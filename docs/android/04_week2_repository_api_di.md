# Week 2 repository, Retrofit and dependency-injection plan

Status: design only. `android/` has no Gradle project; the signatures below illustrate boundaries and are not compiled Kotlin or a claim of working endpoints.

## Repository interfaces

Expose domain models and `Flow` state rather than Room entities or Retrofit DTOs:

```kotlin
interface SessionRepository {
    suspend fun login(username: String, password: String): SessionOutcome
    suspend fun refresh(): SessionOutcome
    suspend fun logout(): LogoutOutcome
    fun observeUser(): Flow<CurrentUser?>
}
interface ChildRepository {
    fun observeChildren(): Flow<List<Child>>
    fun observeChild(localId: String): Flow<Child?>
    suspend fun saveChild(draft: ChildDraft): SaveOutcome
}
interface MeasurementRepository {
    fun observeMeasurements(childLocalId: String): Flow<List<Measurement>>
    suspend fun saveMeasurement(childLocalId: String, draft: MeasurementDraft): SaveOutcome
}
```

`SaveOutcome` distinguishes queued, accepted and action-required states; failures retain an editable local draft. Session outcomes distinguish validation, unauthenticated, access-denied and transient errors. Refresh token rotation, concurrent refresh and logout with pending operations require an agreed policy. WorkManager owns retry scheduling rather than the UI.

## Retrofit skeleton from the draft contract

```kotlin
interface AuthApi {
    @POST("auth/login/") suspend fun login(@Body request: LoginRequest): Response<TokenPairDto>
    @POST("auth/refresh/") suspend fun refresh(@Body request: RefreshRequest): Response<RefreshResponseDto>
    @POST("auth/logout/") suspend fun logout(@Body request: RefreshRequest): Response<Unit>
    @GET("users/me/") suspend fun me(): Response<CurrentUserDto>
}
interface ChildApi {
    @POST("children/") suspend fun create(@Body request: CreateChildDto): Response<ChildDto>
    @POST("children/{childId}/measurements/")
    suspend fun createMeasurement(@Path("childId") childId: String, @Body request: CreateMeasurementDto): Response<MeasurementDto>
}
```

Use a configured base URL ending in `/api/v1/`. Auth endpoints mirror S3's draft; child endpoints are only S4's examples, not part of the auth OpenAPI. Do not invent list, update, sync, pagination or assessment endpoints. DTOs must preserve the exact approved JSON fields, distinguish missing from null, reject malformed responses safely, and map the `error.code`, `message`, optional `details` and `request_id` envelope without logging sensitive content. A queued child requires a server ID acknowledgement before its dependent measurement can be posted.

## Hilt and module boundaries

The app composition root supplies Hilt bindings: database/DAOs, HTTP client and Retrofit services, secure token-storage abstraction, repositories, and a WorkManager worker factory. Feature ViewModels depend on domain repository interfaces; data implementations depend on core network/database. Interceptors attach access tokens only to authenticated requests; login/refresh must avoid recursive refresh. Keystore-backed token handling, build variants and DI versions are Week 3/4 implementation decisions. No tokens in Room, URLs or logs.

## Verification plan once implemented

1. Contract-test DTO parsing, error envelope, nullable assessment and unknown/missing fields against reviewed examples.
2. Test Room foreign keys and migration, stable local-to-server ID mapping, and atomic entity/outbox writes.
3. Test offline child followed by dependent measurement, duplicate acknowledgement, process death and retry without duplicate creation.
4. Test token rotation, concurrent refresh, rejected refresh/logout and centre-scoped cache access; verify no secrets in logs.
5. Test repository flows and ViewModel states for pending, synced, conflict, validation and offline errors.

## Review blockers

S3/S4 must approve identifier formats, nested guardian/consent responses, error codes and API scope; S2/S3 must agree on logout/cache, token rotation and sync semantics; S5 must confirm assessment schema and version fields. This document does not pre-empt Week 3 project setup or Week 10 sync implementation.
