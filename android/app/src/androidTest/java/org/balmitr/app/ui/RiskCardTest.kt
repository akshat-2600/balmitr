package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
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

    @Test fun explanationIncludesAdditionalFactors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val row = RiskEntity("centre", "child", "Synthetic", "watch", 1, null, "rules",
            "fixture", "unknown", """[{"text":"One"},{"text":"Two"},{"text":"Three"}]""", 0L)
        compose.setContent { BalMitrTheme { Column { RiskCard(row, true) {} } } }
        compose.onNodeWithText(context.getString(R.string.w8_method, "fixture")).assertExists()
        compose.onNodeWithText(context.getString(R.string.w8_factors)).performClick()
        compose.onNodeWithText("Three").assertExists()
    }
}
