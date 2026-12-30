package org.balmitr.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val preferences = androidx.compose.runtime.remember(context) {
        context.getSharedPreferences("interface", android.content.Context.MODE_PRIVATE)
    }
    val large = androidx.compose.runtime.remember(preferences) {
        androidx.compose.runtime.mutableStateOf(preferences.getBoolean("large_text", false))
    }
    androidx.compose.runtime.LaunchedEffect(large.value) {
        if (preferences.getBoolean("large_text", false) != large.value)
            preferences.edit().putBoolean("large_text", large.value).apply()
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scaled = androidx.compose.runtime.remember(density, large.value) {
        if (large.value) androidx.compose.ui.unit.Density(density.density, density.fontScale * 1.18f) else density
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStudioLargeText provides large, androidx.compose.ui.platform.LocalDensity provides scaled
    ) {
        WorkspaceNavigation(navController, Modifier.fillMaxSize().statusBarsPadding())
    }
}

@Composable
private fun WorkspaceNavigation(navController: androidx.navigation.NavHostController, modifier: Modifier) {
    NavHost(navController = navController, startDestination = "welcome", modifier = modifier) {
        composable("welcome") {
            fun proceed() {
                if (navController.currentDestination?.route == "welcome") {
                    navController.navigate("login") { popUpTo("welcome") { inclusive = true } }
                }
            }
            WelcomeScreen { proceed() }
            LaunchedEffect(Unit) { delay(1300); proceed() }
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
fun WelcomeScreen(onContinue: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(Color(0xFF065C57)).navigationBarsPadding()
        .studioEnter(Unit).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.studio_demo_notice), modifier = Modifier.align(Alignment.End),
            color = Color.White.copy(alpha = .75f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Brand(light = true, splash = true)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.studio_splash), Modifier.widthIn(max = 240.dp), textAlign = TextAlign.Center,
                fontSize = 14.sp, lineHeight = 22.sp, color = Color.White.copy(alpha = .85f))
        }
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(Color.White, Color(0xFF065C57))) {
            Text(stringResource(R.string.studio_continue), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.studio_not_official), color = Color.White.copy(alpha = .7f),
            fontSize = 11.sp, lineHeight = 16.5.sp, textAlign = TextAlign.Center)
    }
}

@Preview(showBackground = true, widthDp = 320)
@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 393)
@Preview(showBackground = true, widthDp = 412)
@Composable private fun WelcomePreview() { BalMitrTheme { WelcomeScreen() } }
