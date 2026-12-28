from django.http import HttpResponse
from django.urls import reverse
from django.utils import timezone
from drf_spectacular.utils import extend_schema
from rest_framework import serializers
from rest_framework.exceptions import NotFound, ValidationError
from rest_framework.permissions import BasePermission
from rest_framework.response import Response
from rest_framework.throttling import ScopedRateThrottle
from rest_framework.views import APIView

from .analytics import centre_or_404, centres_for, export_csv, monthly
from .reports import fingerprint, owned_job, report_lines, request_report
from .serializers import StrictInputSerializer


class Period(StrictInputSerializer):
    month = serializers.RegexField(r"^20[0-9]{2}-(0[1-9]|1[0-2])$")

    def validate_month(self, value):
        if value > timezone.localdate().strftime("%Y-%m"):
            raise ValidationError("Future period.")
        return value


class Filters(Period):
    centre_id = serializers.UUIDField(required=False)


class PageFilters(Filters):
    page = serializers.IntegerField(default=1, min_value=1, max_value=100000)


class ReportInput(Period):
    centre_id = serializers.UUIDField()
    child_id = serializers.UUIDField(required=False)


class ReportInfo(serializers.Serializer):
    id = serializers.UUIDField()
    state = serializers.CharField()
    expires_at = serializers.DateTimeField()
    download = serializers.CharField(allow_null=True)


class Supervisor(BasePermission):
    def has_permission(self, request, view):
        user = request.user
        return user.is_authenticated and user.is_active and user.role == "supervisor"


class Private(APIView):
    permission_classes = [Supervisor]

    def finalize_response(self, request, response, *args, **kwargs):
        response = super().finalize_response(request, response, *args, **kwargs)
        response["Cache-Control"] = "private, no-store"
        return response


def filtered(request, schema):
    # QueryDict otherwise silently picks the last centre or period.
    if any(len(values) != 1 for _, values in request.query_params.lists()):
        raise ValidationError("Specify each filter only once.")
    params = schema(data=request.query_params)
    params.is_valid(raise_exception=True)
    data = params.validated_data
    centres = centres_for(request.user)
    if "centre_id" in data:
        centre_or_404(request.user, data["centre_id"])
        centres = centres.filter(pk=data["centre_id"])
    return data, centres


class AnalyticsView(Private):
    @extend_schema(parameters=[PageFilters], responses={200: dict})
    def get(self, request):
        data, centres = filtered(request, PageFilters)
        page = data["page"]
        offset = (page - 1) * 10
        rows = list(centres[offset:offset + 11])
        return Response({"page": page, "next_page": page + 1 if len(rows) > 10 else None,
                         "results": monthly(rows[:10], data["month"])})


class ExportView(Private):
    @extend_schema(parameters=[Filters], responses={(200, "text/csv"): str})
    def get(self, request):
        data, centres = filtered(request, Filters)
        rows = list(centres[:101])
        if len(rows) > 100:
            raise ValidationError("Filter by centre to export.")
        response = HttpResponse(export_csv(monthly(rows, data["month"])), content_type="text/csv; charset=utf-8")
        response["Content-Disposition"] = 'attachment; filename="centres.csv"'
        return response


def info(job):
    return dict(id=str(job.pk), state=job.state, expires_at=job.expires_at,
                download=reverse("report-download", args=[job.pk]) if job.state == "ready" else None)


class ReportRequestView(Private):
    throttle_classes = [ScopedRateThrottle]
    throttle_scope = "report_create"

    @extend_schema(request=ReportInput, responses={202: ReportInfo})
    def post(self, request):
        serializer = ReportInput(data=request.data)
        serializer.is_valid(raise_exception=True)
        return Response(info(request_report(request.user, **serializer.validated_data)), status=202)


class ReportStatusView(Private):
    @extend_schema(responses=ReportInfo)
    def get(self, request, pk):
        return Response(info(owned_job(request.user, pk)))


class DownloadView(Private):
    @extend_schema(responses={(200, "application/pdf"): bytes})
    def get(self, request, pk):
        job = owned_job(request.user, pk)
        if job.state != "ready" or not job.document:
            raise NotFound()
        if fingerprint(report_lines(job)) != job.fingerprint or job.expires_at <= timezone.now():
            raise NotFound()
        response = HttpResponse(bytes(job.document), content_type="application/pdf")
        response["Content-Disposition"] = 'attachment; filename="balmitr-report.pdf"'
        return response
