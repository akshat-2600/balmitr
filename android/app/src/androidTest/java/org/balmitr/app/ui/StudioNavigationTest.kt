package org.balmitr.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StudioNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun optionalContactAcceptsOnlyCompleteIndianNumbers() {
        assertEquals("", guardianPhone(" "))
        assertEquals("+911234567890", guardianPhone("12345 67890"))
        assertEquals("+911234567890", guardianPhone("+91 12345-67890"))
        assertNull(guardianPhone("12345"))
        assertNull(guardianPhone("1234567890x"))
        assertNull(guardianPhone("+9771234567890"))
    }

    @Test fun reviewEditsOnlyTheSelectedSection() {
        var edited = 0
        val host = rule.activity
        rule.setContent {
            BalMitrTheme {
                androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
                    StudioReviewSection(R.string.design_child_info, listOf(R.string.studio_name to "QA Child"), true) { edited = 1 }
                    StudioReviewSection(R.string.studio_guardian_centre, listOf(R.string.studio_guardian to "QA Guardian"), true) { edited = 2 }
                }
            }
        }
        val buttons = rule.onAllNodesWithText(host.getString(R.string.studio_edit))
        buttons.assertCountEquals(2)
        buttons[1].performScrollTo().performClick()
        rule.runOnIdle { assertEquals(2, edited) }
        buttons[0].performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, edited) }
    }

    @Test fun unsureObservationCannotBeSavedAsNo() {
        val draft = org.balmitr.app.data.MeasurementDraft("2025-06-05", "11.5", "88.6", "standing", false, "138")
        assertTrue(measurementInputReady(draft, "2023-02-01", "no"))
        assertFalse(measurementInputReady(draft, "2023-02-01", "unsure"))
        var choice = ""
        rule.setContent {
            BalMitrTheme {
                VisitChoices(R.string.week5_oedema, listOf("no" to R.string.week5_no,
                    "yes" to R.string.week5_yes, "unsure" to R.string.studio_form_uncertain), "no") { choice = it }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.week5_no)).assertIsSelected()
        rule.onNodeWithText(rule.activity.getString(R.string.studio_form_uncertain)).performClick()
        rule.runOnIdle { assertEquals("unsure", choice) }
    }

    @Test fun tableKeepsMissingScoresDistinctFromZeroAndSelectsTheRightVisit() {
        var chosen = -1
        val visits = listOf(ObservedPoint(1.0, 3.5, "2025-01-01", null, null),
            ObservedPoint(2.0, 3.6, "2025-01-02", 0.0, null))
        rule.setContent { BalMitrTheme {
            androidx.compose.foundation.layout.Column {
                GrowthTable(visits, "kg", 1) { chosen = it }
            }
        } }
        rule.onNodeWithText("—").assertExists()
        rule.onNodeWithText("0.0").assertExists()
        rule.onNodeWithText("3.5 kg").performClick()
        rule.runOnIdle { assertEquals(0, chosen) }
    }

    @Test fun workerTabsRoundTrip() = verifyTabs("aww", listOf(
        R.string.studio_nav_home to "home", R.string.studio_nav_children to "children",
        R.string.studio_nav_tasks to "tasks", R.string.studio_nav_nutrition to "nutrition"
    ))

    @Test fun adminTabsRoundTrip() = verifyTabs("admin", listOf(
        R.string.studio_nav_home to "home", R.string.studio_nav_children to "children",
        R.string.studio_nav_tasks to "tasks", R.string.studio_nav_nutrition to "nutrition"
    ))

    @Test fun supervisorTabsRoundTrip() = verifyTabs("supervisor", listOf(
        R.string.studio_nav_overview to "home", R.string.studio_nav_centres to "centres",
        R.string.studio_nav_reports to "reports", R.string.studio_nav_settings to "profile"
    ))

    @Test fun caregiverTabsRoundTrip() = verifyTabs("caregiver", listOf(
        R.string.studio_nav_home to "home", R.string.studio_nav_growth to "growth",
        R.string.studio_nav_guidance to "guidance", R.string.studio_nav_settings to "profile"
    ))

    private fun verifyTabs(role: String, expected: List<Pair<Int, String>>) {
        val current = mutableStateOf("home")
        val events = mutableListOf<String>()
        rule.setContent {
            BalMitrTheme {
                StudioNavigation(role, current.value) { route ->
                    events.add(route)
                    current.value = route
                }
            }
        }
        rule.onAllNodes(hasClickAction()).assertCountEquals(expected.size)
        rule.onNodeWithText(rule.activity.getString(expected.first().first)).assertIsSelected()
        val journey = expected.drop(1) + listOf(expected.first())
        for ((label, route) in journey) {
            rule.onNodeWithText(rule.activity.getString(label)).assertIsNotSelected().performClick()
            rule.runOnIdle { assertEquals(route, current.value) }
            rule.onNodeWithText(rule.activity.getString(label)).assertIsSelected()
            rule.onAllNodes(isSelected()).assertCountEquals(1)
        }
        rule.runOnIdle { assertEquals(journey.map { it.second }, events) }
    }

    @Test fun roleDestinations() {
        assertEquals(listOf("home", "children", "tasks", "nutrition"), studioTabs("aww").map { it.route })
        assertEquals(listOf("home", "growth", "guidance", "profile"), studioTabs("caregiver").map { it.route })
        assertEquals(listOf("home", "centres", "reports", "profile"), studioTabs("supervisor").map { it.route })
        assertTrue(studioTabs("unknown").isEmpty())
    }

    @Test fun workerTasksDispatchOnlyAfterTap() {
        var destination = ""
        rule.setContent { BalMitrTheme { StudioNavigation("aww", "home") { destination = it } } }
        rule.onNodeWithText(rule.activity.getString(R.string.studio_nav_home)).assertIsSelected()
        rule.onNodeWithText(rule.activity.getString(R.string.studio_nav_reports)).assertDoesNotExist()
        rule.runOnIdle { assertEquals("", destination) }
        rule.onNodeWithText(rule.activity.getString(R.string.studio_nav_tasks)).performClick()
        rule.runOnIdle { assertEquals("tasks", destination) }
    }

    @Test fun approvalCannotBeGrantedOnDevice() {
        var left = false
        rule.setContent {
            BalMitrTheme { StudioAccess(AccessStep.Pending, "", back = { left = true }) }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.studio_check_status)).assertIsNotEnabled()
        rule.onNodeWithText(rule.activity.getString(R.string.studio_other_account)).performClick()
        rule.runOnIdle { assertTrue(left) }
    }

    @Test fun confirmationOpensOnlyTheAssignedWorkspaceOnTap() {
        val host = rule.activity
        val role = host.getString(R.string.design_role_worker)
        var opened = false
        rule.setContent {
            BalMitrTheme {
                androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
                    StudioAccess(AccessStep.Confirm, host.getString(R.string.studio_role_note), back = {},
                        details = listOf(host.getString(R.string.studio_your_role) to role,
                            host.getString(R.string.studio_assigned) to "Centre A"), proceed = { opened = true })
                }
            }
        }
        rule.onNodeWithText(role).assertExists()
        rule.onNodeWithText("Centre A", substring = true).assertExists()
        rule.onNodeWithText(host.getString(R.string.design_role_supervisor)).assertDoesNotExist()
        rule.runOnIdle { assertFalse(opened) }
        rule.onNodeWithText(host.getString(R.string.studio_open_role, role)).performScrollTo().performClick()
        rule.runOnIdle { assertTrue(opened) }
    }

    @Test fun conflictsRequireBothVersions() {
        rule.setContent { BalMitrTheme { ConflictReview(keepDevice = {}, useServer = {}) } }
        rule.onNodeWithText(rule.activity.getString(R.string.studio_keep)).assertIsNotEnabled()
        rule.onNodeWithText(rule.activity.getString(R.string.studio_server)).assertIsNotEnabled()
    }

    @Test fun profileTabsHaveOneSelectedItemAndDispatchRoute() {
        var route = ""
        rule.setContent {
            BalMitrTheme {
                StudioSegments(listOf("overview" to R.string.week5_tab_growth, "followup" to R.string.week5_tab_followup,
                    "visits" to R.string.week5_tab_visits, "diet" to R.string.week5_tab_diet), "overview") { route = it }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.week5_tab_growth)).assertIsSelected()
        rule.onNodeWithText(rule.activity.getString(R.string.week5_tab_visits)).assertIsNotSelected().performClick()
        rule.runOnIdle { assertEquals("visits", route) }
    }

    @Test fun childRowOpensWithoutLosingPendingStatus() {
        var opened = false
        rule.setContent {
            BalMitrTheme { StudioChildRow("QA Child", "", "watch", RecordStatus.PENDING) { opened = true } }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.design_status_pending)).assertIsDisplayed()
        rule.onNodeWithText("QA Child").performClick()
        rule.runOnIdle { assertTrue(opened) }
    }
}
