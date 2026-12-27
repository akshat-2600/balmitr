package org.balmitr.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import org.balmitr.app.ui.BalMitrApp
import org.balmitr.app.ui.theme.BalMitrTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    internal var interactionListener: (() -> Unit)? = null

    override fun onUserInteraction() {
        super.onUserInteraction()
        interactionListener?.invoke()
    }

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(org.balmitr.app.data.Language.localized(base))
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        org.balmitr.app.data.CareReminders.accept(this, intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) org.balmitr.app.data.CareReminders.accept(this, intent)
        // Keep child information out of screenshots and recent-app previews.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { BalMitrTheme { BalMitrApp() } }
    }
}
