# System architecture and API decisions - Week 2 (draft)

Status: proposed by Student 3; review by Students 1, 2, 4 and 5 is pending. No backend or API is implemented by this document. The Week 2 ERD and Room schema are not yet approved.

## System boundary

```text
Android Compose screens -> ViewModels -> repositories -> Retrofit/Room
                                            | HTTPS /api/v1
                                            v
Django REST: authentication -> permission/scoped queryset -> serializer -> view
                                                    -> application service -> Django models -> MySQL 8
                                                                            -> balmitr_ml package
```

Android uses MVVM and local Room storage; Django follows MTV: models represent persistence, DRF serializers and views handle validation and requests, while application services coordinate workflows. Android screens are the user-facing view. Domain calculations remain in the database-free `balmitr_ml` package and are called by backend services, not by request handlers or the Android client. A later offline estimate is provisional and must use agreed test vectors.

## Contract decisions

- Version routes under `/api/v1/`; the adjacent OpenAPI document is a proposed auth/users skeleton, not a live API.
- Use access and refresh JWTs via SimpleJWT when implemented. Send access tokens as Bearer tokens over HTTPS. Refresh tokens require rotation/revocation design; do not put credentials or tokens in logs or URLs.
- Logout requires refresh-token revocation. Previously issued access tokens remain usable until expiry unless a separate server-side revocation mechanism is implemented; short lifetimes are a deployment decision. Offline cache handling on logout remains unresolved.
- Roles and centre/guardian access are enforced by backend permissions and scoped querysets, never by client-provided role or centre alone. The Week 1 role matrix remains the provisional baseline; administrative hierarchy and caregiver onboarding require agreement.
- Standard errors use `error.code`, `error.message`, optional field-level `error.details`, and optional `request_id`. Avoid returning stack traces or sensitive data. Authentication failures should not reveal whether a username exists.
- Persist validated input, assessment output and engine/reference versions together under an auditable workflow. Exact model fields and transactional behavior await S4's ERD and S5's reviewed interface.
- For offline sync, use the S2 outbox proposal as an input; idempotency, conflict resolution, cursors and revocation behavior remain subject to a separate contract review.

## Dependencies and non-goals

S4 must supply an approved user/centre/guardian ERD and constraints; S5 must confirm growth/risk interfaces and versioning. S1/S2 must review response and error shapes. The draft makes no promise of POSHAN Tracker interoperability and does not implement Django, MySQL, sync, ML inference, or authentication. Those are assigned to later weeks.

## Review checklist

- [ ] Reconcile user fields and role scope with S4's ERD and S2's Room design.
- [ ] Confirm login identifier, caregiver flow, refresh rotation, revocation and logout/cache policy.
- [ ] Agree error codes, status codes, retention/audit policy and API examples across S1-S5.
- [ ] Review ML contract and version persistence with S5; resolve existing interface discrepancies.
- [ ] Review and merge the OpenAPI contract through the `api-contract` PR process.
