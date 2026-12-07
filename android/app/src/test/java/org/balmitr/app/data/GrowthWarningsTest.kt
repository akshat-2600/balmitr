package org.balmitr.app.data

import org.balmitr.app.data.local.MeasurementEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthWarningsTest {
    private val draft = MeasurementDraft("2022-01-01", "9.00", "74.00", "standing", false, null)
    private fun item(id: String, date: String, height: String, position: String) =
        MeasurementEntity(id, null, "child", date, "9.00", height, position, false, null, "PENDING", null)

    @Test fun flagsDuplicateAndLowerHeightUsingSameMethod() {
        val rows = listOf(item("a", "2021-12-01", "75.00", "standing"), item("b", "2022-01-01", "74.00", "standing"))
        assertEquals(setOf("same_day_measurement", "length_height_lower_than_previous_same_method"), growthWarnings(draft, "2020-01-01", rows))
    }

    @Test fun doesNotCompareDifferentMethodsAndUsesAgeBoundary() {
        val previous = listOf(item("a", "2021-12-01", "75.00", "lying"))
        assertTrue(growthWarnings(draft, "2020-01-01", previous).isEmpty())
        assertEquals(setOf("position_differs_from_age_guidance"), growthWarnings(draft.copy(measurementDate = "2021-12-31"), "2020-01-01", emptyList()))
    }

    @Test fun invalidDraftDoesNotGenerateMisleadingWarnings() {
        assertTrue(growthWarnings(draft.copy(weightKg = "0"), "2020-01-01", emptyList()).isEmpty())
    }
}
