# Week 2 MySQL ERD and data dictionary — draft v1

Status: proposed design, not an implemented schema. Review with S3, S5, S2 and the domain/privacy reviewer is pending. Identifiers below are logical types; physical sizes and migration details need review. Use MySQL 8, utf8mb4 and UTC timestamps. `PK` means primary key and `FK` foreign key. No real data is included.

## Relationships

```mermaid
erDiagram
  USER ||--o{ CENTRE_ASSIGNMENT : has
  CENTRE ||--o{ CENTRE_ASSIGNMENT : grants
  CENTRE ||--o{ CHILD : registers
  CHILD ||--o{ GUARDIAN_CHILD : has
  GUARDIAN ||--o{ GUARDIAN_CHILD : linked
  CHILD ||--o{ MEASUREMENT : has
  USER ||--o{ MEASUREMENT : records
  MEASUREMENT ||--o{ GROWTH_ASSESSMENT : produces
  CHILD ||--o{ FOLLOW_UP : has
  CHILD ||--o{ HOME_VISIT : receives
  CHILD ||--o{ REFERRAL : has
  USER ||--o{ NOTIFICATION : receives
  USER ||--o{ SYNC_LOG : initiates
  RECIPE ||--o{ RECIPE_INGREDIENT : contains
  FOOD_ITEM ||--o{ RECIPE_INGREDIENT : used_in
```

## Common fields and constraints

Mutable scoped entities use `id` (server-generated UUID PK), `created_at`, `updated_at`, `created_by_id` and `updated_by_id` (nullable only for controlled system actions), `version` (positive integer for optimistic concurrency), and nullable `deleted_at` for soft deletion where permitted. Offline-created entities additionally use `client_uuid` (UUID, required for client creates); uniqueness and ownership are enforced server-side. Timestamps are timezone-aware UTC values at the API. Foreign keys use restrictive deletion for clinical/audit history; hard deletion or anonymisation follows a separately approved retention policy. `deleted_at` is a tombstone, not proof of erasure. Append-only measurements/assessments and audit events use correction/revision records instead of silent edits; final policy remains open.

## Entity dictionary

| Entity | Fields beyond common fields (logical type; * = required) | Keys, validation and relationships |
|---|---|---|
| User | `username` text*, `role` enum*, `is_active` boolean* | Unique username under agreed normalization; password hash via Django auth, never plaintext. Role admin/supervisor/aww/caregiver; centre membership via assignment. |
| Centre | `name` text*, `code` text, `locality` text | Optional code unique when present; hierarchy and official-code use await S3/S4 approval. |
| CentreAssignment | `user_id` UUID FK*, `centre_id` UUID FK*, `start_at` datetime*, `end_at` datetime | Many-to-many with history; avoid overlapping active assignments by service validation/transaction. |
| Child | `centre_id` FK*, `name` text*, `date_of_birth` date*, `sex` enum*, `consent_status` enum*, `consent_notice_version` text, `consent_recorded_at` datetime | Scoped to centre; DOB not future; calculator currently accepts M/F. Consent legal basis and representation await review. Names are not unique identifiers. |
| Guardian | `name` text*, `contact` text nullable, `locality` text nullable | Minimise contact and protect as personal data; not globally unique. |
| GuardianChild | `guardian_id` FK*, `child_id` FK*, `relationship` text, `access_active` boolean* | Unique guardian/child pair; both links are permission checked. |
| Measurement | `child_id` FK*, `measurement_date` date*, `weight_kg` decimal*, `length_height_cm` decimal*, `position` enum*, `oedema` boolean*, `muac_mm` decimal nullable, `measured_by_id` FK* | Positive finite values; date not before DOB or in future; position lying/standing. Same-day duplicates require review, not automatic uniqueness. No clinical thresholds are asserted here. |
| GrowthAssessment | `measurement_id` FK*, `engine_version` text*, `reference_version` text*, `result` JSON*, `assessed_at` datetime* | Append-only versioned result including scores/statuses/warnings; a measurement may be reassessed. Retain input provenance. |
| FoodItem | `name_en` text*, `name_hi` text nullable, `group` text*, `nutrients` JSON nullable, `source` text nullable, `reviewed` boolean* | Nutrient values require provenance and usage permission; unpublished/unreviewed content must be distinguishable. |
| Recipe | `name` text*, `steps` text*, `min_age_months` integer nullable, `source` text, `reviewed` boolean* | Many foods via RecipeIngredient; no clinical advice without review. |
| RecipeIngredient | `recipe_id` FK*, `food_item_id` FK*, `quantity` decimal nullable, `unit` text nullable | Unique recipe/food pair unless ordered repeated ingredients are explicitly needed. |
| FollowUp | `child_id` FK*, `due_date` date*, `status` enum*, `reason_code` text, `assessment_id` FK nullable | Server-controlled lifecycle; intervals await domain approval. |
| HomeVisit | `child_id` FK*, `follow_up_id` FK nullable, `visit_date` date*, `notes` text nullable | Restrict access and minimise free text; lifecycle and retention open. |
| Referral | `child_id` FK*, `created_date` date*, `destination` text*, `reason_code` text*, `status` enum* | Status transitions and access await S3/S4 decision. |
| Notification | `recipient_id` FK*, `kind` text*, `status` enum*, `scheduled_at` datetime nullable | Minimise content; device-token and delivery semantics are future work. |
| SyncLog | `actor_id` FK*, `operation_id` UUID*, `entity_type` text*, `client_uuid` UUID*, `outcome` text*, `processed_at` datetime* | Unique actor/operation idempotency key; no raw tokens or unnecessary payloads. Cursor/tombstone semantics await S2/S3. |

## Index and audit design

- Child: `(centre_id, deleted_at, name, id)` for scoped lists; `(centre_id, updated_at, id)` for proposed delta traversal.
- Measurement: `(child_id, measurement_date, id)` for growth history; `(updated_at, id)` is insufficient alone for access scope, so design the final sync index against the approved centre/scope join and cursor.
- CentreAssignment: `(user_id, end_at, centre_id)` for active scope; GuardianChild: `(guardian_id, access_active, child_id)` for caregiver lookup.
- FollowUp: `(child_id, status, due_date)` and a centre-scoped due-task query after ownership design is fixed. SyncLog: unique `(actor_id, operation_id)`.
- AuditEvent (separate append-only table): actor, action, entity type/id, time, request ID, outcome and minimal metadata. Do not log secrets or child payloads. Capture corrections, consent changes, access/export and admin changes subject to approved policy.

Index ordering and query plans must be verified on actual MySQL data/queries; these are proposals, not performance claims. ERD/Room/API reconciliation, uniqueness/collation, consent history, correction model, retention and clinical validation remain open.
