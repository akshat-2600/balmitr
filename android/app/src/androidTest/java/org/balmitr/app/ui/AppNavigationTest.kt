package org.balmitr.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.balmitr.app.ui.theme.BalMitrTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun welcomeOpensPresentationOnlyLogin() {
        compose.setContent { BalMitrTheme { BalMitrApp() } }
        compose.onNodeWithText("Continue to sign in").performClick()
        compose.onNodeWithText("Username").assertIsDisplayed()
        compose.onNodeWithText("Sign-in will be available when authentication is connected.").assertIsDisplayed()
        compose.onNode(hasText("Sign in") and hasClickAction()).assertIsNotEnabled()
    }
}
