package org.balmitr.app.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.balmitr.app.ui.theme.BalMitrColors as Ink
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
@OptIn(ExperimentalMaterial3Api::class)
internal fun CareScreen(model: ChildViewModel, scope: ChildScope, centre: CentreAccess, initial: String?,
                        visits: Boolean = false, referrals: Boolean = false, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    val progress = centreProgress(scope, centre)
    val children = state.children.filter { it.centreServerId == centre.id && !it.serverId.isNullOrBlank() &&
        it.consentStatus == "recorded" && it.deletedAt == null }.associateBy { it.serverId!! }
    var selected by rememberSaveable(scope.userId, centre.id, initial) { mutableStateOf(initial) }
    val child = selected?.let { children[it] }
    var kind by rememberSaveable(scope.userId, centre.id, initial, visits, referrals) {
        mutableStateOf(when {
            referrals -> CareKind.REFERRAL
            visits -> CareKind.VISIT
            else -> CareKind.TASK
        })
    }
    var timelineOrigin by rememberSaveable(scope.userId, centre.id, initial) { mutableStateOf(CareKind.TASK) }
    var referralFilter by rememberSaveable(selected) { mutableStateOf<String?>(null) }
    var filter by rememberSaveable(selected) { mutableStateOf<TaskFilter?>(null) }
    var records by remember(scope, centre) { mutableStateOf(emptyList<CareEntity>()) }
    var notice by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var pickingFor by remember(scope, centre) { mutableStateOf<CareKind?>(null) }
    var createFor by remember(scope, centre) { mutableStateOf<Pair<String, CareKind>?>(null) }
    var detailId by remember(selected, kind, filter) { mutableStateOf<String?>(null) }
    var form by remember(selected, kind) { mutableStateOf(false) }
    var edit by remember(selected, kind) { mutableStateOf<CareEntity?>(null) }
    var outcome by remember(selected, kind) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    val worker = scope.role == "aww"
    LaunchedEffect(child, worker) {
        if (child == null || !worker) {
            form = false
            edit = null
            outcome = null
        }
    }
    val jobs = rememberCoroutineScope()
    val today = careDateFormat().format(Date())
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
    var loadedRevision by remember(scope, centre) { mutableLongStateOf(-1L) }
    LaunchedEffect(scope, centre, progress?.revision, busy) {
        val revision = progress?.revision ?: 0L
        if (!busy && loadedRevision != revision) {
            loadedRevision = revision
            runAction {
                records = model.withCare(scope, centre) { cached(scope, centre) }
                outcome = null
            }
        }
    }
    fun save(previous: CareEntity?, changes: Map<String, String>) {
        val target = (if (previous == null) child else children[previous.childId]) ?: return
        val resource = kind
        runAction {
            val saved = model.withCare(scope, centre) { this.save(scope, centre, target, resource, changes, previous) }
            records = records.filterNot { it.id == saved.id && it.kind == saved.kind } + saved
            form = false
            notice = R.string.care_saved
            if (resource == CareKind.TASK) filter = null
            if (resource == CareKind.REFERRAL) referralFilter = null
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
    if (worker && pickingFor != null) {
        ModalBottomSheet(onDismissRequest = { pickingFor = null }) {
            Text(stringResource(R.string.studio_select_child), Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), contentPadding = PaddingValues(20.dp)) {
                items(children.values.toList(), key = { it.clientUuid }) { entry ->
                    TextButton({
                        val target = pickingFor ?: return@TextButton
                        val id = entry.serverId ?: return@TextButton
                        pickingFor = null
                        selected = id
                        createFor = id to target
                    }, Modifier.fillMaxWidth()) { Text(entry.name + " · " + entry.dateOfBirth) }
                }
            }
        }
    }
    LaunchedEffect(createFor, selected, kind) {
        val request = createFor ?: return@LaunchedEffect
        if (child == null || request.first != selected || !worker) { createFor = null; return@LaunchedEffect }
        if (kind != request.second) { kind = request.second; return@LaunchedEffect }
        createFor = null
        notice = 0
        edit = null
        form = true
    }
    if (form && child != null && worker) {
        CareForm(kind, edit, child.dateOfBirth, today, busy, notice,
            dismiss = { form = false }, childLabel = child.name + " · " + studioChildId(child),
            submit = { save(edit, it) })
        if (kind != CareKind.TASK) return
    }
    val scoped = remember(records, children, selected, centre.id) {
        records.filter { it.centreId == centre.id && it.childId in children &&
            (selected == null || it.childId == selected) }
    }
    val sections = remember(scoped, today) { taskSections(scoped, today) }
    val tasks = sections.values.flatten()
    val timeline = kind == CareKind.INTERVENTION
    val page = if (timeline) timelineOrigin else kind
    var measurements by remember(scope, centre, child, timeline, progress?.revision) {
        mutableStateOf(emptyList<org.balmitr.app.data.local.MeasurementEntity>())
    }
    LaunchedEffect(scope, centre, child, timeline, progress?.revision) {
        if (timeline && child != null) {
            try {
                measurements = model.timelineMeasurements(scope, centre, child)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { notice = R.string.care_failed }
        }
    }
    val events = remember(child, timeline, scoped, measurements, centre.id) {
        if (timeline && child != null) careHistory(child, centre.id, scoped, measurements) else emptyList()
    }
    val rows = remember(scoped, kind, referralFilter) {
        scoped.filter { it.kind == kind.path && (kind != CareKind.REFERRAL ||
            referralFilter == null || JSONObject(it.fields).optString("status") == referralFilter) }
            .sortedByDescending { JSONObject(it.fields).optString(if (kind == CareKind.VISIT) "visited_on" else "updated_at") }
    }
    fun statusOf(row: CareEntity): RecordStatus {
        val stream = careStreams.entries.single { it.value.path == row.kind }.key
        return progress.recordStatus(stream, row.id, row.pending)
    }
    fun startEntry(resource: CareKind) {
        if (busy || !worker) return
        if (child == null) pickingFor = resource
        else {
            notice = 0
            if (kind != resource) createFor = child.serverId!! to resource
            else { edit = null; form = true }
        }
    }
    var choosing by remember(scope, centre, kind) { mutableStateOf(false) }
    if (choosing) StudioChildPicker(children.values.toList(), busy, R.string.week5_consent_required,
        { choosing = false }) {
        choosing = false
        selected = it.serverId
        notice = 0
    }
    val details = tasks.firstOrNull { it.id == detailId && kind == CareKind.TASK }
    if (details != null) {
        val task = JSONObject(details.fields)
        val bucket = taskFilter(details.dueOn, today)
        val target = children.getValue(details.childId)
        val editable = worker && !busy && statusOf(details) != RecordStatus.FAILED &&
            details.dueOn != null && task.isNull("completed_on") && !task.optBoolean("provisional")
        ModalBottomSheet(onDismissRequest = { detailId = null }, containerColor = Color.White,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(task.optString("reason").ifBlank { stringResource(R.string.care_tasks) },
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(target.name, fontSize = 12.sp, color = Ink.TextSecondary)
                    }
                    IconButton({ detailId = null }) { Icon(Icons.Filled.Close, stringResource(R.string.studio_close_details)) }
                }
                HorizontalDivider(color = Ink.Border)
                Row(Modifier.fillMaxWidth().background(taskTint(bucket).copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                    .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(bucket.label), Modifier.weight(1f), color = taskTint(bucket), fontWeight = FontWeight.Bold)
                    Text(studioDate(details.dueOn ?: task.optString("completed_on")), fontSize = 12.sp)
                }
                if (!task.isNull("notes") && task.optString("notes").isNotBlank()) {
                    Text(stringResource(R.string.studio_care_notes), fontWeight = FontWeight.Bold)
                    Text(task.getString("notes"), color = Ink.TextSecondary)
                }
                SyncBadge(statusOf(details))
                if (task.optBoolean("provisional")) Text(stringResource(R.string.care_provisional))
                if (editable) {
                    var confirmDone by remember(details) { mutableStateOf(false) }
                    BalMitrButton(stringResource(R.string.care_complete), { confirmDone = true })
                    if (confirmDone) BalMitrConfirmationDialog(
                        stringResource(R.string.care_complete), stringResource(R.string.studio_confirm_done),
                        stringResource(R.string.care_confirm), stringResource(R.string.design_cancel),
                        { confirmDone = false; detailId = null; save(details, mapOf("completed_on" to today)) },
                        { confirmDone = false })
                    if (child != null && task.optString("rules_version").isEmpty()) {
                        TextButton({ detailId = null; edit = details; notice = 0; form = true }) {
                            Text(stringResource(R.string.care_edit))
                        }
                    }
                }
                if (child == null) TextButton({ detailId = null; selected = details.childId }) {
                    Text(stringResource(R.string.care_view_child))
                }
                OutlinedButton({ detailId = null }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.studio_close_details))
                }
            }
        }
    }
    key(selected, kind, filter, referralFilter) {
        LazyColumn(Modifier.fillMaxSize().background(Color(0xFFFAF8F5)).safeDrawingPadding().studioEnter(kind to filter),
            contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val planner = page == CareKind.TASK
                val title = stringResource(if (planner) R.string.care_tasks else titles.getValue(page))
                val subtitle = when {
                    planner -> stringResource(R.string.studio_care_active, tasks.count { it.dueOn != null }) +
                        " · " + (child?.name ?: centre.name)
                    page == CareKind.VISIT -> stringResource(R.string.studio_care_visit_hint)
                    else -> stringResource(R.string.studio_care_refer_hint)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null || !planner || !worker) StudioBack {
                        if (selected == null && !planner) kind = CareKind.TASK else back()
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, Modifier.semantics { heading() }, color = Ink.TextPrimary, fontSize = 19.sp,
                            lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                        Text(subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = Ink.TextSecondary)
                    }
                    if (worker && planner && (selected == null || child != null)) Button({ startEntry(CareKind.TASK) }, enabled = !busy && children.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(12.dp)) {
                        Text("+ " + stringResource(R.string.studio_schedule), fontSize = 13.sp)
                    }
                }
            }
            if (child != null || selected == null) item {
                val history = stringResource(if (page == CareKind.VISIT) R.string.studio_care_history else R.string.studio_care_track) +
                    " (" + scoped.count { it.kind == page.path } + ")"
                val tabs = buildList<Pair<String, String>> {
                    if (page == CareKind.VISIT && worker) add("create" to stringResource(R.string.studio_care_log))
                    if (page == CareKind.VISIT || page == CareKind.REFERRAL) add("list" to history)
                    else add("list" to stringResource(R.string.studio_nav_tasks))
                    if (page == CareKind.REFERRAL && worker) add("create" to stringResource(R.string.studio_care_new))
                    add("timeline" to stringResource(R.string.studio_care_timeline))
                }
                StudioTextSegments(tabs, if (timeline) "timeline" else "list") { option ->
                    if (!busy) when (option) {
                        "create" -> startEntry(page)
                        "timeline" -> { timelineOrigin = page; kind = CareKind.INTERVENTION; notice = 0 }
                        else -> if (timeline) kind = page
                    }
                }
            }
            if (kind == CareKind.TASK) item {
                CareFilters(listOf("" to (stringResource(R.string.studio_all) + " (" + tasks.size + ")")) +
                    taskBuckets.map { it.name to (stringResource(it.label) + " (" + sections.getValue(it).size + ")") },
                    filter?.name.orEmpty(), !busy) { filter = if (it.isEmpty()) null else TaskFilter.valueOf(it) }
            }
            if (kind == CareKind.REFERRAL) item {
                CareFilters(listOf("" to stringResource(R.string.studio_all)) +
                    referralStage.map { it.key to stringResource(it.value) }, referralFilter.orEmpty(), !busy) {
                    referralFilter = it.takeIf(String::isNotEmpty)
                }
            }
            if (kind != CareKind.TASK && initial == null) item {
                StudioCard {
                    if (timeline) Text(stringResource(R.string.studio_timeline), fontWeight = FontWeight.Bold)
                    OutlinedButton({ choosing = true }, Modifier.fillMaxWidth(), enabled = !busy && children.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp)) {
                        Text(child?.let { it.name + " · " + studioChildId(it) } ?:
                            stringResource(if (timeline) R.string.studio_select_child else R.string.studio_all))
                    }
                    if (timeline && child != null) Text(stringResource(R.string.studio_care_latest, events.size),
                        fontSize = 12.sp, color = Ink.TextSecondary)
                    if (!timeline && child != null) TextButton({ selected = null }) { Text(stringResource(R.string.studio_all)) }
                }
            }
            item {
                if (busy || state.busy) LoadingState()
                if (state.message.isNotBlank()) Text(state.message)
                if (notice != 0) Text(stringResource(notice), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (selected != null && child == null) Text(stringResource(R.string.week5_consent_required))
                else if (!busy && !state.busy && when {
                    timeline -> events.isEmpty()
                    kind == CareKind.TASK -> tasks.none { filter == null || taskFilter(it.dueOn, today) == filter }
                    else -> rows.isEmpty()
                }) EmptyState(stringResource(if (timeline && child == null) R.string.studio_select_child else R.string.care_empty))
            }
            if (kind == CareKind.TASK) {
                taskBuckets.forEach { bucket ->
                    val group = sections.getValue(bucket)
                    if ((filter == null || filter == bucket) && group.isNotEmpty()) {
                        item { TaskHeading(bucket, group.size) }
                        items(group, key = { it.id }) { row ->
                            FollowUpCard(row, children.getValue(row.childId).name, bucket, { detailId = row.id }) {
                                if (row.pending || statusOf(row) == RecordStatus.FAILED) SyncBadge(statusOf(row))
                            }
                        }
                    }
                }
            } else if (timeline) {
                items(events, key = { it.key }) { event ->
                    TimelineCard(event) {
                        event.measurement?.let { SyncBadge(progress.recordStatus("measurement", it.clientUuid, it.syncStatus == "PENDING")) }
                        event.record?.let { row ->
                            val data = JSONObject(row.fields)
                            SyncBadge(statusOf(row))
                            if (row.kind == CareKind.TASK.path) Text(stringResource(taskFilter(row.dueOn, today).label))
                            if (row.kind == CareKind.REFERRAL.path) referralStage[data.optString("status")]?.let { Text(stringResource(it)) }
                            if (row.kind == CareKind.INTERVENTION.path) {
                                if (worker && statusOf(row) != RecordStatus.FAILED) TextButton({
                                    edit = row; notice = 0; form = true
                                }, enabled = !busy) { Text(stringResource(R.string.care_edit)) }
                                if (!row.pending) {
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
                if (worker) item { BalMitrButton(stringResource(R.string.care_add), { startEntry(CareKind.INTERVENTION) },
                    enabled = !busy && children.isNotEmpty()) }
            } else items(rows, key = { it.id }) { row ->
                val data = JSONObject(row.fields)
                val stage = data.optString("status")
                val status = statusOf(row)
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(children.getValue(row.childId).name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        SyncBadge(status)
                    }
                    if (kind == CareKind.VISIT) {
                        Text(studioDate(data.getString("visited_on")), fontSize = 12.sp, color = Ink.TextSecondary)
                        Text(data.getString("observations"), fontSize = 13.sp)
                        Text(stringResource(R.string.care_counselling) + " · " + data.getString("counselling"), color = Ink.TextSecondary)
                        if (!data.isNull("notes") && data.optString("notes").isNotBlank()) Text(data.getString("notes"), color = Ink.TextSecondary)
                    } else {
                        Text(data.getString("destination"), color = Ink.PrimaryTeal)
                        ReferralSteps(stage, referralStage)
                        Text(data.getString("reason"), color = Ink.TextSecondary)
                    }
                    if (child == null) TextButton({ selected = row.childId; notice = 0 }, enabled = !busy) {
                        Text(stringResource(R.string.care_view_child))
                    } else if (worker && !busy && status != RecordStatus.FAILED && stage != "closed") {
                        TextButton({ edit = row; notice = 0; form = true }) { Text(stringResource(R.string.care_edit)) }
                        if (kind == CareKind.REFERRAL) ReferralAction(stage) { save(row, mapOf("status" to it)) }
                    }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    CareKind.entries.filter { it != kind }.forEach { tab ->
                        TextButton({ timelineOrigin = page; kind = tab; notice = 0 }, enabled = !busy) { Text(stringResource(titles.getValue(tab))) }
                    }
                }
                if (worker && kind == CareKind.TASK) ReminderToggle(scope)
                SyncPanel(progress, currentLink(), busy || state.busy, model::sync)
            }
        }
    }
}

@Composable
internal fun ReferralAction(stage: String, advance: (String) -> Unit) {
    val next = referralStage.keys.zipWithNext().firstOrNull { it.first == stage }?.second ?: return
    var confirm by remember(stage) { mutableStateOf(false) }
    val label = stringResource(R.string.care_advance, stringResource(referralStage.getValue(next)))
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)) { Text(label) }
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
@OptIn(ExperimentalMaterial3Api::class)
internal fun CareForm(kind: CareKind, previous: CareEntity?, birth: String, today: String,
                      busy: Boolean, notice: Int, dismiss: () -> Unit, childLabel: String = "",
                      submit: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    val original = remember(previous) { previous?.let { JSONObject(it.fields) } }
    val keys = if (kind == CareKind.REFERRAL) listOf("destination", "reason")
        else kind.keys.filterNot { it == "status" || it == "completed_on" }
    val fields = remember(kind, previous) {
        mutableStateMapOf<String, String>().apply {
            for (field in keys) put(field, original?.optString(field) ?: if (field.endsWith("_on")) today else "")
        }
    }
    var invalid by remember { mutableStateOf(false) }
    var review by remember(kind, previous) { mutableStateOf(false) }
    var discard by remember(kind, previous) { mutableStateOf(false) }
    val baseline = remember(kind, previous) { fields.toMap() }
    fun cancelForm() {
        if (busy) return
        if (review) review = false else if (baseline != fields) discard = true else dismiss()
    }
    if (discard) BalMitrConfirmationDialog(
        stringResource(R.string.design_discard_title), stringResource(R.string.design_discard_text),
        stringResource(R.string.design_discard), stringResource(R.string.design_cancel),
        { discard = false; dismiss() }, { discard = false }
    )
    @Composable fun FormBody() {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val header = when {
                review -> R.string.studio_visit_review
                kind == CareKind.TASK && previous == null -> R.string.studio_care_schedule
                else -> titles.getValue(kind)
            }
            if (kind == CareKind.TASK) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(header), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    IconButton(::cancelForm) { Icon(Icons.Filled.Close, stringResource(R.string.studio_close_details)) }
                }
                HorizontalDivider(color = Ink.Border)
            } else StudioTitle(stringResource(header), when (kind) {
                CareKind.VISIT -> stringResource(R.string.studio_care_visit_hint)
                CareKind.REFERRAL -> stringResource(R.string.studio_care_refer_hint)
                else -> ""
            }, ::cancelForm)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioCard {
                    if (childLabel.isNotEmpty()) {
                        Text(stringResource(R.string.studio_select_child), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(childLabel, Modifier.fillMaxWidth().background(Color(0xFFFAF8F5), RoundedCornerShape(16.dp)).padding(14.dp))
                    }
                    for (field in keys) {
                        val value = fields.getValue(field)
                        val label = stringResource(when (field) {
                            "due_on" -> R.string.studio_care_target
                            "destination" -> R.string.studio_care_place
                            "reason" -> if (kind == CareKind.TASK) R.string.studio_care_title else R.string.studio_care_reason
                            else -> labels.getValue(field)
                        })
                        if (review) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                            Text(value)
                        } else if (field.endsWith("_on")) {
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
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFFAF8F5),
                                    unfocusedBorderColor = Ink.Border, focusedBorderColor = Ink.PrimaryTeal),
                                placeholder = {
                                    when (field) {
                                        "observations" -> Text(stringResource(R.string.studio_care_observe))
                                        "counselling" -> Text(stringResource(R.string.studio_care_advice))
                                        "notes" -> Text(stringResource(R.string.studio_care_context))
                                        else -> Unit
                                    }
                                },
                                minLines = if (field == "observations" || field == "counselling" ||
                                    (kind == CareKind.REFERRAL && field == "reason")) 3 else 1,
                                supportingText = { Text(stringResource(R.string.care_length, value.length, limit)) },
                                isError = invalid && field != "notes" && value.isBlank(), maxLines = 5)
                        }
                    }
                }
                if (invalid || notice != 0) Text(stringResource(if (invalid) R.string.care_invalid else notice),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            }
            Button(enabled = !busy, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = {
                val data = fields.toMap()
                invalid = runCatching { validateCare(kind, data, birth, today, original) }.isFailure
                if (!invalid) {
                    if (kind == CareKind.VISIT && !review) review = true else submit(data)
                }
            }) { Text(stringResource(when {
                review -> R.string.care_confirm
                kind == CareKind.VISIT -> R.string.studio_care_review
                kind == CareKind.REFERRAL -> R.string.studio_care_send
                else -> R.string.care_save
            })) }
            TextButton(enabled = !busy, onClick = ::cancelForm, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (review) R.string.studio_edit else R.string.design_cancel))
            }
        }
    }
    if (kind == CareKind.TASK) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { next -> next != SheetValue.Hidden })
        ModalBottomSheet(onDismissRequest = ::cancelForm, sheetState = sheetState, containerColor = Color.White) { FormBody() }
    } else {
        BackHandler { cancelForm() }
        Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
            FormBody()
        }
    }
}

@Preview(widthDp = 320, heightDp = 640, showBackground = true)
@Preview(widthDp = 393, heightDp = 820, locale = "hi", showBackground = true)
@Composable
private fun CareVisitPreview() {
    BalMitrTheme {
        CareForm(CareKind.VISIT, null, "2025-01-01", "2026-12-27", false, 0, {}) {}
    }
}
