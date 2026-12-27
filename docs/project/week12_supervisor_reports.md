# Week 12 · Supervisor analytics and reports

Branch `feature/week12-supervisor-reports` starts at Week 11 commit `b3535bc`. Implementation and verification are separate. The checks below are pending execution.

## Service contract

Use the growth image with `balmitr_ml.analytics` installed and migration `children.0011_supervisor_reports` applied. ReportLab is pinned in backend requirements. Keep a worker running against the same database as the API. After deploying and checking the migration plan in the development environment, use a separate PowerShell window.

```powershell
$web = "balmitr-firebase-13b589a6-web-1"
docker exec $web python manage.py migrate --plan
docker exec $web python manage.py migrate
docker exec $web python manage.py process_reports
```

Use `--once` for a single batch. A stopped worker leaves requests queued and delays deletion of expired files. An interrupted processing job may require a new request. The worker polls every second and claims up to ten jobs at a time.

All routes require a supervisor JWT and current centre assignment. Only the requesting account can access its jobs. Use month YYYY-MM from 2000 through the current UTC month. Pass UUIDs as strings.

| Verb and route under /api/v1/ | Input and result |
| --- | --- |
| GET analytics/centres/ | month, optional centre_id and page starting at 1. Ten centres per page with next_page and results |
| GET analytics/export/ | Same filters except page. CSV up to 100 centres, with potentially unsafe spreadsheet prefixes escaped |
| POST reports/ | JSON month and centre_id, optional child_id for an individual report. Returns 202 with id and state |
| GET reports/{id}/ | Poll for queued, processing, ready or failed. Ready has an authenticated download path |
| GET reports/{id}/download/ | PDF, available for up to 15 minutes from request. Access and the document contents are rechecked. Changes invalidating the snapshot require a new request |

Reports are English, with record identifiers in place of names. Treat the identifiers and all exported files as confidential. No public download URL is created. The Android app polls for about 30 seconds and limits downloads to 5 MiB. It uses the existing session client and [FileProvider read grants](https://developer.android.com/training/secure-file-sharing/share-file). The preview uses a private temporary file. Share requests download again, then schedule cache cleanup after ten minutes via WorkManager. Cleanup can be delayed and cannot revoke copies already made by recipients.

The Android repository keeps up to 12 pages in memory by account, session generation, month, centre and page. A transport failure can reuse a matching page less than five minutes old. An HTTP rejection clears cached pages. A disconnected device cannot learn about a remote revocation immediately. Open centre child list navigates to current records, not a historical enrolment snapshot. The child PDF month is selected separately on the overview.

See [indicator definitions and hand calculation](../ml/21_week12_indicators.md). Django shares one aggregation service across JSON, CSV and PDF. Care indexes combine child, deletion status and relevant date. The existing measurement history index supports the monthly scan.

## Verification and freeze checklist

- [ ] Run ML tests and Django checks, migration drift check and tests.test_week12_reports in the growth image with no skips. Compare the hand calculation with JSON, CSV and both PDFs.
- [ ] Run Android assemble, unit tests, lint and AnalyticsRepositoryTest. Check English and Hindi layouts at small and large widths, enlarged text, TalkBack labels, empty and failure states.
- [ ] With a synthetic supervisor, open Home → Centre analytics. Filter by centre and month, pull to refresh, navigate pages and expand a centre. Verify a recent offline summary and expiry. Reconnect and verify new synced visits.
- [ ] Preview and enlarge the centre PDF. Open the centre child list, select a consented child, choose the month in Overview and preview the growth PDF. Share only synthetic data to a controlled recipient. Confirm denial after revocation, withdrawal, account change and expiry.
- [ ] Record results, remaining issues and test device. Obtain team sign-off against the full 26-module MVP inventory before declaring feature freeze.
