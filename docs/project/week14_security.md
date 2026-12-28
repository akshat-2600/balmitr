# Week 14 verification record

Local verification recorded from the developer's terminal output on feature/week14-security-staging. Use synthetic records throughout.

- ML replay tests passed (3). The full ML suite passed (462 including replay).
- Django system checks passed and no model changes were detected. All 11 selected security, monitoring and backup tests passed.
- Local Compose validation completed. Django's staging deployment check reported security.W021 for HSTS preload, pending domain review.
- Android devDebug app and instrumentation APKs built. Lint and JVM unit tests passed.
- The developer reported that the physical-device devDebug checks passed, including PIN timeout, background lock, recents and screenshot protection, Hindi messaging, offline access, reconnect sync, performance and crash checks. Frame metrics and crash logs were not supplied. Repeat on the signed staging build.

Independent security review and the five-person smoke run remain open. No production approval.

## Staging recovery

EC2 created snapshot `20261227T205854Z`. The source counts were 1 child, 1 measurement and 50 migrations. The operator reported successful off-host download, isolated restore verification and backup timer setup. Keep the verified off-host copy until a newer restore has been tested.

## EC2 operator report

The operator reported successful staging migrations, Firebase credential loading, local API checks, HTTPS and renewal dry run, report worker startup and external unauthenticated API checks on balmitr.duckdns.org. The operator also reported signed APK installation, AWW sign-in and measurement sync, growth and risk checks, supervisor analytics and PDF reporting, caregiver invitation, access restrictions and revocation. The DuckDNS updater passed initial checks. The operator reported successful manual invocation of the AWS reminder service, notification routing, duplicate prevention and timer enablement.

### Stop/start check on 28 December 2026

- The web and report containers resumed with image tag `a60ffa70fafa`. MySQL was healthy with no host port published. The web port was bound to loopback on 8014. Verify SSH source restrictions separately in the EC2 security group.
- DuckDNS matched the current EC2 address. Both normal and address-pinned HTTPS requests from the hotspot returned the expected unauthenticated 401 for `/api/v1/users/me/`.
- The database retained one synthetic child, one measurement, one growth assessment and one risk assessment. There were zero caregiver access records, consistent with revocation. A linked caregiver session would require a fresh invitation.
- The migration check reported no pending changes. All seven consistency counters were zero. The privacy dry run found no stale devices or expired codes and the export was suppressed. Django reported only W021 with HSTS preload disabled.
- The operator reported passing the final app checks. Backup and reminder timers showed triggers after startup. Confirm service outcomes in the journal and record delivery separately when a reminder is eligible.

## Android release

The existing FLAG_SECURE and background PIN gate remain in place. The new five-minute elapsed-time inactivity lock clears sensitive view state. This is a local lock, independent of JWT expiry. Android Keystore protects AES-GCM tokens. Account-specific Room files remain unencrypted at database level. OS sandboxing, device encryption and disabled backups reduce exposure but do not protect an extracted database. Before introducing SQLCipher, test key wrapping, offline queue preservation, migration rollback, lost-key recovery, multi-account isolation, WAL handling and low-end device performance. No destructive fallback.

Use a dedicated staging signing identity stored outside the checkout. Back it up securely. Register org.balmitr.app.staging and its SHA-1 and SHA-256 certificate fingerprints with the staging Firebase project. Place only the Android client configuration at android/app/src/staging/google-services.json. Never embed the Admin SDK key. Use a private PowerShell session with the four BALMITR signing variables supplied securely.

```powershell
Set-Location E:\Balmitr\balmitr\android
$hostName = Read-Host "Verified staging DNS name"
gradle --no-daemon assembleStagingRelease lintStagingRelease testStagingReleaseUnitTest "-PbalmitrStagingHost=$hostName"
$apk = ".\app\build\outputs\apk\staging\release\app-staging-release.apk"
apksigner verify --verbose --print-certs $apk
adb -d install -r $apk
```

Use SDK build-tools apksigner and compare fingerprints. Check the merged manifest, HTTPS endpoint, non-debuggable flag, cleartext denial and absence of classroom activities. Store the R8 mapping privately with the APK checksum. Test Retrofit parsing, Hilt, Room, worker restart and FCM deep links on the minified APK. See [Android optimization guidance](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization).

## Smoke and performance notes

Each of S1–S5 records build hash, device, Android version, role, result and defect IDs. Repeat in English and Hindi. Check sign-in, centre scope, consent, offline registration, measurement upload once after reconnect, risk refresh, follow-up, notification routing, caregiver isolation, supervisor analytics and PDF access after revocation. Confirm timeout at five idle minutes, reset by interaction, immediate background lock, blank recent-app preview and failed PIN recovery. Test offline and after clock rollback.

Run `adb -d shell dumpsys gfxinfo org.balmitr.app.staging reset`, repeat the same scrolling and chart navigation three times and capture `adb -d shell dumpsys gfxinfo org.balmitr.app.staging framestats`. Record total frames, jank, p95, crashes and ANRs. Investigate regressions with a local Compose trace and strip identifiers before sharing. No performance measurements recorded yet.

## API security review matrix

Use the [OWASP API Security Top 10](https://owasp.org/API-Security/editions/2023/en/0x11-t10/) on an authorized isolated environment. All checks pending evidence.

| Area | Acceptance check |
|---|---|
| API1 | Another centre cannot read a child, report, file or sync stream |
| API2 | Reject expired or rotated tokens and reused caregiver codes |
| API3 | Client cannot assign roles, owners, approval or consent audit fields |
| API4 | Verify upload bounds, pagination, per-scope throttles and proxy 429 |
| API5 | Caregiver writes and worker supervisor operations denied |
| API6 | Verify retry idempotency and reminder deduplication |
| API7 | Review outbound destinations and reject caller-supplied fetch URLs |
| API8 | Deployment checks, dependency scan, TLS, CORS and secret isolation |
| API9 | Compare deployed routes to backend/config/v1_routes.txt |
| API10 | Fail closed on invalid Firebase responses and unknown model versions |

DRF local counters are per process. Verify aggregate rate limits at the edge. Resolve all critical/high issues before sign-off.

## ML release

The growth container checks installed package 0.6.0 and provisional rule loading. The ML runtime uses the standard library. Direct Python dependencies are pinned. Record the image digest and resolved transitive package inventory at release. Never load survey-trained joblib files into the web process. Keep the shadow registry empty until model provenance, trusted digest, read-only path, isolation, compatibility and independent review pass.

From ml with the existing experiment environment run `python -m experiments.nfhs.reproduce --kr "$env:BALMITR_KR" --out E:\Balmitr\data\experiments\week14-first`. Use the project virtual environment. Preserve the private manifest and training.txt. Replay in the same Python/platform environment with a fresh output directory and --replay pointing to the first manifest.json. Compare aggregate reports. The existing seeded cross-sectional experiment does not predict future deterioration. Neither training data nor outputs belong in Git.

For host setup, migrations, rollback, monitoring and recovery see [the deployment runbook](../../deploy/README.md).
