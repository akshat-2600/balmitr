# Week 9 server reminders

The Django command uses the same named Firebase Admin app as sign-in. The backend needs the FCM API enabled, messaging permissions on the configured project and accounts migration 0005. Keep credentials outside the repository. Restrict database and backup access because FCM needs the original token for delivery. Never put tokens in URLs, reports or logs.

## Android contract

Use a random UUID per installation. After an AWW signs in and opts into notifications, send an authenticated PUT to /api/v1/devices/<installation_id>/ with JSON {"token":"<FCM registration token>"}. Repeat on rotation and periodically before 30 days. Use the FCM registration token, not an identity token. An empty 204 indicates success. A conflict returns 409. A different account can claim the same installation only with the current token. DELETE the same URL before logout or opt-out while authenticated. DELETE only removes the caller's registration. The existing logout endpoint does not remove devices. For offline logout, revoke the local messaging token and rotate it before registering again. Never automatically transfer cached task data across accounts.

Only active assigned AWW devices with an open due or overdue task and recorded consent qualify. Revoked assignments and deleted children or centres are excluded. The generic notification includes no child, centre, diagnosis or task details. Fetch current data after authentication. The existing care permissions allow assigned AWW staff to progress referrals and restrict supervisors to reading. See [Firebase token management](https://firebase.google.com/docs/cloud-messaging/manage-tokens) and the [Python messaging API](https://firebase.google.com/docs/reference/admin/python/firebase_admin.messaging).

## Device check and schedule

After deploying the new image and migrations, register one synthetic AWW device, create a due task, and place the app in the background. First count eligible devices. The second command actually sends to that user's eligible installations. Only use an isolated test account.

```powershell
$web = "balmitr-firebase-13b589a6-web-1"
$workerId = [int](Read-Host "Synthetic AWW numeric user ID")
docker exec $web python manage.py send_follow_up_reminders --user-id $workerId
docker exec $web python manage.py send_follow_up_reminders --user-id $workerId --apply
```

Check device receipt separately from FCM acceptance. A second run on the same Django calendar day (UTC) should skip that installation. Invalidated tokens are removed on UnregisteredError. Other handled failures release the claim for a later run and cause a nonzero exit. A process interruption after claiming can skip delivery that day. A timeout after provider acceptance can result in a duplicate retry.

Optional Windows daily schedule for that test account only, after the manual test succeeds. The PC must be awake, the user logged in and Docker running. Review the action before registering. No task is installed by the application.

```powershell
$docker = (Get-Command docker.exe -ErrorAction Stop).Source
$action = New-ScheduledTaskAction -Execute $docker -Argument "exec $web python manage.py send_follow_up_reminders --user-id $workerId --apply"
$trigger = New-ScheduledTaskTrigger -Daily -At "09:00"
Register-ScheduledTask -TaskName "BalMitr-Week9-Test" -Action $action -Trigger $trigger
```

To suspend test sends, run Disable-ScheduledTask -TaskName "BalMitr-Week9-Test". A schedule without the user filter would target every eligible installation.

On 26 December 2026 the developer reported device receipt. A separate manual invocation through Windows Task Scheduler returned 0 after a dry run counted one eligible installation. The backend recorded the reminder date. The next scheduled trigger was 09:00 on 27 December. The unattended run was not observed in that check.
