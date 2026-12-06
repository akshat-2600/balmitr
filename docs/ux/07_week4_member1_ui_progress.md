# Week 4 — Student 1 UI progress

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
