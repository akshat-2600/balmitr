"""Server-bounded, centre-scoped delta pages."""
from datetime import datetime, timezone as tz
from uuid import UUID

from django.core import signing
from django.core.exceptions import ObjectDoesNotExist
from django.db import transaction
from django.utils import timezone
from rest_framework.exceptions import PermissionDenied, ValidationError

from .care_service import visible_children
from .measurement_serializers import MeasurementOutputSerializer
from .models import Child, Measurement
from .serializers import ChildOutputSerializer
from .sync_metadata import Conflict, Cursor, delta_page
from .sync_serializers import RESOURCES
from .sync_service import CARE, lock_scope

OUTPUT = {Child: ChildOutputSerializer, Measurement: MeasurementOutputSerializer, **CARE}
SALT = "children.sync.page.v1"


def window(query, scope):
    if "cursor" not in query:
        now = timezone.now()
        return query.get("updated_since", datetime(1970, 1, 1, tzinfo=tz.utc)), now, None
    try:
        bound, start, end, stamp, key = signing.loads(query["cursor"], salt=SALT, max_age=3600)
    except signing.BadSignature as exc:
        raise ValidationError("Invalid or expired cursor.") from exc
    if bound != scope:
        raise ValidationError("Cursor belongs to a different stream.")
    return datetime.fromisoformat(start), datetime.fromisoformat(end), Cursor(datetime.fromisoformat(stamp), UUID(key))


@transaction.atomic
def pull_page(user, query):
    centre_id = query["centre_id"]
    model = RESOURCES[query["entity_type"]]
    scope = [str(user.pk), str(centre_id), query["entity_type"]]
    start, end, after = window(query, scope)
    try:
        lock_scope(user, centre_id)
    except ObjectDoesNotExist as exc:
        raise PermissionDenied() from exc
    changes, cursor = delta_page(model, user=user, centre_id=centre_id, updated_since=start,
                                 until=end, after=after, limit=query["limit"])
    parents = visible_children(user).filter(centre_id=centre_id)
    rows = parents if model is Child else model.objects.filter(
        child__in=parents, deleted_at__isnull=True,
    ).select_related("child")
    records = rows.in_bulk([change.id for change in changes if not change.purge])
    items = []
    for change in changes:
        row = records.get(change.id)
        if not change.purge and (row is None or row.version != change.version or row.updated_at != change.updated_at):
            # The record changed between metadata and payload reads. Retry without advancing.
            raise Conflict()
        items.append({
            "server_id": str(change.id), "entity_client_uuid": str(change.client_uuid),
            "version": change.version, "updated_at": change.updated_at, "deleted_at": change.deleted_at,
            "purge": change.purge, "payload": None if change.purge else OUTPUT[model](row).data,
        })
    token = None
    if cursor:
        token = signing.dumps([scope, start.isoformat(), end.isoformat(), cursor.updated_at.isoformat(),
                               str(cursor.id)], salt=SALT)
    return {"changes": items, "next_cursor": token, "watermark": None if token else end}
