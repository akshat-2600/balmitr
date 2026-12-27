# Week 10 Android sync

## Storage and retry

Room version 9 adds sync_marks in each account database. Existing pending
registration and measurement rows are immutable create operations. The
transactional care_writes table holds ordered edits. Operation IDs are derived
from the resource type, client UUID and local care sequence. No second payload
copy or durable in-flight state is required. Accepted rows and related refresh
markers commit together. An interrupted request retries with the same ID.
The server receipt protects writes after a lost response.

WorkManager schedules an hourly network-constrained job and one-time jobs after
opening the child workspace or saving locally. Workers reauthorize the active
account and enumerate assigned centres. Work requests contain no tokens,
account data or child records. A session change stops further scoped requests.
An offline device cannot learn about a remote revocation until it reconnects.
Opening the child workspace still requires an online access check.

Push at most 50 independent records per call. Upload registrations before
measurements. Send care changes for each record in sequence. Retry transport
errors and retry outcomes with exponential backoff starting at 30 seconds,
with six retries per run. Further opportunities come from periodic work or a
new request. Conflict, validation and denial responses preserve the local
draft and block automatic replay of that operation. Do not remove failure
markers to force an overwrite. Resolving an edit requires a reviewed new
operation against the current version.

## Pull and UI contract

Each centre and resource has a separate since checkpoint. A page is applied
inside a Room transaction. Advance the durable timestamp only after the final
page. Restart interrupted pulls at the previous checkpoint. A daily full
read covers late commits. Tombstones hide children and invalidate dependent
synced rows without deleting pending drafts. New or restored children reset
dependent checkpoints. Growth and risk refresh markers survive interruption.
The worker refreshes up to 20 child assessment histories per run. Optional
derived services may be deferred independently of accepted uploads.

SyncJobs.progress is keyed by user ID and centre ID. Pending counts exclude
failed operations. The last timestamp represents a completed full sync cycle
without known operation failures. The worker records aggregate outcomes in
24 rotating slots and stores operation failure codes separately. WorkManager
does not guarantee exact execution times. A network-connected device still
needs a working backend route, including adb reverse for the USB build.

## Verification

The centre panel uses the selected account and centre. Sync now runs the full
centre cycle. A limited link still permits an attempt. Offline indicates no
active default network. Limited indicates an unvalidated network or a reported
downstream estimate below 256 kbps (excluding unknown zero). This is a UI
heuristic, not a backend health check. The last completion time covers the
core queue and pulls. Optional derived results can still be deferred.

Check SyncPresentationTest and SyncPanelTest. Verify English and Hindi at
320, 360, 393 and 412 dp, with large text and TalkBack. Check focus order,
status announcements, repeated taps and visibility of the failed record.
Calculated light-theme text contrast ratios are 8.35 for synced, 12.18 for
pending, 7.05 for failed and 6.16 for the timestamp on white. The design
package did not supply a dedicated Week 10 screenshot.

Use an isolated synthetic account. Exercise DatabaseTest and SyncEngineTest.
For live verification deploy the Week 10 backend and migrations first. Sign
in online and load a centre. Disconnect, register a synthetic child and add
a measurement. Restore connectivity and verify one server registration and
one measurement. Interrupt a second attempt, reopen, and check deduplication.
Exercise two devices with competing care edits, withdrawal, revocation,
reassignment and session changes. Check sync_marks and the server's aggregate
logs without printing personal records. These live checks remain pending.
