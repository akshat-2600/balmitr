package org.balmitr.app.ui

import org.balmitr.app.data.MeasurementDraft
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementInputTest {
    @Test fun requiresExplicitOedemaAndValidMeasurements() {
        val draft = MeasurementDraft("2020-02-01", "9.10", "75.00", "lying", false, null)
        assertTrue(measurementInputReady(draft, "2020-01-01", "no"))
        assertFalse(measurementInputReady(draft, "2020-01-01", ""))
        assertFalse(measurementInputReady(draft.copy(weightKg = "0"), "2020-01-01", "yes"))
        assertFalse(measurementInputReady(draft.copy(measurementDate = "2019-12-31"), "2020-01-01", "no"))
    }
}
