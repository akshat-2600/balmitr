package org.balmitr.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import android.content.res.Configuration
import java.util.Locale
import org.balmitr.app.BuildConfig
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Rule
import org.junit.Test

class AboutHelpTest {
    @get:Rule val compose = createComposeRule()

    @Test fun englishHelp() = checkHelp(Locale.ENGLISH)
    @Test fun hindiHelp() = checkHelp(Locale.forLanguageTag("hi-IN"))

    private fun checkHelp(locale: Locale) {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        val context = base.createConfigurationContext(config)
        compose.setContent {
            CompositionLocalProvider(LocalConfiguration provides config, LocalContext provides context) {
                BalMitrTheme { HelpButton() }
            }
        }
        compose.onNodeWithText(context.getString(R.string.help_title)).performClick()
        val version = context.getString(R.string.help_version, BuildConfig.VERSION_NAME)
        val back = compose.onNodeWithText(context.getString(R.string.design_back))
        compose.onNode(isDialog()).assertExists()
        back.assertIsDisplayed()
        compose.onNodeWithText(version).performScrollTo().assertIsDisplayed()
        for (resource in listOf(R.string.help_worker, R.string.help_supervisor, R.string.help_family,
            R.string.help_sync, R.string.help_access_body)) {
            compose.onNodeWithText(context.getString(resource)).performScrollTo().assertIsDisplayed()
        }
        back.assertIsDisplayed().performClick()
        compose.onNodeWithText(version).assertDoesNotExist()
    }
}
