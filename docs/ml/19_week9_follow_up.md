# Week 9 • Follow-up rules and intervention outcomes

Student 5 implemented the ML functions. Local execution and Django integration are pending. This work needs no training dataset.

## Scheduling contract

Use balmitr_ml.follow_up.follow_up_plan(level, assessed_on) with the Week 8 level and a stable date for the source assessment. Never use the time of a retry. The returned status is review_required, not_scheduled or scheduled. Only scheduled has a non-null ISO due_on. The response also carries assessed_on, level, rules_version and provisional.

The packaged config/follow_up_rules.json contains synthetic placeholders. Only isolated synthetic workflows may pass allow_provisional=True. Null disables scheduling for a category, while zero schedules the same day. Changing the file requires a new version and review before operational use. Invalid input raises ValueError. Do not substitute a default deadline.

Student 4 should create tasks from a persisted risk event inside an authorized write workflow. Use the child, source event and rule version to prevent duplicate tasks on retry. Do not create tasks during GET requests. Preserve historical deadlines and completed tasks. Student 3 owns centre and role checks and reminder delivery.

## Intervention comparison

Pass intervention_outcome(visits, intervention_date) a single child's current (date, assessment result) pairs after checking centre assignment and consent. Exclude deleted measurements and retain missing assessments as None. Resolve duplicate days upstream. The function uses the closest strictly earlier and strictly later dates. Date-only records cannot establish order on the intervention day.

The existing trend engine calculates post minus pre for comparable WAZ, HAZ and WHZ scores. An available response includes before, after, days_between and z_change. Missing sides, an unusable adjacent result, incompatible references and a short interval have separate statuses. A missing score must not display as zero. This descriptive change cannot establish whether the intervention caused it.

## Checks from the ml directory

```powershell
.\.venv\Scripts\python.exe -m pytest tests\test_follow_up.py -v
.\.venv\Scripts\python.exe -m pytest -q
```
