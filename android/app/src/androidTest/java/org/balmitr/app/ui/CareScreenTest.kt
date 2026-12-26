package org.balmitr.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.CareKind
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CareScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun referralNeedsConfirmation() {
        var next = ""
        val label = context.getString(R.string.care_advance, context.getString(R.string.care_referred))
        compose.setContent { BalMitrTheme { ReferralAction("created") { next = it } } }
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(context.getString(R.string.design_cancel)).performClick()
        compose.runOnIdle { assertEquals("", next) }
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(context.getString(R.string.care_confirm)).performClick()
        compose.runOnIdle { assertEquals("referred", next) }
    }

    @Test fun closedReferralHasNoTransition() {
        compose.setContent { BalMitrTheme { ReferralAction("closed") { error("Closed") } } }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test fun homeVisitRequiresObservationsAndCounselling() {
        var result = emptyMap<String, String>()
        compose.setContent {
            BalMitrTheme {
                CareForm(CareKind.VISIT, null, "2025-01-01", "2026-12-27", false, 0, {}) { result = it }
            }
        }
        val save = compose.onNodeWithText(context.getString(R.string.care_save))
        save.performClick()
        compose.onNodeWithText(context.getString(R.string.care_invalid)).assertExists()
        compose.runOnIdle { assertEquals(emptyMap<String, String>(), result) }
        for ((label, value) in listOf(R.string.care_observations to "Observed", R.string.care_counselling to "Discussed")) {
            compose.onNode(hasSetTextAction() and hasText(context.getString(label))).performScrollTo().performTextInput(value)
        }
        save.performClick()
        compose.runOnIdle {
            assertEquals("2026-12-27", result["visited_on"])
            assertEquals("Observed", result["observations"])
            assertEquals("Discussed", result["counselling"])
        }
    }
}
