# Week 5 — Member 3: API and audit foundations

## Contract

Existing API error bodies remain unchanged for Android compatibility. Validation errors are DRF field-to-error mappings; other handled errors normally use `detail`. Status codes distinguish invalid input (400), authentication (401), permissions (403), scoped missing objects (404), throttling (429) and temporary identity-provider failures (503). A future uniform envelope needs a versioned, coordinated client change.

Every response passing through Django middleware receives a server-generated `X-Request-ID`. Logs record this identifier, HTTP method and status only; do not log bodies, tokens, query parameters, names or measurements. Existing login, refresh and Firebase endpoints use their existing per-minute throttles. DRF's cache-backed throttling is not a complete security control; production requires an appropriate shared cache and deployment-level controls.

Child creation and updates create an `AuditEvent` in the same database transaction. The event stores actor, child UUID, action, time and request ID, but not old/new sensitive values. Successful identical create retries do not create a duplicate event. The API soft-deletes a child only for an administrator assigned to its centre or a superuser; deleted children remain available through the existing scoped tombstone feed. Existing audit entries are not retrospectively created. This records API changes through these services only, not arbitrary admin, direct ORM or database changes. Storage-level immutability, privileged review, retention, and operational audit controls remain to be defined.

## Dependencies and verification

Student 4's measurement endpoints are not in this checkout. The `Measurement` model is included in `children.0001_initial`; measurement change/delete auditing cannot be attached safely until the endpoint write paths exist. The MySQL GitHub Actions job is configured but its result has not been observed. PR review and merging remain manual and were not performed.

Swagger contains a synthetic child-registration request and documents soft deletion. API/schema tests, audit rollback, role and centre tests have been authored but must be run by the user. No real child data should be used for the examples or checks.
