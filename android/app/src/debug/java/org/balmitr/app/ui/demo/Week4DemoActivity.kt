package org.balmitr.app.ui.demo

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.balmitr.app.ui.theme.BalMitrTheme
import java.util.Calendar
import java.util.Locale

/** Debug-only, in-memory preview; never reads real sessions or child records. */
class Week4DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BalMitrTheme { Week4Demo() } }
    }
}

@SuppressLint("SetTextI18n")
@Composable
fun Week4Demo() {
    var page by remember { mutableStateOf("roles") }
    var role by remember { mutableStateOf("") }
    var children by remember { mutableStateOf(listOf("Sample child")) }
    var draft by remember { mutableStateOf(DemoRegistration()) }
    var errors by remember { mutableStateOf(emptySet<String>()) }
    var notice by remember { mutableStateOf("") }
    val context = LocalContext.current
    BackHandler(enabled = page != "roles") {
        page = when (page) { "register" -> "children"; "children", "password" -> "home"; else -> "roles" }
    }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("UI demonstration only", style = MaterialTheme.typography.titleLarge)
            Text("Sample data only. Do not enter real child or account information.")
            Spacer(Modifier.height(16.dp))
            when (page) {
                "roles" -> {
                    Text("Choose a sample role")
                    Button(onClick = { role = "AWW"; page = "home" }) { Text("AWW demo") }
                    Button(onClick = { role = "Supervisor"; page = "home" }) { Text("Supervisor demo") }
                }
                "home" -> {
                    Text("$role home", style = MaterialTheme.typography.headlineSmall)
                    Text("Sample centre")
                    Button(onClick = { page = "children" }) { Text("Children") }
                    Button(onClick = { page = "password" }) { Text("Change password demo") }
                    TextButton(onClick = { page = "roles" }) { Text("Back") }
                }
                "children" -> {
                    Text("Children — sample list", style = MaterialTheme.typography.headlineSmall)
                    if (children.isEmpty()) Text("No sample children")
                    children.forEach { Text(it, modifier = Modifier.padding(vertical = 8.dp)) }
                    if (role == "AWW") Button(onClick = { draft = DemoRegistration(); errors = emptySet(); page = "register" }) { Text("Register sample child") }
                    TextButton(onClick = { page = "home" }) { Text("Back") }
                }
                "register" -> {
                    Text("Register sample child", style = MaterialTheme.typography.headlineSmall)
                    DemoField("Name", draft.name, { draft = draft.copy(name = it) }, "name" in errors)
                    OutlinedTextField(draft.dob, {}, label = { Text("Date of birth") }, readOnly = true, isError = "dob" in errors, modifier = Modifier.fillMaxWidth())
                    if ("dob" in errors) Text("Choose a date within the past six years.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = {
                        val now = Calendar.getInstance()
                        DatePickerDialog(context, { _, year, month, day ->
                            draft = draft.copy(dob = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    }) { Text("Choose date") }
                    Text("Sex for growth reference")
                    Row {
                        listOf("F", "M").forEach { choice ->
                            Row { RadioButton(selected = draft.sex == choice, onClick = { draft = draft.copy(sex = choice) }); Text(choice) }
                        }
                    }
                    if ("sex" in errors) Text("Choose a value.", color = MaterialTheme.colorScheme.error)
                    DemoField("Guardian name", draft.guardian, { draft = draft.copy(guardian = it) }, "guardian" in errors)
                    DemoField("Address / locality", draft.address, { draft = draft.copy(address = it) }, "address" in errors)
                    Row { Checkbox(checked = draft.consent, onCheckedChange = { draft = draft.copy(consent = it) }); Text("Sample notice acknowledged") }
                    if ("consent" in errors) Text("Acknowledge the sample notice.", color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        errors = validateDemoRegistration(draft)
                        if (errors.isEmpty()) {
                            children = children + draft.name.trim()
                            draft = DemoRegistration()
                            notice = "Saved to this demonstration only."
                            page = "children"
                        }
                    }) { Text("Save sample") }
                    TextButton(onClick = { page = "children" }) { Text("Cancel") }
                }
                "password" -> DemoPasswordForm(onBack = { page = "home" })
            }
            if (notice.isNotEmpty() && page == "children") Text(notice)
        }
    }
}

@Composable
private fun DemoField(label: String, value: String, onValueChange: (String) -> Unit, invalid: Boolean) {
    OutlinedTextField(value, onValueChange, label = { Text(label) }, isError = invalid, modifier = Modifier.fillMaxWidth(), singleLine = true)
    if (invalid) Text("Required; maximum 200 characters.", color = MaterialTheme.colorScheme.error)
}

@Composable
private fun DemoPasswordForm(onBack: () -> Unit) {
    var isPin by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptySet<String>()) }
    var notice by remember { mutableStateOf("") }
    val kind = if (isPin) "PIN" else "password"
    Text("Change $kind — demonstration", style = MaterialTheme.typography.headlineSmall)
    Text("Example validation only; no credential will be changed.")
    Row {
        TextButton(onClick = { isPin = false; current = ""; replacement = ""; confirmation = ""; errors = emptySet(); notice = "" }) { Text("Password") }
        TextButton(onClick = { isPin = true; current = ""; replacement = ""; confirmation = ""; errors = emptySet(); notice = "" }) { Text("PIN") }
    }
    listOf(Triple("Current $kind", current, "current"), Triple("New $kind", replacement, "replacement"), Triple("Confirm new $kind", confirmation, "confirmation")).forEach { (label, value, key) ->
        OutlinedTextField(value, { text -> when (key) { "current" -> current = text; "replacement" -> replacement = text; else -> confirmation = text } },
            label = { Text(label) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = if (isPin) KeyboardType.NumberPassword else KeyboardType.Password),
            isError = key in errors, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (key in errors) Text(if (isPin && key != "confirmation") "Use 4 to 6 digits." else if (key == "replacement") "Use at least 8 characters." else "Check this field.", color = MaterialTheme.colorScheme.error)
    }
    Button(onClick = {
        errors = if (isPin) validateDemoPin(current, replacement, confirmation) else validateDemoPassword(current, replacement, confirmation)
        if (errors.isEmpty()) { current = ""; replacement = ""; confirmation = ""; notice = "Validation complete; no credential changed." }
    }) { Text("Check example") }
    if (notice.isNotEmpty()) Text(notice)
    TextButton(onClick = onBack) { Text("Back") }
}
