# Android data-layer architecture and device assumptions

## Decision

The Android client will use Kotlin with Hilt, Retrofit/OkHttp, Room, WorkManager, and Kotlin
Flow/StateFlow. This is the Student 2 implementation boundary within the project-wide Android
MVVM decision in [`docs/ux/03_android_technical_decision.md`](../ux/03_android_technical_decision.md).

The Android client is a presentation/data consumer. It does not contain Django models,
authorisation policy, WHO/risk algorithms, trained ML inference, or clinical-rule configuration.
Those responsibilities remain in the backend service/model layers and `balmitr_ml`.

## Layer boundaries

```text
feature UI (S1)
  -> ViewModel
      -> repository interface
          -> repository implementation (S2)
              -> Room DAO             Retrofit service
              -> sync/outbox worker   authenticated API
```

| Layer | Responsibilities | Must not do |
|---|---|---|
| Retrofit API service | Transport DTOs, endpoint calls, HTTP status/error parsing | Expose DTOs as UI state or store credentials in requests manually. |
| Room DAO | Local queries and atomic database transactions | Apply product/business rules or make network calls. |
| Repository | Map DTO/entity/domain data, coordinate cache/network/outbox, expose flows | Render Compose UI or decide clinical risk. |
| ViewModel | Convert repository state to immutable screen state and request actions | Depend directly on DAOs/Retrofit or hold Android views. |
| WorkManager worker | Execute queued sync/reconciliation within constraints | Own navigation/UI decisions. |

## Proposed package structure

```text
android/
  core/
    common/              Result/error and dispatcher abstractions
    network/             Retrofit, OkHttp, auth interceptor, API DTOs
    database/            Room database, DAOs, entities, migrations
    datastore/           Non-sensitive application preferences
    auth/                Token-storage abstraction and session lifecycle
    sync/                outbox entities/DAO, worker, sync coordinator
  data/
    children/            Child/guardian/measurement repository implementations
    assessments/         Assessment/history repository implementations
    content/             Food, guidance, and recommendation cache/repositories
  domain/
    model/               UI-independent app data models
    repository/          Repository interfaces
  feature/               S1-owned screens and ViewModels by feature
```

The Week 3 project scaffold may begin with packages instead of Gradle modules. Dependency rules
remain the same: `feature` depends on `domain`; `data` implements `domain`; `core` supplies
infrastructure; no feature reads Room/Retrofit directly.

## Repository contract principles

Repository interfaces should expose application models and `Flow` streams, not Retrofit DTOs or
Room entities. Typical operations are intentionally expressed as outcomes:

```kotlin
interface MeasurementRepository {
    fun observeMeasurements(childId: String): Flow<List<Measurement>>
    suspend fun saveMeasurement(draft: MeasurementDraft): SaveOutcome
    suspend fun retry(operationId: String): RetryOutcome
}
```

The concrete names and data classes must follow the approved Week 2 ERD/OpenAPI contract. In
particular, `SaveOutcome` needs enough information to tell the UI whether a write was synced,
queued, or needs corrective action; it must not claim that a queued measurement has been accepted
by the server.

## Error mapping

Map errors once at the data boundary into stable application categories:

| Category | Example | Expected caller behaviour |
|---|---|---|
| Validation | Invalid field or duplicate rule rejected by server | Preserve draft and show field/action guidance. |
| Authorisation | Expired token or centre access denied | Refresh/re-authenticate or stop access; do not retry blindly. |
| Conflict | Base version is stale | Preserve local change and show the defined resolution path. |
| Transient | Timeout, no network, 5xx | Queue/retry within the sync policy. |
| Unknown | Unexpected response/schema mismatch | Fail safely, log non-sensitive diagnostics, and avoid destructive retries. |

Server error codes published in OpenAPI are the source of truth. Android must not parse
human-readable backend messages to decide retry behaviour.

## Device and connectivity assumptions

The Week 1 design assumes an Android phone used in field conditions:

- Network may be intermittent, slow, or temporarily unavailable.
- The device may be shared or have constrained storage, battery, and background execution.
- Screens must remain useful with cached data and explain stale/pending state.
- Sync must tolerate app restarts and avoid continuous polling or unrestricted large downloads.
- Hindi/English support is required; layouts need font scaling and text expansion tolerance.

These are design assumptions, not verified hardware requirements. S1/S2 must confirm supported
Android API level, RAM/storage targets, and device test matrix before the Week 3 scaffold.

## Required contracts before implementation

- S3: OpenAPI authentication, token refresh, standard error envelope, and eventual `/sync` contract.
- S4: ERD, client UUID/version/tombstone fields, server IDs, pagination/cursor behaviour, and audit semantics.
- S5: authoritative assessment/risk/recommendation output schema, version fields, and later offline test vectors.
- S1: screen state/events for queued, failed, and conflict outcomes so repositories do not encode UI copy.
