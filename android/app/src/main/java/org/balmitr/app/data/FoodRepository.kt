package org.balmitr.app.data

import org.balmitr.app.BuildConfig
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.FoodCatalogueEntity
import org.balmitr.app.data.local.FoodItemEntity
import org.balmitr.app.data.local.FoodNutrientEntity
import org.balmitr.app.data.network.ChildApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class CachedFoods(val version: String, val fetchedAt: Long, val items: List<FoodItemEntity>)

/** Downloads a complete reviewed-food snapshot; all access remains account-scoped. */
class FoodRepository(private val api: ChildApi, private val children: ChildRepository,
                     private val databases: AccountDatabaseFactory) {
    // The service currently defines no successful meal payload. Never cache a response.
    internal suspend fun guidanceStatus(scope: ChildScope, centre: CentreAccess, child: ChildEntity): Int {
        val id = requireNotNull(child.serverId)
        require(child.centreServerId == centre.id && child.deletedAt == null && child.consentStatus == "recorded")
        children.verifyCentreAccess(scope, centre)
        val response = api.recommendations(id, scope.session)
        response.body()?.close()
        response.errorBody()?.close()
        children.checkScope(scope, centre)
        return response.code()
    }

    /** First use downloads when no snapshot exists; later freshness is explicit. */
    suspend fun loadOrRefresh(scope: ChildScope, centre: CentreAccess): CachedFoods {
        cached(scope, centre)?.let { return it }
        refresh(scope, centre)
        return cached(scope, centre) ?: throw IOException("Food catalogue was not saved.")
    }

    suspend fun cached(scope: ChildScope, centre: CentreAccess): CachedFoods? {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val meta = db.foodDao().catalogue() ?: return null
            val items = db.foodDao().items(meta.version)
            children.checkScope(scope, centre)
            CachedFoods(meta.version, meta.fetchedAt, items)
        } finally { db.close() }
    }

    suspend fun nutrients(scope: ChildScope, centre: CentreAccess, foodId: String): List<FoodNutrientEntity> {
        children.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        return try {
            val values = db.foodDao().nutrients(foodId)
            children.checkScope(scope, centre)
            values
        } finally { db.close() }
    }

    suspend fun refresh(scope: ChildScope, centre: CentreAccess): Int {
        children.verifyCentreAccess(scope, centre)
        val response = api.foodCatalogue(scope.session)
        if (response.code() in setOf(401, 403)) throw CentreAccessRevokedException()
        if (!response.isSuccessful) throw IOException("Food catalogue unavailable (HTTP ${response.code()}).")
        val payload = response.body()?.string() ?: throw IOException("Missing food catalogue.")
        val snapshot = try { parseFoodSnapshot(payload) } catch (e: Exception) { throw IOException("Invalid food catalogue.", e) }
        children.verifyCentreAccess(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            children.checkScope(scope, centre)
            db.foodDao().replaceCatalogue(FoodCatalogueEntity(version = snapshot.version, fetchedAt = System.currentTimeMillis()),
                snapshot.foods, snapshot.nutrients)
        } finally { db.close() }
        return snapshot.foods.size
    }
}

internal data class FoodSnapshot(val version: String, val foods: List<FoodItemEntity>, val nutrients: List<FoodNutrientEntity>)

internal fun parseFoodSnapshot(payload: String): FoodSnapshot {
    require(payload.length <= 5_000_000)
    val root = JSONObject(payload)
    val version = root.getString("version")
    require(version.matches(Regex("[0-9a-f]{64}")))
    val rows = root.getJSONArray("results")
    require(rows.length() <= 1000)
    val foods = mutableListOf<FoodItemEntity>()
    val nutrients = mutableListOf<FoodNutrientEntity>()
    val seen = mutableSetOf<String>()
    val units = mapOf("energy_kcal_100g" to "kcal", "protein_g_100g" to "g", "iron_mg_100g" to "mg",
        "calcium_mg_100g" to "mg", "vitamin_a_ug_100g" to "ug")
    fun strings(array: JSONArray): String {
        require(array.length() <= 100)
        for (i in 0 until array.length()) require(array.get(i) is String && array.getString(i).isNotBlank())
        return array.toString()
    }
    fun text(row: JSONObject, key: String, max: Int, blank: Boolean = false): String {
        require(row.get(key) is String)
        return row.getString(key).also { require(it.length <= max && (blank || it.isNotBlank())) }
    }
    for (i in 0 until rows.length()) {
        val row = rows.getJSONObject(i)
        val id = text(row, "food_id", 100)
        require(seen.add(id) && row.get("reviewed") == true)
        val age = row.get("min_age_months")
        require(age is Int && age in 0..32767)
        val diet = text(row, "diet", 10); val price = text(row, "price_band", 10)
        require(diet in setOf("veg", "egg", "nonveg") && price in setOf("low", "medium", "high"))
        foods.add(FoodItemEntity(id, version, text(row, "name_en", 200), text(row, "name_hi", 200, true),
            text(row, "group", 40), diet, age, strings(row.getJSONArray("seasons")), strings(row.getJSONArray("regions")),
            price, strings(row.getJSONArray("tags")), strings(row.getJSONArray("allergens")), text(row, "form_note", 10000, true), true))
        val values = row.getJSONArray("nutrients")
        require(values.length() <= units.size)
        val seenNutrients = mutableSetOf<String>()
        for (j in 0 until values.length()) {
            val value = values.getJSONObject(j)
            val name = text(value, "nutrient", 40); val unit = text(value, "unit", 10)
            val amount = text(value, "amount_per_100g", 50)
            require(seenNutrients.add(name) && units[name] == unit && amount.toBigDecimalOrNull()?.let { it.signum() >= 0 } == true)
            nutrients.add(FoodNutrientEntity(id, name, amount, unit, text(value, "source", 500)))
        }
    }
    return FoodSnapshot(version, foods, nutrients)
}
