"""One independent transaction per offline operation. Keep receipts free of payloads."""
import json

from django.core.exceptions import ObjectDoesNotExist
from django.db import IntegrityError, OperationalError, transaction
from django.utils.crypto import salted_hmac
from rest_framework.exceptions import APIException, PermissionDenied

from accounts.models import AuditEvent, CentreAssignment, User
from accounts.permissions import scoped_centres
from centres.models import Centre
from .care_serializers import InterventionSerializer, ReferralSerializer, TaskSerializer, VisitSerializer
from .measurement_serializers import MeasurementInputSerializer
from .measurement_services import record_measurement
from .models import Child, FollowUpTask, HomeVisit, Intervention, Measurement, Referral, SyncReceipt
from .serializers import ChildRegistrationInputSerializer
from .services import register_child, soft_delete_child, update_child
from .sync_metadata import Conflict, require_version
from .sync_recompute import recompute
from .sync_serializers import RESOURCES, SyncOperation

CARE = {FollowUpTask: TaskSerializer, HomeVisit: VisitSerializer,
        Intervention: InterventionSerializer, Referral: ReferralSerializer}


def check_scope(user, centre_id):
    centres = Centre.objects.filter(pk=centre_id, deleted_at__isnull=True)
    if not scoped_centres(user, centres).exists():
        raise PermissionDenied()


def lock_scope(user, centre_id):
    if not user.is_superuser:
        CentreAssignment.objects.select_for_update().get(user=user, centre_id=centre_id)
    return Centre.objects.select_for_update().get(pk=centre_id, deleted_at__isnull=True)


def apply_change(actor, centre, op, request_id):
    model = RESOURCES[op["entity_type"]]
    key = op["entity_client_uuid"]
    action = op["operation_type"]
    data = op["payload"]
    options = dict(actor=actor, request_id=request_id)
    if model is Child:
        if action == "DELETE" and not (actor.is_superuser or actor.role == User.Role.ADMIN):
            raise PermissionDenied()
        if action != "CREATE":
            child = Child.objects.select_for_update().get(centre=centre, client_uuid=key)
            require_version(child, op["base_server_version"])
            if action == "DELETE":
                soft_delete_child(child=child, **options)
                child.refresh_from_db()
                return child, True
        elif Child.objects.filter(centre=centre, client_uuid=key).exists():
            raise Conflict()
        serializer = ChildRegistrationInputSerializer(data={**data, "client_uuid": str(key)})
        serializer.is_valid(raise_exception=True)
        if action == "CREATE":
            return register_child(centre=centre, data=serializer.validated_data, **options), True
        return update_child(child=child, data=serializer.validated_data, **options), True

    child = Child.objects.select_for_update().get(
        pk=op["child_id"], centre=centre, deleted_at__isnull=True,
        consent_status="recorded", consent_recorded_at__isnull=False,
    )
    if model is Measurement:
        if action != "CREATE":
            raise Conflict()
        serializer = MeasurementInputSerializer(data={**data, "client_uuid": str(key)}, context={"child": child})
        serializer.is_valid(raise_exception=True)
        return record_measurement(child=child, data=serializer.validated_data, **options)

    if actor.role != User.Role.AWW or action == "DELETE":
        raise PermissionDenied()
    instance = None
    if action == "UPDATE":
        instance = model.objects.select_for_update().get(pk=key, child=child)
        require_version(instance, op["base_server_version"])
        data = {**data, "version": op["base_server_version"]}
    else:
        data = {**data, "id": str(key), "child_id": str(child.pk)}
    serializer = CARE[model](instance, data=data, partial=instance is not None, context={"child": child})
    serializer.is_valid(raise_exception=True)
    record = serializer.save(version=instance.version + 1) if instance else serializer.save(created_by=actor)
    AuditEvent.objects.create(actor=actor, request_id=request_id, entity_id=record.pk,
                              entity_type=record._meta.model_name, action=action.lower())
    return record, True


@transaction.atomic
def commit_operation(user, centre_id, op, digest, request_id):
    # Serialize concurrent retries for this actor, including first-use receipt creation.
    actor = User.objects.select_for_update().get(pk=user.pk, is_active=True)
    if not actor.is_superuser and actor.role not in (User.Role.AWW, User.Role.ADMIN):
        raise PermissionDenied()
    centre = lock_scope(actor, centre_id)
    key = dict(actor=actor, operation_id=op["operation_id"])
    receipt = SyncReceipt.objects.filter(**key).first()
    if receipt:
        if receipt.fingerprint != digest:
            return {"status": "conflict"}
        return receipt.outcome
    try:
        with transaction.atomic():
            record, changed = apply_change(actor, centre, op, request_id)
            outcome = {"status": "accepted", "server_id": str(record.pk), "version": record.version}
            derived = recompute(record, actor) if changed else None
            if derived is not None:
                outcome["derived"] = derived
    except ObjectDoesNotExist:
        outcome = {"status": "denied"}
    except IntegrityError:
        outcome = {"status": "conflict"}
    except APIException as exc:
        if exc.status_code >= 500:
            raise
        outcome = {"status": {403: "denied", 404: "denied", 409: "conflict"}.get(exc.status_code, "invalid")}
    SyncReceipt.objects.create(**key, fingerprint=digest, outcome=outcome)
    return outcome


def push_item(user, centre_id, raw, index, request_id):
    result = {"index": index}
    if not isinstance(raw, dict):
        return {**result, "status": "invalid"}
    serializer = SyncOperation(data=raw)
    if not serializer.is_valid():
        for field in ("operation_id", "entity_client_uuid"):
            if field in raw and field not in serializer.errors and isinstance(raw[field], str):
                result[field] = raw[field]
        return {**result, "status": "invalid"}
    op = serializer.validated_data
    result.update(operation_id=str(op["operation_id"]), entity_client_uuid=str(op["entity_client_uuid"]))
    try:
        canonical = json.dumps([str(centre_id), raw], sort_keys=True, separators=(",", ":"), allow_nan=False)
        digest = salted_hmac("sync.operation.v1", canonical, algorithm="sha256").hexdigest()
        result.update(commit_operation(user, centre_id, op, digest, request_id))
    except (ObjectDoesNotExist, PermissionDenied):
        result["status"] = "denied"
    except OperationalError:
        result["status"] = "retry"
    except APIException as exc:
        if exc.status_code < 500:
            raise
        result["status"] = "retry"
    return result
