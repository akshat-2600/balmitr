package org.balmitr.app.data

import org.junit.Assert.*
import org.junit.Test

class MealReplyTest {
    private val version = "a".repeat(64)
    private val request = MealRequest.Generate(version, "veg", setOf("test-tag"))
    private val payload = """
        {"context":"$version","source":"Synthetic","rules_version":"test","measurement_date":"2026-01-01",
        "allergens":["test-tag"],"receipt":"11111111-1111-4111-8111-111111111111","missing_slots":[],
        "picks":[{"food_id":"a","name":"Example","slot":"fruit","note":"","reasons":["Test"]}],
        "recipes":[{"name":"Fixture","steps":"Test","ingredients":[
          {"food_id":"a","name":"Example","quantity":"","unit":""}]}]}
    """.trimIndent()

    @Test fun parsesMealAndRecipe() {
        val result = parseMealReply(200, payload, request) as MealReply.Result
        assertEquals("Example", result.picks.single().name)
        assertEquals(listOf("Example"), result.recipes.single().ingredients)
    }

    @Test fun rejectsStaleOrUnrelatedIngredients() {
        assertEquals(MealReply.Failed, parseMealReply(200, payload, request.copy(context = "b".repeat(64))))
        val invalid = payload.replaceFirst("\"food_id\":\"a\"", "\"food_id\":\"b\"")
        assertEquals(MealReply.Failed, parseMealReply(200, invalid, request))
        assertEquals(MealReply.Failed, parseMealReply(200, "{}", request))
    }
}
