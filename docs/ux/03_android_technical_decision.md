# Android UI technical decision - Week 1

## Decision

When the Android project is scaffolded in Week 3, use Kotlin, Jetpack Compose,
Navigation-Compose, Hilt, ViewModel with StateFlow, Room, Retrofit/OkHttp, and WorkManager.
This follows the approved roadmap and gives the app a clear MVVM separation.

No Android project exists in this repository yet. This document is a design decision, not a
dependency installation or a substitute for Student 2's Week 2/3 data-layer design.

## Proposed module and package boundaries

```text
android/
  app/                 composition root, navigation host, build variants
  core/ui/             theme, reusable accessible Compose components
  core/network/        Retrofit/OkHttp configuration and API DTO transport
  core/database/       Room database and migrations
  feature/auth/        login and session presentation
  feature/children/    child list, registration, profile presentation
  feature/measurements/ measurement entry and history presentation
  feature/risk/        risk and explanation presentation
  feature/sync/        user-visible sync state
```

The exact Gradle module split is an implementation decision for the Week 3 scaffold. Start with
packages if module boundaries would slow the first usable vertical slice; preserve the ownership
boundary in either case.

## Responsibilities and boundaries

| Concern | Owner | Rule |
|---|---|---|
| Compose screens, design system, UI state rendering, accessibility | S1 | UI does not call Retrofit, Room, or ML code directly. |
| API DTOs, Room entities/DAOs, repositories, WorkManager, token storage | S2 | Repositories expose domain-oriented flows/results to ViewModels. |
| API contract/auth/error semantics | S3/S4 | OpenAPI is authoritative; no client-only fields without a contract change. |
| Growth/risk/recommendation calculations | S5 via backend | Android displays persisted/backend output. A later provisional offline estimate must be clearly labelled and match S5 test vectors. |

## MVVM and backend relationship

```text
Compose screen (View)
  -> ViewModel (presentation controller/state holder)
  -> Repository (data boundary)
  -> Room cache / Retrofit API
  -> Django REST controller/view -> service layer -> models and balmitr_ml
```

Android MVVM is complementary to Django MTV/MVC-style boundaries. It does not duplicate Django
validation, permissions, persistence, or calculator rules. Client validation is for immediate
feedback; backend validation and server-side assessment remain authoritative.

## UI standards

- One immutable screen-state model per screen, covering loading, content, empty, offline,
  validation error, request error, and retry.
- ViewModels depend on repository interfaces, enabling unit tests with fakes.
- Use string resources and content descriptions; plan layouts for Devanagari expansion.
- Use text/icons in addition to colour for status; errors should say how to recover.
- Use build flavours/configuration for the development API base URL; never put credentials or
  production endpoints in source.
- Keep sensitive screens out of previews/recents in the later security hardening phase.

## Tooling decision and blocked work

The roadmap calls for ktlint and detekt. Their exact plugin versions, Gradle convention, and CI
commands should be selected when S1/S2 create the Android scaffold in Week 3, so they match the
chosen Android Gradle Plugin and Kotlin versions. There is currently no `build.gradle(.kts)`,
`settings.gradle(.kts)`, or Android CI workflow to configure or test.

**Blocker:** adding build rules now would create a partial, unreviewable Android project and
overlap S2's Week 3 ownership of Gradle/data-layer setup. The required artefact for Week 1 is
this documented decision; build-rule implementation is deferred, not omitted.
