# Week 4 — Student 1 UI progress

Security follow-up: the app window now requests screenshot and recent-app
preview protection, and the child ViewModel clears visible state on background.
The developer reported a successful build and manual phone check. These
changes do not encrypt the local child database.

PIN recovery using Android's device-credential confirmation requires a secure
device screen lock. The developer reported the recovery-storage test and
manual cancellation, confirmation and replacement flow passed on a phone.
It is not a replacement for backend authentication or encryption of cached
child data; a security review remains outstanding.

Device-PIN follow-up: the child area now has local PIN setup, unlock and
change UI. It is a device-only app gate, separate from Google and phone
authentication. The developer reported a successful build, device PIN storage
test and manual PIN flow. Recovery and security review are pending.

The real registration screen now includes a date picker restricted to dates
from six years ago through today, while retaining repository and server date
validation. The developer reported the build, unit tests, and manual device
interaction successful. The notes below describe earlier states.

Follow-up: the real navigation now exposes a role-aware child screen after
Firebase sign-in, with centre selection, a development registration form,
local save and manual sync actions. It has not been built or tested. A date
picker, credential changes and full server update/delete reconciliation remain
unfinished. Use synthetic data only.

Integration update (6 December 2026): backend profile and child routes have
been added, but the main Android application is not yet connected to them.
The account-scoped cache and real consent workflow are still prerequisites.

The existing application contains a welcome/login scaffold and an in-progress
Firebase Google/phone flow. Student 1's role homes, child list, child form and
credential-change UI are represented in a separate debug-only demonstration,
`Week4DemoActivity`. It uses only in-memory sample data and never accesses
real sessions, Room, Firebase, or backend child APIs.

The demo includes AWW and supervisor role layouts, a sample child list, an AWW
registration form with a date picker and field errors, and example PIN and
password validation. The preview role selector is not authentication or
authorization; the consent checkbox is not evidence of consent. Demo password
and PIN rules are illustrative, not a backend policy. Data disappears when the
activity is destroyed. Do not enter actual child or account details.

The debug activity is intentionally separate from the normal app navigation.
Connecting real role-based homes requires an authenticated profile and scoped
session from Students 2/3. Real registration and its ViewModel require Student
4's authorized child API, an agreed consent workflow and Student 2's
account-scoped repository. Real PIN/password changes require a supported
backend endpoint and contract. No fake endpoint, claim of saving, or actual
permission was added.

Validation unit tests are provided. The debug activity and tests have not been
built or executed in this task; device navigation and accessibility remain
unverified. Existing test-device activity-launch hangs are separately unresolved.
