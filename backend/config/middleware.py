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
        if request.path_info.startswith("/api/v1/"):
            response["X-API-Version"] = "1"
            response["Cache-Control"] = "private, no-store"
            if response.status_code >= 400:
                # Keep existing field errors, localized messages and domain codes intact.
                response["X-Error-Code"] = {
                    400: "invalid_request", 401: "authentication_required", 403: "access_denied",
                    404: "not_found", 405: "method_not_allowed", 406: "not_acceptable",
                    409: "conflict", 413: "payload_too_large", 415: "unsupported_media_type",
                    429: "rate_limited", 503: "service_unavailable",
                }.get(response.status_code, "server_error" if response.status_code >= 500 else "request_error")
        logger.info("request_id=%s method=%s status=%s", request.request_id, request.method, response.status_code)
        return response
