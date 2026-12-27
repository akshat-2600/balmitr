# Week 13 database and performance checks

Use only the synthetic development stack. No schema migration is proposed. Existing unique client UUIDs, actor and operation keys, assessment versions and positive measurement constraints remain in force. The read-only audit checks active children in deleted centres, sex codes, consent timestamps, visit dates, duplicate same-day visits, referral states and future completions. Investigate findings individually.

## Execution plans

Run after deploying a Week 13 growth image. The seed uses an isolated labelled centre and two inactive accounts in the current development database. It grants no rights to existing users. Omit --apply for a dry run.

```powershell
$web = "balmitr-firebase-13b589a6-web-1"
docker exec $web python manage.py seed_integration --apply
docker exec $web python manage.py audit_integration --explain
```

The seed should produce three measured children of four, one completed task of three and one referral. Repeat seeding preserves existing records. The audit samples the first available centre for plans. Use a dedicated synthetic database for meaningful comparisons. The monthly service now streams database reads in batches of 500 and removes unnecessary ordering from assessment lookup. Aggregation still holds the selected month in memory.

The developer supplied these MySQL 8 EXPLAIN estimates on 27 December 2026. All seven audit counts were zero. The seed command ran in dry-run mode only. These plans reflect the pre-existing development data.

| Query | Candidate access path | Selected plan and estimated rows |
| --- | --- | --- |
| Child delta | centre, updated_at, id | Scan 8 children, filter, sort by updated_at and id, limit 51 |
| Monthly visits | child, measurement_date, id | Scan 8 children, then measurement_history_idx lookup with date condition, 2.2 rows per lookup |
| Follow-up due | child, deleted_at, due_on | Scan 8 children, then task_analytics_idx lookup with due date condition, 1.33 rows per lookup |
| Referrals | child, deleted_at, created_at | Scan 1 referral, then single child primary-key lookup |

The small table scans do not justify adding an index. Repeat on a larger synthetic workload before tuning. Compare selected keys, estimated rows, temporary tables and sorting on equivalent data. These estimates do not measure latency.

## Backup and isolated restore

On 27 December 2026 the developer reported that all three snapshot tests passed. The isolated restore matched the source counts of 13 children, 12 measurements and 50 migrations. The MySQL client returned OK for all 41 base tables using CHECK TABLE. The original backend passed its Django system check afterward.

Use Python 3.11 or later, Docker Desktop and a private encrypted directory outside the checkout. The SQL file is sensitive plaintext, including tokens, until protected by storage controls. Stop schema changes during the snapshot. This application-table backup excludes server accounts, stored programs and triggers. The checksum detects accidental corruption. Restore only a trusted local backup.

```powershell
Set-Location E:\Balmitr\balmitr\backend
$folder = Read-Host "Existing protected backup directory outside Git"
$file = Join-Path $folder ("balmitr-" + (Get-Date -Format yyyyMMdd-HHmmss) + ".sql")
..\ml\.venv\Scripts\python.exe maintenance\mysql_snapshot.py backup $file
..\ml\.venv\Scripts\python.exe maintenance\mysql_snapshot.py restore-drill $file
```

Use the second command only after backup succeeds. The drill checks the digest, restores into a new network-isolated MySQL 8 container, reports row counts and checks tables, then stops the disposable container. Compare counts to a quiescent source. The drill never overwrites the running database. A failed backup may leave a partial file without a checksum. Use a fresh filename for retries.
