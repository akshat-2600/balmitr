# Week 10 offline synchronization

## Member 4 database foundation

Member 4 checks passed as reported by the developer. Migration
children.0008_sync_metadata adds nullable deletion times to the four care tables
and indexes (updated_at, id) to those tables and measurements. Children already
have (centre, updated_at, id). Existing rows remain active. No UUIDs are rewritten.

The writable offline resources in this increment are Child, Measurement,
FollowUpTask, HomeVisit, Intervention and Referral. Child and Measurement keep
their independent client_uuid fields. For care the existing client-supplied
primary key is also exposed as client_uuid. Use pk for care lookups.
Guardian edits belong to the child transaction. Consent history, derived
assessments, credentials, audit logs and server-owned catalogues are not
independent offline write streams.

## Contract for the batch API

- Authenticate and authorize each request and recheck the assignment, consent
  and role for each operation. A denied centre must invalidate the client's
  cached scope. An empty page alone cannot communicate lost access.
- Namespace operation IDs separately from client UUIDs. Check replay before
  applying optimistic concurrency checks. Lock the authorized row inside the
  item transaction and call require_version before update or deletion. Reject
  missing versions on sync. Legacy child PUT accepts an optional version.
  Keep accepted measurements immutable through sync. Preserve stale drafts
  for review. No public care deletion route is added here.
- For permitted soft deletes set deleted_at, increment version and persist
  updated_at atomically. Never send the underlying content for a purge.
- delta_page returns metadata and a continuation cursor for one centre and
  model. Fix a server upper time across pages and use the last (updated_at, id)
  cursor. Recheck visibility before loading live payloads. Child purge removes
  dependent cache entries. On restored consent or reassignment request a fresh
  snapshot including older related rows.
- Persist the completed watermark only after the final local transaction.
  The lower boundary is inclusive. Deduplicate using record identity and version.
  Timestamps alone do not ensure commit order. Handle late commits with overlap
  and periodic authoritative reconciliation before claiming lossless sync.

## Verification

Run tests.test_week10_sync_metadata with config.settings.test. The synthetic
fixture creates 1,000 tasks in the isolated test database and prints an EXPLAIN
plan and page timing. The test asserts a bounded page and one SQL query.
SQLite results do not establish MySQL performance. Check the MySQL plan and
timings separately before deployment. Run tests.test_child_api,
tests.test_week9_care and tests.test_week9_reminders for regressions.

## Member 3 sync API v1

Both endpoints use the existing bearer authentication and no-store responses.
Use one assigned centre per request. The default per-user throttle is 30 pushes
and 120 pulls per minute, subject to the configured Django cache. Multiple
processes need a shared cache for a common limit. Aggregate logs report counts
and elapsed time without record content.

### POST /api/v1/sync/push/

Send JSON with 1 to 50 operations. Synthetic example:

```json
{
  "centre_id": "11111111-1111-4111-8111-111111111111",
  "operations": [{
    "operation_id": "22222222-2222-4222-8222-222222222222",
    "entity_type": "follow_up_task",
    "entity_client_uuid": "33333333-3333-4333-8333-333333333333",
    "operation_type": "CREATE",
    "payload_version": 1,
    "child_id": "44444444-4444-4444-8444-444444444444",
    "payload": {"due_on": "2027-01-09", "reason": "Synthetic follow-up"}
  }]
}
```

| entity_type | operations | payload |
|---|---|---|
| child | CREATE, UPDATE, admin DELETE | complete registration including guardian and consent, or {} on delete |
| measurement | CREATE | measurement input, including date, weight, length/height, position and oedema |
| follow_up_task, home_visit, intervention, referral | AWW CREATE, UPDATE | existing care create or partial edit fields |

Identity fields belong in the envelope. Omit child_id for child operations.
For dependent records use the server child ID after registration succeeds.
Send base_server_version only on UPDATE and DELETE. Supervisors have read access.
For edits apply the existing care state transitions. Preserve pending drafts on conflict.

HTTP 200 includes results in input order with zero-based index, valid operation_id
and entity_client_uuid where available, and status. accepted includes server_id
and version. A rejected item does not roll back siblings. denied, conflict and
invalid need review. Issue a fresh operation ID for a corrected submission.
Retry retry results and interrupted requests with unchanged operation IDs and
payloads. Back off on HTTP 429 and 5xx. Refresh authentication on 401. Recheck
scope on 403. A malformed outer batch returns 400 before processing any items.

Migration children.0009_sync_receipt stores the per-user operation UUID, a keyed
fingerprint and minimal outcome in the same transaction as the write. Reusing
an ID with different content returns conflict. Invalid envelopes and transient
errors do not reserve IDs. Keep receipts across retries. No expiry is configured.
Coordinate signing-key rotation with outstanding retries.

### GET /api/v1/sync/pull/

Supply centre_id and entity_type. Optional limit is 1–200 (default 100).
Omit updated_since for initial load, otherwise use the previous completed
watermark as an ISO timestamp with timezone. For more pages send the returned
next_cursor URL-encoded with the same centre and resource instead of updated_since.
The signed cursor is bound to user, centre and resource and expires after one
hour. Restart from the last completed watermark on cursor expiry.

Each changes entry includes server_id, entity_client_uuid, version, updated_at,
deleted_at, purge and payload. A purge has null payload even when triggered by
consent withdrawal. Active payloads use existing detail serializers. Retry a
409 page without advancing. Only the final page returns a non-null watermark.
Use separate checkpoints per account, centre and entity type.

Run tests.test_week10_sync_api for API coverage and a sequential 50-operation
upload, replay and pull timing. This is a synthetic functional load check.
Multi-worker MySQL contention remains unverified. See the device checks below.
Member 3 checks passed as reported by the developer.

## Member 5 derived results

The sync write path now refreshes enabled server calculations and meal eligibility.
See [server recomputation and Android LMS assets](../ml/20_week10_sync_recomputation.md)
for the derived result fields, confirmation flow, asset format and pending checks.
Member 5 checks passed as reported by the developer.

## Member 2 Android synchronization

The [Android worker and queue](../android/week10_sync.md) now use the batch API,
Room 9 checkpoints, ordered uploads and deferred derived-result refresh.
Member 2 checks passed as reported by the developer after correcting the simulated
network interruption in the Android test double.

## Member 1 sync status

Home, Children, child profile and care show centre-wide status, manual sync,
last successful completion and per-record states. Registration, risk and food
screens include connectivity notices. The sync panel uses existing Material
theme colours, visible labels, a polite live region and flexible-height controls.
The developer reported the Member 1 Android checks passed, including build,
lint, unit tests and the targeted UI, sync and database device tests.

## Development deployment verification

On 27 December 2026 the developer's MySQL deployment applied children.0008
and children.0009, passed Django checks and resolved both sync routes.
The initial pull returned 22 records across six streams. Two subsequent
updated_since cycles returned zero changes. All 18 GET requests returned
HTTP 200.

After the developer switched off airplane mode, automatic sync uploaded a
synthetic child and then a measurement. Both accepted receipt IDs matched
the stored records. The child belonged to the expected centre and the
measurement linked to that child. The database contained one measurement,
one growth assessment and one risk assessment. The receipt reported risk
refreshed and recommendations unavailable. The stored name differed from
the test label, so use receipt IDs for verification.

The developer reported that three manual syncs left the record and receipt
counts unchanged. Recovery after disconnecting the USB backend tunnel and
conflict detection for a stale follow-up edit on a second device also passed.

The developer reported that pending records remained available while
navigating offline and synced after reconnection. Hindi layout, enlarged
text and TalkBack checks passed in the same round of manual testing.
The short offline session did not establish seven-day persistence.
