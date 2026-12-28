package org.balmitr.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import org.balmitr.app.data.Language
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme
import kotlinx.coroutines.delay

@Composable
fun BalMitrApp() {
    val navController = rememberNavController()
    val activity = LocalContext.current as? android.app.Activity
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (activity != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                HelpButton(Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = {
                    Language.select(activity, if (Language.current(activity) == "hi") "en" else "hi")
                    activity.recreate()
                }) { Text(stringResource(R.string.w11_switch)) }
            }
        }
        WorkspaceNavigation(navController, Modifier.weight(1f))
    }
}

@Composable
private fun WorkspaceNavigation(navController: androidx.navigation.NavHostController, modifier: Modifier) {
    NavHost(navController = navController, startDestination = "welcome", modifier = modifier) {
        composable("welcome") {
            WelcomeScreen()
            LaunchedEffect(Unit) {
                delay(1300)
                navController.navigate("login") { popUpTo("welcome") { inclusive = true } }
            }
        }
        composable("login") { FirebaseSignInScreen(onOpenCentres = { navController.navigate("children") }) }
        composable("children") {
            val leave: () -> Unit = {
                org.balmitr.app.data.CareReminders.consume()
                navController.popBackStack()
            }
            androidx.activity.compose.BackHandler(onBack = leave)
            DevicePinGate(onBack = leave)
        }
    }
}

@Composable
fun WelcomeScreen() {
    Scaffold { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Image(painterResource(R.drawable.balmitr_mark), contentDescription = stringResource(R.string.design_logo_description), modifier = Modifier.align(Alignment.Center).padding(bottom = 110.dp).size(78.dp))
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.design_hindi_name), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.design_tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).width(30.dp).height(4.dp).background(Color(0xFFDDB66B), RoundedCornerShape(4.dp)))
        }
    }
}

@Preview(showBackground = true, widthDp = 320)
@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 393)
@Preview(showBackground = true, widthDp = 412)
@Composable private fun WelcomePreview() { BalMitrTheme { WelcomeScreen() } }
