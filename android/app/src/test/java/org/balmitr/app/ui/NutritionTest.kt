package org.balmitr.app.ui

import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.FoodItemEntity
import org.junit.Assert.*
import org.junit.Test
import org.balmitr.app.data.MealReply
import org.balmitr.app.data.MealRequest
import org.balmitr.app.data.parseMealReply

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
        fun reply(code: Int) = parseMealReply(code, null, MealRequest.Options)
        assertEquals(MealReply.Unavailable, reply(503))
        assertEquals(MealReply.Failed, reply(200))
        assertEquals(MealReply.Expired, reply(401))
        listOf(403, 404).forEach { assertEquals(MealReply.Denied, reply(it)) }
        assertEquals(MealReply.Failed, reply(500))
        assertEquals(MealReply.Changed, reply(409))
        assertEquals(MealReply.Failed, reply(204))
        assertEquals(MealReply.Rated, parseMealReply(204, null, MealRequest.Rate("test", true)))
    }
}
