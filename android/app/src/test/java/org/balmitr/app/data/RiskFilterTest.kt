package org.balmitr.app.data

import org.balmitr.app.data.local.RiskEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class RiskFilterTest {
    private val watch = RiskEntity("a", "one", "Synthetic", "watch", 20, "2026-01-02",
        "rules", "v1", "steady", "[]", 1L)
    private val high = watch.copy(childId = "two", level = "high", score = 10, measured = "2026-01-01")
    private val missing = watch.copy(childId = "three", level = "unknown", measured = null, score = 0)
    private val rows = listOf(watch, missing, high)

    @Test fun priorityAndDate() {
        assertEquals(listOf(high, watch, missing), filterRisk(rows, null, null))
        assertEquals(listOf(high), filterRisk(rows, null, "2026-01-02"))
        assertEquals(listOf(watch), filterRisk(rows, "watch", null))
    }
}
