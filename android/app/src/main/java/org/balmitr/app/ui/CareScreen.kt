package org.balmitr.app.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.data.local.CareEntity
import org.balmitr.app.ui.components.*
import org.balmitr.app.ui.theme.BalMitrTheme
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal enum class TaskFilter(val label: Int) {
    OPEN(R.string.care_open), OVERDUE(R.string.care_overdue), TODAY(R.string.care_today),
    UPCOMING(R.string.care_upcoming), DONE(R.string.care_done)
}

internal fun taskFilter(due: String?, today: String) = when {
    due == null -> TaskFilter.DONE
    due < today -> TaskFilter.OVERDUE
    due == today -> TaskFilter.TODAY
    else -> TaskFilter.UPCOMING
}

private val titles = mapOf(CareKind.TASK to R.string.care_tasks, CareKind.VISIT to R.string.care_visits,
    CareKind.REFERRAL to R.string.care_referrals, CareKind.INTERVENTION to R.string.care_timeline)
private val labels = mapOf("due_on" to R.string.care_due, "reason" to R.string.care_reason,
    "visited_on" to R.string.care_visit_date, "observations" to R.string.care_observations,
    "counselling" to R.string.care_counselling, "notes" to R.string.care_notes,
    "destination" to R.string.care_destination, "occurred_on" to R.string.care_date,
    "description" to R.string.care_description, "completed_on" to R.string.care_completed)
private val referralStage = linkedMapOf("created" to R.string.care_created, "referred" to R.string.care_referred,
    "attended" to R.string.care_attended, "closed" to R.string.care_closed)

@Composable
internal fun CareScreen(model: ChildViewModel, scope: ChildScope, centre: CentreAccess, initial: String?,
                        visits: Boolean = false, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    val children = state.children.filter { it.centreServerId == centre.id && it.serverId != null &&
        it.consentStatus == "recorded" && it.deletedAt == null }.associateBy { it.serverId!! }
    var selected by rememberSaveable(scope.userId, centre.id, initial) { mutableStateOf(initial) }
    val child = selected?.let { children[it] }
    var kind by rememberSaveable(selected) { mutableStateOf(if (visits) CareKind.VISIT else CareKind.TASK) }
    var filter by rememberSaveable(selected) { mutableStateOf(TaskFilter.OPEN) }
    var records by remember(scope, centre) { mutableStateOf(emptyList<CareEntity>()) }
    var notice by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var form by remember(selected, kind) { mutableStateOf(false) }
    var edit by remember(selected, kind) { mutableStateOf<CareEntity?>(null) }
    var outcome by remember(selected, kind) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    val jobs = rememberCoroutineScope()
    val today = careDateFormat().format(Date())
    val worker = scope.role == "aww"
    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = 0
        jobs.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: CareConflict) {
                notice = R.string.care_conflict
            } catch (_: Exception) {
                notice = R.string.care_failed
            } finally { busy = false }
        }
    }
    LaunchedEffect(scope, centre) {
        runAction { records = model.withCare(scope, centre) { cached(scope, centre) } }
    }
    fun save(previous: CareEntity?, changes: Map<String, String>) {
        val target = child ?: return
        val resource = kind
        runAction {
            val saved = model.withCare(scope, centre) { this.save(scope, centre, target, resource, changes, previous) }
            records = records.filterNot { it.id == saved.id && it.kind == saved.kind } + saved
            form = false
            notice = R.string.care_saved
            if (resource == CareKind.TASK) filter = if (saved.dueOn == null) TaskFilter.DONE else TaskFilter.OPEN
            outcome = null
        }
    }
    val back: () -> Unit = {
        if (selected != null && initial == null) {
            selected = null
            notice = 0
        } else onBack()
    }
    BackHandler(onBack = back)
    if (form && child != null && worker) {
        CareForm(kind, edit, child.dateOfBirth, today, busy, notice,
            dismiss = { form = false }, submit = { save(edit, it) })
    }
    val rows = records.filter {
        it.kind == kind.path && it.childId in children && (selected == null || it.childId == selected) &&
            (kind != CareKind.TASK || if (filter == TaskFilter.OPEN) it.dueOn != null
                else taskFilter(it.dueOn, today) == filter)
    }.let { list ->
        when (kind) {
            CareKind.TASK -> if (filter == TaskFilter.DONE)
                list.sortedByDescending { JSONObject(it.fields).optString("completed_on") }
                else list.sortedBy { it.dueOn }
            CareKind.INTERVENTION -> list.sortedByDescending { JSONObject(it.fields).optString("occurred_on") }
            CareKind.VISIT -> list.sortedByDescending { JSONObject(it.fields).optString("visited_on") }
            CareKind.REFERRAL -> list.sortedByDescending { JSONObject(it.fields).optString("updated_at") }
        }
    }
    key(selected, kind, filter) {
        LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick = back) { Text(stringResource(R.string.design_back)) }
                Text(stringResource(titles.getValue(kind)), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium)
                Text(child?.name ?: centre.name, style = MaterialTheme.typography.titleMedium)
                if (child != null) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CareKind.entries.forEach { tab ->
                            FilterChip(tab == kind, { kind = tab; notice = 0 },
                                label = { Text(stringResource(titles.getValue(tab))) }, enabled = !busy)
                        }
                    }
                }
                if (kind == CareKind.TASK) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskFilter.entries.forEach { option ->
                            FilterChip(option == filter, { filter = option },
                                label = { Text(stringResource(option.label)) }, enabled = !busy)
                        }
                    }
                }
                OutlinedButton(onClick = {
                    runAction {
                        outcome = null
                        try {
                            records = model.withCare(scope, centre) { sync(scope, centre) }
                        } finally {
                            model.refreshCareChildren(scope, centre)
                            records = model.withCare(scope, centre) { cached(scope, centre) }
                        }
                        notice = R.string.care_synced
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(if (worker) R.string.care_sync else R.string.design_refresh))
                }
                if (worker && child != null) {
                    BalMitrButton(stringResource(R.string.care_add), {
                        edit = null; notice = 0; form = true
                    }, enabled = !busy)
                }
                if (busy) LoadingState()
                if (notice != 0) Text(stringResource(notice), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (selected != null && child == null) Text(stringResource(R.string.week5_consent_required))
                else if (rows.isEmpty() && !busy) EmptyState(stringResource(
                    if (selected == null && worker) R.string.care_start else R.string.care_empty))
            }
            items(rows, key = { it.id }) { row ->
                val data = JSONObject(row.fields)
                val stage = data.optString("status")
                val editable = worker && child != null && !busy
                BalMitrCard(if (child == null) children.getValue(row.childId).name else
                    stringResource(if (row.pending) R.string.design_status_pending else R.string.design_status_synced)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (kind == CareKind.TASK) {
                            val bucket = taskFilter(row.dueOn, today)
                            Text(stringResource(bucket.label), color = if (bucket == TaskFilter.OVERDUE)
                                MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            if (data.optBoolean("provisional")) Text(stringResource(R.string.care_provisional))
                        }
                        if (kind == CareKind.REFERRAL) referralStage[stage]?.let { Text(stringResource(it)) }
                        for (field in kind.keys) {
                            if (field in labels && !data.isNull(field) && data.optString(field).isNotBlank()) {
                                Text(stringResource(labels.getValue(field)), style = MaterialTheme.typography.labelLarge)
                                Text(data.getString(field))
                            }
                        }
                        if (child == null) {
                            TextButton(enabled = !busy, onClick = { selected = row.childId; notice = 0 }) {
                                Text(stringResource(R.string.care_view_child))
                            }
                        } else {
                            if (editable && stage != "closed" && data.isNull("completed_on") &&
                                data.optString("rules_version").isEmpty()) {
                                TextButton(onClick = { edit = row; notice = 0; form = true }) {
                                    Text(stringResource(R.string.care_edit))
                                }
                            }
                            if (editable && kind == CareKind.TASK && row.dueOn != null) {
                                TextButton(onClick = { save(row, mapOf("completed_on" to today)) }) {
                                    Text(stringResource(R.string.care_complete))
                                }
                            }
                            if (editable && kind == CareKind.REFERRAL) ReferralAction(stage) { save(row, mapOf("status" to it)) }
                            if (kind == CareKind.INTERVENTION && !row.pending) {
                                TextButton(enabled = !busy, onClick = {
                                    runAction {
                                        outcome = null
                                        outcome = row.id to model.withCare(scope, centre) { this.outcome(scope, centre, row.id) }
                                    }
                                }) { Text(stringResource(R.string.care_compare)) }
                                outcome?.takeIf { it.first == row.id }?.let { OutcomeText(it.second) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReferralAction(stage: String, advance: (String) -> Unit) {
    val next = referralStage.keys.zipWithNext().firstOrNull { it.first == stage }?.second ?: return
    var confirm by remember(stage) { mutableStateOf(false) }
    val label = stringResource(R.string.care_advance, stringResource(referralStage.getValue(next)))
    TextButton(onClick = { confirm = true }) { Text(label) }
    if (confirm) BalMitrConfirmationDialog(stringResource(R.string.care_referrals), label,
        stringResource(R.string.care_confirm), stringResource(R.string.design_cancel),
        { confirm = false; advance(next) }, { confirm = false })
}

@Composable
private fun OutcomeText(json: JSONObject) {
    val values = json.optJSONObject("z_change")
    if (json.optString("status") != "available" || values == null) {
        Text(stringResource(R.string.care_unavailable))
        return
    }
    Text(stringResource(R.string.care_period, json.getString("before"), json.getString("after")))
    for (key in listOf("waz", "haz", "whz")) {
        if (!values.isNull(key)) Text(stringResource(R.string.care_score, key.uppercase(Locale.ROOT), values.getDouble(key)))
    }
    Text(stringResource(R.string.care_caution))
}

@Composable
internal fun CareForm(kind: CareKind, previous: CareEntity?, birth: String, today: String,
                      busy: Boolean, notice: Int, dismiss: () -> Unit, submit: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    val original = remember(previous) { previous?.let { JSONObject(it.fields) } }
    val keys = kind.keys.filterNot { it == "status" || it == "completed_on" }
    val fields = remember(kind, previous) {
        mutableStateMapOf<String, String>().apply {
            for (field in keys) put(field, original?.optString(field) ?: if (field.endsWith("_on")) today else "")
        }
    }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text(stringResource(titles.getValue(kind))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (field in keys) {
                    val value = fields.getValue(field)
                    val label = stringResource(labels.getValue(field))
                    if (field.endsWith("_on")) {
                        BalMitrDateField(value, label, stringResource(R.string.week5_choose_date)) {
                            val parts = value.split("-").map { it.toInt() }
                            DatePickerDialog(context, { _, year, month, day ->
                                fields[field] = formatBirthDate(year, month, day)
                                invalid = false
                            }, parts[0], parts[1] - 1, parts[2]).apply {
                                if (field != "due_on") datePicker.maxDate = Calendar.getInstance().timeInMillis
                            }.show()
                        }
                    } else {
                        val limit = when (field) { "reason" -> 300; "destination" -> 200; else -> 1000 }
                        OutlinedTextField(value, { if (it.length <= limit) fields[field] = it; invalid = false },
                            enabled = !busy, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text(stringResource(R.string.care_length, value.length, limit)) },
                            isError = invalid && field != "notes" && value.isBlank(), maxLines = 5)
                    }
                }
                if (invalid || notice != 0) Text(stringResource(if (invalid) R.string.care_invalid else notice),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val data = fields.toMap()
                invalid = runCatching { validateCare(kind, data, birth, today, original) }.isFailure
                if (!invalid) submit(data)
            }) { Text(stringResource(R.string.care_save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.design_cancel)) }
        }
    )
}

@Preview(widthDp = 320, heightDp = 640, showBackground = true)
@Preview(widthDp = 393, heightDp = 820, locale = "hi", showBackground = true)
@Composable
private fun CareVisitPreview() {
    BalMitrTheme {
        CareForm(CareKind.VISIT, null, "2025-01-01", "2026-12-27", false, 0, {}, {})
    }
}
