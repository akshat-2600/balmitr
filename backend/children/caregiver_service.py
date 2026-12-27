"""One account-bound invitation per guardian link. Serialize mutations on the child."""
import secrets
from datetime import timedelta

from django.db import transaction
from django.utils import timezone
from django.utils.crypto import salted_hmac
from django.utils.translation import get_language
from rest_framework.exceptions import NotFound

from accounts.models import AuditEvent, User
from .models import CaregiverAccess, Child, FollowUpTask, GuardianChild
from .risk_service import eligible_children, risk_for, RiskUnavailable


def unavailable():
    raise NotFound("लिंक या कोड उपलब्ध नहीं है।" if get_language() == "hi" else "Link or code unavailable.")


def digest(code):
    return salted_hmac("guardian-invitation-v1", code, algorithm="sha256").hexdigest()


def revoke_all(child):
    CaregiverAccess.objects.filter(link__child=child).delete()
    child.guardian_links.update(access_active=False)


def audit(actor, child, action):
    AuditEvent.objects.create(actor=actor, entity_type="caregiver_access", entity_id=child.pk, action=action)


@transaction.atomic
def manage_link(actor, child_id, recipient_id=None):
    child = Child.objects.select_for_update().filter(
        pk=child_id, centre__assignments__user=actor, centre__deleted_at=None, deleted_at=None).first()
    if actor.role != User.Role.AWW or not child:
        unavailable()
    if recipient_id is None:
        revoke_all(child)
        audit(actor, child, "revoke")
        return
    links = list(child.guardian_links.order_by("id")[:2])
    if (len(links) != 1 or child.consent_status != "recorded" or not child.consent_recorded_at
            or not User.objects.filter(pk=recipient_id, role=User.Role.CAREGIVER, is_active=True,
                                       is_staff=False, is_superuser=False).exists()):
        unavailable()
    code = secrets.token_hex(8).upper()
    revoke_all(child)
    CaregiverAccess.objects.create(link=links[0], recipient_id=recipient_id, issued_by=actor,
                                   digest=digest(code), expires_at=timezone.now() + timedelta(minutes=10))
    audit(actor, child, "issue")
    return code


@transaction.atomic
def redeem(actor, code):
    pending = CaregiverAccess.objects.filter(recipient=actor, digest=digest(code), redeemed_at=None)
    child_id = pending.values_list("link__child_id", flat=True).first()
    if not child_id:
        unavailable()
    child = Child.objects.select_for_update().filter(
        pk=child_id, deleted_at=None, centre__deleted_at=None, consent_status="recorded",
        consent_recorded_at__isnull=False).first()
    if not child:
        unavailable()
    access = pending.select_for_update().filter(link__child=child, link__access_active=False,
                                                expires_at__gt=timezone.now()).first()
    if not access or not User.objects.filter(pk=access.issued_by_id, is_active=True, role=User.Role.AWW,
                                              centre_assignments__centre=child.centre).exists():
        unavailable()
    access.redeemed_at = timezone.now()
    access.digest = None
    access.save(update_fields=["digest", "redeemed_at"])
    GuardianChild.objects.filter(pk=access.link_id).update(access_active=True)
    audit(actor, child, "redeem")


def summaries(actor):
    from foods.guidance import cards
    linked = GuardianChild.objects.filter(access_active=True, caregiveraccess__recipient=actor,
                                           caregiveraccess__redeemed_at__isnull=False)
    today = timezone.localdate()
    results = []
    for child in eligible_children().filter(pk__in=linked.values("child_id")).order_by("pk"):
        dob = child.date_of_birth
        months = (today.year - dob.year) * 12 + today.month - dob.month - (today.day < dob.day)
        try:
            level = risk_for(child)["level"]
        except RiskUnavailable:
            level = "unknown"
        due = FollowUpTask.objects.filter(child=child, deleted_at=None, completed_on=None,
                                           provisional=False).order_by("due_on").values_list("due_on", flat=True).first()
        results.append(dict(name=child.name, months=months, next_visit=due,
                            growth=[{"date": v.measurement_date, "kg": str(v.weight_kg)}
                                    for v in child.risk_visits[-12:] if not v.oedema],
                            guidance=cards(months, level)))
    return results
