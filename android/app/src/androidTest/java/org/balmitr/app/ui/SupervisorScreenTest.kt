package org.balmitr.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SupervisorScreenTest {
    @get:Rule val rule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun centre(name: String, count: Int, total: Int): CentreStats {
        val none = Fraction(0, 0)
        val change = Change(0, null)
        return CentreStats(CentreAccess(name, name), Fraction(count, total), none, none, none, none, none, none,
            change, change, 0, 0, 0, false, 0, 0)
    }

    @Test fun coverageUsesCombinedDenominators() {
        val totals = coverageTotals(listOf(centre("A", 1, 1), centre("B", 1, 9)))
        assertEquals(0.2, requireNotNull(totals.share), 0.00001)
        assertEquals(8L, totals.remaining)
        assertNull(coverageTotals(listOf(centre("Empty", 0, 0))).share)
    }

    @Test fun unknownCoverageSortsAfterKnownZero() {
        val rows = listOf(centre("A", 0, 0), centre("B", 4, 10), centre("C", 0, 1))
        assertEquals("C", orderedCentres(rows, R.string.sup_lowest).first().centre.name)
        assertEquals("A", orderedCentres(rows, R.string.sup_lowest).last().centre.name)
        assertEquals("B", orderedCentres(rows, R.string.sup_gap).first().centre.name)
        assertEquals("A", orderedCentres(rows, R.string.sup_name).first().centre.name)
    }

    @Test fun trendTablePreservesUnavailableMonths() {
        val points = listOf(CoverageMonth("2025-12", null), CoverageMonth("2026-01", CoverageTotals(17, 20)))
        rule.setContent { BalMitrTheme { MonthlyTrend(points) } }
        rule.onNodeWithText(context.getString(R.string.sup_table)).performClick()
        rule.onNodeWithText("17", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithText("—", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithText(context.getString(R.string.sup_chart)).performClick()
        rule.onNodeWithText(context.getString(R.string.sup_table)).assertExists()
    }

    @Test fun centreCardOpensSelectedSummary() {
        var clicks = 0
        val row = centre("Synthetic centre", 2, 3)
        rule.setContent { BalMitrTheme { CentreSummaryCard(row, "2026-01") { clicks++ } } }
        rule.onNodeWithText(row.centre.name).performClick()
        rule.runOnIdle { assertEquals(1, clicks) }
    }
}
