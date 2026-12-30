package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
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
        button(R.string.studio_prep).performScrollTo().performClick()
        compose.onNodeWithText("Synthetic steps").performScrollTo().assertExists()
        button(R.string.studio_close_details).performScrollTo().performClick()
        compose.waitForIdle()
        button(R.string.meal_no).performScrollTo().performClick()
        button(R.string.meal_thanks).assertExists()
        compose.runOnIdle { assertEquals(false, rating) }
    }

    @Test fun bilingualIngredientsAndCategoryAreCombined() {
        val recipe = MealRecipe("Khichdi", "Cook", listOf("Rice"), "खिचड़ी", "पकाएँ", listOf("चावल"))
        val unknown = MealRecipe("Other", "Mix", listOf("Rice"))
        val rows = listOf(recipe, unknown)
        assertEquals(listOf(recipe), matchingRecipes(rows, " चावल ", "porridge"))
        assertEquals(listOf(recipe), matchingRecipes(rows, "खिच", ""))
        assertEquals(rows, matchingRecipes(rows, "RICE", ""))
        assertEquals(emptyList<MealRecipe>(), matchingRecipes(rows, "rice", "snack"))
    }

    private fun showDiscovery() {
        val result = MealReply.Result(options, listOf(MealPick("fruit", "Example", "", listOf("Test reason"))),
            listOf(MealRecipe("Khichdi", "First instruction", listOf("Ingredient A")),
                MealRecipe("Seasonal Fruit Bowl", "Second instruction", listOf("Ingredient B"))),
            emptyList(), "receipt")
        compose.setContent {
            BalMitrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { RecipeDiscovery(result) }
            }
        }
    }

    @Test fun searchResetRestoresFeaturedMeal() {
        showDiscovery()
        val featured = context.getString(R.string.studio_featured_meal).uppercase()
        compose.onNodeWithText(featured).assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("unmatched")
        button(R.string.food_no_matches).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(featured).assertDoesNotExist()
        button(R.string.food_reset).performScrollTo().performClick()
        compose.onNodeWithText(featured).assertExists()
    }

    @Test fun whyAndPreparationStayOnSelectedRecipe() {
        showDiscovery()
        button(R.string.studio_why_this).performScrollTo().performClick()
        compose.onNodeWithText("Test reason").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.studio_prep)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performScrollTo().performClick()
        // The card merges its title, ingredient preview and chevron into a single node.
        compose.onNode(hasTextExactly("Ingredient B")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Second instruction").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("First instruction").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.studio_close_details)).performClick()
        compose.onNodeWithText("Second instruction").assertDoesNotExist()
    }
}
