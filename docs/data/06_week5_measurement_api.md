# Week 5 measurement API — Member 4

The existing `Measurement` model and initial migration are reused. Endpoints require a JWT and a child in an active assigned centre. AWWs and admins can create and edit; supervisors can read; assigned admins and superusers can soft-delete. Writes require the child's consent status to be `recorded`; this records a staff assertion, not independent consent verification.

- `GET` / `POST /api/v1/children/{child_id}/measurements/` lists or creates measurements.
- `GET` / `PUT` / `DELETE /api/v1/children/{child_id}/measurements/{measurement_id}/` reads, edits or soft-deletes a measurement. PUT requires the current `version`; stale updates return 409.
- `GET /api/v1/children/{child_id}/growth-history/` returns paginated raw measurements in reverse chronological order. It does not calculate or store assessments.

Create inputs: `client_uuid`, `measurement_date`, `weight_kg`, `length_height_cm`, `position` (`lying`/`standing`), explicit boolean `oedema`, and optional nullable `muac_mm`. Values use kg, cm and mm. Dates must be on or after birth and no later than today; decimal values must be positive and fit the model. A same-payload retry of the same client UUID returns 200; conflicting or inaccessible UUIDs receive a generic validation error. An edit retains the original client UUID. The audit event and mutation share a transaction; events contain metadata only, not previous values.

`assessment` is always null: `pending_growth_assessment` is a no-op integration point, not a result. The position warning reports when the recorded method differs from age guidance; it never changes the measurement or rejects an alternate method. WHO describes lying length below age two and standing height from age two, with exceptions for children unable to use the preferred method: https://iris.who.int/bitstream/handle/10665/346568/WHO-HEP-NFS-21.41-eng.pdf?isAllowed=y&sequence=1#page=43. Clinical review, measurement correction history, same-day duplicates, consent policy and a deployed engine contract remain open.

Tests and OpenAPI checks were authored but not executed by the assistant. Verify in an isolated development environment before use with real data.
