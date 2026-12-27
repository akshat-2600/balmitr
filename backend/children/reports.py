"""Short-lived authenticated PDF snapshots. No public media files."""
import hashlib
import io
import logging
from datetime import timedelta

from django.utils import timezone
from reportlab.lib.pagesizes import A4
from reportlab.pdfgen.canvas import Canvas
from rest_framework.exceptions import NotFound

from .analytics import centre_or_404, cohort, monthly, observations
from .models import ReportJob


def request_report(actor, centre_id, month, child_id=None):
    centre = centre_or_404(actor, centre_id)
    if child_id and not cohort([centre.pk], month).filter(pk=child_id).exists():
        raise NotFound()
    return ReportJob.objects.create(owner=actor, centre=centre, child_id=child_id, month=month,
                                    expires_at=timezone.now() + timedelta(minutes=15))


def report_lines(job):
    centre = centre_or_404(job.owner, job.centre_id)
    lines = [f"Month: {job.month}    AWC: {centre.pk}"]
    if job.child_id:
        children = cohort([centre.pk], job.month).filter(pk=job.child_id)
        if not children.exists():
            raise NotFound()
        from balmitr_ml.analytics import valid_z
        lines += [f"Child ID: {job.child_id}", "Visit date | kg | cm | WAZ | HAZ | WHZ"]
        for v in observations(children, job.month):
            scores = [valid_z(v, k) for k in ("waz", "haz", "whz")]
            lines.append(f"{v['day']} | {v['weight']} | {v['height']} | " +
                         " | ".join("--" if z is None else f"{z:.3f}" for z in scores))
        if len(lines) == 3:
            lines.append("No measurements in this month.")
        lines.append("-- means missing, inapplicable, flagged or out of date.")
    else:
        row = monthly([centre], job.month)[0]
        for key, label in [
            ("coverage", "Measured / eligible"), ("waz", "Underweight"), ("haz", "Stunting"),
            ("whz", "Wasting"), ("overweight", "WHZ above +2"), ("follow_up", "Follow-ups completed"),
            ("referrals", "Referrals attended or closed (current)")]:
            metric = row[key]
            pct = "n/a" if metric["percent"] is None else f"{metric['percent']:.2f}%"
            severe = f"    Severe: {metric['severe']}" if "severe" in metric else ""
            lines.append(f"{label}: {metric['count']}/{metric['total']} ({pct}){severe}")
        lines.append("Below -2 SD, including severe below -3 SD. Valid denominators vary.")
        lines.append(f"WHZ above +3: {row['obese']}. Oedema recorded (excluded from weight indicators): {row['oedema']}")
        lines.append(f"Children with intervention: {row['interventions']['children']}")
        for key in ("trend", "interventions"):
            group = row[key]
            delta = group["mean_waz_change"]
            lines.append(f"{key.title()}: {group['pairs']} pairs, mean WAZ change: {delta if delta is not None else 'n/a'}")
        q = row["quality"]
        lines += [f"Heuristics: {q['implausible']} flagged visits of {q['visits']}, digit preference: {q['digit_preference']}",
                  "Paired changes are descriptive. They do not establish treatment effects."]
    return lines


def fingerprint(lines):
    return hashlib.sha256("\n".join(lines).encode()).hexdigest()


def render_pdf(lines, individual):
    output = io.BytesIO()
    title = "Child growth report" if individual else "AWC monthly summary"
    pdf = Canvas(output, pagesize=A4, pageCompression=0)
    pdf.setTitle(title)
    for offset in range(0, len(lines), 32):
        pdf.setFillColorRGB(0.09, 0.30, 0.23)
        pdf.rect(0, 745, 596, 97, fill=1, stroke=0)
        pdf.setFillColorRGB(1, 1, 1)
        pdf.setFont("Helvetica-Bold", 20)
        pdf.drawString(36, 785, "BalMitr  /  " + title)
        pdf.setFillColorRGB(0.08, 0.17, 0.15)
        pdf.setFont("Helvetica", 10)
        for i, line in enumerate(lines[offset:offset + 32]):
            pdf.drawString(36, 710 - i * 19, line)
        pdf.drawString(36, 42, f"Confidential   |   Provisional monitoring only   |   Page {pdf.getPageNumber()}")
        pdf.showPage()
    pdf.save()
    return output.getvalue()


def process_queue(limit=10):
    ReportJob.objects.filter(expires_at__lte=timezone.now()).delete()
    queue = ReportJob.objects.filter(state="queued").order_by("expires_at")
    for pk in list(queue.values_list("pk", flat=True)[:limit]):
        if not queue.filter(pk=pk).update(state="processing"):
            continue
        try:
            job = ReportJob.objects.select_related("owner").get(pk=pk)
            lines = report_lines(job)
            pdf = render_pdf(lines, job.child_id is not None)
            ReportJob.objects.filter(pk=pk, expires_at__gt=timezone.now()).update(
                state="ready", document=pdf, fingerprint=fingerprint(lines))
        except Exception as error:
            logging.getLogger(__name__).warning("Report generation failed (%s)", type(error).__name__)
            ReportJob.objects.filter(pk=pk).update(state="failed")


def owned_job(actor, pk):
    job = ReportJob.objects.filter(pk=pk, owner=actor, expires_at__gt=timezone.now()).first()
    if not job:
        raise NotFound()
    centre_or_404(actor, job.centre_id)
    if job.child_id and not cohort([job.centre_id], job.month).filter(pk=job.child_id).exists():
        raise NotFound()
    return job
