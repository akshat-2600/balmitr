# Week 4 — Student 4 child registration progress

Follow-up: consent events now record initial status and later changes, actor,
notice version and time. The scoped `consent-history` action lists events;
historical records are not backfilled. Identical retries of a create operation
return the existing scoped record. Both features and migration 0003 require
tests and a fresh-database migration check. Do not treat a staff assertion as
independently verified consent.

## Integration update — 6 December 2026

The Week 4 integration adds authenticated child create, list, retrieve,
search and full update endpoints at `/api/v1/children/`. Querysets use the
existing centre-assignment scope. AWWs and assigned admins may write;
supervisors may read. Lists are paginated and accept `search`, `centre_id`,
`page` and `page_size`. The POST accepts the draft registration fields plus
`centre_id`; PUT accepts the same fields except `centre_id`. IDs are not
automatically merged: repeated operation IDs and possible matches on child
name, date of birth, sex and guardian name are rejected for review.

The recorded consent value is an operator assertion with a notice version,
actor and timestamp, not independent verification. Consent changes are rejected
until a consent-history workflow exists. Do not process real child data until
the final notice, legal basis and operational privacy controls are reviewed.
Tests were added for scoped access, validation and persistence, but must be run
by the developer. Concurrent duplicate-person detection, partial updates,
offline synchronization and independent privacy review remain open.

The following original progress notes describe the state before this update.

Student 4 is assigned child and guardian create/list/search/update APIs,
validation (birth date, age, consent and duplicates), centre-scoped querysets,
pagination, filters, tests and a Postman collection.

## Available components

- Guardian and GuardianChild models implement the Week 2 draft relationship.
  Guardian access defaults to inactive; the pair is unique and both foreign
  keys use protected deletion. Names and contact details are not identifiers.
- `ChildRegistrationInputSerializer` validates the draft input shape, including
  an offline UUID, sex, guardian, consent status and notice version, and date of
  birth from today through six calendar years ago. It rejects unknown fields,
  including client-supplied centre and guardian-access assertions. This is a
  validation component, not an endpoint or persistence implementation. A
  recorded-consent assertion is not independent proof of consent.
- Tests use synthetic data and an isolated database. The migration is additive
  but has not been tested on a deployed MySQL database.

## Blocked or pending

There is no custom user, centre assignment, JWT API, or centre-scoping
permission implementation in this checkout. Student 3 must supply these before
child or guardian records can be safely exposed. The temporary default user
has already been used by initial migrations; Student 3 must resolve the custom
user migration for existing development databases before integration.

After Student 3's work is integrated, implement authorised create/list/search/
update, pagination and filtering, explicit duplicate and idempotency handling,
and tests proving cross-centre isolation. Agree consent and duplicate-review
semantics; names alone must not identify a duplicate. The API draft remains a
proposal, and the input serializer needs contract review before integration.
Publish a Postman collection for the actual secured routes and responses once
those routes exist; no placeholder endpoint is exposed here.

Never use real child data until the privacy and consent workflow is approved.
