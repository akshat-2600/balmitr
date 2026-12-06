# Week 4 — Student 2 data and authentication progress

Sync follow-up: during an online refresh, the app now consumes scoped server
soft-deletion tombstones. Pending records are not changed. Sync/fetch checks
the current assigned-centre list; a confirmed removal clears the displayed
scope. Offline access cannot immediately reflect remote revocation. Tests have
been added but not run; use synthetic data only.

Follow-up: the account-specific Room factory, child repository, session-tagged
requests, login/child ViewModels and role-based child screen are authored but
not built or tested. Sync uploads pending creates and downloads previously
unseen records and refreshes existing synced records. It does not reconcile
deletions, and needs an online
scope check at screen entry. It uses app-private, unencrypted Room storage.
Use only synthetic data. The prior notes below describe earlier states.

Integration update (6 December 2026): the backend now includes a scoped child
API and an authenticated `/api/v1/users/me/` profile. These additions have not
yet been connected to an account-scoped Android repository or registration UI.
The limitations and device-verification requirements below still apply.
`ChildApi` now declares the corresponding Retrofit routes using the existing
session-enabled client. It returns raw responses and is not yet wired to a UI.

The roadmap assigns authentication integration (including secure tokens,
refresh and session expiry), local child and guardian storage, a local-first
child repository, and login/registration ViewModels.

This change adds a Retrofit `AuthApi` for the implemented backend auth routes,
an Android Keystore AES-GCM token-store component, Guardian and GuardianChild
Room tables, an additive 1-to-2 migration, and a Room transaction for creating
a child and guardian together. Tests are authored for API paths, encrypted
token round-trip/tamper handling, local transactions, and migration. The user
reported an interrupted device run; its logs show the four Room tests and the
Keystore test passed, followed by a navigation test that did not complete.
The overall instrumented suite remains unverified.

The auth API returns raw response bodies: callers must validate the response
before using or saving any token. Firebase exchanges now save a valid approved
token pair in the Keystore-backed store, and the Firebase screen offers sign-out.
The single-process SessionManager uses one refresh coordinator, attaches access
tokens only to the configured backend and retries one 401 after refresh. Logout
attempts server revocation and clears the local session even if the server is
unreachable; in that case the UI reports that revocation failed. Previously
issued access tokens may remain usable until they expire. The session and UI
changes have not yet been built, tested or verified against the real backend.
The manifest currently disables app backup. Keystore failure or corrupted data
causes the store to reject and remove the unreadable stored session.

## Remaining work and dependencies

- Verify the Firebase session, secure logout, refresh-token rotation and
  concurrent refresh on a device against the real backend; the password screen
  remains disabled. Implement account-change/cache isolation before exposing
  any cached child data. Do not treat the session code as production-ready.
- Implement a local-first child repository and registration/login ViewModels
  after an account-to-centre scope and the child/guardian registration and
  consent response contract can be enforced. Member 4's registration API is
  not implemented, and the existing child table has no consent representation.
  The transaction is a data primitive only; it is not an authorization check,
  sync queue, or consent record. Do not use it to process real child data.
- Member 1 supplies the login/registration UI integration. Member 3's custom
  user migration for the old development database remains unresolved.
- Verify the additive Room migration against an existing version-1 database,
  test Android Keystore and concurrent refresh on devices, and integrate with
  the real backend before reporting login or registration as complete.
