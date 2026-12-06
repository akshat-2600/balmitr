package org.balmitr.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class ChildAgeDisplayTest {
    private fun day(year: Int, month: Int, date: Int) = Calendar.getInstance().apply { clear(); set(year, month - 1, date) }

    @Test fun completedMonthsDoNotRoundUp() {
        assertEquals(13, ageInCompletedMonths("2024-01-15", day(2025, 2, 15)))
        assertEquals(12, ageInCompletedMonths("2024-01-15", day(2025, 2, 14)))
    }

    @Test fun invalidAndFutureDatesAreNotDisplayed() {
        assertNull(ageInCompletedMonths("2024-02-30", day(2025, 1, 1)))
        assertNull(ageInCompletedMonths("2025-03-01", day(2025, 1, 1)))
    }
}
