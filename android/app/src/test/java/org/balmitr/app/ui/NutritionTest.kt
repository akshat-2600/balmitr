package org.balmitr.app.ui

import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.FoodItemEntity
import org.junit.Assert.*
import org.junit.Test

class NutritionTest {
    private val child = ChildEntity("local", "remote", "centre", "Example", "2023-10-01",
        "female", "SYNCED", 1, null, null, "recorded")
    private val grain = FoodItemEntity("a", "v", "Rice", "चावल", "cereal_millet", "veg",
        6, "[]", "[]", "low", "[]", "[]", "", true)
    private val pulse = grain.copy(foodId = "b", nameEn = "Dal", nameHi = "दाल", groupName = "pulse_legume")
    private val foods = listOf(grain, pulse, grain.copy(foodId = "c", reviewed = false))

    @Test fun filtersReviewedFoodsAndCombinesSearchWithCategory() {
        assertEquals(listOf(grain, pulse), matchingFoods(foods, "", ""))
        assertEquals(listOf(grain), matchingFoods(foods, " RIC ", "cereal_millet"))
        assertEquals(listOf(pulse), matchingFoods(foods, "दाल", ""))
        assertTrue(matchingFoods(foods, "rice", "pulse_legume").isEmpty())
        assertTrue(matchingFoods(emptyList(), "", "").isEmpty())
    }

    @Test fun onlySyncedIdentifiersWithConsentAndCorrectCentreQualify() {
        assertTrue(canRequestMeal(child, "centre"))
        assertFalse(canRequestMeal(child, "other"))
        assertFalse(canRequestMeal(child.copy(serverId = null), "centre"))
        assertFalse(canRequestMeal(child.copy(consentStatus = "withdrawn"), "centre"))
        assertFalse(canRequestMeal(child.copy(deletedAt = "2026-01-01"), "centre"))
    }

    @Test fun neverTreatsUnknownPayloadAsMeal() {
        assertEquals(Guidance.UNAVAILABLE, guidanceFor(503))
        assertEquals(Guidance.UNAVAILABLE, guidanceFor(200))
        listOf(401, 403, 404).forEach { assertEquals(Guidance.DENIED, guidanceFor(it)) }
        assertEquals(Guidance.FAILED, guidanceFor(500))
    }
}
