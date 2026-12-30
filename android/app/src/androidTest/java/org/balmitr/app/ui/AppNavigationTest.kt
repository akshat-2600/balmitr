package org.balmitr.app.ui

import android.util.Log
import androidx.activity.ComponentActivity
import org.balmitr.app.ui.theme.BalMitrTheme
import org.balmitr.app.data.network.SessionManager
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import org.balmitr.app.R
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.balmitr.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runner.Description
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    private val launchProbe = TestRule { base: Statement, _: Description ->
        object : Statement() {
            override fun evaluate() {
                Log.i("BalMitrUiTest", "activity rule: starting")
                val watchdog = Thread {
                    try {
                        Thread.sleep(15000)
                        Thread.getAllStackTraces().filterKeys {
                            it.name == "main" || it.name.startsWith("Instr:") || it.name.startsWith("JUnit")
                        }.forEach { (thread, frames) ->
                            Log.i("BalMitrUiTest", "watchdog thread=${thread.name} state=${thread.state}")
                            frames.take(24).forEach { frame ->
                                Log.i("BalMitrUiTest", "  ${frame.className}.${frame.methodName}:${frame.lineNumber}")
                            }
                        }
                    } catch (_: InterruptedException) {
                        // Test completed before the diagnostic timeout.
                    }
                }.apply { isDaemon = true; start() }
                try {
                    base.evaluate()
                } finally {
                    watchdog.interrupt()
                    Log.i("BalMitrUiTest", "activity rule: finished")
                }
            }
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(launchProbe).around(compose)

    private fun label(id: Int): String = compose.activity.getString(id)

    @Test(timeout = 60000) fun welcomeOpensSignIn() {
        compose.activityRule.scenario.onActivity { activity ->
            assertTrue((activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)
        }
        val hasSession = SessionManager.get(compose.activity.applicationContext).hasSession()
        val destination = label(if (hasSession) R.string.w11_workspace else R.string.studio_welcome)
        // Move the Compose clock through the splash delay before polling for the asynchronous session refresh.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500L)
        compose.waitUntil(5000) {
            compose.onAllNodesWithText(destination).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(destination).performScrollTo().assertIsDisplayed()
        if (!hasSession) compose.onNodeWithText(label(R.string.auth_google)).performScrollTo().assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class SignInContentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun firebaseSignInScreenCanBeOpened() {
        val host = compose.activity
        compose.setContent {
            BalMitrTheme {
                FirebaseSignInContent(false, { error("Unexpected workspace navigation") }, {})
            }
        }
        compose.onNodeWithText(host.getString(R.string.studio_welcome)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(host.getString(R.string.auth_google)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(host.getString(R.string.studio_phone)).performScrollTo().performClick()
        compose.onNodeWithText(host.getString(R.string.studio_send)).performScrollTo().assertIsDisplayed()
    }

    @Test fun phoneCountTracksDigitsAndRespectsCountrySelection() {
        val host = compose.activity
        compose.setContent { BalMitrTheme { FirebaseSignInContent(false, {}, {}) } }
        compose.onNodeWithText(host.getString(R.string.studio_phone)).performScrollTo().performClick()
        compose.onNodeWithText(host.getString(R.string.studio_number_count, 0)).assertExists()
        compose.onNodeWithContentDescription(host.getString(R.string.auth_phone))
            .performScrollTo().performTextInput("12345 67890")
        val fullCount = host.getString(R.string.studio_number_count, 10)
        compose.onNodeWithText(fullCount).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("IN +91").performScrollTo().performClick()
        compose.onNodeWithText("+977").performClick()
        compose.onNodeWithText(fullCount).assertDoesNotExist()
        compose.onNodeWithText("NP +977").assertExists()
    }

    @Test fun retainedSessionOffersWorkspaceInsteadOfLogin() {
        val host = compose.activity
        var opened = false
        compose.setContent { BalMitrTheme { FirebaseSignInContent(true, { opened = true }, {}) } }
        compose.onNodeWithText(host.getString(R.string.studio_phone)).assertDoesNotExist()
        compose.onNodeWithText(host.getString(R.string.auth_google)).assertDoesNotExist()
        compose.onNodeWithText(host.getString(R.string.w11_workspace)).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(opened) }
    }
}
