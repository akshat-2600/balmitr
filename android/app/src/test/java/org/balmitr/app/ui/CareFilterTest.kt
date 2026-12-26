package org.balmitr.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CareFilterTest {
    @Test fun bucketsAcrossYearBoundary() {
        val today = "2027-01-01"
        assertEquals(TaskFilter.OVERDUE, taskFilter("2026-12-31", today))
        assertEquals(TaskFilter.TODAY, taskFilter(today, today))
        assertEquals(TaskFilter.UPCOMING, taskFilter("2027-01-02", today))
        assertEquals(TaskFilter.DONE, taskFilter(null, today))
    }
}
