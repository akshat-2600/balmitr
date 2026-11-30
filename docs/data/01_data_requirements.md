# Child and measurement data requirements

## Scope and authority

This inventory supports pilot child registration, growth monitoring, follow-up, and scoped reporting. Final field names, nullability, indexes, API payloads, and database types belong to the Week 2 ERD and data-dictionary review.

The backend is authoritative for validation, centre scope, and saved assessment outputs. Android validation may improve feedback but cannot replace server validation.

## Child registration

| Field / concept | Required | Classification | Validation / purpose |
|---|---|---|---|
| Stable internal child ID | System-generated | Internal identifier | Do not use a national identifier as the primary key. |
| Centre/AWC assignment | Yes | Operational | Server-authorised for the creating AWW. |
| Child name | Yes for pilot workflow | Personal data | Bounded text; never a unique key. |
| Date of birth | Yes | Personal/health-adjacent | Valid date, not future-dated; supports age calculation. |
| Sex | Yes for current calculator | Personal/health-adjacent | Controlled value aligned with the growth-reference contract. |
| Guardian relationship/link | Yes, subject to consent policy | Personal/relationship data | Limited to the authorised child/centre scope. |
| Guardian name | Minimum necessary | Personal data | Operational use only; not unique. |
| Guardian contact | Optional until use case approval | Sensitive contact data | Collect only for approved reminders/caregiver access. |
| Address/locality | Minimum necessary | Personal/location data | Prefer locality over precise address unless visits require it. |
| Consent record | Required before non-essential processing | Compliance/audit data | Notice/version, actor, time, basis/status; final workflow needs review. |
| Registration/audit metadata | System-generated | Audit data | Actor, time, source; never secrets. |

## Growth measurement input

The current `assess_growth` interface requires the following unless noted otherwise. The backend must validate input before calling the ML package.

| Field | Required | Unit / values | Validation intent |
|---|---|---|---|
| Child reference | Yes | Internal ID/client UUID | Must be in the actor's centre scope. |
| Measurement date | Yes | ISO date | Not before DOB or in the future; duplicate/correction policy pending. |
| Weight | Yes | Kilograms | Number above zero; plausibility warnings. |
| Length/height | Yes | Centimetres | Number above zero; position and plausibility rules. |
| Position | Yes | `lying` or `standing` | Required for WHO length/height adjustment. |
| Oedema | Yes | Boolean | Explicit yes/no; missing is not false. |
| MUAC | Optional | Millimetres | Number above zero when supplied; currently not used for calculator status. |
| Measurer/recorded by | Yes | Authenticated user reference | Server-derived where possible for audit. |
| Entry source/client UUID | System-generated for offline support | Controlled value/UUID | Supports idempotency and sync traceability. |

## Persisted calculated outputs

The client must not edit assessment output. Persist the versioned structured result: WAZ/HAZ/WHZ/BAZ scores and statuses where available, warnings, adjustment/reference information, engine/rules versions, and later risk/follow-up outputs. Do not reconstruct this history from display text.

## Deferred or out-of-scope fields

- Aadhaar, biometrics, facial recognition, national identifiers, and precise GPS.
- Medical diagnosis, prescriptions, and unsupported clinical history.
- ML training labels/features beyond approved operational needs.

## Dependencies requiring confirmation

- S3: identity, standard errors, audit policy, and authorisation model.
- S5: controlled sex values, calculator version/schema, plausibility rules, and MUAC/oedema treatment.
- S3/S4: duplicate/correction, offline IDs/version fields, and retention model.
