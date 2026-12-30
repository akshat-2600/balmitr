package org.balmitr.app.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import org.balmitr.app.data.CardText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.R
import org.balmitr.app.data.FamilyChild
import org.balmitr.app.data.Reading
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class FamilyScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun connectionBannerTracksNetworkAndCacheIndependently() {
        val host = InstrumentationRegistry.getInstrumentation().targetContext
        val link = androidx.compose.runtime.mutableStateOf(LinkState.CONNECTED)
        val cached = androidx.compose.runtime.mutableStateOf(false)
        val unreachable = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            BalMitrTheme { FamilyConnectionNotice(link.value, cached.value, unreachable.value) }
        }
        fun label(id: Int) = compose.onNodeWithText(host.getString(id))
        label(R.string.w11_offline).assertDoesNotExist()
        compose.runOnIdle { link.value = LinkState.OFFLINE }
        label(R.string.w11_offline).assertIsDisplayed()
        label(R.string.w11_cached).assertDoesNotExist()
        compose.runOnIdle { cached.value = true }
        label(R.string.w11_cached).assertIsDisplayed()
        compose.runOnIdle { link.value = LinkState.CONNECTED }
        label(R.string.w11_cached).assertIsDisplayed()
        compose.runOnIdle { cached.value = false; unreachable.value = true }
        label(R.string.w11_unreachable).assertIsDisplayed()
        compose.runOnIdle { unreachable.value = false }
        label(R.string.w11_unreachable).assertDoesNotExist()
        label(R.string.w11_cached).assertDoesNotExist()
    }

    @Test fun devanagariBaseLettersAreAvailable() {
        val paint = android.graphics.Paint()
        for (letter in "अआइईउएकखगचजटडतदनपबमयरलवसह") {
            org.junit.Assert.assertTrue(letter.toString(), paint.hasGlyph(letter.toString()))
        }
    }

    @Test fun hindi320() = render(320)
    @Test fun hindi360() = render(360)
    @Test fun hindi412() = render(412)

    private val hostContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val guidance = CardText("Synthetic title", "Reviewed example text", "https://example.org", "Reviewer")
    private val sample = FamilyChild("Test child", 20, "2026-12-01", listOf(
        Reading("2026-10-01", 8.6), Reading("2026-07-01", 8.0),
        Reading("2026-08-01", 8.2), Reading("2026-09-01", 8.4)
    ), listOf(guidance))

    @Test fun recentWindowUsesVisitDatesAndPreservesSingleReadings() {
        assertEquals(listOf(8.2, 8.4, 8.6), familyVisits(sample.growth, true).map { it.kg })
        assertEquals(4, familyVisits(sample.growth, false).size)
        assertEquals(1, familyVisits(sample.growth.take(1), true).size)
        assertTrue(familyVisits(emptyList(), false).isEmpty())
    }

    @Test fun chartSwitchesToRecentTableAndBack() {
        compose.setContent { BalMitrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { FamilyGrowth(sample.growth) }
        } }
        fun item(id: Int) = compose.onNodeWithText(hostContext.getString(id))
        item(R.string.studio_recent).performScrollTo().performClick()
        compose.onNodeWithText(hostContext.getString(R.string.family_point, 3, 3)).assertExists()
        item(R.string.studio_plot_table).performScrollTo().performClick()
        item(R.string.studio_chart).performScrollTo().performClick()
        fun arrow(id: Int) = compose.onNodeWithContentDescription(hostContext.getString(id))
        arrow(R.string.studio_plot_next).assertIsNotEnabled()
        arrow(R.string.studio_plot_prev).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(hostContext.getString(R.string.family_point, 2, 3)).assertExists()
        arrow(R.string.studio_plot_next).performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText(hostContext.getString(R.string.family_point, 3, 3)).assertExists()
    }

    @Test fun guidanceIsLimitedToSuppliedCards() {
        assertEquals(listOf(guidance), matchingGuidance(sample.guidance, "  REVIEWED "))
        assertEquals(listOf(guidance), matchingGuidance(sample.guidance, "title"))
        assertTrue(matchingGuidance(emptyList(), "").isEmpty())
        assertTrue(matchingGuidance(sample.guidance, "absent").isEmpty())
    }

    @Test fun replacingLinkedChildClearsOpenGuidance() {
        val current = androidx.compose.runtime.mutableStateOf(sample)
        compose.setContent { BalMitrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { FamilySummary(current.value) }
        } }
        compose.onNodeWithText(guidance.title).performScrollTo().performClick()
        compose.onNodeWithText(guidance.body).assertExists()
        compose.onNodeWithText(hostContext.getString(R.string.w11_source, guidance.source, guidance.reviewer)).assertExists()
        compose.runOnIdle { current.value = FamilyChild("Second child", 5, null, emptyList(), emptyList()) }
        compose.onNodeWithText(guidance.body).assertDoesNotExist()
        compose.onNodeWithText(sample.name).assertDoesNotExist()
        compose.onNodeWithText(hostContext.getString(R.string.w11_unscheduled)).assertExists()
    }

    @Test fun supportExplainsReadOnlyAccess() {
        compose.setContent { BalMitrTheme { FamilySupport() } }
        compose.onNodeWithText(hostContext.getString(R.string.family_support)).performClick()
        compose.onNodeWithText(hostContext.getString(R.string.family_safety)).assertExists()
        compose.onNodeWithText(hostContext.getString(R.string.awc_close)).performScrollTo().performClick()
        compose.onNodeWithText(hostContext.getString(R.string.family_safety)).assertDoesNotExist()
    }

    private fun render(width: Int) {
        val host = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(host.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("hi-IN"))
            screenWidthDp = width
        }
        val hindi = host.createConfigurationContext(configuration)
        val child = FamilyChild("परीक्षण", 11, null, listOf(Reading("2026-11-12", 8.2),
            Reading("2026-12-12", 8.4)), emptyList())
        compose.setContent {
            CompositionLocalProvider(LocalContext provides hindi, LocalConfiguration provides configuration,
                LocalDensity provides Density(1f, 1.25f)) {
                BalMitrTheme {
                    Column(Modifier.width(width.dp).testTag("family").verticalScroll(rememberScrollState())) { FamilySummary(child) }
                }
            }
        }
        compose.onNodeWithText(hindi.getString(R.string.w11_chart)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(hindi.getString(R.string.w11_unavailable)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(child.name).performScrollTo().assertIsDisplayed()
        val image = compose.onNodeWithTag("family").captureToImage().asAndroidBitmap()
        check(image.width == width)
        host.openFileOutput("family-hi-$width.png", 0).use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
