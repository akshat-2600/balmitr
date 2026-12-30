# Screenshot comparison log

Use the supplied 2× images to check component order, spacing, typography and state. Compare app content inside the phone frame. The system owns status and navigation bars. Scroll long screens instead of scaling them to a single viewport. Use only authorized synthetic accounts. Keep FLAG_SECURE active.

Source inspection covers the mobile reference images. The developer reported passing the final regression checks. Independent frame-by-frame device comparison remains pending. No reference PNG is used as an application background.

## Phase 12 visual review

Reviewed 71 mobile references and four desktop design references. The rows below track comparison with a running Android build separately. The user approved the existing screens except About and Help. The developer reported all Phase 12 tests passed after the About and Help update. Individual device rows still require paired visual evidence.

| Reference group | Frames | Source comparison and remaining device check |
|---|---:|---|
| Auth | 14 | Check PIN and OTP spacing with the keyboard open. Test state controls stay in the prototype. |
| AWW | 9 | Check the home sections and registration steps. Consent shares the review step. |
| Clinical | 10 | Compare the chart, table and recipe tabs using available measurements and returned recipes. |
| Care | 8 | Check the native child picker, task sheet and four referral stages. |
| Sync | 8 | Check the queue, connectivity pill and retry with a real connection change. |
| Caregiver | 6 | Compare linked child, weight and guidance with the authorized feed. |
| Supervisor | 7 | Check the coverage ring and monthly bars against coverage data. PDF generation requires a running report worker. |
| Settings and accessibility | 9 | Check language, large text and role availability. About has no standalone frame. Use SettingsScreen in RoleScreens.tsx and BalMitrBottomSheet in Primitives.tsx. |
| Workbench | 4 | Desktop reference only. |

For About, check the welcome artwork, installed version, notice and close target. Open Help, scroll to privacy, use Back, then close. Repeat from sign-in for the standalone Help dialog. Check both languages at standard and large text on narrow and wide screens. Confirm TalkBack reads each heading and the close label. Record device width, language, text size and observed differences before changing any result below.

## 01_auth

BalMitrApp, FirebaseSignInScreen, StudioAccess, DevicePinGate

Header, logo, illustration, six cells, actions, error and locked states. No demo credentials or simulated grants.

| Reference | Pixels | Device result |
|---|---|---|
| [Splash Screen](google-ai-studio/balmitr_screenshots/01_auth/01_splash.png) | 808 × 1626 | Pending |
| [Welcome & Sign-In](google-ai-studio/balmitr_screenshots/01_auth/02_welcome.png) | 808 × 1680 | Pending |
| [Google Sign-In Loading](google-ai-studio/balmitr_screenshots/01_auth/03_google_loading.png) | 808 × 1626 | Pending |
| [Google Sign-In Cancelled](google-ai-studio/balmitr_screenshots/01_auth/04_google_cancelled.png) | 808 × 1626 | Pending |
| [Phone Number Entry (+91)](google-ai-studio/balmitr_screenshots/01_auth/05_phone_entry.png) | 808 × 1626 | Pending |
| [OTP Verification](google-ai-studio/balmitr_screenshots/01_auth/06_otp_entry.png) | 808 × 1626 | Pending |
| [Invalid OTP Error](google-ai-studio/balmitr_screenshots/01_auth/07_otp_invalid.png) | 808 × 1626 | Pending |
| [Expired OTP Error](google-ai-studio/balmitr_screenshots/01_auth/08_otp_expired.png) | 808 × 1626 | Pending |
| [Auth Network Failure](google-ai-studio/balmitr_screenshots/01_auth/09_auth_error.png) | 808 × 1626 | Pending |
| [Account Linking](google-ai-studio/balmitr_screenshots/01_auth/10_account_link.png) | 808 × 1626 | Pending |
| [Pending Approval](google-ai-studio/balmitr_screenshots/01_auth/11_pending_approval.png) | 808 × 1626 | Pending |
| [Role Confirmation](google-ai-studio/balmitr_screenshots/01_auth/12_role_confirm.png) | 808 × 1626 | Pending |
| [Session Expired](google-ai-studio/balmitr_screenshots/01_auth/13_session_expired.png) | 808 × 1626 | Pending |
| [App Screen Lock](google-ai-studio/balmitr_screenshots/01_auth/14_screen_lock.png) | 808 × 1626 | Pending |

## 02_aww_core

StudioWorkspace, ChildScreen, StudioRows, MeasurementScreen

Check hero, section order, row spacing, three stages, measurement tiles and child tabs.

| Reference | Pixels | Device result |
|---|---|---|
| [AWW Home Dashboard](google-ai-studio/balmitr_screenshots/02_aww_core/01_aww_home.png) | 808 × 2766 | Pending |
| [Children Directory & Search](google-ai-studio/balmitr_screenshots/02_aww_core/02_children_list.png) | 808 × 2162 | Pending |
| [Child Registration — Step 1 (Child Details)](google-ai-studio/balmitr_screenshots/02_aww_core/03_register_child_step1.png) | 808 × 1626 | Pending |
| [Child Registration — Step 2 (Guardian & Contact)](google-ai-studio/balmitr_screenshots/02_aww_core/04_register_child_step2.png) | 808 × 1626 | Pending |
| [Child Registration — Step 3 (Review & Confirm)](google-ai-studio/balmitr_screenshots/02_aww_core/05_register_child_step3_review.png) | 808 × 1626 | Pending |
| [Child Profile — Growth Tab](google-ai-studio/balmitr_screenshots/02_aww_core/06_child_profile_growth.png) | 808 × 2218 | Pending |
| [Child Profile — Follow-up Tab](google-ai-studio/balmitr_screenshots/02_aww_core/07_child_profile_followup.png) | 808 × 1626 | Pending |
| [Child Profile — Visits Tab](google-ai-studio/balmitr_screenshots/02_aww_core/08_child_profile_visits.png) | 808 × 1626 | Pending |
| [Child Profile — Diet Tab](google-ai-studio/balmitr_screenshots/02_aww_core/09_child_profile_diet.png) | 808 × 1880 | Pending |

## 03_clinical

MeasurementScreen, GrowthPanel, RiskScreen, NutritionScreen, NutritionDiscovery

Phase 6 uses frames 08–10. Check the Nutrition catalogue first, then select an eligible child and confirm diet and exclusions. Only returned recipes can appear. The first recipe is featured only with no active filter. Compare ingredient quantities and numbered steps. Food portions remain on individual picks. The app uses the measurement date and source in place of unavailable recipe metadata.

Check chart scales, table, risk tiles and the two recipe sheet tabs. Compare only returned measurements and approved recipes.

| Reference | Pixels | Device result |
|---|---|---|
| [Measurement Entry Form](google-ai-studio/balmitr_screenshots/03_clinical/01_measurement_entry.png) | 808 × 1862 | Pending |
| [Growth Chart — Weight-for-Age (WFA)](google-ai-studio/balmitr_screenshots/03_clinical/02_growth_wfa_chart.png) | 808 × 1706 | Pending |
| [Growth Chart — Height-for-Age (HFA)](google-ai-studio/balmitr_screenshots/03_clinical/03_growth_hfa_chart.png) | 808 × 1750 | Pending |
| [Growth Chart — Weight-for-Height (WFH)](google-ai-studio/balmitr_screenshots/03_clinical/04_growth_wfh_chart.png) | 808 × 1796 | Pending |
| [Growth Measurements — Accessible Data Table](google-ai-studio/balmitr_screenshots/03_clinical/05_growth_data_table.png) | 808 × 1672 | Pending |
| [Nutrition Risk Dashboard](google-ai-studio/balmitr_screenshots/03_clinical/06_risk_dashboard.png) | 808 × 4476 | Pending |
| [Nutrition Risk — Explanation Bottom Sheet](google-ai-studio/balmitr_screenshots/03_clinical/07_risk_explain_sheet.png) | 808 × 1626 | Pending |
| [Nutrition & Food Discovery](google-ai-studio/balmitr_screenshots/03_clinical/08_nutrition_discovery.png) | 808 × 3574 | Pending |
| [Nutrition — Why Suggested Bottom Sheet](google-ai-studio/balmitr_screenshots/03_clinical/09_nutrition_detail_sheet_why.png) | 808 × 1626 | Pending |
| [Nutrition — Preparation Guidance Sheet](google-ai-studio/balmitr_screenshots/03_clinical/10_nutrition_detail_sheet_prep.png) | 808 × 1626 | Pending |

## 04_workflows

CareScreen

Check selection, due dates, task sheet, history, validation and discard. Check the combined five-source timeline against a single consented child. Referral tracking uses the four server stages. Verify the native child picker before entry and check that failed or provisional tasks cannot be completed.

| Reference | Pixels | Device result |
|---|---|---|
| [Follow-Up Task List](google-ai-studio/balmitr_screenshots/04_workflows/01_follow_up_tasks.png) | 808 × 2116 | Pending |
| [Follow-Up — Task Details Sheet](google-ai-studio/balmitr_screenshots/04_workflows/02_follow_up_task_detail_sheet.png) | 808 × 1626 | Pending |
| [Follow-Up — Schedule Form Sheet](google-ai-studio/balmitr_screenshots/04_workflows/03_follow_up_schedule_sheet.png) | 808 × 1626 | Pending |
| [Child Intervention Timeline](google-ai-studio/balmitr_screenshots/04_workflows/04_intervention_timeline.png) | 808 × 2518 | Pending |
| [Home Visit Form](google-ai-studio/balmitr_screenshots/04_workflows/05_home_visit_form.png) | 808 × 1716 | Pending |
| [Home Visit History](google-ai-studio/balmitr_screenshots/04_workflows/06_home_visit_history.png) | 808 × 1626 | Pending |
| [Health Referral Form](google-ai-studio/balmitr_screenshots/04_workflows/07_referral_form.png) | 808 × 1658 | Pending |
| [Referral Status Tracking](google-ai-studio/balmitr_screenshots/04_workflows/08_referral_tracking.png) | 808 × 1626 | Pending |

## 05_offline_sync

SyncDashboard, SyncPanel, ChildScreen

Compare the AWW banner, connection badge, last sync time, queue counts, retry button and record cards in both languages. Verify that a conflict leaves the resolution controls disabled without both versions. Use real connection and worker states. No simulation chips.

| Reference | Pixels | Device result |
|---|---|---|
| [Offline Sync — Online](google-ai-studio/balmitr_screenshots/05_offline_sync/01_sync_online.png) | 808 × 2008 | Pending |
| [Offline Sync — Offline (Cached Data)](google-ai-studio/balmitr_screenshots/05_offline_sync/02_sync_offline_cached.png) | 808 × 2052 | Pending |
| [Offline Sync — Offline (Pending Records)](google-ai-studio/balmitr_screenshots/05_offline_sync/03_sync_offline_pending.png) | 808 × 3384 | Pending |
| [Offline Sync — Sync In Progress](google-ai-studio/balmitr_screenshots/05_offline_sync/04_sync_in_progress.png) | 808 × 3190 | Pending |
| [Offline Sync — Sync Failed](google-ai-studio/balmitr_screenshots/05_offline_sync/05_sync_failed.png) | 808 × 3258 | Pending |
| [Offline Sync — Sync Conflict](google-ai-studio/balmitr_screenshots/05_offline_sync/06_sync_conflict.png) | 808 × 3300 | Pending |
| [Offline Sync — Sync Completed](google-ai-studio/balmitr_screenshots/05_offline_sync/07_sync_completed.png) | 808 × 2646 | Pending |
| [AWW Home — Offline Banner Preview](google-ai-studio/balmitr_screenshots/05_offline_sync/08_aww_home_with_offline_banner.png) | 808 × 2886 | Pending |

## 06_caregiver

FamilyScreen, FamilyCompanion, FamilyGrowth

Check the English and Hindi home screens, linked child selection, next date, help and guidance sheets, visit selection and table. Check an empty and a cached account. The authorized feed supplies weight and reviewed text, without height, named meals or worker notes.

| Reference | Pixels | Device result |
|---|---|---|
| [Caregiver Home (English, Read-Only)](google-ai-studio/balmitr_screenshots/06_caregiver/01_caregiver_home_en.png) | 808 × 3486 | Pending |
| [Caregiver — Meal Guidance Sheet](google-ai-studio/balmitr_screenshots/06_caregiver/02_caregiver_meal_sheet.png) | 808 × 1626 | Pending |
| [Caregiver — Help & Support Sheet](google-ai-studio/balmitr_screenshots/06_caregiver/03_caregiver_help_sheet.png) | 808 × 1626 | Pending |
| [Caregiver Home (Hindi, Read-Only)](google-ai-studio/balmitr_screenshots/06_caregiver/04_caregiver_home_hi.png) | 808 × 3426 | Pending |
| [Caregiver — Read-Only Growth Progress](google-ai-studio/balmitr_screenshots/06_caregiver/05_caregiver_growth.png) | 808 × 1852 | Pending |
| [Caregiver — Feeding Guidance](google-ai-studio/balmitr_screenshots/06_caregiver/06_caregiver_guidance.png) | 808 × 3574 | Pending |

## 07_supervisor

AnalyticsScreen, SupervisorOverview, SupervisorDetails, ReportPreview

Compare the coverage card, ring, chart and table, sorting, centre sheet, PDF preview, share controls and denied state in both languages. The ring and monthly bars show measurement coverage. The actual PDF is rendered. Sector chips, worker and remote queue details, category splits and historical reports require additional data.

| Reference | Pixels | Device result |
|---|---|---|
| [Supervisor — Coverage Overview](google-ai-studio/balmitr_screenshots/07_supervisor/01_supervisor_overview.png) | 808 × 3614 | Pending |
| [Supervisor — Overview Trend Table](google-ai-studio/balmitr_screenshots/07_supervisor/02_supervisor_overview_table.png) | 808 × 3568 | Pending |
| [Supervisor — Anganwadi Centres List](google-ai-studio/balmitr_screenshots/07_supervisor/03_supervisor_centres.png) | 808 × 1922 | Pending |
| [Supervisor — Centre Drill-Down Sheet](google-ai-studio/balmitr_screenshots/07_supervisor/04_supervisor_centre_drilldown.png) | 808 × 1626 | Pending |
| [Supervisor — Reports List](google-ai-studio/balmitr_screenshots/07_supervisor/05_supervisor_reports.png) | 808 × 1678 | Pending |
| [Supervisor — PDF Report Preview Sheet](google-ai-studio/balmitr_screenshots/07_supervisor/06_supervisor_report_pdf_preview.png) | 808 × 1626 | Pending |
| [Supervisor — Permission Denied State](google-ai-studio/balmitr_screenshots/07_supervisor/07_supervisor_permission_denied.png) | 808 × 1626 | Pending |

## 08_settings_and_accessibility

StudioSettings, StudioDesign, ChildScreen, FamilyScreen, ReminderToggle, StudioWorkspace

Compare role cards, language, persisted text size, switch state, sync return, PIN, About, Hindi and large-text home layouts. Check five skeleton rows, empty search reset and retry with cached entries. Actual profiles omit display names and non-worker reminder switches are disabled.

| Reference | Pixels | Device result |
|---|---|---|
| [Settings (Supervisor)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/01_settings_supervisor.png) | 808 × 1680 | Pending |
| [Settings (AWW · English)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/02_settings_aww_en.png) | 808 × 1626 | Pending |
| [Settings (AWW · Hindi)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/03_settings_aww_hi.png) | 808 × 1626 | Pending |
| [AWW Home (Hindi · Devanagari)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/04_aww_home_hindi.png) | 808 × 2750 | Pending |
| [AWW Home (Large Font Mode)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/05_aww_home_large_font.png) | 808 × 2926 | Pending |
| [Children — Loading Skeleton State](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/06_state_loading.png) | 808 × 1814 | Pending |
| [Children — Empty State](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/07_state_empty.png) | 808 × 1626 | Pending |
| [Children — Error Retry State](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/08_state_error.png) | 808 × 1626 | Pending |
| [Settings (Caregiver)](google-ai-studio/balmitr_screenshots/08_settings_and_accessibility/09_settings_caregiver.png) | 808 × 1626 | Pending |

## 09_workbench

Design workbench

Reference only. Exclude the desktop frame and authoring controls from Android.

| Reference | Pixels | Device result |
|---|---|---|
| [Interactive Prototype Workspace (Desktop)](google-ai-studio/balmitr_screenshots/09_workbench/01_prototype_workspace.png) | 2880 × 1978 | Design reference |
| [Design System Spec & Component Library](google-ai-studio/balmitr_screenshots/09_workbench/02_design_spec.png) | 2880 × 3450 | Design reference |
| [Brand Assets & Illustrations](google-ai-studio/balmitr_screenshots/09_workbench/03_brand_assets.png) | 2880 × 4858 | Design reference |
| [Android Jetpack Compose Handoff](google-ai-studio/balmitr_screenshots/09_workbench/04_compose_code.png) | 2880 × 2806 | Design reference |
