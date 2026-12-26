# Week 8 risk integration

Development preview for synthetic data. The growth Compose override enables the preview
in Django development settings. Use the growth image with children migration 0006 applied.

| Owner | Implementation | Verification status |
|---|---|---|
| 1 | Home attention list, child overview risk details, factors bottom sheet (BM-041 to BM-044) | RiskCardTest and manual navigation passed. Hindi expansion and TalkBack pending |
| 2 | Account Room v7 cache with embedded explanation JSON, filters, snapshot sync | DatabaseTest passed all nine tests. Offline and reconnect checks passed manually. Live revocation pending |
| 3 | Scoped API, rules fallback, versioned research registry, anonymous method logs | Developer reported backend checks passed. No live ML artifact |
| 4 | RiskAssessment, recomputation, pagination and filters | Migration 0006 applied. Synthetic recomputation changed low (0) to watch (15) with WEIGHT_LOSS |
| 5 | Existing rules and trend engine, history adapter and grouped CV | All three five-fold evaluations and the [offline TreeSHAP export](../ml/17_week8_risk_evaluation.md#treeshap-results) completed. Clinical review pending |

## Contracts

- GET /api/v1/centres/{centre_id}/risk/ accepts page (50 rows), level and measured_before (exclusive ISO date).
  Priority order is high, watch, unknown, low, then descending score and child ID.
  All pages must have the same snapshot hash. Each page currently evaluates the centre in batches before slicing.
  Benchmark large centres before rollout.
- GET /api/v1/children/{child_id}/risk/ returns one record. Both reads require a permitted
  role, current centre access and recorded consent with a timestamp. Neither read writes data.
- Run python manage.py recompute_risk --centre UUID first. Add --apply to persist latest
  results and remove ineligible rows for that centre. Reads check the materialized result
  against the exact growth history and rule configurations. Same-day visits use the last created record.
- No joblib artifact is registered. Only a trusted reviewed pipeline with a pinned digest
  and compatible feature contract may be added to the offline registry. An optional
  --experiment comparison needs a separate image with joblib and the pipeline dependencies.
  The worker has a two-second timeout per child. Its output cannot replace the provisional rules.
  The survey pipelines are incompatible with the worker's three ordered z-score inputs.

## Device checks

Use the USB development build and a synthetic assigned account. Refresh children before
testing offline. Open Home → Children needing attention, filter by level and date, and
open a record. Compare the method, version and factors to Child overview → Risk details.
Check no measurements, a single visit and repeat measurements. Disconnect the backend
within an authorized session and check the saved timestamp. Only matching locally cached
children with recorded consent are eligible offline. Reconnect and refresh after a
withdrawal, centre change or deletion. Verify account switching and denied access.
Offline devices cannot immediately detect revocation. Cold startup still needs authorization.

Results above reflect developer-supplied logs and manual checks. All ten NFHS tests
passed, including the synthetic export test. The private stunting forest export
completed with 128 holdout explanations. The app continues to display rule-based results.
