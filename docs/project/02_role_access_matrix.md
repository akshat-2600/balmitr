# Baseline role and access matrix

## Status and design rule

This is the Week 1 RBAC baseline for the Week 2 architecture review. Django must enforce roles
and object scope in permission classes and querysets; Android visibility is supplementary and
must never be the only access control.

All authenticated access is centre-scoped unless a row states otherwise. Sensitive child data is
limited to the minimum needed for each role's task. Audit records must capture the actor and
action, while avoiding storage of credentials or unnecessary sensitive payloads.

## Roles

| Role | Purpose | Scope | Authentication state |
|---|---|---|---|
| Admin | Maintains authorised users, centre assignments, and approved reference/content records | Assigned organisation/centres only; exact hierarchy is an open ERD decision | Full authenticated administrative session |
| Supervisor | Reviews centre performance, priority lists, follow-up/referral progress, and analytics | Assigned centre(s)/AWCs only | Full authenticated supervisor session |
| AWW | Registers and maintains children, records measurements, and completes permitted field workflows | One assigned AWC/centre only | Full authenticated AWW session |
| Caregiver | Reads information for a guardian-linked child and receives approved guidance | Their linked child/children only | Read-only caregiver session issued through an approved guardian-link flow |

## Access matrix

| Resource/action | Admin | Supervisor | AWW | Caregiver | Enforcement point |
|---|---|---|---|---|---|
| Sign in / refresh / sign out | Yes | Yes | Yes | Yes | S3 auth endpoints and token/session policy |
| Manage users and centre assignments | Assigned administrative scope | No | No | No | S3 admin permissions; audit every change |
| View centre list and child records | Assigned scope | Assigned centre(s) | Assigned AWC/centre | Linked child only | S4 queryset scoping + S3 permission class |
| Create/update child and guardian | As authorised by final policy | Review only by default | Assigned AWC/centre | No | S4 validation and scoped write permissions |
| Record measurement | Review/correction only by final policy | Review only by default | Assigned AWC/centre | No | S4 measurement endpoint; immutable/audited history |
| View growth assessment/risk | Assigned scope | Assigned centre(s) | Assigned AWC/centre | Linked child, plain-language view | Backend object permission; UI cannot weaken it |
| Create/complete follow-up or home visit | Policy/configuration only | Review/assign within scope | Assigned AWC/centre | No | S4 lifecycle rules; S3 role permission |
| Create/update referral | Policy/configuration only | Review/authorise as agreed | Create/update within scope | View only if explicitly approved | S4 referral state machine |
| View dashboards/analytics | Assigned scope | Assigned centre(s) | Own AWC operational list only | No | Aggregated server query + scope filter |
| View approved guidance/food content | Yes | Yes | Yes | Linked-child appropriate content | Published-content status and source review |

## Required backend implementation pattern

```text
request identity/JWT
  -> authentication
  -> role permission
  -> centre/guardian queryset scope
  -> object/action validation
  -> service/model operation
  -> audit event
```

- A viewset/controller must begin from an already scoped queryset; it must not fetch an object by
  ID globally and rely only on client-provided centre IDs.
- Create/update payloads must not select another centre, guardian link, owner, or role without a
  server-side authorisation check.
- Android receives only data returned by the scoped API and must clear/restrict cached data as
  agreed in the logout/offline policy.

## Open decisions for Week 2

1. Define the administrative hierarchy and whether an Admin is centre, block, district, or pilot-wide.
2. Define whether a Supervisor can edit records or only assign/review workflows.
3. Define correction versus edit rules for accepted measurements and assessments.
4. Define caregiver enrolment, access-code expiry, revocation, and linked-child changes.
5. Define retention, export, consent, and audit-event policies with project guidance/domain review.
