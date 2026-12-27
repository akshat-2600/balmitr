# Week 10 server recomputation and offline references

## Transaction contract

The sync item transaction owns the measurement, assessment, materialized risk,
audit and replay receipt. On a new measurement, record_measurement invokes the
existing growth engine when enabled. Recompute risk from the ordered eligible
history, including backdated arrivals, when RISK_PREVIEW_ENABLED is true.
A transient growth or risk service failure rolls back the item and permits
another attempt with the same operation ID. Replaying a committed operation
returns its previous acknowledgement. An identical measurement with a second
operation ID does not write another assessment.

For child edits, missing assessments are filled when growth is enabled.
Changed assessment inputs advance the measurement snapshot version and
updated_at, retaining older assessments without overwriting measurements.
A date of birth after an existing active visit is rejected. Consent withdrawal
or deletion clears materialized risk. Previously withdrawn children need a
fresh snapshot on reauthorization.

Push results may include derived.status (processed, disabled, no_measurements,
purge). A processed item includes risk (refreshed or disabled) and
recommendations (confirmation_required or unavailable). These are acknowledgements
for that operation. Read current results through the authorized endpoints.
Refresh growth and risk views after the pull, including for backdated visits.
Rebuild the meal context from the latest eligible assessment and reviewed
catalogue. Discard prior suggestions after the relevant child or measurement
changes. GET the current child recommendations context and POST newly confirmed
preferences and exclusions to generate fresh suggestions. Never put allergy
answers into the sync receipt. Missing reviewed data must not block a visit.

## Android handoff

The packaged growth/lms.json is a provisional numeric lookup asset only.
It covers the existing 16 WHO 2006 and 2007 reference CSVs. Each table uses
source/indicator_sex as its key. Read the unit (days, months or integer mm),
start and flat lms array. At integer key k, read three consecutive coefficients
at offset 3 * (k - start) and divide by scale as doubles. Reject unknown
tables and out-of-bounds keys. Use tails to select the existing lms_zscore
adjustment. The input x uses the original indicator measurement unit.
Do not infer age, position adjustment or clinical labels from these vectors.

growth/lms_vectors.json has three numerical parity examples per table with
absolute tolerance 0.000001. They are generated from the same references,
not independent clinical validation. Server results remain authoritative.
Android consumption of these vectors is scheduled for Week 11.

From ml/, run python -m scripts.export_offline_lms --out ../android/app/src/main/assets/growth --check
to compare with the Python exporter. Omit --check only to intentionally regenerate
the files after reviewing reference changes. Run tests/test_offline_lms.py
and the backend tests.test_week10_recompute and tests.test_week7_meals suites
with the growth package installed.
