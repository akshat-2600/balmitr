package org.balmitr.app.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.balmitr.app.data.network.ChildApi
import org.balmitr.app.data.network.SessionSnapshot
import java.util.UUID

internal sealed interface MealRequest {
    data object Options : MealRequest
    data class Generate(val context: String, val diet: String, val exclusions: Set<String>) : MealRequest {
        fun body() = JSONObject().put("context", context).put("diet", diet)
            .put("exclude_allergens", JSONArray(exclusions.sorted())).put("confirmed", true)
            .toString().toRequestBody("application/json".toMediaType())
    }
    data class Rate(val receipt: String, val helpful: Boolean) : MealRequest {
        fun body() = JSONObject().put("receipt", receipt).put("helpful", helpful)
            .toString().toRequestBody("application/json".toMediaType())
    }
}

internal data class MealPick(val slot: String, val name: String, val note: String, val reasons: List<String>,
    val nameHi: String = "", val portion: String = "", val portionHi: String = "")
internal data class MealRecipe(val name: String, val steps: String, val ingredients: List<String>,
    val nameHi: String = "", val stepsHi: String = "", val ingredientsHi: List<String> = emptyList())

internal sealed interface MealReply {
    data object Loading : MealReply
    data object Failed : MealReply
    data object Denied : MealReply
    data object Expired : MealReply
    data object Unavailable : MealReply
    data object Changed : MealReply
    data object Rated : MealReply
    data class Options(val context: String, val allergens: List<String>, val source: String,
                       val version: String, val measured: String) : MealReply
    data class Result(val options: Options, val picks: List<MealPick>, val recipes: List<MealRecipe>,
                      val missing: List<String>, val receipt: String) : MealReply
}

private fun JSONObject.text(key: String, max: Int = 200, blank: Boolean = false): String {
    val value = get(key)
    require(value is String && value.length <= max && (blank || value.isNotBlank()))
    return value
}

private fun <T> JSONObject.rows(key: String, max: Int, read: (JSONObject) -> T): List<T> {
    val rows = getJSONArray(key)
    require(rows.length() <= max)
    return List(rows.length()) { read(rows.getJSONObject(it)) }
}

private fun JSONObject.strings(key: String): List<String> {
    val values = getJSONArray(key)
    require(values.length() <= 100)
    return List(values.length()) {
        val value = values.get(it)
        require(value is String && value.isNotBlank() && value.length <= 500)
        value
    }
}

internal suspend fun ChildApi.sendMealRequest(id: String, session: SessionSnapshot, request: MealRequest): MealReply {
    val response = when (request) {
        MealRequest.Options -> recommendations(id, session)
        is MealRequest.Generate -> suggestMeals(id, request.body(), session)
        is MealRequest.Rate -> rateMeal(id, request.body(), session)
    }
    response.errorBody()?.close()
    return parseMealReply(response.code(), response.body()?.use { it.string() }, request)
}

internal fun parseMealReply(code: Int, payload: String?, request: MealRequest): MealReply {
    when (code) {
        401 -> return MealReply.Expired
        403, 404 -> return MealReply.Denied
        409 -> return MealReply.Changed
        503 -> return MealReply.Unavailable
        204 -> return if (request is MealRequest.Rate) MealReply.Rated else MealReply.Failed
        200 -> if (request is MealRequest.Rate) return MealReply.Failed
        else -> return MealReply.Failed
    }
    if (payload == null || payload.length > 1_000_000) return MealReply.Failed
    return try {
        val root = JSONObject(payload)
        val options = MealReply.Options(root.text("context"), root.strings("allergens"), root.text("source", 500),
            root.text("rules_version", 64), root.text("measurement_date", 10))
        require(options.context.matches(Regex("[0-9a-f]{64}")))
        if (request == MealRequest.Options) return options
        require(request is MealRequest.Generate && request.context == options.context)
        val receipt = root.text("receipt", 36)
        require(UUID.fromString(receipt).toString() == receipt)
        val ids = mutableSetOf<String>()
        val picks = root.rows("picks", 60) {
            ids.add(it.text("food_id"))
            val portion = it.optJSONObject("household_portion")
            MealPick(it.text("slot"), it.text("name"), it.text("note", 10000, true), it.strings("reasons"),
                it.optString("name_hi"), portion?.text("en", 100).orEmpty(), portion?.text("hi", 100).orEmpty())
        }
        require(picks.isNotEmpty())
        val recipes = root.rows("recipes", 3) { recipe ->
            val hindi = mutableListOf<String>()
            val ingredients = recipe.rows("ingredients", 50) {
                require(it.text("food_id") in ids)
                val amount = it.text("quantity", 40, true)
                val unit = it.text("unit", 40, true)
                require(amount.isBlank() == unit.isBlank())
                hindi.add(listOf(it.optString("name_hi").ifBlank { it.text("name") }, amount, unit)
                    .filter(String::isNotBlank).joinToString(" "))
                listOf(it.text("name"), amount, unit).filter(String::isNotBlank).joinToString(" ")
            }
            require(ingredients.isNotEmpty())
            MealRecipe(recipe.text("name"), recipe.text("steps", 10000), ingredients,
                recipe.optString("name_hi"), recipe.optString("steps_hi"), hindi)
        }
        MealReply.Result(options, picks, recipes, root.strings("missing_slots"), receipt)
    } catch (_: Exception) {
        MealReply.Failed
    }
}
