# Week 2 Room schema design — draft

Status: design for review, not Room entities or an approved schema. Based on the draft [server ERD](../data/04_week2_erd_dictionary.md), [child/measurement examples](../data/05_week2_child_measurement_api_draft.md), and [auth contract](../project/05_auth_users_openapi.json). Scope and field availability depend on server authorisation. Local cache must contain only data needed by the signed-in role; Room does not mirror server password hashes, private audit records, server sync logs, or all user records.

## Entity relationships

```mermaid
erDiagram
  CENTRE ||--o{ CHILD : contains
  GUARDIAN ||--o{ GUARDIAN_CHILD : linked
  CHILD ||--o{ GUARDIAN_CHILD : linked
  CHILD ||--o{ MEASUREMENT : has
  MEASUREMENT ||--o{ ASSESSMENT : has
  CHILD ||--o{ FOLLOW_UP : has
  CHILD ||--o{ HOME_VISIT : has
  CHILD ||--o{ REFERRAL : has
  RECIPE ||--o{ RECIPE_INGREDIENT : contains
  FOOD_ITEM ||--o{ RECIPE_INGREDIENT : used_in
```

## Identity and common metadata

For offline-creatable records use a stable client-generated `client_uuid` as the local primary key, plus nullable `server_id` until acknowledged. Parent references use local keys, including for children created before sync; mapping to server IDs occurs after acknowledgements. The server's UUID `id` remains authoritative remotely. Locally cached server-only entities may use `server_id` as their primary key. Never change a local primary key when a server ID arrives.

Mutable synced records carry `server_version` (nullable before first acknowledgement), `updated_at` (server timestamp nullable before first acknowledgement), `deleted_at` (server tombstone nullable), and local `sync_status` (`PENDING`, `IN_FLIGHT`, `SYNCED`, `RETRYABLE_FAILURE`, `ACTION_REQUIRED`). Local creation/edit time is separate from the server timestamp and is not a pull cursor. The exact server `client_uuid` uniqueness scope and tombstone policy remain open. Every offline edit and its outbox operation must be committed in one Room transaction.

## Proposed cached fields and mappings

| Room entity | Fields / server mapping | Notes |
|---|---|---|
| User | `server_id`, `role`, optional display fields only if supplied | `/users/me/` currently returns only `id`, `role`; never store JWT/password in Room. |
| Centre | `server_id`, `name`, `code?`, `locality?`, server metadata | Cache only centres returned to this role; centre endpoint is not yet defined. |
| Child | local `client_uuid`, nullable `server_id`, `centre_server_id`, `name`, `date_of_birth`, `sex`, consent representation TBD, common metadata | Maps to S4 Child; offline centre must already be known/authorised. Do not interpret locally entered consent as verified. |
| Guardian / GuardianChild | local IDs, nullable server IDs, minimal `name`/approved contact, child and guardian local keys, relationship/access state when authorised | S4 child-create example embeds guardian; link IDs and consent response are absent. Preserve local link while awaiting approved response. |
| Measurement | local `client_uuid`, nullable `server_id`, `child_local_id`, `measurement_date`, `weight_kg`, `length_height_cm`, `position`, `oedema`, nullable `muac_mm`, server metadata | Maps to S4 fields; `measured_by_id` is server-derived and not yet returned in example. Store precise decimal representation; validate finite positive input and units. |
| Assessment | `server_id`, `measurement_local_id`, `engine_version`, `reference_version`, structured result, `assessed_at` | Server-derived/read-only; null/missing assessment is not normal. Output schema and reassessment history await S5. |
| FoodItem / Recipe / RecipeIngredient | server IDs, names, review/source data and authorised ingredient links | Read-only versioned reference cache; detailed schema/content API remains future work. |
| FollowUp / HomeVisit / Referral | local UUID, nullable server ID, `child_local_id`, server fields/status and common metadata | Future offline workflows; status transitions and field permissions remain unapproved. |
| Notification | server ID, recipient-scoped kind/status/schedule | Only authorised minimal content; device tokens are not in this table. |
| OutboxOperation | operation UUID PK, entity type/local UUID, operation, payload version, base server version, state, attempts, next retry and safe error code | Local-only queue; contains no credentials. Server SyncLog is not replicated; preserve idempotency operation ID across retries. |
| SyncCursor | account/scope key, opaque cursor | Local-only; update atomically with applied pull batch. Server cursor format and scope are undecided. |

Use explicit Room foreign keys and indexes for parent/child lookups and outbox state/order. Local hard deletion of parent records must not cascade unsent operations or silently remove measurement history; define retention and tombstone application with S3/S4. Store dates and times in an agreed lossless format and test migrations once a real schema exists.

## Reconciliation and blockers

- **Identity:** auth draft uses an opaque string user ID; S4 proposes UUIDs. Treat server IDs as opaque strings until approved. Child/measurement examples use UUIDs, but no final uniqueness scope is specified.
- **Consent:** ERD stores child consent fields; create example sends a nested object and response omits it. Do not invent verification or treat `recorded` as approved consent.
- **Audit fields:** S4's common fields are not all returned in API examples. Do not fabricate timestamps, actors, or server versions.
- **Guardian:** nested creation has no returned guardian/link ID. Offline mapping and retry handling require an explicit response and idempotency contract.
- **Sync:** push/pull routes, cursor, conflict and tombstone semantics remain proposals in S2's Week 1 strategy, not approved endpoints.
- **Other planned tables:** centre assignments, sync/audit logs and users outside the current session are server-owned; cache only where a reviewed endpoint and role-specific need exist.
