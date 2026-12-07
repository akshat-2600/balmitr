# Week 6 integration status

| Member | Work | Current evidence / remaining work |
| --- | --- | --- |
| 1 | Growth charts and point details | Growth tab now reads the existing ViewModel/cache for WFA, LHFA, WFL and WFH, includes a selectable point list and tap targets, and marks review status. Device rendering, accessibility and 320/360/393/412dp comparisons remain unverified. |
| 2 | Offline assessment/curve cache and warnings | User reported the Android build, unit/lint checks, DatabaseTest and GrowthCacheTest passed before the chart integration. New integration code and chart test have not been run. Offline revocation and measurement deletion remain limitations. |
| 3 | Growth service, reference endpoint and load probe | User reported 66 backend tests and schema checks passed; synthetic in-process probe completed. Production capacity and GitHub CI remain unverified. |
| 4 | Assessment persistence, history, validation and trend queries | User reported tests passed. Assessment-on-save remains opt-in and historical measurements are not automatically backfilled. |
| 5 | Trend and MUAC | User reported tests passed. Existing trend rules are placeholders; MUAC is a separate provisional component. A qualified review and documented sign-off remain outstanding. |

`backend/compose.growth.example.yaml` is a local synthetic-data development override. When layered after the existing Compose and Firebase files, it builds the separately maintained ML package using the named context and explicitly enables growth assessment. This override does not automatically change an existing running container or apply the new `children.0004_growthassessment` migration. Inspect migration plans and preserve the database before applying migrations. Do not use it as evidence of clinical approval.

End-to-end verification still requires a synthetic account/child, the growth-enabled backend and migration, a new measurement recorded after assessment is enabled, an assessment row in MySQL, a successful curve refresh, offline cache checks and comparison against the source references. Chart points require matching engine and reference version strings, sex and measurement method; assessment records do not yet contain the table checksum, so matching strings cannot prove that the exact reference files were used. The existing reference data and classification outputs remain marked as requiring independent/clinical review; do not label the week clinically validated or use synthetic examples as care guidance.
