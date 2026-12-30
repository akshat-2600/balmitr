package org.balmitr.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.balmitr.app.data.local.GrowthAssessmentEntity
import org.balmitr.app.data.local.GrowthCurveEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GrowthChartDataTest {
    private fun curve(indicator: String = "wfa") = GrowthCurveEntity("who2006", indicator, "F", "reference", "engine",
        "a".repeat(64), "independent_review_pending", "days", "kg",
        """[{"x":0,"sd":{"-3":1,"-2":2,"0":3,"2":4,"3":5}},{"x":400,"sd":{"-3":2,"-2":3,"0":4,"2":5,"3":6}}]""", 1)
    private fun assessment(reference: String = "reference", table: String = "wfl") = GrowthAssessmentEntity(1, "child", "measurement", 1,
        "2020-01-01", "F", "2021-01-01", "engine", reference, "2021-01-01T00:00:00Z", "clinical_review_pending",
        """{"age_days":365,"reference_checksums":{"wfa":"${"a".repeat(64)}","wfh":"${"a".repeat(64)}","wfl":"${"a".repeat(64)}"},"measurement":{"weight_kg":4.5,"length_height_cm_used":75},"indicators":{"waz":{"reference":"who2006","z":-1.2,"status":"test"},"whz":{"reference":"who2006","table":"$table","z":null,"status":null}}}""", 1)

    @Test fun plotsOnlyMatchingReferenceAndPreservesServerValues() {
        val result = chartData(curve(), listOf(assessment(), assessment(reference = "different"), assessment().copy(engineVersion = "different")))!!
        assertEquals(1, result.observed.size)
        assertEquals(365.0, result.observed[0].x, 0.0)
        assertEquals(4.5, result.observed[0].y, 0.0)
        assertEquals(-1.2, result.observed[0].z!!, 0.0)
    }

    @Test fun weightForLengthAndHeightDoNotMix() {
        assertEquals(0, chartData(curve("wfh"), listOf(assessment(table = "wfl")))!!.observed.size)
    }

    @Test fun recentVisitsUseDateBeforeSortingByHeight() {
        val visits = listOf(82.0, 76.0, 78.0, 77.0).mapIndexed { index, height ->
            ObservedPoint(height, 10.0, "2025-01-0" + (index + 1), null, null)
        }
        val complete = ChartData(emptyList(), visits.sortedBy { it.x })
        assertEquals(listOf(76.0, 77.0, 78.0), chartWindow(complete, true).observed.map { it.x })
        assertEquals(complete, chartWindow(complete, false))
        assertEquals(emptyList<ObservedPoint>(), chartWindow(ChartData(emptyList(), emptyList()), true).observed)
    }

    @Test fun invalidReferenceIsNotDisplayed() {
        assertNull(chartData(curve().copy(pointsJson = "[]"), listOf(assessment())))
    }

    @Test fun missingOrDifferentChecksumNeverPlotsPoint() {
        val changed = curve().copy(tableSha256 = "b".repeat(64))
        assertEquals(0, chartData(changed, listOf(assessment()))!!.observed.size)
        val noChecksums = assessment().copy(resultJson = """{"age_days":365,"indicators":{}}""")
        assertEquals(0, chartData(curve(), listOf(noChecksums))!!.observed.size)
    }
}
