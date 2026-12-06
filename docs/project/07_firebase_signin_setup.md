# Google and phone sign-in: backend setup

Status: the backend's 35-test mocked suite passed before the Android screen was
added. The Android Firebase verification screen is authored but not yet built
or tested. A real Firebase integration test has not been run.

1. Create a Firebase project; in Authentication enable Google and Phone.
   Register the Android application ID from the actual build variant and add
   its signing SHA-1/SHA-256 fingerprints as required. Download the Android
   configuration for the matching app; keep any sensitive credentials out of Git.
   Use Firebase test phone numbers for development. Real SMS can incur charges
   and may require billing; check current Firebase pricing and quotas.
2. Set up server application default credentials for this project. Keep any
   service account key outside the repository. Prefer managed credentials in
   deployed environments. The Firebase project ID is configuration, not a secret.
3. The Android app must authenticate with Google via Credential Manager and
   Firebase, or verify the SMS code with Firebase, then send the resulting
   **Firebase ID token** over HTTPS to `POST /api/v1/auth/firebase/` as
   `{"id_token":"..."}`. A Google ID token or raw OTP is not accepted here.
4. Django verifies the Firebase token and checks revocation with the Admin SDK.
   It allows up to 30 seconds of clock skew; the computer and server clocks
   must still be synchronized.
   A first signup creates an inactive, roleless account and returns HTTP 202
   with `status: approval_required` and a request UUID. No access or refresh
   token is issued until approval. An approved account gets the existing
   BalMitr JWT pair. Existing accounts are never matched by email or phone.
5. An authorised operator must independently verify the applicant and request
   UUID before using the approval management command. `review_firebase_signup`
   displays contact information in the operator's terminal; treat it as private.
   Approval is a privileged
   server operation, not proof that the applicant may access a centre. The
   operator must separately assign a permitted centre. Do not use a public user
   signup form to grant roles or superuser access.

Google and phone sign-ins represent the same BalMitr account only when Firebase
links them to the same Firebase UID. Account linking/recovery needs a separate
authenticated and reviewed workflow; a matching email or phone alone is not
enough. Disabling a local account prevents new token exchanges; previously
issued access tokens remain usable until expiry, and refresh revocation must be
managed using the existing JWT lifecycle. Firebase revocation alone does not
automatically revoke BalMitr tokens already issued.

The Android screen performs a development identity-verification exchange and
shows a pending request ID if approval is needed. An approved token pair is
stored using Android Keystore encryption and the Firebase session is signed out.
This session handling has not been tested end-to-end; account-scoped child
cache and authenticated child workflows remain unavailable. The emulator-only
debug backend URL uses HTTP for local testing; do not
use real child data or real credentials over that connection. Production must
use HTTPS. For USB-connected phones, build with `-PbalmitrUsbBackend=true` and
use `adb reverse tcp:8000 tcp:8000`; the default `10.0.2.2` address is for an
emulator. USB testing also sends the Firebase ID token over debug-only HTTP.

Phone verification calls Firebase `verifyPhoneNumber` with the current activity,
re-attaches callbacks after an activity restart, supports automatic verification
and manual code entry, and displays a bounded Firebase error code when available.
The phone number and verification ID are retained in Android saved instance
state to resume this flow; the SMS code is not saved. Do not add real phone
numbers, codes, tokens, or raw provider errors to logs. Firebase Phone sign-in,
the permitted SMS regions, SHA-1/SHA-256 fingerprints, Android application
identity and billing configuration must be checked in the Firebase console.
For fictional test numbers Firebase uses the configured test code and sends no
SMS. These lifecycle and error-display changes have not yet been built or tested.

The existing development database used the default Django user. Do not apply
these migrations to it without the separate custom-user migration plan. Test
with a new isolated database. Do not use real child data during development.

For local Docker configuration, `compose.firebase.example.yaml` passes the
project ID and mounts a credential file read-only. The file must exist on the
Docker host and must not be checked in. The existing Compose environment
variables for Django and MySQL remain necessary.
