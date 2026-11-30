# Draft entity list for ERD review

## Purpose

This is a candidate entity inventory, not an approved physical schema. It avoids prematurely choosing Django model fields or relationships before the Week 2 ERD and data-dictionary review.

## Core identity and scope

| Entity | Purpose | Key relationships / notes |
|---|---|---|
| User | Authenticated staff/caregiver identity and role | Assigned to centre(s) according to the final role model. |
| Role / permission assignment | Role capability and scope | Use Django groups/permissions plus scoped relationships; JWT claims are not the source of truth. |
| Centre / AWC | Operational boundary for records and access | Contains child registrations and staff assignments. |
| StaffCentreAssignment | Staff-to-centre scope | Supports scoped querysets and historical audit. |
| Guardian | Contact/relationship record | Linked to child records only where required and consented. |
| Child | Pilot beneficiary record | Belongs to a centre; links to guardians, measurements, and assessments. |
| GuardianChildLink | Explicit child-to-guardian relationship | Supports caregiver scope; relationship/revocation policy remains open. |

## Growth and decision support

| Entity | Purpose | Key relationships / notes |
|---|---|---|
| Measurement | Immutable/auditable anthropometric observation | Child, date, values, position, oedema, optional MUAC, recorder, source/sync metadata. |
| MeasurementCorrection or revision | Corrects a recorded measurement without erasing history | Separate entity is preferred over silent in-place edits. |
| GrowthAssessment | Versioned calculator output for a measurement | Structured scores/statuses/warnings and engine/reference version. |
| RiskAssessment | Versioned rule/model risk output | Method, version, score, reasons, and actions. |
| AuditEvent | Change evidence | Generic design versus model-specific history remains an ERD decision. |

## Guidance, follow-up, and operations

| Entity | Purpose | Key relationships / notes |
|---|---|---|
| FoodItem | Reviewed food reference entry | Source, language, availability, dietary/allergen, and review metadata. |
| Recipe | Structured recipe/guidance item | Ingredients and age suitability; Week 7 schema work. |
| Recommendation | Generated food/guidance result | Versioned inputs/output with retained feedback only if approved. |
| GuidanceContent | Reviewed localised caregiver guidance | Age/risk/topic/language/source/reviewer status. |
| FollowUpTask | Due/overdue child action | Links to assessment/risk where applicable; Week 9 lifecycle work. |
| Intervention | Recorded support/action | Used later for outcome monitoring. |
| HomeVisit | Field-visit record | Links to child/task/intervention; notes policy required. |
| Referral | Referral lifecycle record | Destination, reason, status, dates; state machine required. |
| DeviceRegistration | Push/sync device metadata | Store only data needed for FCM/session lifecycle. |
| SyncOperation | Server-side idempotency/outcome record | Supports client UUID, operation ID, versions, and tombstones. |

## Shared implementation requirements

- Every scope-bearing record needs a path to its owning centre and an access-safe queryset.
- Use server IDs plus client UUID/version metadata where offline creation/sync is planned.
- Prefer explicit lifecycle/status fields and audited transitions over destructive deletion.
- Define soft-delete/tombstone rules per entity before sync work; one deletion policy does not fit all records.
- Return explicit timezone-aware API values and choose one consistent backend timestamp convention.

## Open ERD decisions

1. Centre hierarchy and staff-to-centre cardinality.
2. Guardian/contact normalisation and multi-child caregiver access.
3. Measurement correction, same-day duplicate, and deletion semantics.
4. Generic audit-event table versus model-specific history tables.
5. JSON versus relational representation for warnings/reasons based on query/reporting needs.
6. Retention, anonymisation, and export rules for each entity class.
