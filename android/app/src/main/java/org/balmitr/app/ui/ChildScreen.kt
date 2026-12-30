package org.balmitr.app.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.balmitr.app.data.RiskSnapshot
import org.balmitr.app.data.local.CareEntity
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

import androidx.lifecycle.viewmodel.compose.viewModel
import org.balmitr.app.data.ChildDraft
import org.balmitr.app.R
import org.balmitr.app.ui.components.BalMitrButton

import org.balmitr.app.ui.components.BalMitrTextField
import org.balmitr.app.ui.components.LoadingState

import androidx.compose.ui.semantics.selected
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
    var tab by rememberSaveable { mutableStateOf("home") }
    var syncFromSettings by rememberSaveable { mutableStateOf(false) }
    fun closeSync() {
        tab = if (syncFromSettings) "profile" else "home"
        syncFromSettings = false
    }
    LaunchedEffect(tab) { if (tab != "sync") syncFromSettings = false }
    var search by remember(state.scope?.userId, state.centre?.id) { mutableStateOf("") }
    var childPage by rememberSaveable { mutableIntStateOf(0) }
    var selectedChildId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var birth by rememberSaveable { mutableStateOf("") }
    var sex by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable(state.scope?.userId, state.centre?.id) { mutableStateOf("") }
    var guardian by rememberSaveable { mutableStateOf("") }
    var locality by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf("") }
    var consent by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(model) { model.load() }
    var measureChild by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingChild by remember { mutableStateOf(false) }
    val selectedChild = state.children.firstOrNull { it.clientUuid == selectedChildId }
    val selectedScope = state.scope
    val reminder by org.balmitr.app.data.CareReminders.destination.collectAsState()
    LaunchedEffect(reminder, selectedScope) {
        if (selectedScope != null && reminder != null &&
            !canOpenTasks(reminder, selectedScope.userId, selectedScope.role)) {
            org.balmitr.app.data.CareReminders.consume()
        }
    }
    var roleConfirmed by rememberSaveable(selectedScope?.userId, selectedScope?.role) { mutableStateOf(false) }
    if (selectedScope == null && !state.busy && state.message == stringResource(R.string.w11_expired)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
            StudioAccess(AccessStep.Expired, state.message, back = onBack, proceed = onSignOut)
        }
        return
    }
    if (selectedScope != null && !roleConfirmed) {
        if (canOpenTasks(reminder, selectedScope.userId, selectedScope.role)) {
            LaunchedEffect(selectedScope) { roleConfirmed = true }
        } else {
            val roleLabel = stringResource(when (selectedScope.role) {
                "aww" -> R.string.design_role_worker
                "supervisor" -> R.string.design_role_supervisor
                "caregiver" -> R.string.studio_caregiver
                "admin" -> R.string.design_role_admin
                else -> R.string.studio_unavailable
            })
            Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Brand()
                    LanguageSwitch()
                }
                val details = mutableListOf(stringResource(R.string.studio_your_role) to roleLabel)
                state.centre?.let { details.add(stringResource(R.string.studio_assigned) to it.name) }
                StudioAccess(AccessStep.Confirm, stringResource(R.string.studio_role_note), back = onBack,
                    details = details, proceed = { roleConfirmed = true })
            }
        }
        return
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
    if (selectedScope?.role == "supervisor" && tab in setOf("home","centres","reports")) {
        val section = tab
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AnalyticsScreen(model, selectedScope, {
                    if (tab != "home") tab = "home" else onBack()
                }, section, openReports = { tab = "reports" }) { centre ->
                    model.select(centre)
                    search = ""
                    childPage = 0
                    tab = "children"
                }
            }
            StudioNavigation(selectedScope.role, section) { tab = it }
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
    fun selectTab(item: String) {
        when (item) {
            "tasks" -> if (selectedCentre != null) { showCare = true; showFoods = false } else tab = "children"
            "nutrition" -> if (selectedCentre != null) { showFoods = true; showCare = false } else tab = "children"
            else -> { showCare = false; showFoods = false; tab = item }
        }
    }
    if (showCare && selectedScope != null && selectedCentre != null) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                CareScreen(model, selectedScope, selectedCentre, null) { showCare = false }
            }
            if (selectedScope.role != "supervisor") StudioNavigation(selectedScope.role, "tasks", ::selectTab)
        }
        return
    }
    if (showRisk && selectedScope != null && selectedCentre != null) {
        RiskScreen(model, selectedScope, selectedCentre) { showRisk = false }
        return
    }
    if (showFoods && selectedScope != null && selectedCentre != null) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { FoodCatalogueScreen(model, state) { showFoods = false } }
            if (selectedScope.role != "supervisor") StudioNavigation(selectedScope.role, "nutrition", ::selectTab)
        }
        return
    }
    if (pickingChild && selectedScope?.role in setOf("aww", "admin") && selectedCentre != null) {
        val dismissPicker = { pickingChild = false }
        val selectable = state.children.filter {
            it.centreServerId == selectedCentre.id && it.consentStatus == "recorded" && it.deletedAt == null
        }
        StudioChildPicker(selectable, state.busy, R.string.week5_consent_required, dismissPicker) { child ->
            pickingChild = false
            measureChild = child.clientUuid
            selectedChildId = child.clientUuid
        }
    }
    if (selectedChildId != null && selectedChild != null && selectedScope != null && selectedCentre != null && selectedChild.centreServerId == selectedCentre.id) {
        MeasurementScreen(selectedScope, selectedCentre, selectedChild, model, onBack = { selectedChildId = null; measureChild = null }, startEntry = measureChild == selectedChildId)
        return
    }
    fun clearDraft() { name = ""; birth = ""; sex = ""; guardian = ""; contact = ""; locality = ""; notice = ""; consent = false; registrationStep = 1; validationError = null }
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
    fun backFromRegistration() { if (registrationStep > 1) { consent = false; registrationStep--; validationError = null } else { discardDestination = null; showDiscard = true } }
    BackHandler(enabled = !registration && tab != "home") { if (tab == "sync") closeSync() else tab = "home" }
    BackHandler(enabled = registration) { backFromRegistration() }
    if (showDiscard) AlertDialog(
        onDismissRequest = { showDiscard = false }, title = { Text(stringResource(R.string.design_discard_title)) },
        text = { Text(stringResource(R.string.design_discard_text)) },
        confirmButton = { TextButton(onClick = { clearDraft(); registration = false; tab = discardDestination ?: "children"; discardDestination = null; showDiscard = false }) { Text(stringResource(R.string.design_discard)) } },
        dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.design_cancel)) } },
    )
    var guardians by remember(selectedScope, selectedCentre, progress?.revision, state.children, tab) {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    var visits by remember(selectedScope, selectedCentre, progress?.revision, state.children, tab) {
        mutableStateOf<List<org.balmitr.app.data.local.MeasurementEntity>?>(null)
    }
    var risk by remember(selectedScope, selectedCentre, progress?.revision) { mutableStateOf<RiskSnapshot?>(null) }
    var tasks by remember(selectedScope, selectedCentre, progress?.revision) { mutableStateOf<List<CareEntity>?>(null) }
    var filter by rememberSaveable(selectedCentre?.id) { mutableStateOf<String?>(null) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (selectedScope != null && selectedCentre != null && selectedScope.role in setOf("aww", "admin")
        && !registration && tab in setOf("home", "children") && progress?.phase != "denied") {
        LaunchedEffect(selectedScope, selectedCentre, progress?.revision, lifecycle, state.children, tab) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    while (true) {
                        if (tab == "children") {
                            guardians = try { model.directoryGuardians(selectedScope, selectedCentre) }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (_: Exception) { emptyMap() }
                        }
                        if (tab == "home") {
                            visits = try {
                                model.dashboardVisits(selectedScope, selectedCentre,
                                    org.balmitr.app.data.careDateFormat().format(java.util.Date()))
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (_: Exception) { null }
                        }
                        tasks = try { model.withCare(selectedScope, selectedCentre) { cached(selectedScope, selectedCentre) } }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                        risk = try { model.loadRisk(selectedScope, selectedCentre) }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                        kotlinx.coroutines.delay(60_000L)
                    }
                } finally { risk = null; tasks = null; visits = null; guardians = emptyMap() }
            }
        }
    }
    val connection = currentLink()
    if (!registration && tab == "sync" && selectedScope != null && selectedCentre != null) {
        key(selectedScope.userId, selectedCentre.id) {
            SyncDashboard(progress, connection, state, ::closeSync, model::sync)
        }
        return
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        if (!registration && selectedScope != null)
            StudioNavigation(selectedScope.role, if (tab == "children" && selectedScope.role == "supervisor") "centres" else tab, ::selectTab)
    }) { padding ->
        val scroll = key(tab, registration, registrationStep) { rememberScrollState() }
        Column(Modifier.fillMaxSize().padding(padding).imePadding().studioEnter(tab to registrationStep)
            .verticalScroll(scroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.busy && tab != "children") LoadingState()
            if (!registration && selectedScope != null && tab == "home") {
                if (selectedCentre != null) OfflineSyncBanner(connection, progress) { tab = "sync" }
                StudioHeader(stringResource(R.string.design_worker_greeting), selectedCentre?.name,
                    { tab = "profile" }, if (selectedCentre == null) null else ({ tab = "sync" }))
            }
            if (!registration && selectedScope != null && tab == "children") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.design_children), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Text(listOfNotNull(stringResource(R.string.design_local_count, state.children.size), selectedCentre?.name).joinToString(" · "), fontSize = 12.sp, color = Ink.TextSecondary)
                    }
                    if (selectedCentre != null && selectedScope.role in setOf("aww", "admin"))
                        Button(onClick = { registration = true }, enabled = !state.busy, shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.studio_register))
                        }
                }
            }
            if (state.message.isNotEmpty()) Text(state.message)
            if (selectedScope != null && selectedCentre != null) {
                if (registration || tab != "home") ConnectionNotice(connection)
                if (!registration && tab != "profile" && (progress?.phase in setOf("running","denied","retry","attention")) &&
                    (tab != "home" || connection == LinkState.CONNECTED)) {
                    TextButton({ tab = "sync" }) { Text(stringResource(R.string.studio_sync_status_title)) }
                }
            }
            if (state.scope == null && !state.busy && state.message.isNotBlank()) {
                Text(stringResource(R.string.design_permission_title), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onSignOut) { Text(stringResource(R.string.design_account_signout)) }
                TextButton(onClick = { model.load() }) { Text(stringResource(R.string.retry)) }
            }
            if (!registration && tab == "children" && (selectedCentre == null || (selectedScope?.centres?.size ?: 0) > 1)) state.scope?.centres?.forEach { centre ->
                TextButton(enabled = !state.busy, onClick = { model.select(centre); registration = false }) {
                    Text(if (state.centre == centre) stringResource(R.string.design_selected_centre, centre.name) else centre.name)
                }
            }
            if (!registration && state.scope != null && tab == "home") {
                if (selectedCentre == null) {
                    BalMitrButton(stringResource(R.string.design_no_centre_selected), { tab = "children" })
                } else {
                    StudioDashboard(state, risk, tasks, visits, { tab = "children" }, { showRisk = true }, { showCare = true }, { selectedChildId = it }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BalMitrQuickAction(stringResource(R.string.design_add_child), "+", state.centre != null && state.scope?.role in setOf("aww", "admin") && !state.busy, { tab = "children"; registration = true }, Modifier.weight(1f))
                        BalMitrQuickAction(stringResource(R.string.studio_record_measurement), "▤", !state.busy && selectedScope?.role in setOf("aww", "admin"), { pickingChild = true }, Modifier.weight(1f))
                    }
                    }
                }
            }
            if (!registration && tab == "profile" && selectedScope != null) {
                StudioSettings(selectedScope, selectedCentre?.name, state.busy, onChangePin, onSignOut,
                    if (selectedCentre == null) null else ({ syncFromSettings = true; tab = "sync" }))
            }
            if (state.centre != null && !registration && tab == "children") {
                if (selectedScope?.role == "supervisor") {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton({ showCare = true }) { Text(stringResource(R.string.care_tasks)) }
                        TextButton({ showRisk = true }) { Text(stringResource(R.string.w8_attention)) }
                        TextButton({ showFoods = true }) { Text(stringResource(R.string.food_catalogue_title)) }
                        TextButton({ tab = "sync" }) { Text(stringResource(R.string.sync_title)) }
                    }
                }
                val queryLabel = stringResource(if (selectedScope?.role in setOf("aww", "admin"))
                    R.string.studio_directory_query else R.string.design_search)
                val focus = androidx.compose.ui.platform.LocalFocusManager.current
                OutlinedTextField(search, { search = it; childPage = 0 }, Modifier.fillMaxWidth(),
                    singleLine = true, placeholder = { Text(queryLabel, fontSize = 14.sp) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = Ink.TextSecondary) },
                    shape = RoundedCornerShape(16.dp), colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Ink.SurfaceWhite, focusedContainerColor = Ink.SurfaceWhite,
                        unfocusedBorderColor = Ink.Border))
                val byChild = risk?.rows.orEmpty().filter { it.centreId == state.centre?.id }.associateBy { it.childId }
                val levels = byChild.mapValues { it.value.level }
                if (risk != null) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to R.string.studio_all, "high" to R.string.studio_priority_attention,
                        "watch" to R.string.studio_monitor, "low" to R.string.w8_low, "unknown" to R.string.w8_unknown).forEach { (id, title) ->
                        FilterChip(filter == id, { filter = id; childPage = 0 }, { Text(stringResource(title), fontSize = 12.sp) },
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(containerColor = Ink.SurfaceWhite,
                                selectedContainerColor = Ink.PrimaryTeal, selectedLabelColor = Ink.SurfaceWhite))
                    }
                }
                val query = search.trim()
                val matching = state.children.filter { child ->
                    child.centreServerId == selectedCentre?.id && child.deletedAt == null &&
                        (child.name.contains(query, true) || child.clientUuid.contains(query, true) ||
                            child.serverId?.contains(query, true) == true ||
                            (child.consentStatus == "recorded" && guardians[child.clientUuid]?.contains(query, true) == true))
                }
                    .filter { risk == null || filter == null || it.serverId?.let { id -> levels[id] } == filter }
                    .let { rows ->
                        when (sortMode) {
                            1 -> rows.sortedBy { it.name.lowercase() }
                            2 -> rows.sortedByDescending { child -> child.serverId?.let { byChild[it]?.measured } }
                            else -> rows.sortedBy { child ->
                                child.serverId?.let { levels[it] }?.let { org.balmitr.app.data.riskLevels.indexOf(it) }
                                    ?.takeIf { it >= 0 } ?: Int.MAX_VALUE
                            }
                        }
                    }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.studio_shown, matching.size), Modifier.weight(1f), fontSize = 12.sp, color = Ink.TextSecondary)
                    TextButton({ sortMode = (sortMode + 1) % 3; childPage = 0 }) {
                        val mode = when (sortMode) { 1 -> R.string.studio_name; 2 -> R.string.studio_latest; else -> R.string.studio_priority }
                        Text(stringResource(R.string.studio_sort_label) + ": " + stringResource(mode), fontSize = 12.sp)
                    }
                }
                val lastPage = ((matching.size - 1).coerceAtLeast(0)) / 25
                val currentPage = childPage.coerceIn(0, lastPage)
                if (state.rosterFailed) RosterFeedback(true, model::fetch, null, null)
                if (state.busy && matching.isEmpty()) repeat(5) { StudioLoading(announce = it == 0) }
                else if (matching.isEmpty() && !state.rosterFailed) {
                    RosterFeedback(false, model::fetch,
                        reset = if (query.isEmpty() && filter == null) null else ({
                            focus.clearFocus()
                            search = ""
                            filter = null
                            childPage = 0
                        }),
                        register = if (selectedScope?.role in setOf("aww", "admin")) ({
                            focus.clearFocus()
                            registration = true
                        }) else null)
                } else if (matching.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    matching.drop(currentPage * 25).take(25).forEach { child ->
                        val status = progress.recordStatus("child", child.clientUuid, child.syncStatus == "PENDING")
                        val subtitle = studioChildAge(child.dateOfBirth)
                        val assessment = if (child.consentStatus == "recorded") child.serverId?.let { byChild[it] } else null
                        val guardianName = guardians[child.clientUuid]?.takeIf { child.consentStatus == "recorded" }
                        StudioChildRow(child.name, listOfNotNull(subtitle, studioChildId(child), assessment?.measured?.let { studioDate(it) })
                            .joinToString(" · "), assessment?.level, status, guardianName) {
                            selectedChildId = child.clientUuid
                        }
                    }
                }
                if (matching.size > 25) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = currentPage > 0, onClick = { childPage = currentPage - 1 }) { Text(stringResource(R.string.measurement_previous_page)) }
                    Text(stringResource(R.string.measurement_page_number, currentPage + 1, lastPage + 1))
                    TextButton(enabled = currentPage < lastPage, onClick = { childPage = currentPage + 1 }) { Text(stringResource(R.string.measurement_next_page)) }
                }
                if (!state.rosterFailed) OutlinedButton(enabled = !state.busy, onClick = { model.fetch() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.design_refresh)) }
            }
            if (registration) {
                StudioTitle(stringResource(R.string.studio_register_child), stringResource(R.string.studio_step, registrationStep)) { backFromRegistration() }
                StudioSteps(registrationStep)
                StudioCard {
                if (registrationStep == 1) {
                    BalMitrLabeledField(name, { name = it }, stringResource(R.string.studio_child_full), stringResource(R.string.design_enter_child_name))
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
                    Text(stringResource(R.string.studio_birth_hint), color = Ink.TextSecondary, fontSize = 12.sp)
                    Column {
                        Text(stringResource(R.string.studio_sex_growth), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("F" to R.string.design_female, "M" to R.string.design_male).forEach { (choice, label) ->
                                val chosen = sex == choice
                                OutlinedButton({ sex = choice }, Modifier.weight(1f).heightIn(min = 48.dp).semantics { selected = chosen },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
                                    Text(stringResource(label))
                                }
                            }
                        }
                    }
                }
                if (registrationStep == 2) {
                    BalMitrLabeledField(guardian, { guardian = it }, stringResource(R.string.studio_parent_full), "")
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.studio_phone_optional), style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(contact, { contact = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                    }
                    BalMitrLabeledField(locality, { locality = it }, stringResource(R.string.design_locality), "")
                    state.centre?.let { centre ->
                        Text(stringResource(R.string.studio_assigned), style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(centre.name, {}, readOnly = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                    }
                }
                if (registrationStep == 3) {
                    StudioReviewSection(R.string.design_child_info, listOf(
                        R.string.studio_name to name, R.string.design_birth to birth,
                        R.string.design_sex to stringResource(if (sex == "F") R.string.design_female else R.string.design_male)
                    ), !state.busy) { registrationStep = 1; validationError = null; consent = false }
                    HorizontalDivider(color = Ink.Border)
                    StudioReviewSection(R.string.studio_guardian_centre, listOf(
                        R.string.studio_guardian to guardian,
                        R.string.auth_phone to (guardianPhone(contact) ?: ""),
                        R.string.design_locality to locality,
                        R.string.studio_assigned to state.centre?.name.orEmpty()
                    ), !state.busy) { registrationStep = 2; validationError = null; consent = false }
                    HorizontalDivider(color = Ink.Border)
                    Text(stringResource(R.string.design_notice_heading), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.design_review_notice))
                    BalMitrTextField(notice, { notice = it }, stringResource(R.string.design_notice))
                    Row(Modifier.heightIn(min = 48.dp).toggleable(value = consent, role = Role.Checkbox, onValueChange = { consent = it }), verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = consent, onCheckedChange = null); Text(stringResource(R.string.design_notice_ack)) }
                }

                }
                validationError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (registrationStep > 1) OutlinedButton({ backFromRegistration() },
                        Modifier.weight(1f).heightIn(min = 48.dp), enabled = !state.busy, shape = RoundedCornerShape(16.dp)) {
                        Text(stringResource(R.string.design_back))
                    }
                    BalMitrButton(stringResource(if (registrationStep == 3) R.string.studio_save_child else R.string.design_continue),
                        modifier = Modifier.weight(1f), enabled = !state.busy, onClick = {
                    validationError = validateRegistrationStep(registrationStep, name, birth, sex, guardian, locality, notice, consent)
                        ?: if (registrationStep >= 2 && guardianPhone(contact) == null) R.string.studio_phone_invalid else null
                    if (validationError == null) {
                        if (registrationStep < 3) registrationStep++
                        else { waitingForSave = true; model.save(ChildDraft(name, birth, sex, guardian, locality, notice, requireNotNull(guardianPhone(contact)))) }
                    }
                    })
                }
            }
        }
    }
}

internal fun guardianPhone(value: String): String? {
    if (value.isBlank()) return ""
    val digits = value.trim().replace(" ", "").replace("-", "").removePrefix("+91")
    return if (digits.matches(Regex("[0-9]{10}"))) "+91$digits" else null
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

@Composable
internal fun StudioChildPicker(
    selectable: List<org.balmitr.app.data.local.ChildEntity>, busy: Boolean, emptyLabel: Int,
    dismissPicker: () -> Unit, select: (org.balmitr.app.data.local.ChildEntity) -> Unit
) {
    AlertDialog(onDismissRequest = dismissPicker, title = { Text(stringResource(R.string.studio_select_child)) },
        text = {
            if (selectable.isEmpty()) Text(stringResource(emptyLabel))
            else androidx.compose.foundation.lazy.LazyColumn {
                items(selectable.size) { index ->
                    val child = selectable[index]
                    TextButton({
                        select(child)
                    }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text(child.name + " · " + child.dateOfBirth)
                    }
                }
            }
        }, confirmButton = { TextButton(dismissPicker) { Text(stringResource(R.string.design_cancel)) } })
}
