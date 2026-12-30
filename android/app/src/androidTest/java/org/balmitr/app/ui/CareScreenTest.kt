package org.balmitr.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.CareKind
import org.balmitr.app.data.local.CareEntity
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CareScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun referralNeedsConfirmation() {
        var next = ""
        val label = context.getString(R.string.care_advance, context.getString(R.string.care_referred))
        compose.setContent { BalMitrTheme { ReferralAction("created") { next = it } } }
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(context.getString(R.string.design_cancel)).performClick()
        compose.runOnIdle { assertEquals("", next) }
        compose.onNodeWithText(label).performClick()
        compose.onNodeWithText(context.getString(R.string.care_confirm)).performClick()
        compose.runOnIdle { assertEquals("referred", next) }
    }

    @Test fun closedReferralHasNoTransition() {
        compose.setContent { BalMitrTheme { ReferralAction("closed") { error("Closed") } } }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test fun homeVisitRequiresObservationsAndCounselling() {
        var result = emptyMap<String, String>()
        compose.setContent {
            BalMitrTheme {
                CareForm(CareKind.VISIT, null, "2025-01-01", "2026-12-27", false, 0, {}) { result = it }
            }
        }
        val save = compose.onNodeWithText(context.getString(R.string.studio_care_review))
        save.performClick()
        compose.onNodeWithText(context.getString(R.string.care_invalid)).assertExists()
        compose.runOnIdle { assertEquals(emptyMap<String, String>(), result) }
        for ((label, value) in listOf(R.string.care_observations to "Observed", R.string.care_counselling to "Discussed")) {
            compose.onNode(hasSetTextAction() and hasText(context.getString(label))).performScrollTo().performTextInput(value)
        }
        save.performClick()
        compose.onNodeWithText(context.getString(R.string.studio_visit_review)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyMap<String, String>(), result) }
        compose.onNodeWithText(context.getString(R.string.care_confirm)).performClick()
        compose.runOnIdle {
            assertEquals("2026-12-27", result["visited_on"])
            assertEquals("Observed", result["observations"])
            assertEquals("Discussed", result["counselling"])
        }
    }

    private fun record(kind: CareKind, id: String, due: String? = null, fields: String = "{}") =
        CareEntity(kind.path, id, "remote", "centre", 1, fields, due, false)

    private val child = ChildEntity("local", "remote", "centre", "Example", "2023-10-01",
        "female", "SYNCED", 1, null, null, "recorded")

    @Test fun groupsTasksByDueDayAndExcludesOtherRecords() {
        val rows = listOf(record(CareKind.TASK, "later", "2026-12-31"),
            record(CareKind.TASK, "early", "2026-12-25"), record(CareKind.TASK, "now", "2026-12-27"),
            record(CareKind.TASK, "done", fields = """{"completed_on":"2026-12-26"}"""),
            record(CareKind.VISIT, "visit"), record(CareKind.TASK, "next", "2026-12-28"))
        val sections = taskSections(rows, "2026-12-27")
        assertEquals(listOf("early", "now", "next", "later", "done"), sections.values.flatten().map { it.id })
        assertEquals("now", sections.getValue(TaskFilter.TODAY).single().id)
        assertEquals(2, sections.getValue(TaskFilter.UPCOMING).size)
    }

    @Test fun timelineOrdersAllFiveSourcesAndKeepsIdsDistinct() {
        val records = listOf(
            record(CareKind.TASK, "one", "2026-12-27"),
            record(CareKind.REFERRAL, "one", fields = """{"updated_at":"2026-12-24T10:00:00Z"}"""),
            record(CareKind.VISIT, "one", fields = """{"visited_on":"2026-12-23"}"""),
            record(CareKind.INTERVENTION, "one", fields = """{"occurred_on":"2026-12-25"}"""))
        val visit = MeasurementEntity("one", null, "local", "2026-12-26", "11", "86", "standing",
            false, null, "PENDING", null)
        val events = careHistory(child, "centre", records, listOf(visit, visit.copy(childClientUuid = "other")))
        assertEquals(listOf("2026-12-27", "2026-12-26", "2026-12-25", "2026-12-24", "2026-12-23"),
            events.map { it.date })
        assertEquals(5, events.map { it.key }.distinct().size)
        assertEquals(visit, events[1].measurement)
    }

    @Test fun timelineRejectsOtherChildrenCentresAndWithdrawnConsent() {
        val task = record(CareKind.TASK, "id", "2026-12-27")
        val records = listOf(task, task.copy(childId = "other"), task.copy(centreId = "other"))
        assertEquals(task, careHistory(child, "centre", records, emptyList()).single().record)
        for (blocked in listOf(child.copy(consentStatus = "withdrawn"), child.copy(serverId = null),
            child.copy(deletedAt = "2026-12-27"), child.copy(centreServerId = "other"))) {
            assertEquals(0, careHistory(blocked, "centre", records, emptyList()).size)
        }
    }

    @Test fun taskCardOpensOnlyOnTap() {
        var taps = 0
        val task = record(CareKind.TASK, "id", "2026-12-27", """{"reason":"Repeat visit"}""")
        compose.setContent {
            BalMitrTheme { FollowUpCard(task, "Example", TaskFilter.TODAY, { taps++ }) {} }
        }
        compose.runOnIdle { assertEquals(0, taps) }
        compose.onNodeWithText("Repeat visit").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, taps) }
    }

    @Test fun referralProgressShowsAllActualStagesWithoutAdvancing() {
        val stages = linkedMapOf("created" to R.string.care_created, "referred" to R.string.care_referred,
            "attended" to R.string.care_attended, "closed" to R.string.care_closed)
        compose.setContent { BalMitrTheme { ReferralSteps("referred", stages) } }
        stages.values.forEach { compose.onNodeWithText(context.getString(it)).assertIsDisplayed() }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }
}
