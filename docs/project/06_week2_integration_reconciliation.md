# Week 2 cross-team integration reconciliation

Status: working engineering baseline, accepted by the project owner on 1 December 2026 with design decisions delegated to the lead developer. The backend and Android application do not yet exist. Sources: [S1 wireframes](../ux/05_week2_wireframes.md), [S2 Room design](../android/03_week2_room_schema.md), [S3 architecture](04_system_architecture_week2.md), [S3 auth OpenAPI](05_auth_users_openapi.json), [S4 ERD](../data/04_week2_erd_dictionary.md), [S4 API examples](../data/05_week2_child_measurement_api_draft.md), and [S5 calculator contract](../ml/14_week2_contract_reconciliation.md).

## Field-by-field handoff

| Concept | S1 presentation | S2 Room / client | S3/S4 server and API draft | S5 calculator | Reconciled direction / status |
|---|---|---|---|---|---|
| User identity and role | Login and role home | `server_id`, `role` | `/users/me/` returns opaque string ID and role; ERD proposes UUID | Not used | Treat IDs as opaque strings on client. UUID storage can remain a server detail. Role/centre scope enforced server-side. Draft-compatible. |
| Centre | Display authorised centre | `centre_server_id` | Child create accepts `centre_id`; ERD links Child to Centre | Not used | Use server-authorised centre ID, never trust client selection. Centre-list endpoint is not specified. |
| Child identity | Search/select child | Stable local `client_uuid`, optional `server_id` | Create example returns both `client_uuid` and `id` | Not used | Keep local UUID stable and map server ID on acknowledgement; do not invent list/search API. |
| Name | Required registration input | `name` | Child `name` | Not used | Send name only after client validation; backend validates and scopes. Name is not a unique identifier. |
| DOB and sex | Date picker; F/M for growth reference | `date_of_birth`, `sex` | Child `date_of_birth` ISO date and `sex` | `date_of_birth`, `sex` | Use ISO dates and F/M for this draft; do not conflate reference input with broader identity policy. Reject future DOB server-side. |
| Guardian and consent | Guardian name, notice/consent review | Local guardian/link; consent representation pending | Request nests guardian/consent; response omits their IDs/status; ERD stores separate links and consent fields | Not used | Preserve local draft; never infer verified consent or invent server IDs. S3/S4 and privacy reviewer must approve representation, acknowledgement and lawful basis. |
| Measurement date and values | Date, kg, cm, position, oedema, optional mm | Local measurement linked to local child | Measurement example uses matching field names and units | Same names and units | `measurement_date`, `weight_kg`, `length_height_cm`, `position`, explicit boolean `oedema`, nullable `muac_mm`; validate finite positive numbers and dates at server. |
| Recorder and audit | No editable actor field | No fabricated actor/timestamps | Server derives recorder; ERD has audit fields not in example response | Not used | Server owns actor and timestamps. Add response fields only through a reviewed contract; absence is not a value. |
| Assessment | Unavailable/pending, then server result | Read-only result linked to measurement | Example returns `assessment: null`; ERD stores result and engine/reference versions | Returns indicators, warnings, versions and overall, no embedded risk | Null means unavailable, never normal. Server service persists full actual result plus input provenance and real versions; assessment endpoint/shape still needs S3/S4/S5 agreement. |
| Risk and food | Plain-language reasons, provisional marker | Cache only authorised server output | Future APIs, not yet in auth OpenAPI | Food returns dictionary; risk is separate uncommitted rules | No invented response fields, version or model predictions. Rule/content approval is outstanding. |
| Errors | Field messages, retry and needs-attention states | Map errors at repository boundary | S3 `error.code`, `error.message`, optional `error.details` and `request_id`; S4 example matches | Growth returns `errors` or can raise exceptions | Service translates errors to S3 envelope without exposing sensitive details; no direct ML exception or stack trace in UI. |
| Offline/sync | Pending, syncing, synced, needs attention | Atomic entity/outbox writes; local UUID, `server_version`, cursor | S4 proposes version/client UUID/tombstone; sync endpoint not approved | Server recomputes once integrated | Do not mark server acceptance until acknowledged; dependent measurement waits for child server ID. Idempotency scope, cursor, conflict and revocation require S2/S3/S4 approval. |

## Screen-to-field walkthrough

1. **Login:** `username`/`password` match the auth draft. Phone-as-identifier, token rotation and logout/cache behavior remain unresolved.
2. **AWW home:** authorised centre and sync state are needed, but neither a centre-list endpoint nor pending-count contract is defined. Show unavailable rather than invented values.
3. **Child list:** name/ID search and pagination are desired; list/search responses are not specified. Do not treat the local Room proposal as a server API.
4. **Registration:** name, DOB, sex, guardian and consent map to draft inputs; locality is not present in S4's example, and guardian/consent acknowledgements are missing.
5. **Profile:** child fields and nullable assessment are planned; profile/read endpoint and assessment response are not defined.
6. **Measurement:** all required calculator inputs are represented. The child's DOB and sex come from the authorised record; recorder is server-derived.
7. **Save state:** local pending and server accepted are distinct. Draft sync endpoints and retry outcomes require a separate contract.
8. **Growth history:** requires history, curves and assessed results, planned for later weeks; no current endpoint or visual/chart implementation exists.

## Delegated engineering decisions

The owner accepts the eight text wireframes as the Week 2 design deliverable and does not require Figma or a separate visual review. They are sufficient to begin the later Android work. The following choices settle the engineering handoff; implementation must still be tested and contracts updated when the relevant feature is built.

- **IDs and access:** server IDs are opaque to Android, even if stored as UUIDs on the server. Local client UUIDs remain stable. Backend permission checks scope every record to the authorised centre or guardian; inaccessible child records return 404 without revealing their existence.
- **Guardian acknowledgement:** the create-child response should include the assigned guardian and link IDs alongside the child ID and client UUID. The client retains the local link until that acknowledgement. Add this to the shared OpenAPI when child endpoints are implemented; the current example does not yet provide it.
- **Consent:** retain the presented notice version and a server-recorded event with status, time and actor. A client assertion is not independent verification of guardian authority. The final lawful basis, notice, verification, withdrawal and retention procedures remain a real-data deployment requirement; no legal compliance or expert sign-off is asserted.
- **Sessions:** use username/password for the initial staff login contract. Enable refresh rotation with revocation on logout when implemented; access tokens expire independently. Clear credentials on logout. Pending offline child data must not be silently deleted or exposed to another account; block account switching with pending work and provide an explicit recovery path until a secure account-bound retention design is implemented.
- **Sync:** each operation has a stable UUID scoped to the authenticated actor for idempotency; retries of the same operation return the original outcome. Pull uses a server-issued opaque cursor, applied atomically with local data. Version conflicts preserve the local draft and require an explicit resolution; accepted measurements are corrected through auditable revisions. Exact wire format belongs to the later sync API.
- **Assessment:** the server stores the full actual growth result and its engine/reference versions against the measurement. Risk is a separate result; unavailable assessment is null, not normal. A future endpoint must publish its exact schema before client integration.
- **Errors:** retain S3's error envelope. Use 400 for invalid input, 401 for authentication failures, 404 for inaccessible scoped objects, and 409 for version conflicts. These are design choices pending implementation and tests, not claims about existing behavior.
- **Tooling:** use Python 3.11 and pytest for the existing ML CI baseline; select and pin lint tooling when the relevant tooling task is implemented. Preserve current ML files and resolve the engine/package version mismatch in a separate release task.

## Integration boundaries

- Use the draft S3 error envelope and `/api/v1/` prefix consistently in future API work. S4's examples and S2's Retrofit sketch align for the two create routes; they are not yet in a validated shared OpenAPI specification.
- Preserve role/centre-scoped access in Django querysets and permissions; Android state is presentation only. Keep calculations in `balmitr_ml` called by backend services. No Week 2 code integration is claimed.
- Resolve S5's engine/package version mismatch in a separately scoped release task. Risk code currently exists as uncommitted work; do not treat it as a released dependency.
- Domain validation, lawful data processing and security verification remain necessary before real data or clinical use. The owner has not claimed external expert review occurred.
- Branch/tagging and PR merge remain separate user-controlled Git actions.

## Week 2 progress

| Member | Deliverable | Evidence and status |
|---|---|---|
| S1 | Eight wireframes, tokens, component plan | Eight text layouts and token/component plan accepted by the owner in place of Figma. |
| S2 | Room ERD, repositories, Retrofit, Hilt plan | Design reconciled for the working baseline; implementation and tests belong to Week 3 or later. |
| S3 | Architecture, auth and users OpenAPI | Four-path skeleton and architecture are the working baseline; API implementation and publication remain later Git/development work. |
| S4 | MySQL ERD, dictionary, API examples | Design and synthetic examples are the working baseline; guardian acknowledgement must be incorporated when implementing the API. |
| S5 | Growth/ML interface, features, tooling | Existing specifications and reconciliation form the working baseline; clinical validation and version release work remain separate. |

Week 2's assigned planning artifacts are complete under the owner's accepted text-wireframe substitution and delegated engineering decisions. They are not implemented or integration-tested software. The original Figma and team-review milestones were explicitly waived by the owner, not performed. Clinical/data-protection validation remains a prerequisite for real-world use; no external sign-off is claimed. Several source documents retain historical draft labels and unresolved checklists; this section records the newer owner decision and working baseline without rewriting other members' work.
