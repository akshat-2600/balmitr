package org.balmitr.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.balmitr.app.R
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.network.SessionSnapshot
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StudioSettingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val large = mutableStateOf(false)
    private var pins = 0
    private var syncs = 0
    private var signOuts = 0

    private fun node(id: Int) = rule.onNodeWithText(rule.activity.getString(id))

    private fun display(role: String) {
        val centre = CentreAccess("example", "Test centre")
        val scope = ChildScope("test", role, if (role == "caregiver") emptyList() else listOf(centre),
            SessionSnapshot("synthetic", 1L))
        rule.setContent {
            BalMitrTheme {
                CompositionLocalProvider(LocalStudioLargeText provides large) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        StudioSettings(scope, centre.name, false, { pins++ }, { signOuts++ }, { syncs++ })
                    }
                }
            }
        }
    }

    @Test fun supervisorUsesSelectedCentreAndPinActions() {
        display("supervisor")
        rule.onNodeWithText("Test centre").assertExists()
        node(R.string.prefs_reminders).assertIsNotEnabled()
        node(R.string.prefs_sync).performScrollTo().performClick()
        node(R.string.prefs_lock).performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(1, syncs)
            assertEquals(1, pins)
        }
    }

    @Test fun caregiverDoesNotExposeStaffTools() {
        display("caregiver")
        node(R.string.family_readonly).assertExists()
        rule.onNodeWithText("Test centre").assertDoesNotExist()
        node(R.string.prefs_sync).assertDoesNotExist()
        node(R.string.prefs_reminders).assertIsNotEnabled()
    }

    @Test fun textSizeIsSingleSelection() {
        display("caregiver")
        node(R.string.studio_standard).assertIsSelected()
        node(R.string.studio_large).performScrollTo().performClick()
        node(R.string.studio_large).assertIsSelected()
        node(R.string.studio_standard).assertIsNotSelected().performClick()
        node(R.string.studio_standard).assertIsSelected()
    }

    @Test fun cancelSignOutPreservesSession() {
        display("caregiver")
        node(R.string.design_sign_out).performScrollTo().performClick()
        node(R.string.studio_signout_check).assertExists()
        node(R.string.design_cancel).performClick()
        rule.runOnIdle { assertEquals(0, signOuts) }
    }

    @Test fun aboutOpensWithHelpAndVersion() {
        display("supervisor")
        node(R.string.prefs_about).performScrollTo().performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.help_version, org.balmitr.app.BuildConfig.VERSION_NAME)).assertExists()
        node(R.string.help_title).performScrollTo().performClick()
        node(R.string.help_worker).performScrollTo().assertIsDisplayed()
        node(R.string.help_access_body).performScrollTo().assertIsDisplayed()
        node(R.string.design_back).assertIsDisplayed().performClick()
        node(R.string.help_about_body).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.awc_close)).performClick()
        node(R.string.help_about_body).assertDoesNotExist()
    }

    @Test fun reminderRowIsOneAccessibleSwitch() {
        val enabled = mutableStateOf(false)
        rule.setContent { BalMitrTheme { ReminderSetting(enabled.value, false) { enabled.value = !enabled.value } } }
        node(R.string.prefs_reminders).assertIsOff().performClick()
        node(R.string.prefs_reminders).assertIsOn()
    }

    @Test fun failureOnlyOffersRetry() {
        var attempts = 0
        rule.setContent { BalMitrTheme { RosterFeedback(true, { attempts++ }, {}, {}) } }
        node(R.string.studio_register_child).assertDoesNotExist()
        node(R.string.prefs_reset).assertDoesNotExist()
        node(R.string.retry).performClick()
        rule.runOnIdle { assertEquals(1, attempts) }
    }

    @Test fun readOnlyEmptyRosterCanClearFiltersWithoutRegistration() {
        var resets = 0
        rule.setContent { BalMitrTheme { RosterFeedback(false, {}, { resets++ }, null) } }
        node(R.string.studio_register_child).assertDoesNotExist()
        node(R.string.prefs_reset).performClick()
        rule.runOnIdle { assertEquals(1, resets) }
    }
}
