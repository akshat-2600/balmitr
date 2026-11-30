# Personas, MVP user stories, and journeys

## Shared assumptions

- The user-facing product is a companion for a pilot; it has no official POSHAN Tracker integration.
- Every role sees only the minimum data needed for its work. Centre and guardian scoping are backend-enforced.
- Growth and risk output are support tools. Clinical action text and thresholds remain subject to domain review.

## Persona 1: Anganwadi Worker (AWW)

**Context.** Records children and routine measurements at an AWC, often with intermittent
network access and limited time between services.

**Goals.** Find a child quickly; record an accurate measurement; know what needs follow-up;
continue working when temporarily offline.

**Pain points to avoid.** Re-entering known details, unclear measurement units/methods,
unexplained risk labels, and uncertainty about whether a record was saved.

**MVP stories.**

- As an AWW, I can sign in and see only children assigned to my centre.
- As an AWW, I can register a child with validated essentials and consent state.
- As an AWW, I can record weight, length/height, measurement position, oedema, and optional MUAC, and see whether that record is pending sync.
- As an AWW, I can view the latest saved assessment, its warnings, reasons, and next follow-up action.

### Journey: record a measurement

| Step | AWW action | Expected system response | Dependency |
|---|---|---|---|
| 1 | Sign in | Role-specific, centre-scoped home | S3 JWT/RBAC, S4 centre scope |
| 2 | Search/select a child | Cached list first; refresh when available | S2 repository, S4 child API |
| 3 | Enter measurement | Units, lying/standing guidance, required-field and plausibility feedback | S1 UI, S4 validation, S5 input contract |
| 4 | Save | Clearly show `synced`, `pending`, or `failed`; preserve the entered record locally | S2 local-first repository, S3/S4 API |
| 5 | Review result | Show backend assessment version, flags, and non-diagnostic status text | S5 output, S4 persisted assessment |
| 6 | Act | Open follow-up/referral when available | Week 9 models/APIs |

## Persona 2: Supervisor

**Context.** Oversees one or more centres and needs to identify work requiring attention without
accessing data outside their permitted scope.

**Goals.** See an understandable priority list; drill down to supporting context; monitor
follow-up/referral completion.

**Pain points to avoid.** Undifferentiated alert floods, stale data presented as current, and
aggregate figures without a defined denominator or date range.

**MVP stories.**

- As a Supervisor, I can view centre/AWC-scoped indicators and a prioritised child list.
- As a Supervisor, I can see why a child is flagged and when the data was last measured/synchronised.
- As a Supervisor, I can filter by centre, period, risk/status, and follow-up state when those APIs are available.

### Journey: review children needing attention

| Step | Supervisor action | Expected system response | Dependency |
|---|---|---|---|
| 1 | Sign in | Supervisor-scoped access only | S3 permissions |
| 2 | Open dashboard | Show timestamped data state and date/AWC filters | S4 analytics queries/API |
| 3 | Open priority list | Sort on server-provided risk level and priority score | S4 risk fields; S5 rules/model output |
| 4 | Drill into child | Show trend, explanation, warnings, and task/referral state | S4 APIs; S1 screens |
| 5 | Monitor completion | Show follow-up/referral progress | Week 9 workflow |

## Persona 3: Caregiver

**Context.** Needs simple, respectful information about their own child; may prefer Hindi and
should not gain access to other children or programme administration data.

**Goals.** Understand the latest recorded status, approved guidance, and next visit.

**Pain points to avoid.** Clinical jargon, shame-inducing wording, unexplained colour codes,
English-only content, and access to other families' information.

**MVP stories.**

- As a caregiver, I can access only a guardian-linked child through a secure issued access flow.
- As a caregiver, I can view a simple child summary, a plain-language status, and next-visit information.
- As a caregiver, I can switch between Hindi and English and read cited, reviewed guidance.

### Journey: understand the next visit

| Step | Caregiver action | Expected system response | Dependency |
|---|---|---|---|
| 1 | Authenticate | Guardian link and read-only access | S3 caregiver auth; S4 guardian link |
| 2 | Open child summary | Simple status with date and provisional/sync state where relevant | S4 assessment API; S5 wording |
| 3 | Read guidance | Age/risk-relevant reviewed content in selected language | S4 content API; S5 reviewed content |
| 4 | Check next visit | Show follow-up date/reason without clinical overclaim | Week 9 task workflow |

## Design acceptance criteria for future screens

- A visible text label accompanies every status colour.
- A form makes required fields, units, validation messages, and save state explicit.
- Every risk presentation shows its reason; where supplied, it also identifies rules versus ML and the version.
- Screens support loading, empty, offline, error, and retry states.
- User-facing strings are resources, not literals in UI code, so Hindi can be added safely.
