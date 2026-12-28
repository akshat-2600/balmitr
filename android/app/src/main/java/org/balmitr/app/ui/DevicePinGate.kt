package org.balmitr.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.balmitr.app.data.local.DevicePinStore
import org.balmitr.app.data.local.PinCheck
import org.balmitr.app.data.network.SessionManager
import org.balmitr.app.R

@Composable
fun DevicePinGate(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { DevicePinStore(context) }
    val session = remember(context) { SessionManager.get(context) }
    val childModel: ChildViewModel = viewModel()
    val scope = rememberCoroutineScope()
    var configured by remember { mutableStateOf(store.isConfigured()) }
    var unlocked by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    var recovering by remember { mutableStateOf(false) }
    var recoveryPending by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var lockGeneration by remember { mutableIntStateOf(0) }
    val keyguard = remember(context) { context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
    val credentialLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val authorized = recoveryPending && result.resultCode == Activity.RESULT_OK && keyguard.isDeviceSecure && session.hasSession()
        recoveryPending = false
        recovering = authorized
        unlocked = false
        current = ""; pin = ""; confirm = ""
        message = context.getString(if (authorized) R.string.pin_recover_verified else R.string.pin_recover_cancelled)
    }

    val idle = remember(unlocked, recovering, lockGeneration) {
        IdleLock(android.os.SystemClock.elapsedRealtime())
    }
    if (unlocked || recovering) {
        fun expire() {
            if (!unlocked && !recovering) return
            unlocked = false
            recovering = false
            changing = false
            lockGeneration++
            current = ""; pin = ""; confirm = ""
            message = context.getString(R.string.idle_lock_message)
            childModel.clearSensitiveState()
        }
        DisposableEffect(context, idle) {
            val activity = context as? org.balmitr.app.MainActivity
            activity?.interactionListener = {
                if (!idle.interact(android.os.SystemClock.elapsedRealtime())) expire()
            }
            onDispose { activity?.interactionListener = null }
        }
        LaunchedEffect(idle) {
            while (true) {
                val wait = idle.remaining(android.os.SystemClock.elapsedRealtime())
                if (wait == 0L) {
                    expire()
                    break
                }
                kotlinx.coroutines.delay(wait)
            }
        }
    }

    DisposableEffect(context) {
        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            val changingConfiguration = (context as? Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP) {
                childModel.clearSensitiveState()
                if (!changingConfiguration) {
                    unlocked = false
                    changing = false
                    recovering = false
                    lockGeneration++
                    current = ""; pin = ""; confirm = ""
                }
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    if (configured && unlocked && !changing && !recovering) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                ChildScreen(onBack, childModel, onChangePin = { changing = true; message = "" }, onSignOut = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                org.balmitr.app.data.CareReminders.disable(context.applicationContext)
                                val revoked = withContext(Dispatchers.IO) { session.signOut() }
                                childModel.clearSensitiveState()
                                if (!revoked) Toast.makeText(context, R.string.auth_logout_remote_failure, Toast.LENGTH_LONG).show()
                                onBack()
                            } catch (_: Exception) {
                                Toast.makeText(context, R.string.auth_logout_error, Toast.LENGTH_LONG).show()
                            } finally { busy = false }
                        }
                    }
                })
            }
        }
    } else {
        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text(stringResource(if (!configured) R.string.pin_set_title else if (changing || recovering) R.string.pin_change_title else R.string.pin_unlock_title),
                    modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.pin_description))
                if (changing) PinField(stringResource(R.string.pin_current), current) { current = it }
                PinField(stringResource(if (changing || recovering) R.string.pin_new else R.string.pin_label), pin) { pin = it }
                if (!configured || changing || recovering) PinField(stringResource(R.string.pin_confirm), confirm) { confirm = it }
                Text(stringResource(R.string.pin_hint))
                if (message.isNotEmpty()) Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp), onClick = {
                    if (!DevicePinStore.validPin(pin) || ((!configured || changing || recovering) && pin != confirm)) {
                        message = context.getString(R.string.pin_invalid)
                    } else {
                        busy = true
                        val entered = pin
                        val old = current
                        val startedAt = lockGeneration
                        val isCreating = !configured
                        val isRecovering = recovering
                        val isChanging = changing
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    when {
                                        isCreating -> { store.create(entered); PinCheck.Accepted }
                                        isRecovering -> {
                                            check(session.hasSession() && keyguard.isDeviceSecure)
                                            store.replaceAfterDeviceAuthentication(entered); PinCheck.Accepted
                                        }
                                        isChanging -> store.change(old, entered)
                                        else -> store.verify(entered)
                                    }
                                }
                                current = ""; pin = ""; confirm = ""
                                if (lockGeneration != startedAt) {
                                    configured = store.isConfigured()
                                    unlocked = false
                                    return@launch
                                }
                                when (result) {
                                    PinCheck.Accepted -> { configured = true; unlocked = true; changing = false; recovering = false; message = "" }
                                    PinCheck.Rejected -> message = context.getString(R.string.pin_incorrect)
                                    PinCheck.Locked -> message = context.getString(R.string.pin_locked)
                                }
                            } catch (_: Exception) {
                                message = context.getString(R.string.pin_storage_error)
                            } finally { busy = false }
                        }
                    }
                }) { Text(stringResource(if (!configured) R.string.pin_set else if (changing || recovering) R.string.pin_save else R.string.pin_unlock)) }
                if (configured && !unlocked && !recovering) {
                    TextButton(enabled = !busy, onClick = {
                        @Suppress("DEPRECATION")
                        val intent = if (keyguard.isDeviceSecure) keyguard.createConfirmDeviceCredentialIntent(
                            context.getString(R.string.pin_recover_title), context.getString(R.string.pin_recover_desc)) else null
                        if (intent == null) {
                            message = context.getString(R.string.pin_recover_set_lock)
                        } else {
                            recoveryPending = true
                            try { credentialLauncher.launch(intent) } catch (_: Exception) {
                                recoveryPending = false
                                message = context.getString(R.string.pin_recover_unavailable)
                            }
                        }
                    }) { Text(stringResource(R.string.pin_forgot)) }
                }
                TextButton(enabled = !busy, onClick = {
                    current = ""; pin = ""; confirm = ""; message = ""
                    if (changing || recovering) { changing = false; recovering = false } else onBack()
                }) { Text(stringResource(if (changing || recovering) R.string.cancel else R.string.design_back)) }
            }
        }
    }
}

@Composable
private fun PinField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 8 && it.all(Char::isDigit)) onValueChange(it) },
        label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
}
