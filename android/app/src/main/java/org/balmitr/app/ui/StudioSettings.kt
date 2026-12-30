package org.balmitr.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.ChildScope
import org.balmitr.app.ui.components.BalMitrConfirmationDialog
import org.balmitr.app.ui.theme.BalMitrColors as Ink

@Composable
private fun SettingsLabel(icon: Int, label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Ink.PrimaryTeal)
        Text(stringResource(label), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingsAction(icon: Int, label: Int, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = action)
        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SettingsLabel(icon, label) }
        Icon(painterResource(R.drawable.studio_prefs_chevron), null, Modifier.size(16.dp), tint = Ink.TextSecondary)
    }
}

@Composable
internal fun SettingsChoice(choices: List<Int>, selected: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().background(Color(0xFFEEF3F1), RoundedCornerShape(16.dp))
        .padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.forEach { option ->
            val active = option == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if (active) Color.White else Color.Transparent)
                .selectable(active, role = Role.RadioButton) { if (!active) select(option) }
                .heightIn(min = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(option), textAlign = TextAlign.Center, fontSize = 13.sp, lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold, color = if (active) Ink.TextPrimary else Ink.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioSettings(scope: ChildScope, centreName: String?, busy: Boolean,
                            pin: () -> Unit, signOut: () -> Unit, sync: (() -> Unit)? = null) {
    var confirm by remember(scope) { mutableStateOf(false) }
    var about by remember(scope) { mutableStateOf(false) }
    val role = stringResource(when (scope.role) {
        "aww" -> R.string.design_role_worker
        "supervisor" -> R.string.design_role_supervisor
        "caregiver" -> R.string.studio_caregiver
        "admin" -> R.string.design_role_admin
        else -> R.string.studio_unavailable
    })
    Text(stringResource(R.string.studio_nav_settings), Modifier.semantics { heading() },
        fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold)
    StudioCard {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(56.dp).background(Ink.PrimaryTeal, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.studio_settings), null, Modifier.size(26.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(role, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp)
                Text(if (scope.role == "caregiver") stringResource(R.string.family_readonly)
                    else centreName ?: stringResource(R.string.design_no_centre_selected),
                    fontSize = 12.sp, lineHeight = 17.sp, color = Ink.TextSecondary)
            }
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White,
        border = BorderStroke(1.dp, Ink.Border)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            SettingsLabel(R.drawable.studio_prefs_globe, R.string.studio_language)
            Spacer(Modifier.height(10.dp))
            LanguageSwitch(fullWidth = true)
            LocalStudioLargeText.current?.let { scale ->
                Spacer(Modifier.height(22.dp))
                SettingsLabel(R.drawable.studio_prefs_type, R.string.studio_size)
                Spacer(Modifier.height(10.dp))
                SettingsChoice(listOf(R.string.studio_standard, R.string.studio_large),
                    if (scale.value) R.string.studio_large else R.string.studio_standard) {
                    scale.value = it == R.string.studio_large
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = Ink.Border)
            if (scope.role == "aww") ReminderToggle(scope, settings = true)
            else ReminderSetting(false, false, null)
            HorizontalDivider(color = Ink.Border)
            if (scope.role != "caregiver" && sync != null) {
                SettingsAction(R.drawable.studio_sync, R.string.prefs_sync, sync)
                HorizontalDivider(color = Ink.Border)
            }
            SettingsAction(R.drawable.studio_prefs_lock, R.string.prefs_lock, pin)
            HorizontalDivider(color = Ink.Border)
            SettingsAction(R.drawable.studio_prefs_info, R.string.prefs_about) { about = true }
        }
    }
    Button({ confirm = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy,
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFFF0C8C8)),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFCEAEA), contentColor = Ink.Critical)) {
        Icon(painterResource(R.drawable.studio_prefs_logout), null, Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.design_sign_out))
    }
    if (confirm) BalMitrConfirmationDialog(
        stringResource(R.string.design_sign_out), stringResource(R.string.studio_signout_check),
        stringResource(R.string.design_sign_out), stringResource(R.string.design_cancel),
        { confirm = false; signOut() }, { confirm = false })
    if (about) AboutSheet { about = false }
}
