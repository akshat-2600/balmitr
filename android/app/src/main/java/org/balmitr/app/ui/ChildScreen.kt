package org.balmitr.app.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import org.balmitr.app.data.ChildDraft
import org.balmitr.app.R
import org.balmitr.app.ui.components.BalMitrButton
import org.balmitr.app.ui.components.BalMitrChildListItem
import org.balmitr.app.ui.components.BalMitrMetricCard
import org.balmitr.app.ui.components.BalMitrTextField
import org.balmitr.app.ui.components.LoadingState
import org.balmitr.app.ui.components.BalMitrStepIndicator
import org.balmitr.app.ui.components.BalMitrSearchBar
import org.balmitr.app.ui.components.BalMitrBottomNavigation
import org.balmitr.app.ui.components.BalMitrQuickAction
import org.balmitr.app.ui.components.BalMitrLabeledField
import java.util.Calendar
import java.util.Locale

@Composable
fun ChildScreen(onBack: () -> Unit, model: ChildViewModel = viewModel(), onChangePin: () -> Unit = {}, onSignOut: () -> Unit = onBack) {
    val state by model.state.collectAsState()
    var registration by rememberSaveable { mutableStateOf(false) }
    var registrationStep by rememberSaveable { mutableIntStateOf(1) }
    var showDiscard by remember { mutableStateOf(false) }
    var discardDestination by remember { mutableStateOf<String?>(null) }
    var waitingForSave by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<Int?>(null) }
    var sexMenu by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("home") }
    var search by rememberSaveable { mutableStateOf("") }
    var childPage by rememberSaveable { mutableIntStateOf(0) }
    var selectedChildId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var birth by rememberSaveable { mutableStateOf("") }
    var sex by rememberSaveable { mutableStateOf("") }
    var guardian by rememberSaveable { mutableStateOf("") }
    var locality by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf("") }
    var consent by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(model) { model.load() }
    val selectedChild = state.children.firstOrNull { it.clientUuid == selectedChildId }
    val selectedScope = state.scope
    val reminder by org.balmitr.app.data.CareReminders.destination.collectAsState()
    LaunchedEffect(reminder, selectedScope) {
        if (selectedScope != null && reminder != null &&
            !canOpenTasks(reminder, selectedScope.userId, selectedScope.role)) {
            org.balmitr.app.data.CareReminders.consume()
        }
    }
    if (selectedScope?.role == "caregiver") {
        FamilyScreen(model, selectedScope, onChangePin, onSignOut)
        return
    }
    val selectedCentre = state.centre
    val progress = centreProgress(selectedScope, selectedCentre)
    LaunchedEffect(selectedScope, selectedCentre, progress?.revision, state.busy) {
        if (selectedScope != null && selectedCentre != null && !state.busy && (progress?.revision ?: 0L) > 0L)
            model.refreshAfterSync(selectedScope, selectedCentre)
    }
    var showFoods by rememberSaveable { mutableStateOf(false) }
    var showAnalytics by rememberSaveable { mutableStateOf(false) }
    if (showAnalytics && selectedScope?.role == "supervisor") {
        AnalyticsScreen(model, selectedScope, { showAnalytics = false }) { centre ->
            model.select(centre)
            search = ""
            childPage = 0
            tab = "children"
            showAnalytics = false
        }
        return
    }
    var showRisk by rememberSaveable { mutableStateOf(false) }
    var showCare by rememberSaveable { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reminder, selectedScope, state.busy, registration, target, selectedCentre) {
        val scope = selectedScope ?: return@LaunchedEffect
        if (state.busy || registration || !canOpenTasks(reminder, scope.userId, scope.role)) return@LaunchedEffect
        if (target == null && scope.centres.size > 1) {
            choosing = true
            return@LaunchedEffect
        }
        if (selectedCentre != null && (target == null || selectedCentre.id == target)) {
            model.sync()
            showRisk = false
            showFoods = false
            showCare = true
        }
        target = null
        org.balmitr.app.data.CareReminders.consume()
    }
    if (choosing && selectedScope != null && canOpenTasks(reminder, selectedScope.userId, selectedScope.role)) {
        val dismiss = { choosing = false; org.balmitr.app.data.CareReminders.consume() }
        AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.care_tasks)) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn {
                    items(selectedScope.centres.size) { index ->
                        val centre = selectedScope.centres[index]
                        TextButton(enabled = !state.busy, onClick = {
                            choosing = false
                            target = centre.id
                            if (selectedCentre != centre) model.select(centre)
                        }) { Text(centre.name) }
                    }
                }
            }, confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.design_cancel)) } })
    }
    if (showCare && selectedScope != null && selectedCentre != null) {
        CareScreen(model, selectedScope, selectedCentre, null) { showCare = false }
        return
    }
    if (showRisk && selectedScope != null && selectedCentre != null) {
        RiskScreen(model, selectedScope, selectedCentre) { showRisk = false }
        return
    }
    if (showFoods && selectedScope != null && selectedCentre != null) {
        FoodCatalogueScreen(model, state) { showFoods = false }
        return
    }
    if (selectedChildId != null && selectedChild != null && selectedScope != null && selectedCentre != null && selectedChild.centreServerId == selectedCentre.id) {
        MeasurementScreen(selectedScope, selectedCentre, selectedChild, model, onBack = { selectedChildId = null })
        return
    }
    fun clearDraft() { name = ""; birth = ""; sex = ""; guardian = ""; locality = ""; notice = ""; consent = false; registrationStep = 1; validationError = null }
    val savedMessage = stringResource(R.string.sync_saved)
    LaunchedEffect(state.message) {
        if (waitingForSave && state.message.isNotBlank()) {
            waitingForSave = false
            if (state.message == savedMessage) {
                clearDraft()
                registration = false
                tab = "children"
            }
        }
    }
    fun backFromRegistration() { if (registrationStep > 1) { registrationStep--; validationError = null } else { discardDestination = null; showDiscard = true } }
    BackHandler(enabled = !registration && tab != "home") { tab = "home" }
    BackHandler(enabled = registration) { backFromRegistration() }
    if (showDiscard) AlertDialog(
        onDismissRequest = { showDiscard = false }, title = { Text(stringResource(R.string.design_discard_title)) },
        text = { Text(stringResource(R.string.design_discard_text)) },
        confirmButton = { TextButton(onClick = { clearDraft(); registration = false; tab = discardDestination ?: "children"; discardDestination = null; showDiscard = false }) { Text(stringResource(R.string.design_discard)) } },
        dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.design_cancel)) } },
    )
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        if (state.scope != null) BalMitrBottomNavigation(if (registration) "children" else tab) {
            if (registration) { discardDestination = it; showDiscard = true } else tab = it
        }
    }, floatingActionButton = {
        if (!registration && tab == "children" && state.centre != null && state.scope?.role in setOf("aww", "admin")) {
            ExtendedFloatingActionButton(onClick = { registration = true }, containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary, shape = RoundedCornerShape(26.dp),
                text = { Text(stringResource(R.string.design_add_child)) }, icon = { Text("+") })
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.busy) LoadingState()
            if (!registration && state.scope != null && tab == "home") Text(stringResource(R.string.app_name).uppercase(), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
            if (!registration && state.scope != null && tab == "home") {
                Text(stringResource(if (state.scope?.role == "supervisor") R.string.design_supervisor_home else R.string.design_worker_greeting), style = MaterialTheme.typography.headlineMedium)
            }
            if (!registration && state.scope != null && tab == "children") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.design_children), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.design_local_count, state.children.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!registration && tab == "profile") Text(stringResource(R.string.design_dev_notice), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.message.isNotEmpty()) Text(state.message)
            if (selectedScope != null && selectedCentre != null) {
                if (registration || tab == "profile") ConnectionNotice()
                else SyncPanel(progress, currentLink(), state.busy, model::sync)
            }
            if (state.scope == null && !state.busy && state.message.isNotBlank()) {
                Text(stringResource(R.string.design_permission_title), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSignOut) { Text(stringResource(R.string.design_account_signout)) }
                TextButton(onClick = { model.load() }) { Text(stringResource(R.string.retry)) }
            }
            if (!registration && tab == "children") state.scope?.centres?.forEach { centre ->
                TextButton(enabled = !state.busy, onClick = { model.select(centre); registration = false }) {
                    Text(if (state.centre == centre) stringResource(R.string.design_selected_centre, centre.name) else centre.name)
                }
            }
            if (!registration && state.scope != null && tab == "home") {
                Text(state.centre?.name ?: stringResource(R.string.design_no_centre_selected), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (selectedCentre != null) {
                    BalMitrButton(stringResource(R.string.care_tasks), enabled = !state.busy,
                        onClick = { showCare = true })
                    TextButton(enabled = !state.busy, onClick = { showRisk = true }) {
                        Text(stringResource(R.string.w8_attention))
                    }
                    TextButton(enabled = !state.busy, onClick = { showFoods = true }) {
                        Text(stringResource(R.string.food_catalogue_title))
                    }
                }
                if (state.scope?.role == "supervisor") BalMitrMetricCard(stringResource(R.string.design_assigned_centres), state.scope?.centres?.size?.toString() ?: "—", stringResource(R.string.design_centre_note), showAction = false) { tab = "children" }
                else BalMitrMetricCard(stringResource(R.string.design_registered_children), state.children.size.toString(), stringResource(R.string.design_cached_records)) { tab = "children" }
                if (state.scope?.role == "supervisor") {
                    Button(onClick = { showAnalytics = true }, enabled = !state.busy) {
                        Text(stringResource(R.string.awc_dashboard))
                    }
                    Text(stringResource(R.string.design_centre_overview), style = MaterialTheme.typography.titleMedium)
                    state.scope?.centres?.forEach { centre ->
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(centre.name, style = MaterialTheme.typography.titleMedium)
                                TextButton(enabled = !state.busy, onClick = { model.select(centre); tab = "children" }) { Text(stringResource(R.string.design_view_centre)) }
                            }
                        }
                    }
                }
                if (state.scope?.role != "supervisor") {
                    Text(stringResource(R.string.design_quick_actions), style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BalMitrQuickAction(stringResource(R.string.design_add_child), "+", state.centre != null && state.scope?.role in setOf("aww", "admin") && !state.busy, { tab = "children"; registration = true }, Modifier.weight(1f))
                        BalMitrQuickAction(stringResource(R.string.design_child_records), "▤", true, { tab = "children" }, Modifier.weight(1f))
                    }
                    Text(stringResource(R.string.design_child_records), style = MaterialTheme.typography.titleMedium)
                    if (state.children.isEmpty()) {
                        if (!state.busy && selectedCentre != null) Text(stringResource(R.string.design_empty_children))
                    } else Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        state.children.take(3).forEach { child ->
                            BalMitrChildListItem(child.name, "") {
                                SyncBadge(progress.recordStatus("child", child.clientUuid, child.syncStatus == "PENDING"))
                            }
                        }
                    }
                }
            }
            if (!registration && tab == "profile") {
                Spacer(Modifier.height(100.dp))
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp).align(Alignment.CenterHorizontally)) { Box(contentAlignment = Alignment.Center) { Text("●", color = MaterialTheme.colorScheme.primary) } }
                Text(stringResource(R.string.design_account), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                state.scope?.role?.let { role ->
                    val roleName = stringResource(when (role) { "supervisor" -> R.string.design_role_supervisor; "admin" -> R.string.design_role_admin; else -> R.string.design_role_worker })
                    Text(stringResource(R.string.design_signed_in_role, roleName), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.design_account), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.design_account_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(state.centre?.name ?: stringResource(R.string.design_no_centre_selected))
                        selectedScope?.takeIf { it.role == "aww" }?.let { ReminderToggle(it) }
                        FilledTonalButton(onClick = onChangePin, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.design_change_pin)) }
                    }
                }
                Button(enabled = !state.busy, onClick = onSignOut, modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp)) { Text(stringResource(R.string.design_sign_out)) }
            }
            if (state.centre != null && !registration && tab == "children") {
                BalMitrSearchBar(search, { search = it; childPage = 0 }, stringResource(R.string.design_search))
                val matching = state.children.filter { it.name.contains(search.trim(), ignoreCase = true) ||
                    it.clientUuid.contains(search.trim(), ignoreCase = true) || it.serverId?.contains(search.trim(), ignoreCase = true) == true }
                val lastPage = ((matching.size - 1).coerceAtLeast(0)) / 25
                val currentPage = childPage.coerceIn(0, lastPage)
                if (matching.isEmpty() && !state.busy) Text(stringResource(if (search.isBlank()) R.string.design_empty_children else R.string.design_no_matching))
                else Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    matching.drop(currentPage * 25).take(25).forEachIndexed { index, child ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val status = progress.recordStatus("child", child.clientUuid, child.syncStatus == "PENDING")
                        val age = remember(child.dateOfBirth) { ageInCompletedMonths(child.dateOfBirth) }
                        val subtitle = if (age == null) "" else {
                            val years = age / 12; val months = age % 12
                            stringResource(R.string.design_age_join,
                                pluralStringResource(R.plurals.design_age_years, years, years),
                                pluralStringResource(R.plurals.design_age_months, months, months))
                        }
                        Box(Modifier.fillMaxWidth().clickable { selectedChildId = child.clientUuid }) {
                            BalMitrChildListItem(child.name, subtitle) { SyncBadge(status) }
                        }
                    }
                }
                if (matching.size > 25) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = currentPage > 0, onClick = { childPage = currentPage - 1 }) { Text(stringResource(R.string.measurement_previous_page)) }
                    Text(stringResource(R.string.measurement_page_number, currentPage + 1, lastPage + 1))
                    TextButton(enabled = currentPage < lastPage, onClick = { childPage = currentPage + 1 }) { Text(stringResource(R.string.measurement_next_page)) }
                }
                OutlinedButton(enabled = !state.busy, onClick = { model.fetch() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.design_refresh)) }
            }
            if (registration) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { backFromRegistration() }) { Text(stringResource(R.string.design_back)) }
                    Text(stringResource(R.string.design_step_four, registrationStep), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BalMitrStepIndicator(registrationStep, 4)
                Text(stringResource(when (registrationStep) { 1 -> R.string.design_child_info; 2 -> R.string.design_guardian_info; 3 -> R.string.design_notice_heading; else -> R.string.design_review_heading }), style = MaterialTheme.typography.headlineMedium)
                if (registrationStep == 1) {
                    Text(stringResource(R.string.design_child_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BalMitrLabeledField(name, { name = it }, stringResource(R.string.design_child_name), stringResource(R.string.design_enter_child_name))
                    val openDatePicker = {
                    val today = Calendar.getInstance()
                    val selected = Calendar.getInstance()
                    if (birth.isNotEmpty()) {
                        val parts = birth.split("-").mapNotNull { it.toIntOrNull() }
                        if (parts.size == 3) selected.set(parts[0], parts[1] - 1, parts[2])
                    }
                    DatePickerDialog(context, { _, year, month, day ->
                        birth = formatBirthDate(year, month, day)
                    }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH),
                        selected.get(Calendar.DAY_OF_MONTH)).apply {
                        datePicker.maxDate = today.timeInMillis
                        datePicker.minDate = (today.clone() as Calendar).apply {
                            add(Calendar.YEAR, -6)
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }.show()
                    }
                    Column {
                        Text(stringResource(R.string.design_birth), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(birth, {}, readOnly = true, placeholder = { Text(stringResource(R.string.design_choose_date_placeholder)) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp),
                            trailingIcon = { IconButton(enabled = !state.busy, onClick = openDatePicker) { Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.design_choose_birth)) } },
                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface))
                    }
                    Column {
                        Text(stringResource(R.string.design_sex), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Box {
                            OutlinedButton(onClick = { sexMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Text(when (sex) { "F" -> stringResource(R.string.design_female); "M" -> stringResource(R.string.design_male); else -> stringResource(R.string.design_choose_sex) }, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(expanded = sexMenu, onDismissRequest = { sexMenu = false }) {
                                listOf("F" to R.string.design_female, "M" to R.string.design_male).forEach { (choice, label) ->
                                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { sex = choice; sexMenu = false })
                                }
                            }
                        }
                    }
                }
                if (registrationStep == 2) {
                    BalMitrTextField(guardian, { guardian = it }, stringResource(R.string.design_guardian))
                    BalMitrTextField(locality, { locality = it }, stringResource(R.string.design_locality))
                }
                if (registrationStep == 3) {
                    BalMitrTextField(notice, { notice = it }, stringResource(R.string.design_notice))
                    Row(Modifier.heightIn(min = 48.dp).toggleable(value = consent, role = Role.Checkbox, onValueChange = { consent = it }), verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = consent, onCheckedChange = null); Text(stringResource(R.string.design_notice_ack)) }
                }
                if (registrationStep == 4) {
                    Text(stringResource(R.string.design_review_notice))
                    Text(name); Text(birth); Text(if (sex == "F") stringResource(R.string.design_female) else stringResource(R.string.design_male))
                    Text(guardian); Text(locality); Text(notice)
                }
                validationError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                BalMitrButton(stringResource(if (registrationStep == 4) R.string.design_save else R.string.design_continue), enabled = !state.busy, onClick = {
                    validationError = validateRegistrationStep(registrationStep, name, birth, sex, guardian, locality, notice, consent)
                    if (validationError == null) {
                        if (registrationStep < 4) registrationStep++
                        else { waitingForSave = true; model.save(ChildDraft(name, birth, sex, guardian, locality, notice)) }
                    }
                })
            }
        }
    }
}

internal fun validateRegistrationStep(step: Int, name: String, birth: String, sex: String,
                                      guardian: String, locality: String, notice: String, consent: Boolean): Int? = when {
    step == 1 && name.isBlank() -> R.string.design_name_required
    step == 1 && name.trim().length > 200 -> R.string.design_field_too_long
    step == 1 && birth.isBlank() -> R.string.design_birth_required
    step == 1 && sex !in setOf("F", "M") -> R.string.design_sex_required
    step == 2 && guardian.isBlank() -> R.string.design_guardian_required
    step == 2 && (guardian.trim().length > 200 || locality.trim().length > 200) -> R.string.design_field_too_long
    step == 3 && (notice.isBlank() || !consent) -> R.string.design_ack_required
    step == 3 && notice.trim().length > 64 -> R.string.design_field_too_long
    else -> null
}

internal fun formatBirthDate(year: Int, zeroBasedMonth: Int, day: Int): String {
    val date = Calendar.getInstance().apply {
        isLenient = false
        clear()
        set(year, zeroBasedMonth, day)
    }
    date.timeInMillis // Force validation of impossible dates.
    return String.format(Locale.US, "%04d-%02d-%02d", year, zeroBasedMonth + 1, day)
}

internal fun ageInCompletedMonths(birth: String, today: Calendar = Calendar.getInstance()): Int? {
    val parser = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val date = try { parser.parse(birth) } catch (_: java.text.ParseException) { null } ?: return null
    if (parser.format(date) != birth) return null
    val born = Calendar.getInstance().apply { time = date }
    var months = (today.get(Calendar.YEAR) - born.get(Calendar.YEAR)) * 12 + today.get(Calendar.MONTH) - born.get(Calendar.MONTH)
    if (today.get(Calendar.DAY_OF_MONTH) < born.get(Calendar.DAY_OF_MONTH)) months--
    return months.takeIf { it >= 0 }
}
