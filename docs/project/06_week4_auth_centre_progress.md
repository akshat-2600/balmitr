# Week 4 — Student 3 authentication and centre work

Integration update (6 December 2026): an authenticated `/api/v1/users/me/`
endpoint now returns the server user ID, role and superuser flag. A scoped
child API has been added; tests for these additions are written but have not
been run. The user previously reported 35 backend tests passing before these
changes. The original notes below are historical.

This implementation is authored but has not been run or verified. Do not use
it with real data before the requested checks and security review.

## Components

- `accounts.User` uses Django's username/password support, a role and an
  optional phone field. No role is assigned by default. No public user-creation
  endpoint is provided.
- `/api/v1/auth/login/`, `refresh/` and `logout/` use SimpleJWT. Refresh tokens
  rotate and are blacklisted after rotation or logout. Logout checks token
  ownership. Already-issued access tokens remain valid until expiry (15 minutes).
- Centre endpoints scope existing objects to active assignments. AWWs and
  supervisors have read access, while assigned admins can manage their centres.
  A bootstrap Django superuser may create centres and assignments. Until an
  organisation scope for unassigned users exists, ordinary admins cannot
  create assignments. AWWs can have one assignment at a time.
- Assignments can be listed and removed by an admin only within assigned
  centres. Roles do not grant implicit access to unassigned centres. Caregiver
  centre access is not implemented.

## Database migration warning

The Week 3 database has already applied migrations referring to Django's
default `auth.User`. Switching `AUTH_USER_MODEL` on that existing database is
not a supported automatic data migration. Do not run `migrate` against it or
delete its volume. Preserve it and create a separate empty development
database, or design and test an explicit data migration before switching.
The new initial user migration is intended for a fresh database. Existing
accounts, password hashes, ownership links and LGD data have not been moved.

## Verification and outstanding work

Run Django checks, the full test suite, schema generation and migration drift
checks using the isolated test settings. Then test a **fresh**, separate MySQL
database, token lifecycle and centre permissions. Confirm migration output and
Swagger against the actual installed dependency versions. The tests have been
written but not run in this task.

The Week 1 role matrix calls for audit events, but an audit subsystem and
organisation hierarchy do not exist yet. Centre and assignment operations do
not yet produce those events. Provisioning users, account lockout and a shared
production rate-limit backend also need an agreed operational design. DRF's
default cache-backed throttle is not a complete brute-force protection system.
Member 4 must integrate its child APIs with `scoped_centres` and object
permissions and test cross-centre isolation. Child registration routes remain
unavailable. Android token storage and logout cache handling are Member 2's
dependencies.
