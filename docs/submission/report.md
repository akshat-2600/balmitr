# BalMitr | System report

## Purpose and scope

BalMitr follows a visit from field entry to a centre report. An Anganwadi worker can record measurements while disconnected. After sync, the server recomputes growth and care priorities. Supervisors see aggregate results for assigned centres. A guardian invitation gives a caregiver read-only access to a linked child. The college release uses synthetic records.

## Architecture and responsibility

| Layer | Responsibility | Boundary |
|---|---|---|
| Android Compose | Role navigation, Hindi and English, validation feedback, charts and accessibility | Screens observe ViewModel state |
| Android data | Repositories coordinate Retrofit, Room and WorkManager | Account-specific storage separates users. Keystore protects tokens and selected caches. Room itself is not independently encrypted. |
| Django REST Framework | Authenticate, validate serializers, enforce role, consent and centre scope, return versioned API messages | Every request needs its own authorisation decision |
| Domain services | Synchronisation, revocation, guidance eligibility, aggregates and report jobs | View code delegates business rules and transactions |
| Python growth package | Compute reference indicators and explainable priorities | The backend owns persistence. Survey experiments remain outside the runtime path. |
| MySQL and background jobs | Durable records, operation receipts, PDF jobs and reminders | Separate application, migration and snapshot credentials |

The Android app connects over HTTPS to Nginx on EC2. Nginx forwards to Gunicorn on loopback. Django uses the private MySQL network. The report worker uses the same application image. Firebase supports identity and push delivery. A successful send response alone cannot confirm that a phone displayed a notification.

## How a visit becomes a report

1. A worker selects a centre, checks consent and saves a visit. Local state identifies a pending change. Offline access expires and cannot learn about revocation immediately.
2. After reconnecting, sync rechecks access. The server uses operation receipts to recognise retries. A conflicting update needs reconciliation. Repeated uploads must preserve one measurement.
3. A measurement change invalidates its old assessment. A provisional device result can be shown while the server result is pending. A stale result must never appear as a newly completed assessment.
4. The supervisor requests an assigned centre and month. The API computes totals and exposes CSV. PDF requests go through a report job. Check scope again at download and treat expired links as unavailable.
5. The caregiver reads a limited summary through a guardian link. A worker handles corrections. A shared report or downloaded file needs separate handling once it leaves the app.

## Data model and delivery

The generated erd.mmd describes relations declared by the Django models. The data dictionary lists columns, types, nullability, references, indexes and declared constraints. Centre assignments connect users to centres. A child can have many measurements, consent events and care records. Measurements underpin growth assessments. Recipes reference foods through ingredients. Sync receipts support repeatable writes.

Versioned migrations in each backend app are the schema source of truth. Run the migration plan and consistency audit in the [runbook](deployment.md). Keep snapshots, raw survey files and account credentials outside the submission.

## Worked analytics check

The Week 12 fixture has four eligible children and one withdrawn child. Three eligible children have visits. Coverage is 3 / 4 = 75%. The latest valid scores are −2, −3.2 and 0. A strict threshold below −2 counts one, giving 1 / 3 = 33.33%. If the first score becomes stale, the proportion becomes 1 / 2 = 50% while coverage stays at 75%. With no valid scores the percentage is unavailable. One of two due tasks is complete and one of one referrals is attended. A paired change from −3 to −2 is +1. This comparison alone cannot attribute a change to treatment.

## Evaluation and limitations

The Week 15 operator log records 3,102 of 3,346 core backend statements covered (92.71%) and 72 passing Android instrumentation tests in one run. Separate targeted repeats overlap that suite. The 90-second staging check used two simulated users sharing one synthetic AWW account. All 37 requests succeeded, with 340 ms median and approximately 1,000 ms p95. This small run does not establish production capacity. Final-build regression results belong in the acceptance record.

The team reported verifying usability, accessibility, offline restart and CSV calculations. Gaps include delayed offline revocation, a limited device sample, external handling of exported reports and missing independent clinical performance evidence. The [ML report](model-card.md) documents the boundary between the app and the research experiment.

Evidence in the source tree includes docs/project/week15_validation.md, docs/ml/21_week12_indicators.md and docs/ml/22_week13_model_card.md.
