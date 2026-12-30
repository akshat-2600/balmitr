package org.balmitr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.balmitr.app.R
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.MeasurementDraft
import org.balmitr.app.data.validMeasurementDraft
import org.balmitr.app.data.growthWarnings
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.ui.components.BalMitrButton
import java.util.Calendar

@Composable
private fun VisitNumber(labelId: Int, unitId: Int, value: String, onChange: (String) -> Unit) {
    val label = stringResource(labelId)
    val unit = stringResource(unitId)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            color = Ink.BackgroundIvory, border = BorderStroke(1.dp, Ink.Border)) {
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(value, onChange, singleLine = true,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .semantics { contentDescription = "$label, $unit" },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink.TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    decorationBox = { input ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart) { input() }
                    })
                VerticalDivider(color = Ink.Border)
                Box(Modifier.fillMaxHeight().background(Color(0xFFEEF3F1)).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center) {
                    Text(unit, fontSize = 13.5.sp, color = Ink.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun VisitChoices(label: Int, options: List<Pair<String, Int>>, current: String, select: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(label), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, title) ->
                val active = current == id
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                    color = if (active) Ink.SoftTeal else Color.White,
                    border = BorderStroke(1.dp, if (active) Ink.PrimaryTeal else Ink.Border)) {
                    Box(Modifier.selectable(active, role = Role.RadioButton, onClick = { select(id) })
                        .heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(title), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (active) Ink.PrimaryDark else Ink.TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

internal fun measurementInputReady(draft: MeasurementDraft, birth: String, oedemaChoice: String): Boolean =
    oedemaChoice in setOf("yes", "no") && validMeasurementDraft(draft, birth)

@Composable
fun MeasurementScreen(scope: ChildScope, centre: CentreAccess, child: ChildEntity, childModel: ChildViewModel, onBack: () -> Unit,
                      model: MeasurementViewModel = viewModel(), startEntry: Boolean = false) {
    val state by model.state.collectAsState()
    val workspace by childModel.state.collectAsState()
    val progress = centreProgress(scope, centre)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var guardianName by remember(scope, centre, child, progress?.revision) { mutableStateOf<String?>(null) }
    if (child.consentStatus == "recorded" && scope.role in setOf("aww", "admin")) {
        LaunchedEffect(scope, centre, child, lifecycle, progress?.revision) {
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                try {
                    guardianName = childModel.directoryGuardians(scope, centre, child.clientUuid)[child.clientUuid]
                    kotlinx.coroutines.awaitCancellation()
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { guardianName = null }
                finally { guardianName = null }
            }
        }
    }
    var entering by rememberSaveable(child.clientUuid) {
        mutableStateOf(startEntry && scope.role in setOf("aww", "admin") && child.consentStatus == "recorded")
    }
    var profileTab by rememberSaveable(child.clientUuid) { mutableStateOf("overview") }
    var date by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var weight by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var height by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var muac by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var position by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var oedema by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var requiredError by rememberSaveable(child.clientUuid) { mutableStateOf(false) }
    var reviewing by remember(child.clientUuid) { mutableStateOf(false) }
    var awaitingSave by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val canWrite = scope.role in setOf("aww", "admin") && child.consentStatus == "recorded"
    var loadedRevision by remember(scope, centre, child.clientUuid) { mutableLongStateOf(-1L) }
    LaunchedEffect(scope, centre, child.clientUuid, progress?.revision, state.busy) {
        val revision = progress?.revision ?: 0L
        if (loadedRevision == -1L) model.clear()
        if (loadedRevision != revision && (loadedRevision == -1L || !state.busy)) {
            loadedRevision = revision
            model.load(scope, centre, child.clientUuid)
        }
    }
    DisposableEffect(model) { onDispose { model.clear() } }
    LaunchedEffect(state.message) {
        if (awaitingSave && state.message == MeasurementMessage.SAVED) {
            awaitingSave = false; entering = false
            date = ""; weight = ""; height = ""; muac = ""; position = ""; oedema = ""
        } else if (state.message == MeasurementMessage.FAILED) awaitingSave = false
    }
    BackHandler { if (entering) entering = false else if (profileTab == "growth") profileTab = "overview" else onBack() }
    if (!entering && profileTab == "growth") {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StudioTitle(stringResource(R.string.studio_growth_charts), child.name + " · " + studioChildId(child)) {
                profileTab = "overview"
            }
            ConnectionNotice()
            GrowthPanel(scope, centre, child)
        }
        return
    }
    var nutrition by rememberSaveable(scope.userId, centre.id, child.clientUuid) { mutableStateOf("") }
    if (profileTab in setOf("followup", "visits") && child.serverId != null && child.consentStatus == "recorded") {
        CareScreen(childModel, scope, centre, child.serverId, profileTab == "visits") { profileTab = "overview" }
        return
    }
    if (nutrition == "risk" && child.serverId != null && child.consentStatus == "recorded") {
        RiskScreen(childModel, scope, centre, child.serverId) { nutrition = "" }
        return
    }
    if (nutrition == "foods") {
        val foodState by childModel.state.collectAsState()
        FoodCatalogueScreen(childModel, foodState) { nutrition = "" }
        return
    }
    if (nutrition == "suggestions") {
        MealScreen(childModel, child, centre) { nutrition = "" }
        return
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().studioEnter(profileTab to entering).verticalScroll(key(profileTab, entering) { rememberScrollState() }).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StudioTitle(stringResource(if (entering) R.string.week5_record else R.string.week5_profile),
                if (entering) listOfNotNull(child.name, studioChildAge(child.dateOfBirth)).joinToString(" · ") else studioChildId(child)) { if (entering) entering = false else onBack() }
            ConnectionNotice()
            if (!entering) {
                StudioCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        StudioInitials(child.name, null, large = true)
                        Column(Modifier.weight(1f)) {
                            Text(child.name, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Text(listOfNotNull(studioChildAge(child.dateOfBirth), centre.name, guardianName)
                                .joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SyncBadge(progress.recordStatus("child", child.clientUuid, child.syncStatus == "PENDING"))
                        }
                    }
                    state.items.filter { it.childClientUuid == child.clientUuid }.maxByOrNull { it.measurementDate }?.let { last ->
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.week5_latest), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Text(studioDate(last.measurementDate), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioMetric(R.string.studio_weight_label, stringResource(R.string.studio_kg_value, last.weightKg))
                            StudioMetric(R.string.studio_height_label, stringResource(R.string.studio_cm_value, last.lengthHeightCm))
                            StudioMetric(R.string.studio_muac_label, last.muacMm?.let { stringResource(R.string.studio_mm_value, it) } ?: "—")
                        }
                    }
                    if (canWrite) BalMitrButton(stringResource(R.string.week5_record), enabled = !state.busy, onClick = { entering = true })
                    else if (scope.role in setOf("aww", "admin")) Text(stringResource(R.string.week5_consent_required))
                }
            }
            if (state.busy) CircularProgressIndicator(Modifier.size(24.dp))
            if (state.message != MeasurementMessage.NONE) Text(stringResource(when (state.message) {
                MeasurementMessage.SAVED -> R.string.sync_saved
                MeasurementMessage.SYNCED -> R.string.week5_synced
                MeasurementMessage.REFRESHED -> R.string.week5_refreshed
                else -> R.string.week5_failure
            }), color = if (state.message == MeasurementMessage.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            if (entering) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    color = Ink.SoftTeal, border = BorderStroke(1.dp, Color(0xFFC7E4DC))) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = Ink.PrimaryDark)
                        Text(stringResource(R.string.week5_method_guidance), color = Ink.PrimaryDark,
                            fontSize = 12.5.sp, lineHeight = 20.sp)
                    }
                }
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White,
                    border = BorderStroke(1.dp, Ink.Border)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.week5_date), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Surface(onClick = {
                        val now = Calendar.getInstance()
                        DatePickerDialog(context, { _, y, m, d -> date = formatBirthDate(y, m, d) },
                            now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
                            .apply { datePicker.maxDate = now.timeInMillis }.show()
                    }, enabled = !state.busy, shape = RoundedCornerShape(16.dp),
                        color = Ink.BackgroundIvory, border = BorderStroke(1.dp, Ink.Border)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (date.isBlank()) stringResource(R.string.week5_choose_date) else studioDate(date),
                                Modifier.weight(1f), fontSize = 14.5.sp)
                            Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                        }
                    }
                }
                VisitNumber(R.string.studio_form_weight, R.string.studio_form_kg, weight) { weight = it }
                VisitNumber(R.string.studio_form_height, R.string.studio_form_cm, height) { height = it }
                VisitChoices(R.string.studio_form_method, listOf("lying" to R.string.week5_lying,
                    "standing" to R.string.week5_standing), position) { position = it }
                VisitNumber(R.string.studio_form_muac, R.string.studio_form_mm, muac) { muac = it }
                VisitChoices(R.string.week5_oedema, listOf("no" to R.string.week5_no, "yes" to R.string.week5_yes,
                    "unsure" to R.string.studio_form_uncertain), oedema) { oedema = it }
                if (oedema == "unsure") Text(stringResource(R.string.studio_form_resolve), color = Ink.Warning)
                Text(stringResource(R.string.week6_review_pending), color = Ink.TextSecondary, fontSize = 12.sp)
                val previewDraft = MeasurementDraft(date, weight, height, position, oedema == "yes", muac.trim().ifBlank { null })
                growthWarnings(previewDraft, child.dateOfBirth, state.items).forEach { warning ->
                    Text(stringResource(when (warning) {
                        "same_day_measurement" -> R.string.week6_same_day_warning
                        "position_differs_from_age_guidance" -> R.string.week6_method_warning
                        else -> R.string.week6_height_warning
                    }), color = MaterialTheme.colorScheme.tertiary)
                }
                if (requiredError) Text(stringResource(R.string.week5_required), color = MaterialTheme.colorScheme.error)
                BalMitrButton(stringResource(R.string.studio_form_review), enabled = canWrite && !state.busy && oedema != "unsure", onClick = {
                    val draft = MeasurementDraft(date, weight, height, position, oedema == "yes", muac.trim().ifBlank { null })
                    requiredError = !measurementInputReady(draft, child.dateOfBirth, oedema)
                    if (!requiredError) {
                        reviewing = true
                    }
                })
                if (reviewing && canWrite) AlertDialog(
                    onDismissRequest = { reviewing = false },
                    title = { Text(stringResource(R.string.studio_review)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text(child.name)
                            Text(date)
                            Text(stringResource(R.string.week5_weight) + " · " + weight)
                            Text(stringResource(R.string.week5_height) + " · " + height)
                            if (muac.isNotBlank()) Text(stringResource(R.string.week5_muac) + " · " + muac)
                            Text(stringResource(if (position == "lying") R.string.week5_lying else R.string.week5_standing))
                            Text(stringResource(R.string.week5_oedema) + " · " +
                                stringResource(if (oedema == "yes") R.string.week5_yes else R.string.week5_no))
                        }
                    },
                    dismissButton = { TextButton({ reviewing = false }) { Text(stringResource(R.string.studio_edit)) } },
                    confirmButton = {
                        Button(onClick = {
                            reviewing = false
                            if (measurementInputReady(previewDraft, child.dateOfBirth, oedema)) {
                                awaitingSave = true
                                model.save(scope, centre, child.clientUuid, previewDraft)
                            }
                        }, enabled = !state.busy) { Text(stringResource(R.string.week5_save)) }
                    })
                }
                }
            } else {
                StudioSegments(listOf("overview" to R.string.week5_tab_growth,
                    "followup" to R.string.week5_tab_followup, "visits" to R.string.week5_tab_visits,
                    "diet" to R.string.week5_tab_diet), profileTab) {
                    profileTab = it
                }
                if (profileTab == "diet") {
                    DietPanel(child, centre.id, { nutrition = "suggestions" }, { nutrition = "foods" })
                } else if (profileTab == "overview") {
                TextButton({ profileTab = "growth" }) { Text(stringResource(R.string.studio_growth_charts)) }
                if (child.serverId != null && child.consentStatus == "recorded") {
                    TextButton(onClick = { nutrition = "risk" }) { Text(stringResource(R.string.w8_detail)) }
                    if (scope.role == "aww") LinkPanel(childModel, scope, child.serverId)
                    if (scope.role == "supervisor") {
                        ChildReport(childModel.analytics, scope, centre.id, child.serverId)
                    }
                }
                Text(stringResource(R.string.week5_latest), style = MaterialTheme.typography.titleMedium)
                if (state.items.isEmpty()) Text(stringResource(R.string.week5_empty))
                state.items.filter { it.childClientUuid == child.clientUuid }.forEach { item ->
                    OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                        Text(studioDate(item.measurementDate), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.week5_values, item.weightKg, item.lengthHeightCm))
                        SyncBadge(progress.recordStatus("measurement", item.clientUuid, item.syncStatus == "PENDING"))
                        if (item.syncStatus == "PENDING" && child.consentStatus == "recorded") ProvisionalPanel(child, item)
                    } }
                }
                if (state.items.isEmpty()) Text(stringResource(R.string.week5_assessment_pending), color = MaterialTheme.colorScheme.onSurfaceVariant)
                SyncPanel(progress, currentLink(), state.busy || workspace.busy, childModel::sync)
                OutlinedButton(onClick = { model.fetch(scope, centre, child.clientUuid) }, enabled = !state.busy && child.serverId != null, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.week5_refresh)) }
                if (child.serverId == null) Text(stringResource(R.string.week5_child_pending))
                } else {
                    Text(stringResource(if (child.serverId == null) R.string.week5_child_pending
                        else R.string.week5_consent_required))
                }
            }
        }
    }
}
