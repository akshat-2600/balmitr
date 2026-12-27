"""Read-only monthly analytics, shared by JSON, CSV and report generation."""
import csv
import io
from collections import defaultdict
from datetime import date, datetime, timezone

from django.db.models import Count, F, Min, Q
from rest_framework.exceptions import NotFound, APIException

from centres.models import Centre
from .models import Child, FollowUpTask, GrowthAssessment, Intervention, Measurement, Referral


class EngineMissing(APIException):
    status_code = 503
    default_detail = "Analytics package unavailable."


def centres_for(actor):
    if not actor.is_active or actor.role != "supervisor":
        return Centre.objects.none()
    return Centre.objects.filter(assignments__user=actor, deleted_at=None).order_by("name", "pk")


def boundaries(month):
    start = date.fromisoformat(month + "-01")
    end = date(start.year + (start.month == 12), start.month % 12 + 1, 1)
    return start, end, datetime(end.year, end.month, 1, tzinfo=timezone.utc)


def cohort(ids, month):
    start, end, cutoff = boundaries(month)
    return Child.objects.filter(centre_id__in=ids, centre__deleted_at=None, deleted_at=None,
                                consent_status="recorded", consent_recorded_at__isnull=False,
                                created_at__lt=cutoff, date_of_birth__lt=end)


def observations(children, month):
    start, end, _ = boundaries(month)
    visits = Measurement.objects.filter(child__in=children, deleted_at=None,
        measurement_date__gte=start, measurement_date__lt=end).order_by("measurement_date", "created_at", "id")
    scores = GrowthAssessment.objects.filter(measurement__in=visits.order_by(),
        measurement_version=F("measurement__version"), measurement_date=F("measurement__measurement_date"),
        child_sex=F("measurement__child__sex"), child_date_of_birth=F("measurement__child__date_of_birth"))
    results = dict(scores.order_by().values_list("measurement_id", "result").iterator(chunk_size=500))
    fields = ("id", "child__centre_id", "child_id", "measurement_date", "weight_kg", "length_height_cm", "oedema")
    for order, (pk, centre, child, day, weight, height, oedema) in enumerate(
            visits.values_list(*fields).iterator(chunk_size=500)):
        yield dict(centre=centre, child=child, day=day, weight=weight, height=height,
                   oedema=oedema, result=results.get(pk), order=order)


def monthly(centres, month):
    try:
        from balmitr_ml.analytics import aggregate, ratio
    except ImportError as exc:
        raise EngineMissing from exc
    start, end, cutoff = boundaries(month)
    children = cohort([c.pk for c in centres], month)
    totals = dict(children.values("centre_id").annotate(total=Count("pk")).values_list("centre_id", "total"))
    readings, events = defaultdict(list), defaultdict(dict)
    for row in observations(children, month):
        readings[row["centre"]].append(row)
    interventions = Intervention.objects.filter(child__in=children, deleted_at=None,
        occurred_on__gte=start, occurred_on__lt=end).values("child__centre_id", "child_id").annotate(first=Min("occurred_on"))
    for row in interventions:
        events[row["child__centre_id"]][row["child_id"]] = row["first"]

    def completion(qs, finished):
        counts = qs.values("child__centre_id").annotate(total=Count("pk"), done=Count("pk", filter=finished))
        return {r["child__centre_id"]: ratio(r["done"], r["total"]) for r in counts}

    tasks = completion(FollowUpTask.objects.filter(child__in=children, deleted_at=None, provisional=False,
        due_on__gte=start, due_on__lt=end), Q(completed_on__lt=end))
    referrals = completion(Referral.objects.filter(child__in=children, deleted_at=None,
        created_at__gte=datetime(start.year, start.month, 1, tzinfo=timezone.utc), created_at__lt=cutoff),
        Q(status__in=["attended", "closed"]))
    return [dict(centre_id=str(c.pk), name=c.name, month=month,
                 follow_up=tasks.get(c.pk, ratio(0, 0)), referrals=referrals.get(c.pk, ratio(0, 0)),
                 **aggregate(totals.get(c.pk, 0), readings[c.pk], events[c.pk])) for c in centres]


def centre_or_404(actor, pk):
    centre = centres_for(actor).filter(pk=pk).first()
    if not centre:
        raise NotFound()
    return centre


def export_csv(rows):
    output = io.StringIO(newline="")
    writer = csv.writer(output)
    columns = {"centre_id": "", "month": "", "name": "", "oedema": "", "obese": ""}
    for k in ("coverage", "waz", "haz", "whz", "overweight", "follow_up", "referrals"):
        for field in ("count", "total", "percent"):
            columns[k + "." + field] = ""
        if k in ("waz", "haz", "whz"):
            columns[k + ".severe"] = ""
    for k in ("trend.pairs", "trend.mean_waz_change", "interventions.children", "interventions.pairs",
              "interventions.mean_waz_change", "quality.visits", "quality.implausible", "quality.digit_preference"):
        columns[k] = ""
    writer.writerow(columns)
    for row in rows:
        flat = dict(row)
        for k, v in row.items():
            if isinstance(v, dict):
                flat.update({k + "." + field: value for field, value in v.items()})
        if flat["name"].lstrip().startswith(("=", "+", "-", "@")) or flat["name"].startswith(("\t", "\r", "\n")):
            flat["name"] = "'" + flat["name"]
        writer.writerow([flat[k] for k in columns])
    return output.getvalue()
