# Week 7 · Student 1 · Nutrition

The signed-in Home and child Diet tab use the existing ChildViewModel, FoodRepository and account database. Search is local to the reviewed snapshot. The saved time is the device fetch time. Refresh rechecks centre access. Offline access depends on an already authorised scope. A cold launch still requires authorisation.

| Design | Implementation and device checks |
| --- | --- |
| BM-022 / 040 | Open a child and scroll the tabs to Diet. Confirm the selected child and centre. Pending registrations and missing consent must disable suggestions. |
| BM-033 / 034 | Open Food catalogue from Home and Diet. Check the empty state for the unreviewed starter set. Refresh, disconnect the backend and retry. Check that the saved time remains visible on a network failure. Use an isolated populated test snapshot for English and Hindi search, group filters and clearing no results. |
| BM-035 | Open a reviewed item. Check diet, listed allergens, supplied preparation note, per-100-g units and sources. Missing allergen information must never imply safety. Return to the filtered list. |
| BM-036 / 037 / 038 | For a synced synthetic child with consent, request suggestions. Check the scoped GET, HTTP 503 pending state, meal details, explanation sheet, back navigation, disconnected retry and denied access. No response is saved. |
| BM-039 | When the service returns options, choose diet and explicitly confirm exclusions. Check returned ingredients, steps, source, feedback and retry. No recipe is displayed without a matched reviewed record. See [integration contract](../project/11_week7_recommendation_progress.md). |

Check rotation, TalkBack, larger type and widths 320, 360, 393 and 412 dp. Confirm account and centre changes do not show the prior catalogue. Compare with week-07 captures. The profile retains the existing shell. Categories come from reviewed data. Explanation copy reflects unavailable guidance.

Verification pending for this change. Run the Android build, lint, unit tests including NutritionTest and device checks above. Earlier cache test results cover the data layer only.
