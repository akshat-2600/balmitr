package org.balmitr.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import org.balmitr.app.BuildConfig
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrColors as Ink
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutSheet(close: () -> Unit) {
    var help by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(if (help) R.string.help_title else R.string.prefs_about)
    val sheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
    ModalBottomSheet(
        modifier = Modifier.heightIn(max = sheetHeight),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        scrimColor = Ink.TextPrimary.copy(alpha = 0.45f),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 12.dp).size(40.dp, 4.dp)
                .background(Ink.Border, RoundedCornerShape(2.dp)))
        },
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White
    ) {
        Column(Modifier.fillMaxWidth().semantics { paneTitle = title }) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, Modifier.semantics { heading() }, fontSize = 17.sp, lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold, color = Ink.TextPrimary)
                    if (!help) Text(stringResource(R.string.help_version, BuildConfig.VERSION_NAME),
                        color = Ink.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, stringResource(R.string.awc_close),
                        Modifier.size(40.dp).background(Color(0xFFFAF8F3), RoundedCornerShape(12.dp))
                            .padding(12.dp), tint = Ink.TextSecondary)
                }
            }
            HorizontalDivider(color = Ink.Border)
            if (help) {
                HelpBody(Modifier.weight(1f, fill = false)) { help = false }
            } else {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Image(painterResource(R.drawable.studio_welcome), null,
                        Modifier.fillMaxWidth().aspectRatio(340f / 220f))
                    Text(stringResource(R.string.help_about_body), fontSize = 13.sp, lineHeight = 21.sp,
                        color = Ink.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(R.drawable.studio_prefs_info), null,
                            Modifier.padding(top = 2.dp).size(16.dp), tint = Ink.PrimaryDark)
                        Text(stringResource(R.string.prefs_school), fontSize = 13.sp, lineHeight = 19.sp,
                            color = Ink.PrimaryDark, fontWeight = FontWeight.Medium)
                    }
                    Button(onClick = { help = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Ink.PrimaryDark, contentColor = Color.White)) {
                        Text(stringResource(R.string.help_title))
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionLabel() {
    Text(stringResource(R.string.help_version, BuildConfig.VERSION_NAME), color = Ink.PrimaryDark,
        fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun AboutHelp(close: () -> Unit) {
    val title = stringResource(R.string.help_title)
    Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = Color.White) {
        Column(Modifier.safeDrawingPadding()) {
            Text(title, Modifier.padding(horizontal = 20.dp, vertical = 12.dp).semantics { heading() },
                color = Ink.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
            HorizontalDivider(color = Ink.Border)
            HelpBody(Modifier.weight(1f), close)
        }
    }
}

@Composable
private fun HelpBody(modifier: Modifier, back: () -> Unit) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        TextButton(onClick = back, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.design_back), color = Ink.PrimaryDark)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VersionLabel()
            Text(stringResource(R.string.help_scope), fontSize = 14.sp, lineHeight = 21.sp, color = Ink.TextSecondary)
            HelpTopic(R.drawable.studio_children, R.string.design_role_worker, R.string.help_worker)
            HelpTopic(R.drawable.studio_centres, R.string.design_role_supervisor, R.string.help_supervisor)
            HelpTopic(R.drawable.studio_guidance, R.string.studio_caregiver, R.string.help_family)
            HelpTopic(R.drawable.studio_sync, R.string.sync_title, R.string.help_sync)
            HelpTopic(R.drawable.studio_shield, R.string.help_access, R.string.help_access_body)
        }
    }
}

@Composable
private fun HelpTopic(icon: Int, label: Int, body: Int) {
    StudioCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(icon), null, Modifier.size(36.dp)
                .background(Ink.PrimaryTeal.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(8.dp),
                tint = Ink.PrimaryDark)
            Text(stringResource(label), Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Bold, color = Ink.TextPrimary)
        }
        Text(stringResource(body), fontSize = 14.sp, lineHeight = 22.sp, color = Ink.TextSecondary)
    }
}

@Preview(widthDp = 320, heightDp = 640, locale = "hi", fontScale = 1.5f)
@Preview(widthDp = 393, heightDp = 850)
@Composable
private fun HelpPreview() { BalMitrTheme { AboutHelp {} } }
