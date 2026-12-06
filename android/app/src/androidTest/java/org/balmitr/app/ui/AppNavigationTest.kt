package org.balmitr.app.ui

import android.util.Log
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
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

    @Test(timeout = 60000) fun welcomeOpensSignIn() {
        compose.waitUntil(5000) { compose.onAllNodesWithText("Welcome back").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Welcome back").assertIsDisplayed()
        compose.onNodeWithText("Continue with Google").assertIsDisplayed()
    }

    @Test(timeout = 60000) fun firebaseSignInScreenCanBeOpened() {
        compose.activityRule.scenario.onActivity { activity ->
            assertTrue((activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)
        }
        Log.i("BalMitrUiTest", "navigation: opening login")
        compose.waitUntil(5000) { compose.onAllNodesWithText("Continue with phone").fetchSemanticsNodes().isNotEmpty() }
        Log.i("BalMitrUiTest", "navigation: checking Google button")
        compose.onNodeWithText("Continue with Google").assertIsDisplayed()
        Log.i("BalMitrUiTest", "navigation: checking phone button")
        compose.onNodeWithText("Continue with phone").performClick()
        compose.onNodeWithText("Send code").assertIsDisplayed()
        Log.i("BalMitrUiTest", "navigation: completed")
    }
}
