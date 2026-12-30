package org.balmitr.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.balmitr.app.R
import org.balmitr.app.data.CareReminders
import org.balmitr.app.data.ChildScope

@Composable
internal fun ReminderToggle(scope: ChildScope, settings: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val jobs = rememberCoroutineScope()
    var enabled by remember(scope.userId) { mutableStateOf(CareReminders.enabled(context, scope.userId)) }
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    fun enable() {
        CareReminders.enable(context, scope)
        enabled = CareReminders.enabled(context, scope.userId)
        denied = false
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) enable() else denied = true
    }
    val toggle: () -> Unit = {
        if (enabled) {
            busy = true
            jobs.launch {
                try { CareReminders.disable(context) } finally { enabled = false; busy = false }
            }
        } else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else enable()
    }
    if (settings) ReminderSetting(enabled, busy, toggle)
    else TextButton(enabled = !busy, onClick = toggle) { Text(stringResource(if (enabled) R.string.care_off else R.string.care_on)) }
    if (denied) Text(stringResource(R.string.care_denied))
}

@Composable
internal fun ReminderSetting(enabled: Boolean, busy: Boolean, toggle: (() -> Unit)?) {
    val action = if (toggle == null) Modifier.semantics(mergeDescendants = true) { disabled() }
        else Modifier.toggleable(enabled, enabled = !busy, role = Role.Switch) { toggle() }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).then(action),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.studio_prefs_bell), null, Modifier.size(20.dp), tint = Ink.PrimaryTeal)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(stringResource(R.string.prefs_reminders), fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            if (toggle == null) Text(stringResource(R.string.prefs_worker_only), color = Ink.TextSecondary,
                fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(checked = enabled, onCheckedChange = null, enabled = toggle != null && !busy)
    }
}
