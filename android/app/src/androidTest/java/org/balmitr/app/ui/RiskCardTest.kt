package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
import android.content.res.Configuration
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.local.RiskEntity
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Rule
import org.junit.Test

class RiskCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun hindiAtLargeFontHasNamedActionAndTranslatedReason() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("hi-IN"))
            fontScale = 1.5f
        }
        val hindi = base.createConfigurationContext(config)
        val row = RiskEntity("centre", "child", "परीक्षण", "watch", 15, "2026-01-01", "rules",
            "fixture", "down", """[{"code":"WEIGHT_LOSS","text":"Fallback"}]""", 0L)
        compose.setContent {
            CompositionLocalProvider(LocalContext provides hindi, LocalConfiguration provides config,
                LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                BalMitrTheme {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        RiskCard(row, false) {}
                    }
                }
            }
        }
        compose.onNodeWithText("पिछली बार से वज़न घटा है").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("परीक्षण का जोखिम विवरण खोलें").performScrollTo().assertIsDisplayed()
    }

    @Test fun referralOpensOnlyOnExplicitActionFromExplanation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val row = RiskEntity("centre", "child", "Synthetic", "high", 1, null, "rules",
            "fixture", "down", "[]", 0L)
        var opened = 0
        compose.setContent { BalMitrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RiskCard(row, true, referral = { opened++ }) {}
            }
        } }
        compose.onNodeWithText(context.getString(R.string.w8_factors)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.studio_risk_disclaimer)).assertExists()
        compose.runOnIdle { org.junit.Assert.assertEquals(0, opened) }
        compose.onNodeWithText(context.getString(R.string.studio_open_referrals)).performScrollTo().performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, opened) }
    }

    @Test fun explanationIncludesAdditionalFactors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val row = RiskEntity("centre", "child", "Synthetic", "watch", 1, null, "rules",
            "fixture", "unknown", """[{"text":"One"},{"text":"Two"},{"text":"Three"},{"text":"Four"}]""", 0L)
        compose.setContent { BalMitrTheme { Column { RiskCard(row, true) {} } } }
        compose.onNodeWithText(context.getString(R.string.w8_method, "fixture")).assertExists()
        compose.onNodeWithText("Three").assertExists()
        compose.onNodeWithText("Four").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.w8_factors)).performClick()
        compose.onNodeWithText(context.getString(R.string.w8_sheet)).assertExists()
        compose.onNodeWithText(context.getString(R.string.studio_open_referrals)).assertDoesNotExist()
        compose.onNodeWithText("Four").performScrollTo().assertIsDisplayed()
    }
}
