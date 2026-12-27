import logging
from collections import Counter
from time import monotonic

from drf_spectacular.utils import extend_schema
from rest_framework.parsers import JSONParser
from rest_framework.response import Response
from rest_framework.throttling import ScopedRateThrottle
from rest_framework.views import APIView

from .sync_pull import pull_page
from .sync_serializers import SyncBatch, SyncBatchResponse, SyncPageResponse, SyncQuery
from .sync_service import check_scope, push_item
from .views import ChildPermission

logger = logging.getLogger(__name__)


class SyncView(APIView):
    permission_classes = [ChildPermission]
    throttle_classes = [ScopedRateThrottle]
    parser_classes = [JSONParser]

    def finalize_response(self, *args, **kwargs):
        response = super().finalize_response(*args, **kwargs)
        response["Cache-Control"] = "no-store"
        return response


class SyncPushView(SyncView):
    throttle_scope = "sync_push"

    @extend_schema(request=SyncBatch, responses=SyncBatchResponse)
    def post(self, request):
        start = monotonic()
        batch = SyncBatch(data=request.data)
        batch.is_valid(raise_exception=True)
        data = batch.validated_data
        check_scope(request.user, data["centre_id"])
        results = [
            push_item(request.user, data["centre_id"], item, i, getattr(request, "request_id", None))
            for i, item in enumerate(data["operations"])
        ]
        logger.info("sync push counts=%s elapsed_ms=%.1f",
                    dict(Counter(item["status"] for item in results)), (monotonic() - start) * 1000)
        return Response({"results": results})


class SyncPullView(SyncView):
    throttle_scope = "sync_pull"

    @extend_schema(parameters=[SyncQuery], responses=SyncPageResponse)
    def get(self, request):
        start = monotonic()
        query = SyncQuery(data=request.query_params)
        query.is_valid(raise_exception=True)
        page = pull_page(request.user, query.validated_data)
        logger.info("sync pull resource=%s count=%d elapsed_ms=%.1f", query.validated_data["entity_type"],
                    len(page["changes"]), (monotonic() - start) * 1000)
        return Response(page)
