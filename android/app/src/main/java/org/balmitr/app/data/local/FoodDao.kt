package org.balmitr.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Storage primitive only. The server catalogue and authorization contract are pending. */
@Dao
interface FoodDao {
    @Query("SELECT * FROM food_catalogue WHERE id = 'current' LIMIT 1")
    suspend fun catalogue(): FoodCatalogueEntity?

    @Query("SELECT * FROM food_items WHERE catalogueVersion = :version ORDER BY nameEn, foodId")
    suspend fun items(version: String): List<FoodItemEntity>

    @Query("SELECT * FROM food_nutrients WHERE foodId = :foodId ORDER BY nutrient")
    suspend fun nutrients(foodId: String): List<FoodNutrientEntity>

    @Query("DELETE FROM food_items")
    suspend fun deleteItems()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItems(items: List<FoodItemEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertNutrients(items: List<FoodNutrientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCatalogue(item: FoodCatalogueEntity)

    @Transaction
    suspend fun replaceCatalogue(metadata: FoodCatalogueEntity, foods: List<FoodItemEntity>, nutrients: List<FoodNutrientEntity>) {
        require(metadata.id == "current" && metadata.version.isNotBlank() && metadata.fetchedAt > 0)
        require(foods.isNotEmpty() && foods.all { it.foodId.isNotBlank() && it.catalogueVersion == metadata.version })
        val ids = foods.map { it.foodId }.toSet()
        require(ids.size == foods.size)
        require(nutrients.all { it.foodId in ids && it.nutrient.isNotBlank() && it.unit.isNotBlank() &&
            it.source.isNotBlank() && it.amountPer100g.toBigDecimalOrNull()?.let { amount -> amount.signum() >= 0 } == true })
        require(nutrients.map { it.foodId to it.nutrient }.toSet().size == nutrients.size)
        deleteItems()
        insertItems(foods)
        insertNutrients(nutrients)
        putCatalogue(metadata)
    }
}
