package org.balmitr.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BirthDateTest {
    @Test fun pickerMonthIsConvertedToIsoDate() {
        assertEquals("2024-01-03", formatBirthDate(2024, 0, 3))
        assertEquals("2024-12-31", formatBirthDate(2024, 11, 31))
        assertEquals("2024-02-29", formatBirthDate(2024, 1, 29))
    }

    @Test(expected = IllegalArgumentException::class)
    fun impossibleDateIsRejected() {
        formatBirthDate(2023, 1, 29)
    }
}
