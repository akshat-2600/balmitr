package org.balmitr.app.ui

import android.app.DatePickerDialog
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

internal fun measurementInputReady(draft: MeasurementDraft, birth: String, oedemaChoice: String): Boolean =
    oedemaChoice in setOf("yes", "no") && validMeasurementDraft(draft, birth)

@Composable
fun MeasurementScreen(scope: ChildScope, centre: CentreAccess, child: ChildEntity, childModel: ChildViewModel, onBack: () -> Unit,
                      model: MeasurementViewModel = viewModel()) {
    val state by model.state.collectAsState()
    val workspace by childModel.state.collectAsState()
    val progress = centreProgress(scope, centre)
    var entering by rememberSaveable(child.clientUuid) { mutableStateOf(false) }
    var profileTab by rememberSaveable(child.clientUuid) { mutableStateOf("overview") }
    var date by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var weight by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var height by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var muac by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var position by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var oedema by rememberSaveable(child.clientUuid) { mutableStateOf("") }
    var requiredError by rememberSaveable(child.clientUuid) { mutableStateOf(false) }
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
    BackHandler { if (entering) entering = false else onBack() }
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
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { if (entering) entering = false else onBack() }) { Text(stringResource(R.string.design_back)) }
            Text(stringResource(when {
                entering -> R.string.week5_record
                profileTab == "diet" -> R.string.week5_tab_diet
                else -> R.string.week5_profile
            }), style = MaterialTheme.typography.headlineMedium)
            Text(child.name, style = MaterialTheme.typography.titleMedium)
            Text(centre.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (entering) ConnectionNotice()
            else {
                SyncBadge(progress.recordStatus("child", child.clientUuid, child.syncStatus == "PENDING"))
                SyncPanel(progress, currentLink(), state.busy || workspace.busy, childModel::sync)
            }
            if (state.busy) CircularProgressIndicator(Modifier.size(24.dp))
            if (state.message != MeasurementMessage.NONE) Text(stringResource(when (state.message) {
                MeasurementMessage.SAVED -> R.string.sync_saved
                MeasurementMessage.SYNCED -> R.string.week5_synced
                MeasurementMessage.REFRESHED -> R.string.week5_refreshed
                else -> R.string.week5_failure
            }), color = if (state.message == MeasurementMessage.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            if (entering) {
                Text(stringResource(R.string.week5_date))
                OutlinedButton(enabled = !state.busy, onClick = {
                    val now = Calendar.getInstance()
                    DatePickerDialog(context, { _, y, m, d -> date = formatBirthDate(y, m, d) },
                        now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).apply { datePicker.maxDate = now.timeInMillis }.show()
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(date.ifBlank { stringResource(R.string.week5_choose_date) }) }
                OutlinedTextField(weight, { weight = it }, label = { Text(stringResource(R.string.week5_weight)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(height, { height = it }, label = { Text(stringResource(R.string.week5_height)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(muac, { muac = it }, label = { Text(stringResource(R.string.week5_muac)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.week5_method_guidance))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(position == "lying", { position = "lying" }, label = { Text(stringResource(R.string.week5_lying)) })
                    FilterChip(position == "standing", { position = "standing" }, label = { Text(stringResource(R.string.week5_standing)) })
                }
                Text(stringResource(R.string.week5_oedema))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(oedema == "yes", { oedema = "yes" }, label = { Text(stringResource(R.string.week5_yes)) })
                    FilterChip(oedema == "no", { oedema = "no" }, label = { Text(stringResource(R.string.week5_no)) })
                }
                val previewDraft = MeasurementDraft(date, weight, height, position, oedema == "yes", muac.trim().ifBlank { null })
                growthWarnings(previewDraft, child.dateOfBirth, state.items).forEach { warning ->
                    Text(stringResource(when (warning) {
                        "same_day_measurement" -> R.string.week6_same_day_warning
                        "position_differs_from_age_guidance" -> R.string.week6_method_warning
                        else -> R.string.week6_height_warning
                    }), color = MaterialTheme.colorScheme.tertiary)
                }
                if (requiredError) Text(stringResource(R.string.week5_required), color = MaterialTheme.colorScheme.error)
                BalMitrButton(stringResource(R.string.week5_save), enabled = !state.busy, onClick = {
                    val draft = MeasurementDraft(date, weight, height, position, oedema == "yes", muac.trim().ifBlank { null })
                    requiredError = !measurementInputReady(draft, child.dateOfBirth, oedema)
                    if (!requiredError) {
                        awaitingSave = true
                        model.save(scope, centre, child.clientUuid, draft)
                    }
                })
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("overview" to R.string.week5_tab_overview, "growth" to R.string.week5_tab_growth,
                        "followup" to R.string.week5_tab_followup, "visits" to R.string.week5_tab_visits,
                        "diet" to R.string.week5_tab_diet).forEach { (id, label) ->
                        FilterChip(selected = profileTab == id, onClick = { profileTab = id }, label = { Text(stringResource(label)) })
                    }
                }
                if (profileTab == "growth") {
                    GrowthPanel(scope, centre, child)
                } else if (profileTab == "diet") {
                    DietPanel(child, centre.id, { nutrition = "suggestions" }, { nutrition = "foods" })
                } else if (profileTab == "overview") {
                if (child.serverId != null && child.consentStatus == "recorded") {
                    TextButton(onClick = { nutrition = "risk" }) { Text(stringResource(R.string.w8_detail)) }
                    if (scope.role == "aww") LinkPanel(childModel, scope, child.serverId)
                    if (scope.role == "supervisor") {
                        ChildReport(childModel.analytics, scope, centre.id, child.serverId)
                    }
                }
                Text(stringResource(R.string.week5_latest), style = MaterialTheme.typography.titleMedium)
                if (state.items.isEmpty()) Text(stringResource(R.string.week5_empty))
                state.items.forEach { item ->
                    OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                        Text(item.measurementDate, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.week5_values, item.weightKg, item.lengthHeightCm))
                        SyncBadge(progress.recordStatus("measurement", item.clientUuid, item.syncStatus == "PENDING"))
                        if (item.syncStatus == "PENDING" && child.consentStatus == "recorded") ProvisionalPanel(child, item)
                    } }
                }
                Text(stringResource(R.string.week5_assessment_pending), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (canWrite) BalMitrButton(stringResource(R.string.week5_record), enabled = !state.busy, onClick = { entering = true })
                else if (scope.role in setOf("aww", "admin")) Text(stringResource(R.string.week5_consent_required))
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
