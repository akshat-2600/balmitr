package org.balmitr.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import org.balmitr.app.BuildConfig
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme

@Composable
internal fun HelpButton(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }) { Text(stringResource(R.string.help_title)) }
    }
    if (open) {
        // Dialog creates a separate composition. Keep the language of the launching screen.
        val screenContext = LocalContext.current
        val screenConfiguration = LocalConfiguration.current
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(
            usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn
        )) {
            CompositionLocalProvider(
                LocalContext provides screenContext,
                LocalConfiguration provides screenConfiguration
            ) {
                AboutHelp { open = false }
            }
        }
    }
}

@Composable
private fun AboutHelp(close: () -> Unit) {
    val title = stringResource(R.string.help_title)
    Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
            TextButton(onClick = close) { Text(stringResource(R.string.design_back)) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.help_version, BuildConfig.VERSION_NAME),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.help_scope))
                for ((label, body) in listOf(
                    R.string.design_role_worker to R.string.help_worker,
                    R.string.design_role_supervisor to R.string.help_supervisor,
                    R.string.w11_family to R.string.help_family,
                    R.string.sync_title to R.string.help_sync,
                    R.string.help_access to R.string.help_access_body
                )) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(label), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Preview(widthDp = 320, heightDp = 640, locale = "hi", fontScale = 1.5f)
@Preview(widthDp = 393, heightDp = 850)
@Composable
private fun HelpPreview() { BalMitrTheme { AboutHelp {} } }
