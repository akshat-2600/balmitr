# Week 13 · Integration board

Base commit 00f0a46. Use synthetic records only. Sign off against the same Android build, API image and database migration level.

## Version 1 contract

The route and method baseline is [v1_routes.txt](../../backend/config/v1_routes.txt), relative to /api/v1/. The 45 entries normalise UUID and router parameters to {id}. The Django tests resolve each baseline entry, check for extra routes and compare Retrofit calls in the checkout. The checkout test requires the Android source. Existing serializer and journey tests cover payload behaviour. Changes to a route, field, meaning, role or status require explicit compatibility review and a regression test. Review the generated schema alongside this baseline. An incompatible contract needs a separate version.

Responses include X-API-Version and X-Request-ID. Errors add X-Error-Code without changing the body. Codes include invalid_request, authentication_required, access_denied, not_found, method_not_allowed, not_acceptable, conflict, payload_too_large, unsupported_media_type, rate_limited and service_unavailable. Other request and server failures use request_error and server_error. A successful sync batch still carries per-operation statuses. Keep request identifiers for troubleshooting and omit personal fields, device tokens and credentials.

## Android integration

The app uses the existing session, PIN, repositories and account databases. The six mutable streams are children, measurements, follow-up tasks, visits, referrals and interventions. Derived risk and analytics refresh on sync revisions. Meals remain online with context and consent validation. Report creation and download require renewed access checks. Keep synthetic previews, classroom fixtures and the pre-existing debug demonstration out of production journeys.

The updated Android client handles a data-only FCM message containing exactly {"route":"follow_up"}. Install it before switching the sender. Older clients may ignore the new payload. Local and remote reminders share one daily notification per installation. Opt-out clears the pending route. Taps use an immutable app intent, a local nonce and the normal session and PIN checks. A matching AWW opens follow-ups, with centre selection if multiple assignments exist. Registration defers routing while a draft is active. Select an account with no local reminder already displayed today to test delivery.

## Manual run for all five students

Each student runs the complete sequence. Record tester, build and image, device, locale, UTC time, expected versus observed outcome, issue and retest. Student 4 observes Student 1's AWW journey and records navigation confusion, extra taps and recovery failures.

1. Sign in as an assigned synthetic AWW. Verify Hindi and English labels, empty search, denied access and recovery from loss of connectivity.
2. Register a synthetic child with consent. Enter a measurement offline. Reconnect and confirm one child, one measurement, a current assessment and the risk explanation. Repeat sync and verify no duplicate.
3. Check food choices and feedback only with approved test configuration. Otherwise verify unavailable guidance and no stale suggestions. Exercise the isolated recommendation tests separately.
4. Create a due follow-up, home visit, referral and intervention. Progress the referral, sync, reopen and compare with a second device. Check conflicts and account isolation.
5. Opt in on the synthetic worker device. Follow the [reminder checklist](week9_reminders.md). Confirm delivery in foreground and background on separate eligible runs, cold and warm taps, PIN gating, task refresh, wrong-account denial and opt-out. FCM acceptance alone does not verify receipt.
6. Redeem an issued caregiver code. Confirm linked-child read-only access. Check cached content and verify revocation after reconnect.
7. Open supervisor analytics, filter, drill down and compare the monthly counts with [the indicator definitions](../ml/21_week12_indicators.md). Run the report worker, check both PDFs, share a synthetic report and confirm denied download after revocation.
8. Log out, switch accounts and verify no old child, report or notification destination is exposed.

| Tester | Device and result | Reviewer or issue |
| --- | --- | --- |
| Student 1 | Pending | Student 4 UX review pending |
| Student 2 | Pending | FCM and sync |
| Student 3 | Pending | API and model fallback |
| Student 4 | Pending | Database consistency and restore |
| Student 5 | Pending | Guidance and model checks |

## Local automated checks

The developer's Week 13 terminal log shows 459 ML tests passed, including both integration checks. Django reported no system issues or migration drift. All six Week 13 Django tests passed in the growth image with Android source mounted, including route matching, the worker-to-supervisor journey and the synthetic audit. Android devDebug assembly, test APK assembly, lint and JVM unit tests completed successfully. Device execution and GitHub Actions remain unverified.

## Development deployment

The developer verified the Week 13 image, package and runtime version 0.6.0, the expected unauthenticated 401 response and API headers. The [database checklist](../data/09_week13_database.md) records the MySQL plans, seven zero-count audit checks and successful isolated restore. Firebase accepted one reminder and subsequent same-day attempts found no eligible device. The manually triggered Windows task returned 0 after its settings changed.

## Open gates

- Run the Android checks and the ML-enabled backend pytest suite in CI. Review the API contract diff and confirm all release journeys use live sources.
- Record the five runs and the paired UX review. Resolve all failures.
- Verify unattended scheduling, device receipt and navigation from a fresh notification.
- Obtain the domain review described in [the model card and evaluation results](../ml/22_week13_model_card.md).
- Commit the reviewed changes and model card after verification. Release sign-off remains pending.
