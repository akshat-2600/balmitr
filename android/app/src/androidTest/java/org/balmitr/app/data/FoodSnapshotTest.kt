package org.balmitr.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FoodSnapshotTest {
    private fun food() = JSONObject().put("food_id", "synthetic").put("name_en", "Synthetic").put("name_hi", "")
        .put("group", "fruit").put("diet", "veg").put("min_age_months", 6).put("seasons", JSONArray().put("all"))
        .put("regions", JSONArray()).put("price_band", "low").put("tags", JSONArray()).put("allergens", JSONArray())
        .put("form_note", "").put("reviewed", true).put("nutrients", JSONArray().put(JSONObject()
            .put("nutrient", "protein_g_100g").put("amount_per_100g", "1.20").put("unit", "g").put("source", "Synthetic")))
    private fun payload(rows: JSONArray) = JSONObject().put("version", "a".repeat(64)).put("results", rows).toString()

    @Test fun parsesReviewedAndEmptySnapshots() {
        val snapshot = parseFoodSnapshot(payload(JSONArray().put(food())))
        assertEquals("synthetic", snapshot.foods.single().foodId)
        assertEquals("1.20", snapshot.nutrients.single().amountPer100g)
        assertTrue(parseFoodSnapshot(payload(JSONArray())).foods.isEmpty())
    }

    @Test fun rejectsUnreviewedAndDuplicateItems() {
        for (rows in listOf(JSONArray().put(food().put("reviewed", false)), JSONArray().put(food()).put(food()))) {
            try {
                parseFoodSnapshot(payload(rows))
                throw AssertionError("Invalid data was accepted")
            } catch (_: IllegalArgumentException) { }
        }
    }
}
