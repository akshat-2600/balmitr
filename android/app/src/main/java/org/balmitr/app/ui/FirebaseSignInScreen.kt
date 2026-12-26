package org.balmitr.app.ui

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.balmitr.app.BuildConfig
import org.balmitr.app.R
import org.balmitr.app.data.network.SessionManager
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Firebase identity exchange and encrypted BalMitr session handling. */
@Composable
fun FirebaseSignInScreen(onOpenCentres: () -> Unit = {}) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val session = remember(context) { SessionManager.get(context) }
    var phone by rememberSaveable { mutableStateOf("") }
    var phoneMode by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var verificationRequested by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val loginViewModel: LoginViewModel = viewModel()
    val signedIn by loginViewModel.signedIn.collectAsState()
    var message by remember { mutableStateOf("") }
    val configured = FirebaseApp.getApps(context).isNotEmpty()

    LaunchedEffect(session) { loginViewModel.refresh() }

    fun exchangeFirebaseUser() {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
        if (user == null) {
            busy = false
            message = "Firebase sign-in failed. Please try again."
            return
        }
        user.getIdToken(true).addOnCompleteListener { task ->
            val idToken = if (task.isSuccessful) task.result?.token else null
            if (!task.isSuccessful || idToken.isNullOrEmpty()) {
                auth.signOut()
                busy = false
                message = "Could not obtain a Firebase token."
                return@addOnCompleteListener
            }
            scope.launch {
                message = try {
                    withContext(Dispatchers.IO) { exchangeFirebaseToken(idToken, session) }
                } catch (_: Exception) {
                    "Could not reach the BalMitr backend. Check its address and network connection."
                } finally {
                    auth.signOut()
                    busy = false
                }
                loginViewModel.refresh()
            }
        }
    }

    fun signInWithPhone(credential: PhoneAuthCredential) {
        FirebaseAuth.getInstance().signInWithCredential(credential).addOnCompleteListener { task ->
            if (task.isSuccessful) exchangeFirebaseUser()
            else {
                busy = false
                message = phoneVerificationError(task.exception)
            }
        }
    }

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            verificationRequested = false
            busy = true
            signInWithPhone(credential)
        }

        override fun onVerificationFailed(error: FirebaseException) {
            verificationRequested = false
            busy = false
            message = phoneVerificationError(error)
        }

        override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
            verificationId = id
            busy = false
            message = "Enter the verification code. Test numbers use the code configured in Firebase."
        }

        override fun onCodeAutoRetrievalTimeOut(id: String) {
            verificationId = id
            verificationRequested = false
            busy = false
        }
    }

    fun requestPhoneVerification() {
        if (activity == null) {
            verificationRequested = false
            busy = false
            message = "Phone verification needs an active screen. Reopen the app and try again."
            return
        }
        try {
            busy = true
            val auth = FirebaseAuth.getInstance()
            auth.useAppLanguage()
            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phone).setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity).setCallbacks(callbacks).build()
            PhoneAuthProvider.verifyPhoneNumber(options)
        } catch (_: IllegalArgumentException) {
            verificationRequested = false
            busy = false
            message = "Phone verification could not start. Check the number and try again."
        }
    }

    // Firebase detaches callbacks when an activity stops. Reattach after a
    // browser/reCAPTCHA interruption or activity recreation, as documented.
    val resumeVerification by rememberUpdatedState(newValue = {
        if (verificationRequested && configured && phone.isNotBlank()) requestPhoneVerification()
    })
    DisposableEffect(activity) {
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) resumeVerification()
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.balmitr_mark), contentDescription = stringResource(R.string.design_logo_description), modifier = Modifier.size(44.dp))
                Text(stringResource(R.string.auth_need_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.design_welcome), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.design_welcome_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            if (!configured) Text(stringResource(R.string.auth_not_configured))
            if (signedIn) {
                Text(stringResource(R.string.auth_signed_in))
                Button(enabled = !busy, onClick = onOpenCentres) { Text(stringResource(R.string.auth_open_centres)) }
                Button(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        message = try {
                            org.balmitr.app.data.CareReminders.disable(context.applicationContext)
                            val revoked = withContext(Dispatchers.IO) { session.signOut() }
                            if (revoked) "Signed out." else "Signed out locally; the server session could not be revoked."
                        } catch (_: Exception) {
                            "Could not complete sign-out. Please try again."
                        }
                        loginViewModel.refresh()
                        busy = false
                    }
                }) { Text(stringResource(R.string.design_sign_out)) }
            }
            if (!signedIn && !phoneMode) Button(enabled = configured && !busy && activity != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp), onClick = {
                val webClientId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                if (webClientId == 0) {
                    message = "Google sign-in is not configured for this app."
                } else {
                    busy = true
                    message = ""
                    scope.launch {
                        try {
                            val option = GetGoogleIdOption.Builder().setServerClientId(context.getString(webClientId))
                                .setFilterByAuthorizedAccounts(false).build()
                            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                            val credential = CredentialManager.create(context).getCredential(activity!!, request).credential
                            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                busy = false
                                message = "No Google account was selected."
                            } else {
                                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                                FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                                    .addOnCompleteListener { task ->
                                        if (task.isSuccessful) exchangeFirebaseUser()
                                        else { busy = false; message = "Google sign-in failed. Please try again." }
                                    }
                            }
                        } catch (_: Exception) {
                            busy = false
                            message = "Google sign-in was cancelled or unavailable."
                        }
                    }
                }
            }) { Text(stringResource(R.string.auth_google)) }
            if (!signedIn) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(enabled = !busy, onClick = { phoneMode = !phoneMode; message = "" }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp)) {
                    Text(stringResource(if (phoneMode) R.string.auth_other_options else R.string.auth_phone_option))
                }
            }
            if (!signedIn && phoneMode) {
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.auth_sms_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(stringResource(R.string.auth_phone)) }, singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp))
            Spacer(Modifier.height(8.dp))
            Button(enabled = configured && !busy && !signedIn && activity != null, onClick = {
                if (!phone.matches(Regex("\\+[1-9][0-9]{7,14}"))) {
                    message = "Enter a phone number with country code, for example +91..."
                } else {
                    verificationId = null
                    code = ""
                    message = ""
                    verificationRequested = true
                    requestPhoneVerification()
                }
            }) { Text(stringResource(R.string.auth_send_code)) }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text(stringResource(R.string.auth_code)) }, singleLine = true, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp))
            Spacer(Modifier.height(8.dp))
            Button(enabled = configured && !busy && !signedIn && verificationId != null, onClick = {
                val id = verificationId
                if (id == null || code.isBlank()) message = "Enter the verification code."
                else { busy = true; signInWithPhone(PhoneAuthProvider.getCredential(id, code.trim())) }
            }) { Text(stringResource(R.string.auth_verify_code)) }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.auth_approval_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (message.isNotEmpty()) Text(message)
        }
    }
}

internal fun phoneVerificationError(error: Exception?): String {
    val explanation = when (error) {
        is FirebaseAuthMissingActivityForRecaptchaException -> "The verification screen is unavailable. Reopen the app and try again."
        is FirebaseAuthInvalidCredentialsException -> "The phone number or verification code is invalid or expired."
        is FirebaseTooManyRequestsException -> "Too many attempts or quota reached. Try again later."
        is FirebaseNetworkException -> "Network unavailable. Check your internet connection."
        else -> "Phone verification failed. Check Firebase phone sign-in settings."
    }
    // Only surface a bounded provider error code, never its message, OTP or number.
    val errorCode = (error as? FirebaseAuthException)?.errorCode
    return if (errorCode != null && errorCode.matches(Regex("[A-Z0-9_]{1,80}")))
        "$explanation ($errorCode)" else explanation
}

private fun exchangeFirebaseToken(idToken: String, session: SessionManager): String {
    val url = BuildConfig.BASE_URL + "auth/firebase/"
    // Debug-only local connections: emulator loopback or USB adb reverse.
    val localDebug = BuildConfig.DEBUG && (url.startsWith("http://10.0.2.2:8000/") ||
        url.startsWith("http://127.0.0.1:8000/"))
    require(url.startsWith("https://") || localDebug)
    val request = Request.Builder().url(url)
        .post(JSONObject().put("id_token", idToken).toString().toRequestBody("application/json".toMediaType())).build()
    OkHttpClient().newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (response.code == 200) {
            return if (session.accept(body)) "Signed in on this device."
            else "Could not save the session. Sign out of an existing session and try again."
        }
        return authExchangeMessage(response.code, body)
    }
}

internal fun authExchangeMessage(status: Int, body: String): String = when (status) {
    202 -> {
        val requestId = try { JSONObject(body).optString("request_id") } catch (_: org.json.JSONException) { "" }
        if (requestId.matches(Regex("[0-9a-fA-F-]{36}")))
            "Approval required. Request ID: $requestId. Give this ID to your administrator."
        else "The backend returned an invalid approval response (HTTP 202)."
    }
    200 -> "Identity approved."
    else -> "Sign-in could not be completed (HTTP $status)."
}
