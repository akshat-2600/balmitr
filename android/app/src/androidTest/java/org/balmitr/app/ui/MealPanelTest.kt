package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.MealPick
import org.balmitr.app.data.MealRecipe
import org.balmitr.app.data.MealReply
import org.balmitr.app.data.MealRequest
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MealPanelTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val options = MealReply.Options("a".repeat(64), listOf("test-tag"), "Synthetic", "test", "2026-01-01")
    private fun button(id: Int) = compose.onNodeWithText(context.getString(id))

    @Test fun confirmingThenChangingExclusionsRequiresConfirmationAgain() {
        var sent: MealRequest.Generate? = null
        compose.setContent {
            BalMitrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MealPreferences(options) { sent = it }
                }
            }
        }
        button(R.string.food_view).assertIsNotEnabled()
        button(R.string.food_vegetarian).performScrollTo().performClick()
        button(R.string.meal_none).performScrollTo().performClick()
        compose.onNodeWithText("test-tag").performScrollTo().performClick()
        button(R.string.food_view).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.meal_confirm, "test-tag")).performScrollTo().performClick()
        button(R.string.food_view).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(setOf("test-tag"), sent?.exclusions) }
    }

    @Test fun recipeAndRatingUseReturnedContent() {
        val result = MealReply.Result(options, listOf(MealPick("fruit", "Example", "", emptyList())),
            listOf(MealRecipe("Fixture", "Synthetic steps", listOf("Example"))), emptyList(), "receipt")
        var rating: Boolean? = null
        compose.setContent {
            BalMitrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    MealResults(result, {}) { rating = it; MealReply.Rated }
                }
            }
        }
        compose.onNodeWithText("Synthetic steps").performScrollTo().assertExists()
        button(R.string.meal_no).performScrollTo().performClick()
        button(R.string.meal_thanks).assertExists()
        compose.runOnIdle { assertEquals(false, rating) }
    }
}
