"""One generic follow-up reminder per eligible Android installation per day."""
from datetime import timedelta

from django.db.models import Exists, OuterRef, Q
from firebase_admin import exceptions, messaging
from google.auth.exceptions import GoogleAuthError
from requests.exceptions import RequestException

from accounts.firebase_service import FirebaseNotConfigured, firebase_app
from accounts.models import DeviceToken, User

from .models import FollowUpTask


def eligible_devices(now, today):
    tasks = FollowUpTask.objects.filter(
        child__centre__assignments__user_id=OuterRef("user_id"),
        child__centre__deleted_at__isnull=True, child__deleted_at__isnull=True,
        child__consent_status="recorded", child__consent_recorded_at__isnull=False,
        completed_on__isnull=True, deleted_at__isnull=True, due_on__lte=today,
    )
    return DeviceToken.objects.filter(
        Exists(tasks), user__is_active=True, user__role=User.Role.AWW,
        refreshed_at__gte=now - timedelta(days=30),
    ).filter(Q(last_reminder_on__isnull=True) | Q(last_reminder_on__lt=today))


def send_reminder(token):
    message = messaging.Message(
        token=token,
        notification=messaging.Notification(title="BalMitr", body="Open BalMitr to review your tasks."),
        android=messaging.AndroidConfig(ttl=timedelta(hours=1),
                                        notification=messaging.AndroidNotification(tag="balmitr-follow-up")),
    )
    messaging.send(message, app=firebase_app())


def dispatch(now, today, *, apply=False, user_id=None):
    candidates = eligible_devices(now, today)
    if user_id is not None:
        candidates = candidates.filter(user_id=user_id)
    counts = dict(eligible=0, accepted=0, expired=0, failed=0, skipped=0)
    if not apply:
        counts["eligible"] = candidates.count()
        return counts
    for device in candidates.order_by("pk").iterator(chunk_size=100):
        counts["eligible"] += 1
        # Claim with a conditional write before contacting FCM. No transaction spans network I/O.
        current = DeviceToken.objects.filter(pk=device.pk, user_id=device.user_id,
                                             token_digest=device.token_digest)
        claimed = current.filter(Q(last_reminder_on__isnull=True) | Q(last_reminder_on__lt=today))
        if not candidates.filter(pk=device.pk, user_id=device.user_id).exists() or not claimed.update(
                last_reminder_on=today):
            counts["skipped"] += 1
            continue
        try:
            send_reminder(device.token)
        except messaging.UnregisteredError:
            current.delete()
            counts["expired"] += 1
        except (FirebaseNotConfigured, exceptions.FirebaseError, GoogleAuthError, RequestException,
                ValueError, OSError):
            current.filter(last_reminder_on=today).update(last_reminder_on=device.last_reminder_on)
            counts["failed"] += 1
        else:
            counts["accepted"] += 1
    return counts
