package org.balmitr.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GrowthCacheTest {
    private lateinit var db: BalMitrDatabase

    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build() }
    @After fun close() = db.close()

    @Test fun returnsOnlyCurrentMatchingAssessmentAndKeepsOtherChildIsolated() = runBlocking {
        db.centreDao().insert(CentreEntity("centre", "Synthetic"))
        val child = ChildEntity("child", "server-child", "centre", "Synthetic", "2020-01-01", "F", "SYNCED", 1, null, null)
        db.childDao().insert(child)
        db.measurementDao().insert(MeasurementEntity("local-m", "server-m", "child", "2021-01-01", "9.00", "75.00", "lying", false, null, "SYNCED", 1))
        val event = GrowthAssessmentEntity(1, "child", "server-m", 1, "2020-01-01", "F", "2021-01-01", "engine", "reference", "2021-01-01T00:00:00Z", "clinical_review_pending", "{}", 1)
        db.growthDao().replaceAssessments("child", listOf(event))
        assertEquals(listOf(event), db.growthDao().currentAssessments("child"))
        assertEquals(emptyList<GrowthAssessmentEntity>(), db.growthDao().currentAssessments("other"))
        db.measurementDao().refreshSynced("local-m", "child", "server-m", "2021-01-01", "9.10", "75.00", "lying", false, null, 2)
        assertEquals(emptyList<GrowthAssessmentEntity>(), db.growthDao().currentAssessments("child"))
    }

    @Test fun changedChildInputsInvalidateCachedAssessment() = runBlocking {
        db.centreDao().insert(CentreEntity("centre", "Synthetic"))
        val child = ChildEntity("child", "server-child", "centre", "Synthetic", "2020-01-01", "F", "SYNCED", 1, null, null)
        db.childDao().insert(child)
        db.measurementDao().insert(MeasurementEntity("local-m", "server-m", "child", "2021-01-01", "9.00", "75.00", "lying", false, null, "SYNCED", 1))
        val event = GrowthAssessmentEntity(1, "child", "server-m", 1, "2020-01-01", "F", "2021-01-01", "engine", "reference", "2021-01-01T00:00:00Z", "clinical_review_pending", "{}", 1)
        db.growthDao().replaceAssessments("child", listOf(event))
        db.childDao().updateSynced("child", "server-child", "Synthetic", "2020-01-02", "F", 2, "recorded", "test")
        assertEquals(emptyList<GrowthAssessmentEntity>(), db.growthDao().currentAssessments("child"))
    }

    @Test fun curveCacheIsKeyedByIndicatorAndSex() = runBlocking {
        val curve = GrowthCurveEntity("who2006", "wfa", "F", "ref", "engine", "a".repeat(64), "independent_review_pending", "days", "kg", "[]", 1)
        db.growthDao().putCurve(curve)
        assertEquals(curve, db.growthDao().curve("who2006", "wfa", "F"))
        assertEquals(null, db.growthDao().curve("who2006", "wfa", "M"))
    }
}
