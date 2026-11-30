# Offline sync strategy proposal

## Goal

Support temporary loss of connectivity without losing essential AWW work, while keeping the
Django backend authoritative for identity, centre scope, validation, audit records, growth
assessment, risk, and conflict resolution.

This is a technical proposal for the Week 2 contract review. It is not an implemented protocol
and must not be treated as a substitute for the server sync API planned for Week 10.

## Proposed model

```text
Compose/ViewModel
  -> Repository transaction
      -> Room entity + OutboxOperation (same local transaction)
      -> WorkManager sync worker, when constraints permit
          -> POST /api/v1/sync/push (idempotent batch)
          -> GET /api/v1/sync/pull?cursor=... (delta batch)
      -> Room transaction applies acknowledgements and deltas
```

### Local states

| State | Meaning | User-facing meaning |
|---|---|---|
| `PENDING` | Local operation is queued. | Saved on this device; waiting to synchronise. |
| `IN_FLIGHT` | A worker is attempting transport. | Synchronising. |
| `SYNCED` | The server accepted the operation and returned its version. | Synced. |
| `RETRYABLE_FAILURE` | Network/server-transient failure; retry with backoff. | Waiting to retry. |
| `ACTION_REQUIRED` | Validation, permission, or conflict outcome requires review. | Needs attention; do not silently discard. |

`IN_FLIGHT` must be recoverable after process death: on worker startup, expired in-flight entries
return to `PENDING` unless an acknowledgement can be reconciled safely.

## Outbox requirements

Each offline write is inserted with the changed Room entity in one database transaction. The
conceptual record is:

| Field | Purpose |
|---|---|
| `operation_id` | Client-generated UUID; idempotency key for a single operation. |
| `entity_type` / `entity_client_uuid` | Identifies the locally created or updated entity. |
| `operation_type` | `CREATE`, `UPDATE`, or `DELETE`; exact enum needs the API contract. |
| `base_server_version` | Server version known when editing; enables conflict detection. |
| `payload_version` | Allows future payload changes without ambiguous parsing. |
| `created_at`, `attempt_count`, `next_attempt_at` | Retry ordering and bounded backoff. |
| `state`, `last_error_code` | Drives UI state without storing sensitive raw error payloads. |

The payload must be derived from validated local data. It must not contain JWTs, diagnostic logs,
or data for entities outside the signed-in user's centre.

## Push and pull contract requirements for S3/S4

The final protocol must supply the following; Android implementation is blocked until it does.

### Push

- Authenticated, centre-scoped batch endpoint with per-item results.
- Echoed `operation_id`, entity `client_uuid`, server ID/version, and final status for every item.
- Duplicate `operation_id` must return the original outcome, not create a second record.
- Classification of errors: retryable transport/service error versus validation, permission, or
  conflict error requiring user action.
- Transaction semantics stated explicitly: per-item acceptance is preferred for a mixed batch;
  the server must document any all-or-nothing exceptions.

### Pull

- Opaque, server-issued cursor preferred over device-clock timestamps.
- Stable ordering and pagination, including deletions/tombstones and server version.
- Responses limited to the authenticated user's current centre/role scope.
- Cursor advancement only after the Room apply transaction succeeds.
- Assessment/risk/recommendation updates returned after the server recomputes them.

## Conflict policy options and recommendation

| Entity | Recommended policy | Reason | Server decision required |
|---|---|---|---|
| Child demographic fields | Detect version mismatch; preserve local draft and request review. | Incorrect merge can change identity/guardian data. | Field-level merge rules and supervisor/AWW authority. |
| Measurement | Immutable after accepted save; submit a correction/new measurement rather than overwrite. | Preserves clinical audit history and avoids conflicting values. | Correction model and same-day duplicate rule. |
| Follow-up/home visit/referral state | Server state machine; reject invalid stale transitions and return current state. | Lifecycle must be auditable. | Transition matrix and actor permissions. |
| Food/guidance/reference data | Server version wins; replace cached catalog atomically. | Curated content must remain consistent and reviewed. | Version/eTag and retention rules. |
| Local UI preference | Device/local value wins. | It has no shared clinical or operational meaning. | None. |

No generic last-write-wins policy should be used for clinical or follow-up data. A conflict must
remain visible until the designated user or server rule resolves it.

## Worker scheduling and retry

- Use unique WorkManager work for a one-time manual retry and a periodic reconciliation job.
- Require a connected network for network operations; do not require unmetered connectivity for
  small operational records unless the user/configuration explicitly chooses it.
- Use exponential backoff only for retryable failures; validation and permission failures enter
  `ACTION_REQUIRED` and must not loop indefinitely.
- Perform bounded batches and persist progress after each confirmed batch so cancellation or
  process death does not duplicate work.
- Run pull after a successful push and during app foreground refresh, subject to the same cursor
  guarantees.

## Security and privacy controls

- Store session credentials in Keystore-backed storage when the auth design is implemented;
  never put them in Room or the outbox.
- Minimise cached child data and clear/retain it only according to the yet-to-be-approved logout
  policy.
- Do not include names, measurements, token material, or payloads in application logs.
- Treat a permission failure after sync as a security-relevant state: stop retries and avoid
  exposing server details beyond a safe user message.

## Acceptance tests for future implementation

1. A lost response after server acceptance is retried without creating a duplicate record.
2. A process death during an in-flight operation leaves a recoverable queue state.
3. A validation error remains visible with the local draft intact and does not retry forever.
4. Two devices editing the same child/measurement follow the documented conflict path.
5. A tombstone received through pull removes/hides the cached record without re-uploading it.
6. A server recomputation replaces provisional cached assessment/risk data with the authoritative version.
