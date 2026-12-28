# BalMitr 1.0.0 | College submission

The release uses fictional records at https://balmitr.duckdns.org. Keep the staging package identity so existing testers can upgrade. Week 15 reached develop through PR #51 at 457cef9. The owner confirmed five-member acceptance and closure of high and critical defects for that revision. Record final-build results separately below.

## Reading order

1. [Role manual](manual.md) and [offline demonstration](demo.md)
2. [System report](report.md), [ML report and model card](model-card.md) and [AI presentation and viva](ai.html)
3. [Build, deployment and recovery](deployment.md). In the source repository see android/README.md and deploy/README.md.
4. Import [Postman requests](BalMitr.postman_collection.json) into a private workspace. The generated reference directory contains openapi.json, dictionary.md and erd.mmd. Open the schema in a local Swagger viewer and the ERD in a Mermaid viewer.

## Week 16 candidate results

The operator supplied these results from feature/week16-submission. The final signed APK still needs independent acceptance.

| Check | Evidence |
|---|---|
| Android devDebug | After the Help dialog locale fix, Hindi Help passed individually and all 79 instrumentation tests passed in 69.44 seconds. The individual test is included in the 79. |
| Android lint and unit tests | The operator reran lintDevDebug and testDevDebugUnitTest after the dialog locale fix. Both passed in a combined build of 2 minutes 44 seconds. |
| Backend coverage | 92.88% across 3,427 statements, with 244 missed. |
| API and database documentation | candidate-01 verified 67 operations and generated the schema, ERD and dictionary. The export script also copied the Postman collection. |
| ML and manual tooling | 472 ML tests and one manual generator test passed. Device photos still need visual review. |

## Release record

Keep completed evidence beside the immutable build bundle. Enter the commit, APK SHA-256, signing certificate digest, deployed image ID, device, date, tester, outcome and issue reference for each check. Remove personal details and credentials from evidence.

- [ ] S1 verifies About and help, both languages, accessibility, screenshots and user instructions.
- [ ] S2 records clean build, full regression, offline video and installed signed APK version.
- [ ] S3 confirms CI, merged feature → develop → main PRs, TLS, deployment revision and API checks.
- [ ] S4 compares dictionary and ERD to migrations, verifies synthetic analytics and records the isolated restore result.
- [ ] S5 checks the model card, evidence limits and AI slides against the released package.
- [ ] Two students independent of each tested component complete the smoke checks below.
- [ ] Team accepts the report and video. Record any new defects and repeat affected checks after changes.
- [ ] Verify a single v1.0.0 tag, final checksums and submission receipt.

## Independent smoke checks

| Journey | Suggested testers if independent | Expected result | Actual result and evidence |
|---|---|---|---|
| Android | S3 and S4 | Upgrade preserves data. Help opens in both languages. Offline visit survives restart and uploads once. | Pending |
| API and database | S1 and S2 | Anonymous request gets 401. Authorised centre counts match the synthetic visit. A second, unassigned account receives no private data. | Pending |
| Growth and guidance | S1 and S4 | A known reference vector matches. Missing approval suppresses recommendations. | Pending |

Replace testers who contributed to the component. Each tester records their own result. Recheck the server image and app digest after the last test. Follow the tag instructions in the runbook only after acceptance.
