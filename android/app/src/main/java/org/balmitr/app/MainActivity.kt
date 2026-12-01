package org.balmitr.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import org.balmitr.app.ui.BalMitrApp
import org.balmitr.app.ui.theme.BalMitrTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BalMitrTheme { BalMitrApp() } }
    }
}
