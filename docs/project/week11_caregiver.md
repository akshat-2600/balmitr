# Week 11 · Hindi, English and caregiver access

Base commit 207884c. The developer reported successful ML, Django and Android
build checks. On 27 December 2026 the physical phone passed OfflineLmsTest
(48 vectors), FamilyCacheTest, TokenStoreTest and four FamilyScreenTest cases.
All three synthetic Hindi PNGs were generated. Visual review remains pending.

The developer subsequently reported passing Week 11 deployment, migrations,
draft seeding, caregiver sign-in, linking, read-only access and revocation.
Language persistence, offline access and provisional scores also passed.
The original dashboard only showed a warning after a cached response.
After adding a pinned connectivity banner, the developer reported that the
rebuild, lint, unit tests, all five FamilyScreenTest cases and the manual
disconnect and reconnect check passed.

Visual inspection of all three PNGs, named domain and Hindi translation
reviews, and verification of approved guidance and household portions remain
open. The functional test results do not establish content approval.

## Responsibilities

1. Compose language switch, family overview, weight by visit, readable readings,
   guidance, next visit, invitation controls and synthetic Hindi layout captures.
2. Existing authenticated session and PIN flow, language preference, encrypted
   offline snapshot and provisional LMS calculations. The calculator uses the
   Week 10 integer tables and the same tail convention as the Python package.
3. Django guardian access and locale handling. The existing Firebase approval
   command already accepts caregiver. No centre assignment should be granted.
4. Guidance, household measures and recipe fields, Django admin and repeatable
   draft import. Existing bilingual food names remain authoritative.
5. Topic selection and recommender 0.2. Unknown and high risk select only the
   support topic. This mapping is editorial and still requires domain review.

## Development verification

Use synthetic accounts and records only. Run the growth-image Django system
check, migration drift check, tests.test_week11_family and tests.test_week7_meals.
Run the ML suite and the Android devDebug lint, unit and instrumentation builds.
After checking the development migration plan, apply children.0010 and
foods.0002. Run manage.py seed_guidance twice. Expect eight draft records and,
if rice, moong_dal and masoor_dal exist, two draft recipe records on a fresh
catalogue. No seed changes existing approvals. The growth package is required.

1. Sign in with a new synthetic Firebase identity. Review its request ID and
   approve it with manage.py approve_firebase_user REQUEST_UUID --role caregiver.
   Sign in again and open the workspace. Verify that it has no staff controls.
2. On the assigned AWW device open a consented, synced synthetic child's overview.
   Confirm the guardian in person before entering the numeric caregiver account ID.
   POST /api/v1/children/{uuid}/caregiver-link/ accepts recipient. The child must
   have exactly one guardian. Issuing again replaces existing access immediately.
   The code expires in ten minutes. Share privately. Do not log or screenshot it.
3. Enter the code on the caregiver device. POST /api/v1/caregiver/redeem/ accepts
   code. Check another account and replay both fail. The JWT still comes from
   normal sign-in. A code neither creates an account nor grants a staff role.
4. GET /api/v1/caregiver/children/ and /api/v1/caregiver/guidance/ derive scope
   from active links, consent and deletion flags. Compare English and Hindi with
   Accept-Language. Check the last twelve visits, omission of oedema weights,
   earliest open non-provisional follow-up and absence of staff notes.
5. Disconnect the USB tunnel and refresh. After PIN unlock the last successful
   response may be read for the same backend, access token and language until
   token expiry or 15 minutes from caching, whichever comes first. Reconnect and
   revoke with DELETE on the issuance route. Refresh to verify removal. Offline
   clients cannot learn of revocation immediately. Cached records are encrypted
   separately from credentials. A new login or logout clears the cache.
6. Save a synthetic measurement offline as AWW. Verify provisional scores appear
   only on pending rows and disappear on sync. Out-of-table inputs and oedema
   withhold local results. Compare all 48 packaged vectors using OfflineLmsTest.
7. Run FamilyScreenTest on API 26+ and inspect the synthetic captures in the
   debug app's internal files directory. Use Android Studio Device Explorer to
   save family-hi-320.png, family-hi-360.png and family-hi-412.png. Inspect
   conjuncts, matras, chart labels, clipping, font scaling and TalkBack order.
   These are simulated widths, not a claim of three physical devices.
   Keep FLAG_SECURE on the real activity. Check sign-in, PIN, staff workflows,
   offline errors, navigation and language persistence on restart separately.

## Review and release gates

Draft topics use [WHO infant and young child feeding](https://www.who.int/news-room/fact-sheets/detail/infant-and-young-child-feeding)
and [ICMR-NIN Dietary Guidelines for Indians, p. 45](https://www.nin.res.in/dietaryguidelines/pdfjs/locale/DGI07052024P.pdf#page=45).
The sources inform the drafts and do not endorse the software, recipes, risk
mapping or translations. No IFCT nutrient values were imported. Record actual
content review and Hindi-language review in the admin before publication.
Household measures require reviewed source-backed labels for the exact age band.
Missing or overlapping measures are omitted. Existing external content such as
free-text notes, units and reasons may still be in its original language.

Code handling follows the [OWASP single-use token guidance](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).
Codes are random, stored as keyed digests, bound to the recipient and consumed
under database locks. Audit events omit the code. Before deployment test
concurrent redemption on MySQL, configure a shared throttle cache and HTTPS,
and review caregiver verification, local retention and revocation policies.
No independent clinical or translation approval has been recorded.
