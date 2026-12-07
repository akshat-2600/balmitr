package org.balmitr.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class MeasurementValidationTest {
    private val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse("2026-12-01")!!
    private val draft = MeasurementDraft("2026-01-01", "9.10", "75.00", "lying", false, null)

    @Test fun acceptsValidValuesAndOptionalMuac() {
        assertTrue(validMeasurementDraft(draft, "2025-01-01", today))
        assertTrue(validMeasurementDraft(draft.copy(muacMm = "125.5"), "2025-01-01", today))
    }

    @Test fun rejectsInvalidDatesValuesAndPosition() {
        listOf(draft.copy(measurementDate = "2024-01-01"), draft.copy(measurementDate = "2027-01-01"),
            draft.copy(measurementDate = "2026-02-30"), draft.copy(weightKg = "NaN"),
            draft.copy(weightKg = "0"), draft.copy(weightKg = "10000"), draft.copy(lengthHeightCm = "1.234"),
            draft.copy(muacMm = "-2"), draft.copy(position = "sitting")).forEach {
            assertFalse(validMeasurementDraft(it, "2025-01-01", today))
        }
    }
}
