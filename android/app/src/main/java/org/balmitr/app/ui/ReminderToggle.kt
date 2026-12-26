package org.balmitr.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
internal fun ReminderToggle(scope: ChildScope) {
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
    TextButton(enabled = !busy, onClick = {
        if (enabled) {
            busy = true
            jobs.launch {
                try { CareReminders.disable(context) } finally { enabled = false; busy = false }
            }
        } else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else enable()
    }) { Text(stringResource(if (enabled) R.string.care_off else R.string.care_on)) }
    if (denied) Text(stringResource(R.string.care_denied))
}
