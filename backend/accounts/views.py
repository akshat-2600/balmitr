import logging

from django.conf import settings
from firebase_admin import auth, exceptions as firebase_exceptions
from google.auth.exceptions import GoogleAuthError
from drf_spectacular.utils import extend_schema
from rest_framework import status
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.throttling import AnonRateThrottle
from rest_framework.views import APIView
from rest_framework_simplejwt.exceptions import TokenError
from rest_framework_simplejwt.tokens import RefreshToken
from rest_framework_simplejwt.views import TokenObtainPairView, TokenRefreshView

from .firebase_service import FirebaseNotConfigured, get_or_create_identity, identity_from_claims, token_error_category, verify_firebase_token
from .serializers import CurrentUserSerializer, FirebaseExchangeSerializer, FirebasePendingSerializer, FirebaseTokenPairSerializer, LogoutSerializer

logger = logging.getLogger(__name__)


class CurrentUserView(APIView):
    permission_classes = [IsAuthenticated]
    serializer_class = CurrentUserSerializer

    @extend_schema(responses=CurrentUserSerializer)
    def get(self, request):
        return Response(self.serializer_class(request.user).data)


class LoginThrottle(AnonRateThrottle):
    scope = "login"


class RefreshThrottle(AnonRateThrottle):
    scope = "refresh"


class FirebaseThrottle(AnonRateThrottle):
    scope = "firebase"


class FirebaseExchangeView(APIView):
    authentication_classes = []
    permission_classes = [AllowAny]
    throttle_classes = [FirebaseThrottle]
    serializer_class = FirebaseExchangeSerializer

    @extend_schema(request=FirebaseExchangeSerializer, responses={200: FirebaseTokenPairSerializer, 202: FirebasePendingSerializer})
    def post(self, request):
        serializer = self.serializer_class(data=request.data)
        serializer.is_valid(raise_exception=True)
        try:
            claims = verify_firebase_token(serializer.validated_data["id_token"])
        except (auth.InvalidIdTokenError, auth.RevokedIdTokenError, auth.UserDisabledError, ValueError) as error:
            logger.warning("Firebase token verification rejected (%s; category=%s)", type(error).__name__, token_error_category(error))
            return Response({"detail": "Invalid or unsupported identity token."}, status=status.HTTP_401_UNAUTHORIZED)
        except (FirebaseNotConfigured, firebase_exceptions.FirebaseError, GoogleAuthError):
            return Response({"detail": "Identity verification is unavailable."}, status=status.HTTP_503_SERVICE_UNAVAILABLE)
        try:
            uid, provider = identity_from_claims(claims)
        except ValueError:
            logger.warning("Firebase verified identity failed claim validation")
            return Response({"detail": "Invalid or unsupported identity token."}, status=status.HTTP_401_UNAUTHORIZED)
        identity, _ = get_or_create_identity(uid, provider, claims)
        if not identity.user.is_active:
            return Response({"status": "approval_required", "request_id": str(identity.pk)}, status=status.HTTP_202_ACCEPTED)
        refresh = RefreshToken.for_user(identity.user)
        return Response({"access": str(refresh.access_token), "refresh": str(refresh)})


class LoginView(TokenObtainPairView):
    permission_classes = [AllowAny]
    throttle_classes = [LoginThrottle]


class RefreshView(TokenRefreshView):
    permission_classes = [AllowAny]
    throttle_classes = [RefreshThrottle]


class LogoutView(APIView):
    permission_classes = [IsAuthenticated]
    serializer_class = LogoutSerializer

    def post(self, request):
        serializer = self.serializer_class(data=request.data)
        serializer.is_valid(raise_exception=True)
        try:
            token = RefreshToken(serializer.validated_data["refresh"])
            if str(token.get(settings.SIMPLE_JWT.get("USER_ID_CLAIM", "user_id"))) != str(request.user.pk):
                raise TokenError("Invalid token")
            token.blacklist()
        except TokenError:
            return Response({"detail": "Invalid or expired refresh token."}, status=status.HTTP_400_BAD_REQUEST)
        return Response(status=status.HTTP_204_NO_CONTENT)
