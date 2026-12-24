package org.balmitr.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FoodCacheTest {
    private lateinit var db: BalMitrDatabase
    private fun food(id: String, version: String = "v1") = FoodItemEntity(
        id, version, "Synthetic", "", "fruit", "veg", 6, "[\"all\"]", "[]", "low", "[]", "[]", "", false,
    )

    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build() }
    @After fun close() = db.close()

    @Test fun catalogueReplacementStoresVersionAndRemovesOldNutrients() = runBlocking {
        val dao = db.foodDao()
        val old = food("old")
        dao.replaceCatalogue(FoodCatalogueEntity(version = "v1", fetchedAt = 1), listOf(old),
            listOf(FoodNutrientEntity("old", "protein", "1.20", "g", "synthetic")))
        assertEquals(listOf(old), dao.items("v1"))
        assertEquals("1.20", dao.nutrients("old").single().amountPer100g)
        val next = food("new", "v2")
        dao.replaceCatalogue(FoodCatalogueEntity(version = "v2", fetchedAt = 2), listOf(next), emptyList())
        assertEquals("v2", dao.catalogue()?.version)
        assertEquals(listOf(next), dao.items("v2"))
        assertEquals(emptyList<FoodNutrientEntity>(), dao.nutrients("old"))
        assertEquals(emptyList<FoodItemEntity>(), dao.items("v1"))
    }

    @Test fun incompleteOrInvalidReplacementKeepsExistingCatalogue() = runBlocking {
        val dao = db.foodDao()
        dao.replaceCatalogue(FoodCatalogueEntity(version = "v1", fetchedAt = 1), listOf(food("old")), emptyList())
        val invalidSets = listOf(
            listOf(FoodNutrientEntity("other", "protein", "1", "g", "source")),
            listOf(FoodNutrientEntity("new", "protein", "NaN", "g", "source")),
            listOf(FoodNutrientEntity("new", "protein", "1", "g", "")),
        )
        for (bad in invalidSets) {
            try {
                dao.replaceCatalogue(FoodCatalogueEntity(version = "v2", fetchedAt = 2), listOf(food("new", "v2")), bad)
                throw AssertionError("Invalid catalogue was accepted")
            } catch (_: IllegalArgumentException) { }
            assertEquals("v1", dao.catalogue()?.version)
            assertEquals(listOf(food("old")), dao.items("v1"))
            assertNull(dao.items("v2").firstOrNull())
        }
    }

    @Test fun emptyReviewedCatalogueClearsPreviousItems() = runBlocking {
        val dao = db.foodDao()
        dao.replaceCatalogue(FoodCatalogueEntity(version = "v1", fetchedAt = 1), listOf(food("old")), emptyList())
        dao.replaceCatalogue(FoodCatalogueEntity(version = "v2", fetchedAt = 2), emptyList(), emptyList())
        assertEquals("v2", dao.catalogue()?.version)
        assertEquals(emptyList<FoodItemEntity>(), dao.items("v1"))
        assertEquals(emptyList<FoodItemEntity>(), dao.items("v2"))
    }
}
