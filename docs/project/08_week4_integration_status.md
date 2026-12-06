# Week 4 integration status — 6 December 2026

## Current status and security follow-up

The developer subsequently reported that the Android build and manual phone
checks for clearing the child screen on background, PIN re-entry and ordinary
screenshot protection worked. These are developer-reported results; the
assistant did not execute the checks.

The developer reported the individual instrumented checks and synthetic
registration, sync, account-switch, supervisor, consent-history, deletion,
revocation, two-device and PIN-recovery workflows working. The full Android
instrumented suite did not complete in one invocation: activity startup hung
in the navigation test. Individual navigation tests were reported passing.

The child screen now clears its in-memory presentation state and cancels its
active operation when the app is backgrounded; reopening rechecks the session and
centre before displaying cached records. MainActivity sets FLAG_SECURE to
prevent ordinary screenshots and recent-app previews. These latest changes
and the secure-window assertion are unverified. Local Room data remains
unencrypted, and the PIN is an app UI gate, not database encryption. An
already-offline device cannot immediately receive remote access revocation.
Final consent notice, legal basis, retention and privacy controls require
institutional review before real data use. The old development database's
custom-user migration and WHO software-output provenance remain documented
limitations. Use synthetic data until these issues are resolved.

The following dated notes are historical; where they differ from this current
status, the later follow-ups and verification results take precedence.

## Device PIN recovery

The developer additionally reported that a synthetic pending child survived
device-credential PIN recovery and successfully synced after reconnecting.
This was a manual developer-reported check; the assistant did not run it.

The developer reported that the individual recovery-storage instrumented test
passed on a USB phone. The developer also reported successful manual checks of
cancelled and successful device verification, PIN replacement, existing
synthetic-record availability, and unlocking with the replacement PIN. The
full instrumented class did not complete on the emulator; lifecycle edge cases
and security review remain open.

PIN recovery is implemented using Android's secure device-credential prompt.
After the system reports success for an active local session, the user can set
a replacement device PIN without deleting Room data. Anyone who can confirm the
device's screen lock can recover this device-local PIN. A secure screen lock is
required. The reported manual check covered the system prompt and previously
synced synthetic records; lifecycle interruptions and preservation of unsynced
records require further testing. This remains a UI gate and does not encrypt
the child database.

## Two-device follow-up

The developer reported that the first test account signed in on an Android
emulator and loaded the synthetic child previously synced from the phone. The
emulator initially received HTTP 400 because development settings rejected
its `10.0.2.2` Host header. The development-only host list was corrected;
the developer reported all eight auth/centre tests passed and sign-in worked
after rebuilding the isolated test backend. These are developer-reported
results; the assistant did not execute the tests.

## Consent and supervisor follow-up

The developer reported that a second synthetic account displayed its assigned
centre as a supervisor without registration or upload controls. A manual
backend check using an authenticated DRF test client withdrew and restored a
synthetic child's consent and confirmed both events in the history. This was
not an Android consent workflow or a validation of the project's legal basis.

## Account-switch follow-up

The developer reported that switching to a second approved test identity,
assigning it a separate synthetic centre, and the centre/cache isolation
check worked. This was a manual, developer-reported result; the assistant did
not execute the workflow. Broader multi-device and revocation tests remain.

## Offline registration follow-up

The developer reported that the synthetic offline registration and
reconnection test passed using USB reverse to disconnect and restore the
local backend. This was a developer-reported manual result, not an automated
test or a verification of remote revocation while offline.

## Device PIN follow-up

The developer also reported that the manual incorrect-PIN delay test worked:
five incorrect attempts triggered the delay and the correct PIN worked after
waiting. This remains a developer-reported check, not a security review.

Developer-reported verification: Android build, lint, unit tests and the
`DevicePinStoreTest` instrumented class passed; the developer also reported
that the manual device PIN flow works. These results were not executed by the
assistant. PIN recovery, the protection limits below, and security review
remain open.

The user selected a device-only PIN rather than a server login credential.
The child screen now has a PIN setup, unlock and change gate, backed by a
salted PBKDF2 verifier and a device-keystore HMAC key. Five incorrect attempts
cause a 30-second local delay. The gate locks when the activity stops. Tests
are authored but not run. This is an application UI lock: the Room database is
not encrypted by the PIN, device compromise and changes to the device clock
are outside its protection, and it does not enforce remote access revocation.
There is no PIN recovery flow yet; clearing app data loses unsynced records.
Use synthetic data only and do not consider the lock production-ready.

The developer reported the sync follow-up checks successful. A date picker was
subsequently added to the real registration screen; the developer reported its
build and manual device check successful. An additional backend test for
revoked and supervisor access was added after the sync check and is unverified.

## Sync follow-up (awaiting verification)

The developer subsequently reported that a synthetic server-side soft deletion
was reflected on the phone after an online refresh. This was a manual result;
the assistant did not run the workflow. Offline revocation and the data-at-rest
limitations below remain.

The backend now offers a centre-scoped, cursor-paginated feed of soft-deleted
child IDs and timestamps. Android applies those tombstones only to matching
synced records, retains pending local registrations, and clears a tombstone if
the server later returns the record as active. Online fetch and upload check
current centre assignments; if access is removed, the child screen clears its
visible scope. Tests for the feed and local tombstones are written but have not
been executed. Reconciliation requires a successful online refresh. Immediate
revocation cannot be delivered to an offline device: cached data remains on
the device, and offline access remains possible for an already-authorised
session. This is not a production privacy control or remote wipe.

The verification notes below precede this follow-up.

## Developer-reported verification

The developer also confirmed that the existing WHO Anthro software comparison
was already performed. The WFA case CSV contains ten cases; the software
version and independent provenance were not recorded.

The developer reported passing backend tests and checks, passing Android
instrumented test classes individually, and a successful synthetic sign-in,
registration and sync. A database query showed one synthetic child and one
consent event in the test centre. The developer also reported 59 focused ML
tests passing and all 1,857 rows of each downloaded WHO WFA workbook matching
the corresponding project LMS CSV. See `docs/ml/06_validation_log.md` for
workbook hashes. Independent provenance of the reported WHO Anthro software
comparison and Android cache deletion reconciliation remain open. These results were reported by the developer;
they were not executed by the assistant.

## Follow-up implementation

An authenticated profile and assigned-centre check now precedes access to an
account-specific Room database. The Android child screen can queue synthetic
registrations locally, retry uploads, and load new server records; session
generation tags prevent a queued request from silently using a different
session. A role-aware screen and login/child ViewModels have been added.
Room 2-to-3 and backend consent-event migrations are authored. Registration
retries return the existing record only for an identical payload in the same
authorised centre. Consent changes create actor/time history entries.

These changes are unverified. Cache refresh updates existing synced records
but does not yet reconcile server deletions. Offline
access requires an initial online scope check, and permission revocation is not
known to an already-offline device. The local database uses Android's private
app storage, not additional database encryption. The old unscoped database is
not imported. The notice, legal basis, retention and privacy controls are still
not established, and consent events are staff assertions. Use synthetic data
only. Existing consent states were not backfilled with fabricated events.

The notes below describe the state before this follow-up implementation.

This audit preserves the existing uncommitted Firebase and Android work.
No build, test, migration, commit or push was run during the integration.

| Member | Work and current status |
| --- | --- |
| 1 | Sign-in scaffold and a separate demonstration of role homes and registration exist. Real profile, registration and credential-change navigation remain incomplete. |
| 2 | Encrypted session storage, refresh coordination, logout, Room primitives and Retrofit auth are present. Retrofit profile/child route declarations were added. Account-scoped cache, child repository, synchronization, ViewModels and device verification remain incomplete. |
| 3 | JWT, Firebase exchange, role/centre permissions and centre assignments exist. A current-user endpoint and tests were added. These additions require verification; existing development database migration remains unresolved. |
| 4 | Centre-scoped child and guardian registration/list/search/full-update routes, validation, duplicate review signal, tests and Postman collection were added. They require execution and integration testing. Concurrent duplicate detection and consent history remain unresolved. |
| 5 | Age and WFA implementation and published-value tests exist. Previous ML test results are recorded in `docs/ml/06_validation_log.md`; independent full-table and WHO software provenance review remains open. |

The backend registration consent value is a staff assertion, not proof of
consent. Real child data must not be used until the project's final notice,
legal basis, consent history and operational controls are reviewed. Android
must not expose existing unscoped Room child records as a user's cache.
The device instrumentation suite previously stalled in activity startup;
the full suite and Android/backend workflow remain unverified.
