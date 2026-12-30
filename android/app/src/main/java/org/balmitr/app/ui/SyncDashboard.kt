package org.balmitr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.SyncProgress
import org.balmitr.app.data.SyncQueueEntry
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import java.text.DateFormat
import java.util.Date

internal enum class SyncDisplay { CHECKING, DENIED, RUNNING, CONFLICT, FAILED, RETRY, OFFLINE, PENDING, REFRESH, CONFIRMED, READY }

internal fun syncDisplay(progress: SyncProgress?, link: LinkState): SyncDisplay = when {
    progress == null -> SyncDisplay.CHECKING
    progress.phase == "denied" -> SyncDisplay.DENIED
    progress.phase == "running" -> SyncDisplay.RUNNING
    "conflict" in progress.issues.values -> SyncDisplay.CONFLICT
    progress.failed > 0 || progress.issues.isNotEmpty() -> SyncDisplay.FAILED
    progress.phase == "retry" -> SyncDisplay.RETRY
    progress.pending > 0 || progress.queue.isNotEmpty() -> SyncDisplay.PENDING
    progress.assessmentsPending -> SyncDisplay.REFRESH
    link == LinkState.OFFLINE -> SyncDisplay.OFFLINE
    progress.phase == "idle" && progress.lastSync != null -> SyncDisplay.CONFIRMED
    else -> SyncDisplay.READY
}

internal fun canStartSync(progress: SyncProgress?, link: LinkState, busy: Boolean) =
    !busy && link != LinkState.OFFLINE && progress?.phase !in setOf("running", "denied")

@Composable
internal fun OfflineSyncBanner(link: LinkState, progress: SyncProgress?, open: () -> Unit) {
    if (link == LinkState.CONNECTED) return
    val count = progress?.let { it.pending + it.failed }
    val label = when {
        link == LinkState.LIMITED -> stringResource(R.string.studio_sync_weak)
        count == null || progress?.phase == "denied" -> stringResource(R.string.studio_sync_off)
        else -> stringResource(R.string.studio_sync_wait, count)
    }
    Surface(color = Color(0xFFFDF2DE), contentColor = Color(0xFF844900), shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFFF5D499)), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp).heightIn(min = 50.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Info, null, Modifier.size(16.dp))
            Text(label, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
            TextButton(open, contentPadding = PaddingValues(4.dp)) {
                Text(stringResource(R.string.studio_sync_view), color = Color(0xFF844900),
                    textDecoration = TextDecoration.Underline, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SyncPill(text: String, warning: Boolean = false, error: Boolean = false) {
    val background = if (error) Color(0xFFFCEAEA) else if (warning) Color(0xFFFDF2DE) else Ink.SoftTeal
    val foreground = if (error) Color(0xFF971F1F) else if (warning) Color(0xFF844900) else Color(0xFF005E58)
    Surface(shape = RoundedCornerShape(18.dp), color = background, contentColor = foreground,
        border = BorderStroke(1.dp, foreground.copy(alpha = .2f))) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SyncOverview(progress: SyncProgress?, link: LinkState, busy: Boolean, last: String, sync: () -> Unit) {
    val mode = syncDisplay(progress, link)
    val problem = mode == SyncDisplay.FAILED || mode == SyncDisplay.DENIED || mode == SyncDisplay.RETRY
    val title = when (mode) {
        SyncDisplay.CHECKING -> R.string.studio_sync_check
        SyncDisplay.DENIED, SyncDisplay.FAILED -> R.string.studio_sync_problem
        SyncDisplay.RETRY -> R.string.sync_failed
        SyncDisplay.RUNNING -> R.string.studio_sync_waiting
        SyncDisplay.CONFLICT -> R.string.studio_sync_conflicted
        SyncDisplay.OFFLINE -> R.string.studio_sync_cache
        SyncDisplay.PENDING -> R.string.sync_saved
        SyncDisplay.REFRESH -> R.string.studio_sync_refresh
        SyncDisplay.CONFIRMED -> R.string.studio_sync_confirm
        SyncDisplay.READY -> R.string.studio_sync_ready
    }
    val explanation = when (mode) {
        SyncDisplay.DENIED -> R.string.sync_denied
        SyncDisplay.FAILED -> if ("denied" in progress?.issues?.values.orEmpty()) R.string.sync_denied else R.string.sync_review
        SyncDisplay.RETRY -> R.string.sync_retry
        SyncDisplay.RUNNING -> R.string.studio_sync_upload
        SyncDisplay.CONFLICT -> R.string.sync_conflict
        SyncDisplay.OFFLINE -> R.string.sync_offline
        SyncDisplay.PENDING -> if (link == LinkState.OFFLINE) R.string.sync_offline else R.string.studio_sync_upload
        SyncDisplay.REFRESH -> R.string.sync_assessments_pending
        SyncDisplay.CONFIRMED -> R.string.studio_sync_ok
        else -> R.string.studio_sync_info
    }
    StudioCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.studio_cloud), null, Modifier.size(54.dp))
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SyncPill(stringResource(when {
                    link == LinkState.OFFLINE -> R.string.studio_sync_off
                    link == LinkState.LIMITED -> R.string.studio_sync_weak
                    mode == SyncDisplay.RUNNING -> R.string.sync_running
                    mode == SyncDisplay.CONFIRMED -> R.string.design_status_synced
                    problem -> R.string.studio_sync_failed_label
                    else -> R.string.studio_sync_on
                }), link != LinkState.CONNECTED || mode == SyncDisplay.CONFLICT, problem)
                Text(stringResource(title), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(explanation), color = Ink.TextSecondary, fontSize = 13.sp, lineHeight = 20.sp)
                if (progress?.assessmentsPending == true && mode !in setOf(SyncDisplay.DENIED, SyncDisplay.REFRESH, SyncDisplay.RUNNING))
                    Text(stringResource(R.string.sync_assessments_pending), fontSize = 12.sp)
            }
        }
        if (mode == SyncDisplay.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.studio_sync_last_label to last,
                R.string.design_status_pending to (progress?.pending?.toString() ?: "—"),
                R.string.studio_sync_failed_label to (progress?.failed?.toString() ?: "—")).forEach { (label, value) ->
                Column(Modifier.weight(1f).fillMaxHeight().background(Ink.BackgroundIvory, RoundedCornerShape(16.dp))
                    .padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(label), color = Ink.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                    Text(value, fontSize = if (label == R.string.studio_sync_last_label) 12.sp else 16.sp,
                        lineHeight = 16.sp, fontWeight = FontWeight.Bold,
                        color = if (label == R.string.studio_sync_failed_label && (progress?.failed ?: 0) > 0)
                            Color(0xFFB32D2D) else Ink.TextPrimary)
                }
            }
        }
        Button(sync, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = canStartSync(progress, link, busy),
            shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(when (mode) {
                SyncDisplay.RUNNING -> R.string.sync_running
                SyncDisplay.RETRY -> R.string.retry
                else -> R.string.sync_now
            }))
        }
    }
}

@Composable
internal fun SyncEntryCard(entry: SyncQueueEntry, name: String?) {
    val label = when (entry.kind) {
        "child" -> R.string.studio_sync_child
        "measurement" -> R.string.studio_care_measure
        "home_visit" -> R.string.studio_care_visit
        "follow_up_task" -> R.string.studio_care_task
        "referral" -> R.string.studio_care_ref
        "intervention" -> R.string.studio_care_event
        else -> R.string.studio_sync_unknown
    }
    val conflict = entry.issue == "conflict"
    StudioCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(label) + (name?.let { " · $it" } ?: ""), Modifier.weight(1f),
                fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
            SyncPill(stringResource(when {
                conflict -> R.string.studio_sync_conflicted
                entry.issue != null -> R.string.studio_sync_failed_label
                else -> R.string.design_status_pending
            }), conflict, entry.issue != null && !conflict)
        }
        entry.date?.let { Text(studioDate(it), fontSize = 12.sp, color = Ink.TextSecondary) }
        when {
            conflict -> ConflictReview()
            entry.issue == "denied" -> Text(stringResource(R.string.sync_denied))
            entry.issue != null -> Text(stringResource(R.string.sync_review))
            entry.blocked -> Text(stringResource(R.string.studio_sync_hold))
            else -> Text(stringResource(R.string.sync_saved), color = Ink.TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun SyncDashboard(progress: SyncProgress?, link: LinkState, state: ChildScreenState,
    back: () -> Unit, sync: () -> Unit) {
    val centre = state.centre ?: return
    val locale = LocalConfiguration.current.locales[0]
    val last = progress?.lastSync?.let {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(it))
    }
    val names = remember(state.children, centre) {
        state.children.filter { it.centreServerId == centre.id && it.deletedAt == null && it.consentStatus == "recorded" }
            .associate { it.clientUuid to it.name }
    }
    val queue = if (progress?.phase == "denied") emptyList() else progress?.queue.orEmpty()
    LazyColumn(Modifier.fillMaxSize().background(Ink.BackgroundIvory).safeDrawingPadding().studioEnter(centre.id),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            StudioTitle(stringResource(R.string.studio_sync_status_title),
                centre.name + " · " + (last?.let { stringResource(R.string.sync_last, it) }
                    ?: stringResource(R.string.sync_never)), back)
        }
        if (state.message.isNotBlank()) item { Text(state.message) }
        item { SyncOverview(progress, link, state.busy, last ?: "—", sync) }
        if (progress != null && progress.phase != "denied") {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.studio_sync_queue), Modifier.weight(1f).semantics { heading() },
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.studio_sync_total, queue.size), fontSize = 12.sp, color = Ink.TextSecondary)
                }
            }
            items(queue) { entry ->
                val name = names[entry.childClientUuid]
                SyncEntryCard(if (name == null) entry.copy(date = null) else entry, name)
            }
            if (queue.isEmpty() && progress.failed == 0 && progress.pending == 0 && progress.issues.isEmpty() &&
                progress.phase == "idle" && !progress.assessmentsPending) item {
                StudioCard {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.Check, null, Modifier.size(44.dp).background(Ink.SoftTeal, RoundedCornerShape(16.dp))
                            .padding(10.dp), tint = Ink.PrimaryTeal)
                        Text(stringResource(R.string.studio_sync_clear), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.studio_sync_clear_info), color = Ink.TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        item {
            StudioCard {
                Text(stringResource(R.string.studio_sync_storage), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.studio_sync_storage_info), fontSize = 12.sp, lineHeight = 19.sp,
                    color = Ink.TextSecondary)
            }
        }
    }
}
