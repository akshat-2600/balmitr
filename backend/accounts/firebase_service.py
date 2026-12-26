"""Verify Firebase identities and provision inactive local accounts."""
import uuid
from hashlib import sha256

import firebase_admin
from django.conf import settings
from django.db import IntegrityError, transaction
from firebase_admin import auth, credentials

from .models import FirebaseIdentity, User


class FirebaseNotConfigured(Exception):
    pass


def token_error_category(error):
    """Return a fixed diagnostic category, never the provider's raw message."""
    parts = []
    current = error
    for _ in range(4):
        if current is None:
            break
        parts.append(str(current).lower())
        current = current.__cause__
    detail = " ".join(parts)
    if "too early" in detail or "used before" in detail or "issued in the future" in detail:
        return "clock_or_issued_in_future"
    if "expired" in detail:
        return "expired"
    if "audience" in detail or '"aud"' in detail:
        return "audience"
    if "issuer" in detail or '"iss"' in detail:
        return "issuer"
    if "signature" in detail:
        return "signature"
    return "other"


def firebase_app():
    if not settings.FIREBASE_PROJECT_ID:
        raise FirebaseNotConfigured("Firebase project is not configured")
    try:
        app = firebase_admin.get_app("balmitr")
    except ValueError:
        try:
            app = firebase_admin.initialize_app(credentials.ApplicationDefault(),
                                                {"projectId": settings.FIREBASE_PROJECT_ID}, name="balmitr")
        except ValueError:  # Another request initialized the named app.
            app = firebase_admin.get_app("balmitr")
    return app


def verify_firebase_token(token):
    app = firebase_app()
    # Firebase and the local server can differ slightly in clock time. The SDK
    # permits a bounded skew while still verifying signature, expiry and revocation.
    return auth.verify_id_token(token, app=app, check_revoked=True, clock_skew_seconds=30)


def identity_from_claims(claims):
    uid = claims.get("uid")
    firebase_claim = claims.get("firebase")
    if not isinstance(firebase_claim, dict):
        raise ValueError("Invalid Firebase claims")
    provider = firebase_claim.get("sign_in_provider")
    if not isinstance(uid, str) or not uid or len(uid) > 128:
        raise ValueError("Invalid identity")
    if provider == "google.com":
        email = claims.get("email")
        if claims.get("email_verified") is not True or not isinstance(email, str) or not email or len(email) > 254:
            raise ValueError("Verified email is required")
    elif provider == "phone":
        phone = claims.get("phone_number")
        if not isinstance(phone, str) or not phone.startswith("+") or len(phone) > 32:
            raise ValueError("Verified phone is required")
    else:
        raise ValueError("Unsupported sign-in method")
    return uid, provider


def get_or_create_identity(uid, provider, claims):
    # Hash the case-sensitive UID before storage: MySQL commonly uses a
    # case-insensitive text collation, which must not merge distinct UIDs.
    uid_hash = sha256(uid.encode("utf-8")).hexdigest()
    existing = FirebaseIdentity.objects.select_related("user").filter(uid_hash=uid_hash).first()
    if existing:
        return existing, False
    try:
        with transaction.atomic():
            user = User(username=f"firebase_{uuid.uuid4().hex}", is_active=False)
            if provider == "google.com":
                user.email = claims["email"]
            else:
                user.phone = claims["phone_number"]
            user.set_unusable_password()
            user.save()
            return FirebaseIdentity.objects.create(uid_hash=uid_hash, user=user), True
    except IntegrityError:
        # If two verified requests arrived concurrently, the losing transaction
        # has rolled back both its user and identity; use the winning record.
        existing = FirebaseIdentity.objects.select_related("user").filter(uid_hash=uid_hash).first()
        if existing is None:
            raise
        return existing, False
