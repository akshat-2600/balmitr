"""Request correlation without logging request bodies or patient identifiers."""
import logging
import uuid

logger = logging.getLogger(__name__)


class RequestIdMiddleware:
    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        # Generate our own identifier: untrusted headers cannot forge log entries.
        request.request_id = uuid.uuid4()
        response = self.get_response(request)
        response["X-Request-ID"] = str(request.request_id)
        logger.info("request_id=%s method=%s status=%s", request.request_id, request.method, response.status_code)
        return response
