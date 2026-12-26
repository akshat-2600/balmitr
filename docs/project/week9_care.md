# Week 9 care records

The developer reported 16 focused and 445 total ML tests passing. Student 4 added migration children.0007_care_records, API handlers and risk scheduling. The developer reported the backend checks passed after correcting the rejected home visit response and adding a ninth regression test.

## Android integration contract

Routes under /api/v1/ accept authenticated GET and POST on collections and GET and PATCH on /<uuid>/. Lists use the existing child pagination and accept child_id and centre_id UUID filters. Visibility requires an active centre, an undeleted child, recorded consent with a timestamp and the existing centre scope. Assigned AWW accounts can write. Supervisors and administrators have read access under the existing scope. No caregiver access or deletes.

| Collection | Required creation fields in addition to child_id | Other fields |
| --- | --- | --- |
| follow-up-tasks/ | reason, due_on | completed_on, read-only rules_version and provisional |
| home-visits/ | visited_on, observations, counselling | notes |
| interventions/ | occurred_on, description | GET /api/v1/interventions/<uuid>/outcome/ |
| referrals/ | reason, destination | status defaults to created |

Dates use YYYY-MM-DD. Task bucket accepts due (today), overdue, upcoming and completed, using the Django local date (currently UTC). Completed tasks are locked. Automatic tasks only accept completion. Each referral advances one step per PATCH through created, referred, attended and closed. Closure is final.

On POST supply an optional offline-generated UUID as id. A duplicate returns 409. Read the scoped detail and compare the record before assuming a retry succeeded. PATCH requires the latest version and at least one change. Never send id or child_id on PATCH. A version conflict returns 409. Refresh before resolving. The API records mutation metadata in AuditEvent.

The outcome endpoint compares the nearest current assessments strictly before and after the intervention. Same-day duplicates use the latest created measurement. A stale adjacent assessment blocks comparison. Only render available deltas. This describes observed change and cannot attribute it to treatment.

## Scheduling

GET and dry runs create no tasks. The recompute_risk command with --apply uses the latest measurement date as a stable anchor. Deduplication uses child, measurement ID, measurement version and rule version. Replays preserve completion. Earlier open tasks are retained for staff review. The provisional intervals are disabled by default.

For an isolated synthetic centre only, after applying migrations in a growth-enabled development environment, use the following command inside the web container with the actual synthetic centre UUID.

```text
python manage.py recompute_risk --centre <synthetic-centre-uuid> --apply --synthetic-follow-ups
```

The flag requires DEBUG. The operator must verify that the whole centre contains synthetic records. Do not use it with real children. The command is not a background reminder service.

## Integration results

Student 3 added [device registration and the reminder job](week9_reminders.md). Student 2 integrated Room and Android reminders. Student 1 added native care screens, English and Hindi resources, previews, a filter test and three Compose tests. The developer reported passing backend and Android tests and verified the synthetic follow-up, home visit, referral closure, intervention comparison, offline sync, supervisor access and push delivery workflows. Scheduling intervals remain provisional.

## Device walkthrough

The supplied design package ends at Week 8. Week 9 uses the existing Material theme, cards, controls, date picker and profile tabs.

1. Use an assigned synthetic AWW with a synced child and recorded consent. Choose Home → Follow-up tasks → Sync centre records.
2. Open that child and select Follow-up. Create tasks for yesterday, today and tomorrow. Check Overdue, Due today and Upcoming in the profile and on Home.
3. Disconnect after loading the profile. Record a home visit with observations and counselling. Add a dated intervention. Create a referral with a reason and destination. Verify pending badges.
4. Reconnect and sync. Reload and confirm each record appears once. Compare growth on the intervention using suitable earlier and later assessments.
5. Progress the referral through referred, attended and closed, confirming each step. Mark a task completed and sync again. Check the Completed filter and confirm closed referrals have no further action.
6. Verify supervisor read-only controls, Hindi at large text size, TalkBack reading order and reminder delivery separately.

## Android storage and synchronization

Room version 8 adds care_records and care_writes in the existing per-account database. CareKind identifies tasks, visits, interventions and referrals. The shared DAO keeps centre, child, record version and due date queryable. The remaining fields follow the API JSON names. A single transaction saves a local change and appends its upload to the ordered queue. An acknowledged earlier change cannot overwrite a later pending change. Offline writes require an already authorized AWW session and a locally cached, server-registered child with recorded consent. Offline revocation detection must wait for connectivity.

Student 1 can use ChildViewModel.care with the current scope and centre. Call cached for local records, save for a new record or supply previous to edit it, sync for explicit full synchronization and outcome for online intervention comparisons. On a version conflict keep local changes and request reconciliation. The foreground sync stops at a conflicting write. Background task refresh does not upload edits.

Enable follow-up reminders from the AWW account panel. WorkManager checks locally each hour and schedules connected refresh every 12 hours, subject to Android scheduling. Local reminders use the server UTC calendar and are limited to one per day. Remote pushes are separate and can coincide with local notifications. Device registration requires configured Firebase and notification permission. Logout cancels work and attempts remote deregistration and token deletion. Offline cleanup cannot guarantee immediate server deregistration. Use synthetic data throughout device verification.
