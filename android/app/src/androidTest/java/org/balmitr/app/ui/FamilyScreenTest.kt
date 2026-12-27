package org.balmitr.app.ui

import android.content.res.Configuration
import android.graphics.Bitmap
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
                    Column(Modifier.width(width.dp).testTag("family")) { FamilySummary(child) }
                }
            }
        }
        compose.onNodeWithText(hindi.getString(R.string.w11_chart)).assertIsDisplayed()
        compose.onNodeWithText(hindi.getString(R.string.w11_unavailable)).assertIsDisplayed()
        val image = compose.onNodeWithTag("family").captureToImage().asAndroidBitmap()
        check(image.width == width)
        host.openFileOutput("family-hi-$width.png", 0).use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
