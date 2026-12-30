package org.balmitr.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.balmitr.app.R
import org.balmitr.app.data.SyncProgress
import org.balmitr.app.data.SyncQueueEntry
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SyncPanelTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun offlineConflictInHindiAtDoubleFontScale() {
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("hi-IN"))
            fontScale = 2f
        }
        val hindi = context.createConfigurationContext(config)
        compose.setContent {
            CompositionLocalProvider(LocalContext provides hindi, LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                BalMitrTheme {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        SyncPanel(SyncProgress("attention", 2, 1, null, mapOf(("child" to "stub") to "conflict")),
                            LinkState.OFFLINE, false) {}
                    }
                }
            }
        }
        compose.onNodeWithText(hindi.getString(R.string.sync_offline)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(hindi.getString(R.string.sync_conflict)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("अभी सिंक करें").performScrollTo().assertIsNotEnabled()
    }

    @Test fun limitedNetworkAllowsManualRetry() {
        var attempts = 0
        compose.setContent {
            BalMitrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SyncPanel(SyncProgress("retry", 1, 0, null), LinkState.LIMITED, false) { attempts++ }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.sync_limited)).assertExists()
        compose.onNodeWithText(context.getString(R.string.sync_now)).performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, attempts) }
    }

    @Test fun syncStatusTextMaintainsContrast() {
        lateinit var colors: androidx.compose.material3.ColorScheme
        compose.setContent { BalMitrTheme { colors = androidx.compose.material3.MaterialTheme.colorScheme } }
        compose.runOnIdle {
            for ((text, background) in listOf(
                colors.onError to colors.error,
                colors.onSurface to colors.tertiaryContainer,
                colors.onPrimaryContainer to colors.primaryContainer,
                colors.onSurfaceVariant to colors.surface
            )) {
                val a = text.luminance()
                val b = background.luminance()
                val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
                org.junit.Assert.assertTrue("Sync status contrast was $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun deniedAppearsOnceAndDisablesRetry() {
        val denied = SyncProgress("denied", 0, 1, null, mapOf(("child" to "stub") to "denied"))
        compose.setContent { BalMitrTheme { SyncPanel(denied, LinkState.CONNECTED, false) {} } }
        compose.onAllNodesWithText(context.getString(R.string.sync_denied)).assertCountEquals(1)
        compose.onNodeWithText(context.getString(R.string.sync_now)).assertIsNotEnabled()
    }

    @Test fun reconnectDoesNotAnnounceSuccessBeforeAssessmentsRefresh() {
        val link = androidx.compose.runtime.mutableStateOf(LinkState.OFFLINE)
        val progress = androidx.compose.runtime.mutableStateOf(
            SyncProgress("idle", 0, 0, 1000L, assessmentsPending = true)
        )
        compose.setContent {
            BalMitrTheme {
                SyncPanel(progress.value, link.value, false) {
                    progress.value = progress.value.copy(assessmentsPending = false)
                }
            }
        }
        val action = compose.onNodeWithText(context.getString(R.string.sync_now))
        val success = compose.onNodeWithText(context.getString(R.string.design_status_synced))
        action.assertIsNotEnabled()
        compose.runOnIdle { link.value = LinkState.LIMITED }
        compose.onNodeWithText(context.getString(R.string.sync_assessments_pending)).assertExists()
        success.assertDoesNotExist()
        action.assertIsEnabled().performClick()
        success.assertExists()
        compose.onNodeWithText(context.getString(R.string.sync_assessments_pending)).assertDoesNotExist()
    }

    @Test fun runningDisablesRepeatAndDoesNotShowSuccess() {
        compose.setContent {
            BalMitrTheme { SyncPanel(SyncProgress("running", 0, 0, 1000L), LinkState.CONNECTED, false) {} }
        }
        compose.onNodeWithText(context.getString(R.string.sync_now)).assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.design_status_synced)).assertDoesNotExist()
    }

    @Test fun successfulCycleShowsTimeAndSyncedBadge() {
        compose.setContent {
            BalMitrTheme { SyncPanel(SyncProgress("idle", 0, 0, 1000L), LinkState.CONNECTED, false) {} }
        }
        compose.onNodeWithText(context.getString(R.string.design_status_synced)).assertExists()
        compose.onNodeWithText(context.getString(R.string.sync_never)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.sync_now)).assertIsEnabled()
    }

    @Test fun offlineBannerOpensSyncWithAllOutstandingChanges() {
        var opened = 0
        compose.setContent {
            BalMitrTheme {
                OfflineSyncBanner(LinkState.OFFLINE, SyncProgress("attention", 2, 1, null)) { opened++ }
            }
        }
        compose.onNodeWithText(context.getString(R.string.studio_sync_wait, 3)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.studio_sync_view)).performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test fun dashboardRequiresAnIdleConfirmedCycle() {
        val idle = SyncProgress("idle", 0, 0, 1L)
        assertEquals(SyncDisplay.CHECKING, syncDisplay(null, LinkState.CONNECTED))
        assertEquals(SyncDisplay.READY, syncDisplay(idle.copy(lastSync = null), LinkState.CONNECTED))
        assertEquals(SyncDisplay.CONFIRMED, syncDisplay(idle, LinkState.CONNECTED))
        assertEquals(SyncDisplay.OFFLINE, syncDisplay(idle, LinkState.OFFLINE))
        assertEquals(SyncDisplay.REFRESH, syncDisplay(idle.copy(assessmentsPending = true), LinkState.CONNECTED))
        assertEquals(SyncDisplay.PENDING, syncDisplay(idle.copy(pending = 2), LinkState.OFFLINE))
        assertEquals(SyncDisplay.RETRY, syncDisplay(idle.copy(phase = "retry"), LinkState.CONNECTED))
        assertEquals(SyncDisplay.FAILED, syncDisplay(idle.copy(failed = 1), LinkState.CONNECTED))
        val conflict = idle.copy(failed = 1, issues = mapOf(("child" to "test") to "conflict"))
        assertEquals(SyncDisplay.CONFLICT, syncDisplay(conflict, LinkState.CONNECTED))
        assertEquals(SyncDisplay.DENIED, syncDisplay(conflict.copy(phase = "denied"), LinkState.CONNECTED))
        assertEquals(SyncDisplay.RUNNING, syncDisplay(idle.copy(phase = "running"), LinkState.CONNECTED))
    }

    @Test fun queueConflictCannotReplaceEitherCopyWithoutVersions() {
        compose.setContent {
            BalMitrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SyncEntryCard(SyncQueueEntry("measurement", "local", "conflict"), "Synthetic")
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.studio_keep)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.studio_server)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.studio_sync_locked)).assertExists()
    }

    @Test fun dashboardRetryIsBlockedWhenOfflineBusyRunningOrDenied() {
        val retry = SyncProgress("retry", 1, 0, null)
        assertEquals(true, canStartSync(retry, LinkState.LIMITED, false))
        assertEquals(false, canStartSync(retry, LinkState.OFFLINE, false))
        assertEquals(false, canStartSync(retry, LinkState.CONNECTED, true))
        for (phase in listOf("running", "denied")) {
            assertEquals(false, canStartSync(retry.copy(phase = phase), LinkState.CONNECTED, false))
        }
    }

    @Test fun dashboardRetryUsesTheExistingSyncAction() {
        val centre = org.balmitr.app.data.CentreAccess("centre", "Synthetic")
        val state = ChildScreenState(centre = centre)
        var calls = 0
        compose.setContent {
            BalMitrTheme {
                SyncDashboard(SyncProgress("retry", 1, 0, null), LinkState.CONNECTED, state, {}) { calls++ }
            }
        }
        val retry = context.getString(R.string.retry)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(retry))
        compose.onNodeWithText(retry).performClick()
        compose.runOnIdle { assertEquals(1, calls) }
    }
}
