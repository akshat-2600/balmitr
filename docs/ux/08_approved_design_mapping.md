# Week 1–4 Android design implementation

## Screenshot-based refinement

The supplied `screenshots/` now contains eight PNGs (splash, login, worker
home, child list, registration, supervisor home, profile and components).
They were visually inspected. The Compose screens were adjusted for the
automatic splash, branded sign-in, dashboard quick-action cards, white bordered
lists, profile layout, four-step registration and labelled date/sex controls.
Google and phone actions replace the reference's username/password fields to
preserve the user's selected authentication contract. Synthetic screenshot
names, counts and centre information are not displayed as real data; the UI
uses the existing scope and cached records. Existing manual sync remains
available. Exact visual equivalence, responsive rendering and sign-in after
these changes are not verified. The full combined instrumented suite has an
existing activity-start hang. The design directory is currently ignored by
the repository's `.gitignore`.

The developer reported the requested Android build command successful after
this UI pass. The assistant did not execute the build or tests; device and
visual verification remain open.

The visual source is `BalMitr-UI-Design/`: `DESIGN_SYSTEM.md`, the five JSON
token files, local HTML/CSS/JS prototype and subsequently supplied screenshot
exports. All eight screenshot files were visually inspected. The earlier
package README/QA report predates these exports. This environment has no
available Android rendering surface, so pixel comparison is still pending.

| Reference | Android implementation | Verification / limitation |
| --- | --- | --- |
| Colour, typography, shapes, spacing | `ui/theme/Theme.kt` | Token mapping authored; colour/render comparison not run. Android system sans-serif provides device-dependent glyph fallback. |
| Logo | `res/drawable/balmitr_mark.xml` | Vector approximation of supplied SVG; visual comparison not run. |
| Reusable fields, buttons, cards, child row, status and step components | `ui/components/Components.kt` | Compose previews at 320, 360, 393 and 412 dp; not rendered here. |
| BM-001 splash / welcome | `WelcomeScreen` | Automatic transition to sign-in; visual/device check pending. |
| BM-003 sign-in | `FirebaseSignInScreen` | Uses the screenshot's branding and layout, adapted to real Google/phone actions. The screenshot's username/password fields are not supported by the selected identity contract. |
| Change credential | `DevicePinGate` | Existing device-only PIN change/recovery; Google passwords and phone OTPs are provider-managed. |
| BM-010 AWW / BM-072 supervisor | `ChildScreen` home | Uses only existing authorised scope and locally available counts; does not invent names, analytics or totals. |
| BM-015 children / BM-017 registration | `ChildScreen` | Local search and four UI steps reuse `ChildViewModel`. Existing sync action is retained; no new sync service is introduced by this UI change. |
| BM-011 account | `ChildScreen` profile | Shows available centre, PIN change and uses the existing session manager to sign out. No unsupported profile API. |
| Loading, error, empty and denied | `Components.kt`, `ChildScreen` | Existing ViewModel messages still include hard-coded English; typed session-expiry and permission states require a Student 2 contract. |

## Screen checklist

- [x] Theme/token mapping and reusable Compose components authored.
- [x] Welcome, login, worker/supervisor home, child list, registration and
  profile presentation authored using existing data contracts.
- [x] Four-step registration, inline validation, discard confirmation and
  date picker authored; draft uses saveable UI state.
- [x] Unit cases for registration steps authored.
- [ ] Record the detailed lint and test output for the developer-reported
  successful combined build command.
- [ ] Render/compare each screen against the supplied screenshots at 320/360/393/412dp.
- [ ] Verify TalkBack, keyboard/insets, long text and large font on devices.
- [ ] Typed session-expiry, permission and save-success events supplied by
  the data-layer owner; current code must infer successful registration from
  the existing ViewModel message, which is a fragile temporary integration.
- [ ] Replace existing hard-coded authentication and ViewModel error strings
  with resource-backed UI state without taking ownership of the data layer.
- [ ] Complete the broader registration UI preview coverage and review the
  exact icon, component and screen dimensions against device renders.

No growth charts, measurement entry, child profile, AI, nutrition, referral,
caregiver or supervisor analytics UI was added. The device PIN and Room data
security limitations in `docs/project/08_week4_integration_status.md` remain.
