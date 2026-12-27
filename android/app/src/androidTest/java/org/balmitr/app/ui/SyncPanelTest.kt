package org.balmitr.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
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
}
