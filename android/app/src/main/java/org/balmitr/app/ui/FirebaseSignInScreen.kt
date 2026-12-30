package org.balmitr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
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
    val loginViewModel: LoginViewModel = viewModel()
    val signedIn by loginViewModel.signedIn.collectAsState()
    LaunchedEffect(loginViewModel) { loginViewModel.refresh() }
    val reminder by org.balmitr.app.data.CareReminders.destination.collectAsState()
    LaunchedEffect(reminder, signedIn) {
        if (reminder != null && signedIn) onOpenCentres()
    }

    FirebaseSignInContent(signedIn, onOpenCentres, loginViewModel::refresh)
}

@Composable
internal fun FirebaseSignInContent(
    signedIn: Boolean,
    onOpenCentres: () -> Unit,
    refreshSession: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val session = remember(context) { SessionManager.get(context) }
    var phone by rememberSaveable { mutableStateOf("") }
    var phoneMode by rememberSaveable { mutableStateOf(false) }
    var otpError by remember { mutableStateOf<Int?>(null) }
    var code by remember { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var verificationRequested by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val configured = FirebaseApp.getApps(context).isNotEmpty()

    fun exchangeFirebaseUser() {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
        if (user == null) {
            busy = false
            message = context.getString(R.string.w11_auth_firebase)
            return
        }
        user.getIdToken(true).addOnCompleteListener { task ->
            val idToken = if (task.isSuccessful) task.result?.token else null
            if (!task.isSuccessful || idToken.isNullOrEmpty()) {
                auth.signOut()
                busy = false
                message = context.getString(R.string.w11_auth_token)
                return@addOnCompleteListener
            }
            scope.launch {
                message = try {
                    withContext(Dispatchers.IO) { exchangeFirebaseToken(context, idToken, session) }.also { pending = it.pending }.text
                } catch (_: Exception) {
                    context.getString(R.string.w11_auth_connection)
                } finally {
                    auth.signOut()
                    busy = false
                }
                refreshSession()
            }
        }
    }

    fun signInWithPhone(credential: PhoneAuthCredential) {
        FirebaseAuth.getInstance().signInWithCredential(credential).addOnCompleteListener { task ->
            if (task.isSuccessful) exchangeFirebaseUser()
            else {
                busy = false
                otpError = when ((task.exception as? FirebaseAuthException)?.errorCode) {
                    "ERROR_SESSION_EXPIRED" -> R.string.studio_otp_expired
                    "ERROR_INVALID_VERIFICATION_CODE" -> R.string.studio_otp_wrong
                    else -> null
                }
                message = phoneVerificationError(context, task.exception)
            }
        }
    }

    var resendAt by rememberSaveable { mutableLongStateOf(0L) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    fun callbacks(request: Int) = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            if (request != generation || !verificationRequested) return
            verificationRequested = false
            busy = true
            signInWithPhone(credential)
        }

        override fun onVerificationFailed(error: FirebaseException) {
            if (request != generation || !verificationRequested) return
            verificationRequested = false
            busy = false
            message = phoneVerificationError(context, error)
        }

        override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
            if (request != generation || !verificationRequested) return
            resendAt = android.os.SystemClock.elapsedRealtime() + 28_000L
            verificationId = id
            busy = false
            message = context.getString(R.string.w11_auth_enter_code)
        }

        override fun onCodeAutoRetrievalTimeOut(id: String) {
            if (request != generation || !verificationRequested) return
            verificationId = id
            verificationRequested = false
            busy = false
        }
    }

    fun requestPhoneVerification() {
        if (activity == null) {
            verificationRequested = false
            busy = false
            message = context.getString(R.string.w11_auth_screen)
            return
        }
        try {
            busy = true
            val auth = FirebaseAuth.getInstance()
            auth.useAppLanguage()
            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phone).setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity).setCallbacks(callbacks(generation)).build()
            PhoneAuthProvider.verifyPhoneNumber(options)
        } catch (_: IllegalArgumentException) {
            verificationRequested = false
            busy = false
            message = context.getString(R.string.w11_auth_phone_start)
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

    fun google() {
                val webClientId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                if (webClientId == 0) {
                    message = context.getString(R.string.w11_auth_google_setup)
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
                                message = context.getString(R.string.w11_auth_google_select)
                            } else {
                                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                                FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                                    .addOnCompleteListener { task ->
                                        if (task.isSuccessful) exchangeFirebaseUser()
                                        else { busy = false; message = context.getString(R.string.w11_auth_google_error) }
                                    }
                            }
                        } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
                            busy = false
                            message = context.getString(R.string.w11_auth_google_cancel)
                        } catch (cancelledRequest: kotlinx.coroutines.CancellationException) {
                            throw cancelledRequest
                        } catch (_: Exception) {
                            busy = false
                            message = context.getString(R.string.w11_auth_google_error)
                        }
                    }
                }

    }

    var country by rememberSaveable { mutableStateOf("+91") }
    var menu by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(resendAt) {
        do {
            seconds = ((resendAt - android.os.SystemClock.elapsedRealtime() + 999L) / 1000L).coerceIn(0L, 28L).toInt()
            if (seconds > 0) kotlinx.coroutines.delay(250L)
        } while (seconds > 0)
    }
    fun send() {
        if (!phone.matches(Regex("\\+[1-9][0-9]{7,14}"))) {
            message = context.getString(R.string.w11_auth_number)
            return
        }
        otpError = null
        code = ""
        message = ""
        generation++
        verificationRequested = true
        requestPhoneVerification()
    }
    val verifying = phoneMode && verificationId != null
    fun previous() {
        otpError = null
        generation++
        verificationRequested = false
        if (pending) { pending = false; phoneMode = false; verificationId = null; code = ""; message = ""; return }
        if (verifying) {
            verificationId = null
            verificationRequested = false
            code = ""
        } else phoneMode = false
        message = ""
    }
    androidx.activity.compose.BackHandler(!signedIn && (phoneMode || pending) && !busy) { previous() }
    val cancelled = message == stringResource(R.string.w11_auth_google_cancel)
    val shape = RoundedCornerShape(16.dp)
    val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()
            .studioEnter(Triple(signedIn, phoneMode, verifying))
            .verticalScroll(key(phoneMode, verifying, pending, signedIn, busy, cancelled) { rememberScrollState() }).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!busy && !cancelled) {
                if (phoneMode && !signedIn && !pending) {
                    StudioBack(::previous)
                    Spacer(Modifier.height(2.dp))
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Brand()
                    if (!pending) LanguageSwitch()
                    else Text(stringResource(R.string.studio_review_pending), color = Color(0xFFA96508), fontSize = 12.sp)
                }
            }
            if (!configured) Text(stringResource(R.string.auth_not_configured))
            if (signedIn) {
                Text(stringResource(R.string.auth_signed_in))
                Button(enabled = !busy, onClick = onOpenCentres) { Text(stringResource(R.string.w11_workspace)) }
                Button(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        message = try {
                            org.balmitr.app.data.CareReminders.disable(context.applicationContext)
                            val revoked = withContext(Dispatchers.IO) { session.signOut() }
                            if (revoked) context.getString(R.string.w11_auth_signed_out) else context.getString(R.string.w11_auth_local_logout)
                        } catch (_: Exception) {
                            context.getString(R.string.w11_auth_logout)
                        }
                        refreshSession()
                        busy = false
                    }
                }) { Text(stringResource(R.string.design_sign_out)) }
            }

            else if (pending) {
                StudioAccess(AccessStep.Pending, message, back = ::previous)
            } else if (busy) {
                Column(Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Brand()
                    Surface(Modifier.size(80.dp), shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.dp, Color(0xFFDCE5E1)), color = Color.White) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(72.dp), strokeWidth = 3.dp)
                            if (!phoneMode) Image(painterResource(R.drawable.studio_google), null, Modifier.size(28.dp))
                        }
                    }
                    Text(stringResource(if (phoneMode) R.string.studio_checking else R.string.studio_signing),
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (!phoneMode) Text(stringResource(R.string.studio_account_check),
                        Modifier.widthIn(max = 260.dp), fontSize = 13.5.sp, lineHeight = 22.sp,
                        color = Color(0xFF536764), textAlign = TextAlign.Center)
                }
            } else if (!phoneMode) {
                if (cancelled) {
                    StudioBack { message = "" }
                    Surface(Modifier.size(64.dp).align(Alignment.CenterHorizontally),
                        shape = RoundedCornerShape(24.dp), color = Color(0xFFFEF4E2),
                        border = BorderStroke(1.dp, Color(0xFFF0D5A3))) {
                        Box(contentAlignment = Alignment.Center) { Text("⊗", fontSize = 32.sp, color = Color(0xFFA96508)) }
                    }
                }
                if (!cancelled) Image(painterResource(R.drawable.studio_welcome), null,
                    Modifier.padding(top = 8.dp, bottom = 12.dp).fillMaxWidth().aspectRatio(340f / 220f))
                Text(stringResource(if (cancelled) R.string.studio_cancelled else R.string.studio_welcome),
                    Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 4.dp).widthIn(max = 332.dp), textAlign = TextAlign.Center, fontWeight = if (cancelled) FontWeight.Bold else FontWeight.ExtraBold,
                    fontSize = if (cancelled) 22.sp else 25.sp, lineHeight = 30.sp, letterSpacing = (-.625).sp,
                    style = MaterialTheme.typography.headlineSmall.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading))
                Text(stringResource(if (cancelled) R.string.studio_retry_hint else R.string.studio_intro),
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = if (cancelled) 280.dp else 310.dp),
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp, lineHeight = 22.75.sp)
                Surface(Modifier.padding(top = 8.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                    color = if (cancelled) Color.Transparent else Color.White,
                    border = if (cancelled) null else BorderStroke(1.dp, Color(0xFFDCE5E1))) {
                    Column(Modifier.padding(if (cancelled) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = ::google, enabled = configured && activity != null,
                            modifier = wide, shape = shape, border = BorderStroke(1.dp, Color(0xFFC9D6D1))) {
                            Image(painterResource(R.drawable.studio_google), null, Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(if (cancelled) R.string.studio_retry_google else R.string.auth_google),
                                fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        if (!cancelled) Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(Modifier.weight(1f), color = Color(0xFFEEF3F1))
                            Text(stringResource(R.string.studio_or), fontSize = 11.5.sp, color = Color(0xFF7E908D))
                            HorizontalDivider(Modifier.weight(1f), color = Color(0xFFEEF3F1))
                        }
                        Button(onClick = { phoneMode = true; message = "" }, modifier = wide, shape = shape) {
                            Icon(painterResource(R.drawable.studio_phone), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.studio_phone), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                        if (cancelled) TextButton({ message = "" }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.studio_return_welcome))
                        } else {
                            Text(stringResource(R.string.studio_not_official), Modifier.fillMaxWidth().padding(top = 4.dp),
                                textAlign = TextAlign.Center, color = Color(0xFF536764), fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                    }
                }
            } else {
                Text(stringResource(if (verifying) R.string.studio_otp else R.string.studio_number),
                    fontSize = 23.sp, lineHeight = 31.sp, letterSpacing = (-.46).sp, fontWeight = FontWeight.ExtraBold)
                if (!verifying) {
                    Text(stringResource(R.string.auth_sms_note), fontSize = 13.5.sp,
                        lineHeight = 22.sp, color = Color(0xFF536764))
                    val digits = phone.removePrefix(country)
                    val complete = country == "+91" && digits.length == 10
                    val fieldLabel = stringResource(R.string.auth_phone)
                    Text(fieldLabel, Modifier.padding(top = 12.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            OutlinedButton({ menu = true }, Modifier.heightIn(min = 54.dp), shape = shape,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF172B2A)),
                                border = BorderStroke(1.dp, Color(0xFFDCE5E1))) {
                                Text(when (country) {
                                    "+91" -> "IN +91"
                                    "+977" -> "NP +977"
                                    else -> "BD +880"
                                }, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Default.ArrowDropDown, null, Modifier.size(20.dp))
                            }
                            DropdownMenu(menu, { menu = false }) {
                                listOf("+91", "+977", "+880").forEach { prefix ->
                                    DropdownMenuItem({ Text(prefix) }, {
                                        phone = prefix + phone.removePrefix(country)
                                        country = prefix
                                        menu = false
                                    })
                                }
                            }
                        }
                        OutlinedTextField(digits, { value ->
                            phone = country + value.filter { it in '0'..'9' }.take(16 - country.length)
                        }, Modifier.weight(1f).semantics { contentDescription = fieldLabel }, singleLine = true, shape = shape,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                                focusedBorderColor = if (complete) Color(0xFF237A50) else Color(0xFF087F78),
                                unfocusedBorderColor = if (complete) Color(0xFF237A50) else Color(0xFFDCE5E1)),
                            trailingIcon = if (complete) {
                                { Icon(Icons.Default.CheckCircle, null, Modifier.size(20.dp), tint = Color(0xFF237A50)) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    }
                    if (country == "+91") Text(stringResource(R.string.studio_number_count, digits.length),
                        fontSize = 12.sp, color = Color(0xFF536764))
                    Button(onClick = ::send, enabled = configured && activity != null,
                        modifier = Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 48.dp), shape = shape) {
                        Text(stringResource(R.string.studio_send))
                    }
                } else {
                    Text(stringResource(R.string.studio_sent_to, phone), fontSize = 14.sp)
                    CodeCells(code, otpError != null) {
                        code = it
                        if (otpError == R.string.studio_otp_wrong) { otpError = null; message = "" }
                    }
                    otpError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleMedium) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(::previous) { Text(stringResource(R.string.studio_change)) }
                        if (otpError != R.string.studio_otp_expired) {
                            TextButton(onClick = ::send, enabled = seconds == 0 && configured && activity != null) {
                                Text(if (seconds == 0) stringResource(R.string.studio_resend)
                                    else stringResource(R.string.studio_resend_in, seconds))
                            }
                        }
                    }
                    if (otpError == R.string.studio_otp_expired) {
                        Button(onClick = ::send, enabled = seconds == 0 && configured && activity != null,
                            modifier = wide, shape = shape) {
                            Text(if (seconds == 0) stringResource(R.string.studio_new_code)
                                else stringResource(R.string.studio_resend_in, seconds))
                        }
                    } else Button(enabled = configured && code.length == 6, modifier = wide, shape = shape, onClick = {
                        val id = verificationId
                        if (id == null || code.isBlank()) message = context.getString(R.string.w11_auth_otp)
                        else { verificationRequested = false; busy = true; signInWithPhone(PhoneAuthProvider.getCredential(id, code.trim())) }
                    }) { Text(stringResource(R.string.studio_verify)) }

                }
            }
            if (message.isNotEmpty() && !cancelled && !pending) StudioCard {
                Text(message, color = MaterialTheme.colorScheme.onSurface)
            }
            if (!phoneMode && !busy && !cancelled && !pending && !signedIn)
                Text(stringResource(R.string.auth_approval_note), Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center, fontSize = 11.sp, lineHeight = 16.sp, color = Color(0xFF536764))
            if (signedIn) HelpButton()
        }
    }
}

@Composable
private fun CodeCells(code: String, invalid: Boolean, update: (String) -> Unit) {
    val label = stringResource(R.string.auth_code)
    BasicTextField(code, { update(it.filter { c -> c in '0'..'9' }.take(6)) },
        Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
        decorationBox = { input ->
            Box {
                Box(Modifier.matchParentSize().alpha(0f)) { input() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(6) { i ->
                        Surface(Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp),
                            color = if (invalid) Color(0xFFFFF0F0) else Color.White,
                            border = BorderStroke(1.dp, if (invalid) Color(0xFFB53737) else if (i == code.length) MaterialTheme.colorScheme.primary
                                else Color(0xFFDCE5E1))) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(if (i < code.length) "•" else "", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                    color = if (invalid) Color(0xFFB53737) else Color(0xFF172B2A))
                            }
                        }
                    }
                }
            }
        })
}

internal fun phoneVerificationError(context: android.content.Context, error: Exception?): String {
    val explanation = when (error) {
        is FirebaseAuthMissingActivityForRecaptchaException -> context.getString(R.string.w11_auth_recaptcha)
        is FirebaseAuthInvalidCredentialsException -> context.getString(R.string.w11_auth_invalid)
        is FirebaseTooManyRequestsException -> context.getString(R.string.w11_auth_quota)
        is FirebaseNetworkException -> context.getString(R.string.w11_auth_network)
        else -> context.getString(R.string.w11_auth_phone_error)
    }
    // Only surface a bounded provider error code, never its message, OTP or number.
    val errorCode = (error as? FirebaseAuthException)?.errorCode
    return if (errorCode != null && errorCode.matches(Regex("[A-Z0-9_]{1,80}")))
        "$explanation ($errorCode)" else explanation
}

private data class ExchangeNotice(val text: String, val pending: Boolean = false)

private fun exchangeFirebaseToken(context: android.content.Context, idToken: String, session: SessionManager): ExchangeNotice {
    val url = BuildConfig.BASE_URL + "auth/firebase/"
    // Debug-only local connections: emulator loopback or USB adb reverse.
    val localDebug = BuildConfig.DEBUG && (url.startsWith("http://10.0.2.2:8000/") ||
        url.startsWith("http://127.0.0.1:8000/"))
    require(url.startsWith("https://") || localDebug)
    val request = Request.Builder().url(url).header("Accept-Language", org.balmitr.app.data.Language.current(context))
        .post(JSONObject().put("id_token", idToken).toString().toRequestBody("application/json".toMediaType())).build()
    OkHttpClient().newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (response.code == 200) {
            return ExchangeNotice(if (session.accept(body)) context.getString(R.string.w11_auth_signed_in)
            else context.getString(R.string.w11_auth_session_save))
        }
        val text = authExchangeMessage(context, response.code, body)
        return ExchangeNotice(text, response.code == 202 && text != context.getString(R.string.w11_auth_invalid_response))
    }
}

internal fun authExchangeMessage(context: android.content.Context, status: Int, body: String): String = when (status) {
    202 -> {
        val requestId = try { JSONObject(body).optString("request_id") } catch (_: org.json.JSONException) { "" }
        if (requestId.matches(Regex("[0-9a-fA-F-]{36}")))
            context.getString(R.string.w11_auth_approval, requestId)
        else context.getString(R.string.w11_auth_invalid_response)
    }
    200 -> context.getString(R.string.w11_auth_approved)
    else -> context.getString(R.string.w11_auth_http, status)
}
