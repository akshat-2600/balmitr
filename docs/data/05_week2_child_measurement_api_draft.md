# Child and measurement API examples — Week 2 draft

Planning examples only; no endpoints are implemented. All requests require S3's Bearer JWT and centre-scoped permissions. Route and response choices require OpenAPI review with S1–S3 and S5. Examples are synthetic; no calculation results are claimed.

## Create child

`POST /api/v1/children/`

```json
{"client_uuid":"71d8c32e-3386-42dd-88fd-3c24c1eaa001","centre_id":"7a84ab75-4473-45a9-8879-e926b951a001","name":"Example Child","date_of_birth":"2024-01-01","sex":"F","guardian":{"name":"Example Guardian"},"consent":{"status":"recorded","notice_version":"draft-1"}}
```

`201 Created` (server assigns IDs and verifies centre access and consent workflow):

```json
{"id":"252e5892-ecb4-457d-830f-b04e4c78a001","client_uuid":"71d8c32e-3386-42dd-88fd-3c24c1eaa001","centre_id":"7a84ab75-4473-45a9-8879-e926b951a001","name":"Example Child","date_of_birth":"2024-01-01","sex":"F","version":1}
```

Guardian representation, consent values and detailed response require approval. The backend must not accept a client assertion of consent as independently verified. Reject future DOB, invalid fields, inaccessible centres and duplicate operation IDs according to the agreed contract. Duplicate-person matching must not rely on name alone.

## Create measurement

`POST /api/v1/children/252e5892-ecb4-457d-830f-b04e4c78a001/measurements/`

```json
{"client_uuid":"196e2276-ecf0-4260-b8e4-ec0adbeea001","measurement_date":"2026-11-01","weight_kg":10.4,"length_height_cm":82.0,"position":"standing","oedema":false,"muac_mm":null}
```

`201 Created` (recording actor is taken from the authenticated session):

```json
{"id":"82740c97-57ae-4b31-bb30-f6feac29a001","child_id":"252e5892-ecb4-457d-830f-b04e4c78a001","client_uuid":"196e2276-ecf0-4260-b8e4-ec0adbeea001","measurement_date":"2026-11-01","weight_kg":10.4,"length_height_cm":82.0,"position":"standing","oedema":false,"muac_mm":null,"version":1,"assessment":null}
```

`assessment: null` means no result is available; it does not indicate a normal status. Assessment computation/persistence is planned for Week 6. Validate positive finite numbers, position, required explicit oedema, date versus DOB and current date, and scoped child access. Same-day duplicate and correction policies remain open.

## Error shape

Example `400 Bad Request`, matching S3's draft envelope:

```json
{"error":{"code":"VALIDATION_ERROR","message":"Check the submitted fields.","details":[{"field":"weight_kg","code":"INVALID_VALUE","message":"Weight must be greater than zero."}]},"request_id":"example-request"}
```

Unauthenticated requests return 401; unauthorised access must not disclose another centre's child. Exact 403/404 policy, pagination, idempotency, consent handling and per-field limits require S3/S4/S2 approval. Do not use these examples as a substitute for the eventual OpenAPI contract or clinical validation.
