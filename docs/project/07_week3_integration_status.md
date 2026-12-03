# Week 3 integration status — 3 December 2026

This is a Week 3 integration record, not approval for real child data or evidence that later-week features exist. The project owner's delegated engineering decisions apply; no clinical or data-usage sign-off is asserted.

## Completed handoffs and evidence

| Area | Current state | Verification |
|---|---|---|
| S1 Android UI | Compose launcher, welcome/login screens, theme, components and navigation exist. Login deliberately remains disabled until Week 4 authentication. | User-reported `assembleDevDebug lintDevDebug testDevDebugUnitTest` succeeded; the local Android test report records the navigation test passing. |
| S2 Android data | Hilt, Room User/Centre/Child skeleton, Retrofit client, non-sensitive DataStore placeholder and dev URL exist. | Local Android test report records Room and navigation tests: 2 tests, 0 failures on an Android 15 emulator (3 December). This is not an end-to-end API test. |
| S3 backend | Django/DRF, dev/prod settings, MySQL Compose setup, Swagger and seed placeholder exist. | Running `backend-web-1`: 8 Django tests passed using in-memory SQLite; Swagger and schema returned HTTP 200. |
| S4 data | Centre/Child/Measurement models and migrations exist; MySQL configuration is shared with S3. | Model/test file hashes in the running container matched this workspace; `makemigrations --check --dry-run` reported no changes under test settings. Read-only `showmigrations` reported both initial migrations applied to the existing development database. |
| S5 ML | Package, WHO CSVs, reference loaders/LMS and CI exist. | Earlier static check validated 16 CSV headers and numeric LMS fields; pytest and independent WHO provenance/clinical validation remain unverified in this audit. |

## Cross-member boundary

- Android dev builds use `http://10.0.2.2:8000/api/v1/` for emulator-to-host access. Backend Compose binds port 8000 to host loopback. An HTTP request made from `emulator-5554` to `10.0.2.2:8000/api/docs/` returned 200 on 3 December 2026. This verifies network reachability, not a Retrofit business workflow; no Week 3 business endpoint exists under `/api/v1/` yet.
- The Week 2 auth document is a draft contract; generated Swagger describes implemented routes only. Login, JWT, roles, child APIs, assessment calls and Room sync are later-week work and must not be presented as operational.
- Django owns persistence and validation, scoped permissions and future service orchestration. The ML package remains separate and will be called by backend services. Android UI consumes ViewModel/repository state, not Django models or ML internals.
- The backend uses the temporary default Django user. The Week 4 custom-user change must account for already applied migrations before any persistent production data is introduced.

## Outstanding Week 3 items

1. **Official geography fixtures:** the official LGD source is identified in [S4's status](../data/06_week3_models_geography.md), but no verified dated state/district/block dataset or geography models/import exist. The fixture is not complete.
2. **Session persistence:** the Week 3 plan mentions DataStore for tokens. The current placeholder stores no credentials. A secure implementation and its authentication lifecycle remain unimplemented; do not store tokens in plaintext preferences.
3. **Gradle wrapper and clean-clone verification:** a standard Gradle 8.9 wrapper was generated and its first-run `--version` verified in this integration pass. It is currently uncommitted; the monorepo has not been verified from a clean clone for every member. Android requires JDK 17 and SDK 35.
4. **CI:** workflows exist for each area; no GitHub CI result was inspected in this audit. The Android workflow does not run instrumented device tests. Backend CI currently uses SQLite, not MySQL.
5. **ML validation:** pytest result and independent verification of table provenance are outstanding. Download dates and reviewers are missing from the source register. Risk/experiment files and ML metadata changes are uncommitted workspace work and are not treated as a release.
6. **Device/backend connection:** emulator-to-Django HTTP reachability is verified, but Retrofit request handling and contract compatibility remain unverified until a business endpoint exists.

## Overall

Week 3 is **partially complete**, despite the working scaffolds and successful checks above. The remaining items require a verified geography source, safe credential design, and clean-environment/CI verification. Owner delegation permits engineering decisions but does not turn unperformed tests into passing tests or create source provenance.
