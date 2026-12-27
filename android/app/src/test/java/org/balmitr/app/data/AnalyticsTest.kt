package org.balmitr.app.data

import org.balmitr.app.ui.shiftMonth
import org.junit.Assert.*
import org.junit.Test

class AnalyticsTest {
    @Test fun monthBoundariesAndQueryValidation() {
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals("2026-12", shiftMonth("2027-01", -1))
        assertTrue(runCatching { DashboardQuery("2025-13") }.isFailure)
        assertTrue(runCatching { DashboardQuery("2025-01", page = 0) }.isFailure)
    }

    @Test fun missingAndZeroAreDifferent() {
        assertNull(Fraction(0, 0).share)
        assertEquals(0f, Fraction(0, 3).share!!, 0f)
        assertEquals(0.75f, Fraction(3, 4).share!!, 0f)
        assertTrue(runCatching { Fraction(4, 3) }.isFailure)
        assertTrue(runCatching { Fraction(1, 2, 2) }.isFailure)
    }
}
