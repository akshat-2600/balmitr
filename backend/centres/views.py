from django.db import IntegrityError, transaction
from django.utils import timezone
from rest_framework import mixins, status, viewsets
from rest_framework.exceptions import PermissionDenied, ValidationError
from rest_framework.response import Response

from accounts.models import CentreAssignment, User
from accounts.permissions import CanAccessAssignedCentre, IsCentreAdministrator, scoped_centres
from .models import Centre
from .serializers import AssignmentSerializer, CentreSerializer


class CentreViewSet(viewsets.ModelViewSet):
    serializer_class = CentreSerializer
    permission_classes = [CanAccessAssignedCentre]

    def get_queryset(self):
        return scoped_centres(self.request.user, Centre.objects.filter(deleted_at__isnull=True)).order_by("name", "id")

    def perform_create(self, serializer):
        # No organisational hierarchy exists yet; only a bootstrap superuser can create centres.
        if not self.request.user.is_superuser:
            raise PermissionDenied("Only a superuser may create a centre until organisational scope is defined.")
        serializer.save(created_by=self.request.user, updated_by=self.request.user)

    def perform_update(self, serializer):
        serializer.save(updated_by=self.request.user)

    def perform_destroy(self, instance):
        instance.deleted_at = timezone.now()
        instance.updated_by = self.request.user
        instance.save(update_fields=["deleted_at", "updated_at", "updated_by"])


class AssignmentViewSet(mixins.ListModelMixin, mixins.CreateModelMixin,
                        mixins.DestroyModelMixin, viewsets.GenericViewSet):
    serializer_class = AssignmentSerializer
    permission_classes = [IsCentreAdministrator]

    def get_queryset(self):
        centres = scoped_centres(self.request.user, Centre.objects.filter(deleted_at__isnull=True))
        return CentreAssignment.objects.filter(centre__in=centres).order_by("id")

    def create(self, request, *args, **kwargs):
        if not request.user.is_superuser:
            raise PermissionDenied("Only a superuser may assign unscoped users until organisation scope is defined.")
        serializer = self.get_serializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        user = serializer.validated_data["user"]
        centre_id = serializer.validated_data["centre_id"]
        centre = scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True, pk=centre_id)).first()
        if centre is None:
            raise ValidationError({"centre_id": "Centre is unavailable."})
        try:
            with transaction.atomic():
                user = User.objects.select_for_update().get(pk=user.pk)
                if not user.is_active or user.role != User.Role.AWW:
                    raise ValidationError({"user_id": "Select an active AWW."})
                if CentreAssignment.objects.filter(user=user).exists():
                    raise ValidationError({"user_id": "AWW is already assigned to a centre."})
                assignment = CentreAssignment.objects.create(user=user, centre=centre)
        except IntegrityError:
            raise ValidationError({"detail": "Assignment already exists."})
        return Response(self.get_serializer(assignment).data, status=status.HTTP_201_CREATED)
