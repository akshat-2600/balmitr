# Week 15 release verification

Target 7–13 February 2027. Local release/v1.0 starts from develop at 106c7a4.
The QA branch starts at 353d3e9, already included in that merge. Target the
release branch with the fixes and merge the tested release back to develop.
Repeat checks on the merged tree with the tracked Gradle wrapper. Keep existing
local demo files out of the release. Use only synthetic staging accounts.

## Evidence log

Record commit, APK digest, backend image, device/OS, date, tester, actual
result, ticket and retest evidence. Record skipped tests separately. Strip
names, IDs, tokens, raw logs and identifying screenshots from shared evidence.

| Owner | Check | Result |
|---|---|---|
| S1 | Compose, contrast, TalkBack, English/Hindi usability | Compose and sync contrast tests passed. Operator confirmed usability with 3–5 participants, TalkBack and large-font checks. |
| S2 | Device offline recovery, low-end device, battery and data | Operator reported passing offline restart, reconnect and Phase 6 performance tests. Numerical readings and separate low-end device evidence were not supplied. |
| S3 | Full regression, restricted staging load, security retest | Read-only load smoke passed. Operator reported all six Phase 8 steps passed. |
| S4 | Core coverage and analytics hand counts | Phase 2 passed at 92.71%. Operator confirmed staging CSV results against hand calculations. |
| S5 | WHO vectors, risk and food validation | Operator reported passing the automated suites and verified applicable checks. Holdout availability and results were not specified. |

## Regression and triage

Run from the repository root with PowerShell. The backend script builds a
separate test image, uses in-memory SQLite and disables networking during tests.
CI also checks Android sources and MySQL. The coverage gate measures combined
statement coverage of accounts, centres, children and foods excluding migrations.
Review each app's missing lines even when the overall result reaches 70%.

```powershell
.\qa\week15\backend.ps1
Set-Location ml
.\.venv\Scripts\python.exe -m pytest -q -rs
Set-Location ..\android
gradle assembleDevDebug assembleDevDebugAndroidTest lintDevDebug testDevDebugUnitTest -PbalmitrUsbBackend=true
adb -d install -r -t .\app\build\outputs\apk\dev\debug\app-dev-debug.apk
adb -d install -r -t .\app\build\outputs\apk\androidTest\dev\debug\app-dev-debug-androidTest.apk
adb -d shell am instrument -w org.balmitr.app.dev.test/androidx.test.runner.AndroidJUnitRunner
```

| Finding | Owner | Expected retest | Status |
|---|---|---|---|
| W15-01 | S1/S2 | One denial announcement, manual sync disabled after centre denial | Single message and disabled action verified in Compose. Operator reported passing TalkBack checks. |
| W15-02 | S2 | Pending growth/risk markers prevent a new success timestamp and badge | Room markers and Compose badge passed. Verify timestamps on device. |
| W15-03 | S4 | Repeated centre or month returns 400 for JSON and CSV | Phase 2 regression passed |
| W15-04 | S5 | Trimmed, case-insensitive exclusions hold across rotation | Operator reported Phase 1 passed |
| W15-05 | S3/S4 | API v1 success and error responses carry the full private, no-store policy | Phase 2 passed after updating seven assertions across six suites |
| W15-06 | S2 | After online sync, restart offline and unlock with the correct AWW PIN. Confirm assigned centres and pending changes, then reconnect. | Operator reported passing the five cache tests and staging restart retest. |

The AWW dashboard can reopen after a connectivity failure using the last
encrypted assignment list for the same backend and access token. The unlock
window ends at access-token expiry or 15 minutes after verification, whichever
comes first. Test once immediately after online verification and once after
expiry. The latter should request reconnection. An explicit server denial
must not open cached records. A device without connectivity cannot learn of
new revocations until it reconnects. Background sync requires online checks.

### Phase 2 coverage evidence

The operator supplied the coverage report after the Django suite completed.
The report covers 3,102 of 3,346 statements. The rerun excerpt omits the
test and skip counts. Phase 3 build, lint and JVM tests also passed according
to the operator.

### Phase 4 device regression

The operator's devDebug instrumentation run passed 72 tests in 72.774 seconds.
SyncPanelTest (7) and DatabaseTest (10) also passed separately and are
included in the 72. AppNavigationTest completed both tests. The earlier
stall did not recur in this run. Its cause remains undiagnosed.

| App | Statements | Missed | Coverage |
|---|---:|---:|---:|
| accounts | 327 | 39 | 88.07% |
| centres | 241 | 24 | 90.04% |
| children | 2,460 | 154 | 93.74% |
| foods | 318 | 27 | 91.51% |
| Total | 3,346 | 244 | 92.71% |

The suite did not exercise review_firebase_signup.py, process_reports.py
or risk_worker.py. Keep these gaps visible during staging verification.

S3 assigns severity, reproducer, owner, build and retest date to each defect.
Block release on data exposure, loss, unsafe results, crashes blocking a core
journey or other open critical/high issues. Require a second tester for closure.

### Phase 8 security regression

The operator reported passing the selected backend security suites, Django
deployment and migration checks, HTTPS and anonymous access checks, service
and listener checks, temporary account cleanup, and Android PIN, token and
AWW cache tests. The rerun report did not include warning details or counts.
Critical and high issue closure still requires review of the defect log.

## Usability and offline protocol

Use one copy of the [participant worksheet](../../qa/week15/usability.md)
per session. Keep completed sheets private and record anonymised findings here.

Recruit 3–5 consenting AWWs or peers/faculty. Use participant codes only.
Ask each to unlock, switch language, register a synthetic child offline,
record a visit, confirm sync, find the risk explanation and schedule a follow-up.
Observe unaided completion, time, mis-taps, assistance and confusing wording.
Repeat after fixes. Record each result as participant / task / time / help /
finding / ticket / retest. Test TalkBack focus order, PIN feedback without
speaking digits, sync state announcements and 200% font scaling at 320–412 dp.

On a low-end device and a second phone, use the signed staging APK without
USB forwarding. Record Android Settings battery and app data counters before
and after a timed 15-minute run. Repeat with equal-duration idle and connected
baselines on the same device, unplugged, same brightness. Note coarse counters
as unavailable. Record device RAM, network, elapsed time, battery percentage
change, app bytes and retry count. Use a controlled slow hotspot for weak Wi-Fi.

1. Disable mobile data and Wi-Fi in airplane mode. Queue a child, measurement
   and follow-up, background the app, reopen and verify the queue survives.
2. Reconnect on a weak link, interrupt an upload and reconnect normally.
   Verify one server record per operation and no loss. Check both fresh
   assessments before accepting the success badge. Repeat after reboot.
3. Test conflicting edits on two devices. Verify an explicit conflict and
   preservation of unsent edits. Revoke a synthetic assignment and reconnect.
   Verify scoped denial and no cross-account data on sign-out/sign-in.
4. Repeat the Week 14 security matrix including caregiver and supervisor
   isolation, expired links, PIN timeout, notifications and report access.
   Record offline revocation delay separately.

## Analytics cross-check

The January fixture has four eligible children. Three were measured (75%).
The latest WAZ values are −2, −3.2 and 0, giving 1/3 below −2 (33.33%)
and one severe result. One of two follow-ups completed (50%) and one of one
referrals completed (100%). The fourth child's February 1 visit changes only
February coverage to 1/4 (25%). Without an assessment its WAZ denominator
is zero and prevalence must be null. Compare the API with these fixed counts
and verify the corresponding CSV on equivalent synthetic staging data.

## Bounded staging smoke test

On 28 December 2026 the operator ran Locust 2.48.0 for 90 seconds with two
virtual users sharing one synthetic AWW account. Exit code 0. All 37 requests
succeeded at 0.43 requests/s. Overall mean 389 ms, median 340 ms, approximate
p95 1,000 ms and maximum 1,255 ms.

| GET route | Requests | Failures | Mean ms | Approximate p95 ms |
|---|---:|---:|---:|---:|
| /api/v1/centres/ | 13 | 0 | 358 | 390 |
| /api/v1/foods/catalogue/ | 14 | 0 | 467 | 1255 |
| /api/v1/users/me/ | 10 | 0 | 322 | 360 |

Available RAM went from 214 to 266 MiB and swap use from 175 to 272 MiB.
Nginx was active and all three containers were running afterward. Snapshots
do not establish peak memory use or restart counts. Track catalogue latency
on repeat runs. The operator disabled the temporary account after testing.

Use an agreed quiet window with staging running and monitor memory and HTTP
errors on the small instance. Run on the laptop. Use a short-lived synthetic
AWW access token only. Keep it out of command history and shared output.
Stop on service degradation. The test covers read paths only. It cannot
establish write capacity or peak production throughput.

```powershell
Set-Location E:\Balmitr\balmitr
.\ml\.venv\Scripts\python.exe -m venv qa\week15\.venv
$python = '.\qa\week15\.venv\Scripts\python.exe'
& $python -m pip install 'locust>=2.32,<3'
$secret = Read-Host 'Temporary synthetic AWW access token' -AsSecureString
try {
    $env:BALMITR_QA_TOKEN = [System.Net.NetworkCredential]::new('', $secret).Password
    & $python -m locust -f qa/week15/locustfile.py --headless -u 2 -r 1 -t 90s --only-summary
} finally {
    Remove-Item Env:BALMITR_QA_TOKEN -ErrorAction SilentlyContinue
    $secret.Dispose()
}
```

Record Locust version, route counts, failures, throughput, p50/p95 and
server memory before and after. Require all three routes and zero failures.
If access is unavailable, leave this test pending.

## ML validation and limitations

The operator reported passing the WHO reference, risk, trend, MUAC,
recommendation and evaluator tests. Per-suite counts and skip summaries
were not supplied. The evaluator tests use fixtures and do not establish
agreement on independently labelled cases.

Run from ml. Record counts, skips and failures for each reference suite.
The published weight tables use rounded inputs. The all-indicator comparisons
use the existing WHO software vectors with tolerance 0.01. Do not treat a
skipped suite as a pass.

```powershell
.\.venv\Scripts\python.exe -m pytest -v -rs tests/test_wfa_published_who.py tests/test_who_reference_cases.py tests/test_who_cases_all_indicators.py tests/test_risk.py tests/test_food.py tests/test_week15_validation.py
```

For a separate independently labelled, de-identified test set, freeze the
cases before testing and exclude all tuning participants. Record label
provenance, reviewer, selection criteria, partition method and sample size.
Keep the JSONL outside Git. Use one object per line. The following synthetic
schema example is a software fixture and must be excluded from the holdout.

```json
{"measurement":{"sex":"M","date_of_birth":"2025-01-01","measurement_date":"2025-01-01","weight_kg":3.3,"length_height_cm":49.9,"position":"lying","oedema":false},"preferences":{"diet":"veg","exclude_allergens":[],"exclude_food_ids":[]},"risk":"low","mode":"none","food_ids":[]}
```

Run `python -m experiments.validate_week15 PATH_TO_PRIVATE_JSONL` in the ML
environment. Record aggregate risk level, mode, exact unordered food ID set
and joint agreement against the supplied labels. A mismatch exits 1. Invalid
or duplicate input aborts. The evaluator cannot verify label independence.
It exercises provisional single-visit rules with the unreviewed starter
catalogue. It excludes longitudinal prediction, live reviewed recipes,
portion adequacy, ranking order and clinical effectiveness. A separate
review of deployed guidance remains necessary. The operator's confirmation
was conditional on suitable data being available. No independent dataset
description, case count or aggregate agreement report was supplied.

## Release decision

The project owner confirmed sign-off from all five members and closure of
critical and high findings for Week 15. Individual signatures, dates and
build hashes were not supplied. Week 16 final-build acceptance is separate.

| Owner | Name | Build | Date | Decision |
|---|---|---|---|---|
| S1 | | | | Approved (owner confirmation) |
| S2 | | | | Approved (owner confirmation) |
| S3 | | | | Approved (owner confirmation) |
| S4 | | | | Approved (owner confirmation) |
| S5 | | | | Approved (owner confirmation) |
