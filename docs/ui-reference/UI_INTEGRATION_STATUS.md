# Approved Android UI inventory

Reference paths start at google-ai-studio/. Android paths start at android/app/src/main/java/org/balmitr/app/ui/. A = connected, B = needs presentation wiring, C = partial, D = missing, E = visual. Baseline from daf9c9b. The prototype workbench, simulated network selector and code viewer are authoring tools.

| Reference screen | Reference source file | Existing BalMitr screen | Existing ViewModel or owner | Existing callbacks or events | Feature implementation status | Integration action |
|---|---|---|---|---|---|---|
| splash | src/components/screens/AuthFlow.tsx | BalMitrApp.kt | NavHost | navigate | E | Port visuals and retain callbacks |
| welcome | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | select / phone / Google | B | Port visuals and retain callbacks |
| google_loading | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | getCredential | B | Port visuals and retain callbacks |
| google_cancelled | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | retry / phone | B | Port visuals and retain callbacks |
| phone | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | requestPhoneVerification | B | Port visuals and retain callbacks |
| otp | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | signInWithPhone | B | Port visuals and retain callbacks |
| otp_invalid | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | phoneVerificationError | B | Port visuals and retain callbacks |
| otp_expired | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | retry request | C | Wire available fields only |
| loading | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | exchangeFirebaseUser | B | Port visuals and retain callbacks |
| auth_error | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | authExchangeMessage | B | Port visuals and retain callbacks |
| account_link | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | request access | D | Retain design only |
| role_confirm | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | onOpenCentres | C | Wire available fields only |
| pending_approval | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | approval response | C | Wire available fields only |
| session_expired | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | session invalidation | C | Wire available fields only |
| screen_lock | src/components/screens/AuthFlow.tsx | DevicePinGate.kt | PIN store | unlock / recover | B | Port visuals and retain callbacks |
| aww_home | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt | ChildViewModel | select / sync | C | Wire available fields only |
| children | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt | ChildViewModel | search / select | B | Port visuals and retain callbacks |
| register_child | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt | ChildViewModel | save / discard | C | Wire available fields only |
| child_profile | src/components/screens/AwwCoreScreens.tsx | MeasurementScreen.kt | MeasurementViewModel | profileTab | C | Wire available fields only |
| measurement_entry | src/components/screens/ClinicalScreens.tsx | MeasurementScreen.kt | MeasurementViewModel | save / sync | C | Wire available fields only |
| growth | src/components/screens/ClinicalScreens.tsx | GrowthPanel.kt | GrowthViewModel | load / select point | C | Wire available fields only |
| risk_dashboard | src/components/screens/ClinicalScreens.tsx | RiskScreen.kt | ChildViewModel | loadRisk / explain | C | Wire available fields only |
| nutrition | src/components/screens/ClinicalScreens.tsx | NutritionScreen.kt | ChildViewModel | guidance / foodDetails | C | Wire available fields only |
| follow_up | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | taskFilter / save | C | Wire available fields only |
| home_visit | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | visit / save | C | Wire available fields only |
| referral | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | referral / outcome | C | Wire available fields only |
| offline_sync | src/components/screens/WorkflowScreens.tsx | SyncDashboard.kt and SyncPanel.kt | ChildViewModel | sync / retry | C | Wire available fields only |
| caregiver_home | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | familyPage / redeem | B | Port visuals and retain callbacks |
| caregiver_growth | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | FamilySummary | C | Wire available fields only |
| caregiver_guidance | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | FamilySummary | C | Wire available fields only |
| supervisor_overview | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | month / filter | C | Wire available fields only |
| supervisor_centres | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | select / drill | C | Wire available fields only |
| supervisor_reports | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | ReportButton / share | C | Wire available fields only |
| settings | src/components/screens/RoleScreens.tsx | StudioSettings.kt | ChildViewModel | pin / signOut / reminders | C | Wire available fields only |

## Native integration

These entries describe source wiring. Android build, instrumented tests and a visual comparison on device are still pending. Screen IDs are reference destinations. The app keeps the existing NavHost and uses scoped tabs and sheets inside it. A connected entry covers the stated action and does not imply pixel parity.

| Screen | Source under google-ai-studio | Android file under ui | Owner | Baseline | Integration | Navigation | Binding | Gap | Next step |
|---|---|---|---|---|---|---|---|---|---|
| splash | src/components/screens/AuthFlow.tsx | BalMitrApp.kt | NavHost | E | UI integrated and connected | Guarded splash → login | 1.3 s timer or continue | — | Verify both languages on device |
| welcome | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Login | Firebase configuration, language, Google and phone actions | — | Verify both languages on device |
| google_loading | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Provider dialog | Credential Manager request state | — | Verify both languages on device |
| google_cancelled | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Login retry | Provider cancellation, retry or phone | — | Verify both languages on device |
| phone | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Login → phone | Calling code and real verification request | — | Verify both languages on device |
| otp | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Phone → code | Masked six digit input, provider verification ID | — | Verify both languages on device |
| otp_invalid | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Code validation | Firebase invalid-code error | — | Verify both languages on device |
| otp_expired | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | C | UI integrated and connected | Code retry | Provider expiry only. Resend clock does not infer expiry | — | Verify both languages on device |
| loading | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Login exchange | Firebase exchange progress | — | Verify both languages on device |
| auth_error | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt | LoginViewModel | B | UI integrated and connected | Login recovery | Sanitized provider error and server response | — | Verify both languages on device |
| account_link | src/components/screens/AuthFlow.tsx | StudioAccess.kt | None | D | UI integrated, awaiting functionality | No public route | Details and proceed callback only | Verified account match and linking challenge | See pending register for account_link |
| role_confirm | src/components/screens/AuthFlow.tsx | ChildScreen.kt + StudioAccess.kt | ChildViewModel | C | UI integrated and connected | After PIN | Only assigned role and current centre. Existing AWW reminders keep direct routing | — | Verify both languages on device |
| pending_approval | src/components/screens/AuthFlow.tsx | FirebaseSignInScreen.kt + StudioAccess.kt | LoginViewModel | C | UI integrated, functionality partially connected | Firebase 202 | Validated request identifier and return to sign-in | Approval polling and assignment detail | See pending register for pending_approval |
| session_expired | src/components/screens/AuthFlow.tsx | ChildScreen.kt + StudioAccess.kt | ChildViewModel | C | UI integrated and connected | Workspace expiry | Expired session message and sign-in recovery | — | Verify both languages on device |
| screen_lock | src/components/screens/AuthFlow.tsx | DevicePinGate.kt | PIN store | B | UI integrated and connected | Before protected workspace | Device PIN verification, reset, recovery and inactivity lock | — | Verify both languages on device |
| aww_home | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt + StudioWorkspace.kt | ChildViewModel | C | UI integrated, functionality partially connected | AWW / Home | Scoped registered children, high/watch flags, daily tasks, child picker, monthly local coverage and recent measurements | Personalised greeting | See pending register for aww_home |
| children | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt | ChildViewModel | B | UI integrated and connected | AWW / Children | Centre selection, name and ID search, consent-scoped AWW/admin guardian search, risk filters, sorting, pagination and record status | — | Verify both languages on device |
| register_child | src/components/screens/AwwCoreScreens.tsx | ChildScreen.kt | ChildViewModel | C | UI integrated, functionality partially connected | Children / Add | Three stages, optional +91 contact, editable review and explicit notice acknowledgement | Separate structured address | See pending register for register_child |
| child_profile | src/components/screens/AwwCoreScreens.tsx | MeasurementScreen.kt | MeasurementViewModel | C | UI integrated, functionality partially connected | Child selection | Profile, measurements, growth, diet and care tabs | Timeline event drill-down | See pending register for child_profile |
| measurement_entry | src/components/screens/ClinicalScreens.tsx | MeasurementScreen.kt | MeasurementViewModel | C | UI integrated and connected | Child or dashboard / Record | Child scope, validation, review, local save and status | — | Verify both languages on device |
| growth | src/components/screens/ClinicalScreens.tsx | GrowthPanel.kt | GrowthViewModel | C | UI integrated and connected | Profile / Growth | Reference overlay, last three or all, visit navigation and selectable z-score table | — | Verify both languages on device |
| risk_dashboard | src/components/screens/ClinicalScreens.tsx | RiskScreen.kt | ChildViewModel | C | UI integrated and connected | Dashboard / Attention | Scoped levels, date filter, counts and explanations | — | Verify both languages on device |
| nutrition | src/components/screens/ClinicalScreens.tsx | NutritionScreen.kt | ChildViewModel | C | UI integrated, functionality partially connected | Nutrition or child / Diet | Reviewed catalogue, food details, meal options, feedback | Recipe imagery for unmatched preparations | See pending register for nutrition |
| follow_up | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | C | UI integrated and connected | Tasks or profile | Grouped tasks, child timeline, scheduling and completion confirmation | — | Verify both languages on device |
| home_visit | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | C | UI integrated and connected | Care / Visits | Child-filtered visit history, timeline, validation, review, discard and save | — | Verify both languages on device |
| referral | src/components/screens/WorkflowScreens.tsx | CareScreen.kt | ChildViewModel | C | UI integrated and connected | Care / Referrals | Four-stage tracking, filters, timeline, create, edit and advance with confirmation | — | Verify both languages on device |
| offline_sync | src/components/screens/WorkflowScreens.tsx | SyncDashboard.kt and SyncPanel.kt | ChildViewModel | C | UI integrated, functionality partially connected | Home / Sync | Home banner, centre queue, errors, last success and sync action | Conflict resolution, individual retries and upload history | See pending register for offline_sync |
| caregiver_home | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | C | UI integrated, functionality partially connected | Caregiver / Home | Linked child selector, code redemption, next date, help and offline status | Caregiver greeting name, follow-up details and assessment status | See pending register for caregiver_home |
| caregiver_growth | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | C | UI integrated, functionality partially connected | Caregiver / Growth | Linked weights, selectable plot, last three and data table | Linked child height and reference scores | See pending register for caregiver_growth |
| caregiver_guidance | src/components/screens/RoleScreens.tsx | FamilyScreen.kt, FamilyCompanion.kt and FamilyGrowth.kt | ChildViewModel | C | UI integrated, functionality partially connected | Caregiver / Guidance | Searchable reviewed guidance and detail sheets | Structured meal details for family | See pending register for caregiver_guidance |
| supervisor_overview | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | C | UI integrated, functionality partially connected | Supervisor / Overview | Monthly coverage, chart and table, centre filters and refresh | Sector and assessment categories | See pending register for supervisor_overview |
| supervisor_centres | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | C | UI integrated, functionality partially connected | Supervisor / Centres | Pagination, coverage sorting, KPI sheet and child list | Worker and sync metadata | Verify both languages on device |
| supervisor_reports | src/components/screens/RoleScreens.tsx | AnalyticsScreen.kt, SupervisorOverview.kt and SupervisorDetails.kt | ChildViewModel | C | UI integrated, functionality partially connected | Supervisor / Reports | Monthly PDF generation, preview, PDF and CSV sharing | Historical report library | See pending register for supervisor_reports |
| settings | src/components/screens/RoleScreens.tsx | StudioSettings.kt + StudioDesign.kt + ReminderToggle.kt | ChildViewModel + PIN gate | C | UI integrated, functionality partially connected | Role settings | Language, persisted text size, PIN, help, sign out and AWW reminders | Display names and non-worker reminders | Verify both languages on device |

## Fidelity review

- The approved runtime uses React, Tailwind and SVG. The Kotlin examples in src/data/composeCode.ts supply the Material palette and component guidance. The native screens use the existing Android UI package. No web runtime or simulated data provider is included.
- The Android theme carries the 13 handoff colors. Shared layouts use 20 dp page padding, rounded surfaces, 180 ms entry, 220 ms sheet content and 1.3 s shimmer. CSS units map to dp and sp. Large text multiplies system scaling by 1.18 instead of reproducing each CSS selector.
- The brand artwork was converted from SVG paths into Android vector resources. Native line icons substitute for Lucide imports. The exported web fonts are referenced remotely, so platform fallback can change line wrapping and Hindi metrics. The splash has a guarded continue action.
- Login retains configured providers, masked codes and actual error states. It omits prototype credentials, role grants, and simulated status controls. Confirmation uses the authorized scope after PIN unlock.
- Registration combines review and consent. Editing details clears the acknowledgement. Contact uses the existing guardian contact field. The directory and profile display eight characters of the server or local identifier. Profile MUAC remains in millimetres to match storage. Measurement review uses a native dialog. MUAC entry is in mm. Unsure cannot be saved as a negative observation. The growth screen uses separate weight-for-length and weight-for-height references. Visit navigation uses date order and plotting uses the reference axis. AWW risk explanations link to the existing child referral tab without submitting a referral. Existing care forms retain their validated fields and date controls. Recent activity shows the latest local measurement for each of the two most recently measured children with recorded consent. Coverage counts distinct consented children measured this month through today (UTC) divided by all non-deleted registered children in the centre cache, including pending local registrations. This is a device estimate.
- Growth uses the existing checked WHO chart data. Caregiver views use the linked summary payload. Supervisor views retain monthly filters, live report creation and the system share flow. Risk details and nutrition use Material sheets. Native scrolling, system back, IME insets and minimum touch targets can differ from the browser frame.
- Original screen modules remain under pending-integration/src/components/screens. Compare to the full project in google-ai-studio for assets and relative imports. Neither reference tree belongs in an APK.

## Screenshot comparison

See [the 75-image comparison log](SCREENSHOT_COMPARISON.md). The current pass uses the supplied 2× frames and source together. StudioRows.kt contains shared back controls, registration steps, row layouts, metrics and segmented controls. On 29 December 2026 the developer reported successful dev debug builds, lint and unit tests. After the access, PIN and dashboard changes all 89 device tests passed in 75.146 seconds. The developer subsequently confirmed Phase 4 regression and manual directory, registration and profile checks passed. The developer confirmed Phase 5 measurement, growth and risk tests passed. Phase 6 adds a scoped child picker, bilingual recipe search, filters, cards and detail tabs in NutritionDiscovery.kt. The developer reported that all Phase 6 tests passed after the ingredient matcher fix. The green tick indicates ten digits entered for India only. Firebase verifies ownership. On expiry the replacement code action respects the existing resend countdown. No simulated failure controls or sample codes are shown. Visual comparison on device remains pending.

## Verification

1. Build the dev APK and its test APK. Run lint, unit tests, then all device tests including AppNavigationTest, StudioNavigationTest and CareScreenTest.
2. Compare English and Hindi at 320, 360, 393 and 412 dp, both text sizes, with TalkBack and the keyboard. Inspect navigation labels, shadows, type, illustration crops, chart animation, dialogs and bottom insets. Keep secure-window protection active.
3. Use synthetic accounts. Check Google cancel, invalid and expired OTP, pending review, lock recovery, offline restart, reminder routing, centre switching, consent removal and sign-out. Verify no other user's data appears.
4. Register, measure, edit before confirming, synchronize and reopen. Check care transitions, food filtering and feedback, caregiver read-only access, supervisor filters and PDF share. Record device, locale, build, expected result and actual result.

See [Pending feature integration](PENDING_FEATURE_INTEGRATION.md).

## Phase 7 — care workflows

The Tasks screen groups all visible tasks by due date or completion and opens the selected record in a detail sheet. Only an AWW can write. The same completion action handles centre and child views. The existing reminder toggle and account-checked notification destination remain in use.

CareWorkflow.kt combines centre-scoped records with locally cached measurements for one consented child. Tasks use their due or completion date, home visits use the visit date, interventions use the event date and referrals use the available update timestamp. Undated records sort last. Centre access, consent and sync checks remain in place. The form uses the existing child picker before entry. Follow-up type, separate task notes, referral date and referral notes need a writable contract. The backend tracks created, referred, attended and closed.

The developer reported Phase 7 tests passed after the worker role declaration fix. Independent screenshot comparison remains pending.

## Phase 8 — Offline synchronization

The AWW home banner opens the bilingual sync dashboard. The dashboard reads connectivity, centre-scoped Room queue metadata and worker status. A successful status requires an idle cycle with a recorded sync time and no outstanding records, failures or assessment refresh. Later edits behind a conflict remain queued. Only children with recorded consent in the current centre supply names and measurement dates.

Retry uses the existing sync action. The app has no simulated network states, fabricated upload history or automatic conflict overrides. Five dashboard tests and one queue test were added, and the care conflict regression now checks both queue entries. The developer reported all Phase 8 tests passed. Independent device screenshot comparison remains pending.

## Phase 9 — Supervisor interface

The Overview, Centres and Reports destinations retain supervisor authorization and the existing analytics cache. One, three and five month views use the selected month as the end of the range. Cards describe the selected month on the current page. Coverage divides summed measured counts by summed eligible totals. Empty denominators display insufficient data. Chart and table use the same rows. A different centre set or a missing month leaves a gap.

The centre sheet includes prevalence, severe counts, care outcomes, paired growth changes and data-quality flags. Its report action selects that centre. Reports use authenticated monthly PDF jobs and centre-specific CSV export. The share sheet grants temporary read access. No new backend or database migration is required.

Eight instrumentation tests were added for coverage, sorting, chart switching, centre selection, comparable months, export isolation and access denial. The developer reported all Phase 9 checks passed, including PDF preview, PDF sharing and CSV sharing after starting the local worker. Six PDF jobs had remained queued. CSV returned 200 independently of the worker. Independent screenshot comparison remains pending.

### Local report verification

The Firebase and growth Compose configuration runs the web server only. Check for an active worker in the local web container before starting one in a separate PowerShell terminal.

```powershell
$web = "balmitr-firebase-13b589a6-web-1"
$worker = docker top $web | Select-String 'manage.py process_reports'
if ($worker) { $worker } else { docker exec $web python manage.py process_reports }
```

Keep the terminal open during PDF testing. A manual worker stops when the container stops. Check again after recreating the container. The app polls each new PDF job for up to 30 attempts. CSV uses a separate synchronous endpoint. With a synthetic centre, preview a new PDF, open the share sheet for each format and verify the attachment locally. No external recipient is needed.

## Phase 10 — Caregiver interface

The read-only family view uses the existing caregiver summary and session- and language-bound cache. Select a linked child on Home, Growth or Guidance. The home card shows the latest recorded weight, a compact visit plot, the next confirmed date and up to three reviewed guidance cards. Support explains how to contact the worker and keep the access code private. A new link can be redeemed from an empty home or from Settings. Offline code submission is disabled.

The Growth chart shows weight by visit in date order. Tapping a point, using the arrows and switching to the table all inspect the same readings. Guidance search and details use only the linked response. The selected card closes when the child changes. There are no staff-only requests, generated risk categories, fabricated portions or inferred visit times.

The developer reported all Phase 10 tests passed after correcting the previous-visit selector to use the icon accessibility description.

## Phase 11 — Settings and accessibility

Workers, supervisors and caregivers share a role-aware settings panel. The current-user API has no display name. Settings shows the verified role with the selected centre or caregiver read-only label. The full-width language selector uses the existing app locale. Large text applies the existing 1.18 multiplier to the system font scale and stores the choice in the interface preferences.

The reminder switch uses existing AWW permissions and registration. Other roles see the unavailable reason. Sync opens for centre accounts and returns to Settings. Screen lock uses the existing PIN change flow. About shows the installed version and opens Help inside the same sheet. Sign-in retains the secure Help dialog. The caregiver link form is available on Home and Settings. Sign-out still requires confirmation.

The directory shows five placeholder rows during an empty load and announces loading once. Failed manual refresh preserves cached rows, with a retry action. Empty results offer filter reset when applicable and registration for permitted roles. Search clears keyboard focus on IME search.

Eight additional instrumentation tests included. The user reported passing tests and requested a visual correction to About and Help.

## Phase 12 — Visual comparison

Reviewed the source components and the 75 references in [the comparison log](SCREENSHOT_COMPARISON.md). Changes are limited to About and Help. The Settings sheet follows the prototype header, close control, 26 dp corners, 86% height cap and welcome illustration. Help uses the existing Studio cards with role icons and a persistent Back action. The Settings test now checks entry, scrolling, return and dismissal. The developer reported that all Phase 12 tests passed. Independent screenshot comparison remains pending.

## Phase 13 — Final integration and regression

The developer reported passing Phase 12 tests. Phase 13 adds four StudioNavigationTest cases. Each checks the visible tab count, selected state, exact route order and return to the first tab for one role. These exercise the navigation component. Run the actual journeys below to check the destination screens, permissions and server responses.

| Journey | Device verification with synthetic records |
|---|---|
| Session | Sign in, unlock, change language and sign out. Change account and verify the previous account's records are absent. |
| AWW and admin | Open Children, Tasks and Nutrition. Verify the selected centre and that a child without consent cannot receive a new assessment or personalized meal. |
| Measurements | Check history, chart, risk and guidance for a consented child. Verify the unavailable state when reviewed content is missing. |
| Offline | Sync, disconnect the backend tunnel and network, reopen with PIN and save one permitted change. Restore both and verify one server record and an empty queue after retry. |
| Reminder | Open a test reminder with its AWW account. Verify the centre chooser when applicable. A different user must never open the original account's tasks. |
| Supervisor | Check month and centre filters, drill-down, PDF preview and PDF and CSV share sheets. Use the local report worker described above. |
| Caregiver | Check linked children, growth and guidance online and cached. Verify no worker editing controls appear. |
| Settings | Check English and Hindi, large text, About, Help, Back and Close. |

Source checks covered the Retrofit routes for authentication, sync, care, risk, recommendations, caregiver access, analytics and reports. PDF download and CSV sharing use the existing report provider. The developer reported all Phase 13 tests passed. The final attachment contains Git checks only. The 136 instrumented tests counted in source include 15 StudioNavigationTest cases. No independent test run or paired screenshot comparison is recorded here.

Keep original screenshots, the prototype source, local handoff, debug demo and unrelated project notes outside the UI commit. The reference links in these documents require the local reference directory.
