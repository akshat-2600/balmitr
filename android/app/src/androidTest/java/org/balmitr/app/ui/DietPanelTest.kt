package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DietPanelTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val child = ChildEntity("local", "remote", "centre", "Example", "2023-10-01",
        "female", "SYNCED", 1, null, null, "recorded")

    @Test fun consentRequiredForSuggestionsButCatalogueRemainsAccessible() {
        var destination = ""
        compose.setContent {
            BalMitrTheme {
                Column {
                    DietPanel(child.copy(consentStatus = "withdrawn"), "centre",
                        { destination = "meal" }, { destination = "foods" })
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.food_view)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.food_explore)).performClick()
        compose.runOnIdle { assertEquals("foods", destination) }
    }

    @Test fun eligibleChildCanOpenSuggestions() {
        var requests = 0
        compose.setContent {
            BalMitrTheme { Column { DietPanel(child, "centre", { requests++ }, {}) } }
        }
        compose.onNodeWithText(context.getString(R.string.food_view)).performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun pickerExcludesOtherCentresPendingAndWithdrawnChildren() {
        val rows = listOf(child, child.copy(centreServerId = "other"),
            child.copy(serverId = null), child.copy(consentStatus = "withdrawn"))
        assertEquals(listOf(child), rows.filter { canRequestMeal(it, "centre") })
    }
}
