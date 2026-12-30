package org.balmitr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.CareKind
import org.balmitr.app.data.local.CareEntity
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import org.json.JSONObject

internal data class CareEvent(val key: String, val date: String, val label: Int, val summary: String,
    val record: CareEntity? = null, val measurement: MeasurementEntity? = null)

internal fun careHistory(child: ChildEntity, centre: String, records: List<CareEntity>,
    measurements: List<MeasurementEntity>): List<CareEvent> {
    if (child.centreServerId != centre || child.deletedAt != null ||
        child.consentStatus != "recorded" || child.serverId.isNullOrBlank()) return emptyList()
    val events = records.filter { it.centreId == centre && it.childId == child.serverId }.mapNotNull { row ->
        val data = JSONObject(row.fields)
        val key = row.kind + "/" + row.id
        when (row.kind) {
            CareKind.TASK.path -> CareEvent(key, row.dueOn ?: data.optString("completed_on"),
                R.string.studio_care_task, data.optString("reason"), row)
            CareKind.VISIT.path -> CareEvent(key, data.optString("visited_on"),
                R.string.studio_care_visit, data.optString("observations"), row)
            CareKind.REFERRAL.path -> CareEvent(key, data.optString("updated_at").take(10),
                R.string.studio_care_ref, data.optString("destination") + " — " + data.optString("reason"), row)
            CareKind.INTERVENTION.path -> CareEvent(key, data.optString("occurred_on"),
                R.string.studio_care_event, data.optString("description"), row)
            else -> null
        }
    }
    val visits = measurements.filter { it.childClientUuid == child.clientUuid }.map {
        CareEvent("measurement/" + it.clientUuid, it.measurementDate, R.string.studio_care_measure, "", measurement = it)
    }
    return (events + visits).sortedWith(compareByDescending<CareEvent> { it.date }.thenBy { it.key })
}

internal val taskBuckets = listOf(TaskFilter.OVERDUE, TaskFilter.TODAY, TaskFilter.UPCOMING, TaskFilter.DONE)

internal fun taskSections(tasks: List<CareEntity>, today: String): Map<TaskFilter, List<CareEntity>> {
    val groups = tasks.filter { it.kind == CareKind.TASK.path }.groupBy { taskFilter(it.dueOn, today) }
    return taskBuckets.associateWith { bucket ->
        val rows = groups[bucket].orEmpty()
        if (bucket == TaskFilter.DONE) rows.sortedByDescending { JSONObject(it.fields).optString("completed_on") }
        else rows.sortedBy { it.dueOn }
    }
}

internal fun taskTint(bucket: TaskFilter) = when (bucket) {
    TaskFilter.OVERDUE -> Color(0xFFC42F2F)
    TaskFilter.TODAY -> Color(0xFF995800)
    TaskFilter.DONE -> Color(0xFF207A50)
    else -> Ink.PrimaryTeal
}

@Composable
internal fun CareFilters(options: List<Pair<String, String>>, current: String, enabled: Boolean, pick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (id, label) ->
            FilterChip(current == id, { pick(id) }, { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                enabled = enabled, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 38.dp),
                border = BorderStroke(1.dp, if (current == id) Ink.PrimaryTeal else Ink.Border),
                colors = FilterChipDefaults.filterChipColors(containerColor = Color.White, labelColor = Ink.TextSecondary,
                    selectedContainerColor = Ink.PrimaryTeal, selectedLabelColor = Color.White))
        }
    }
}

@Composable
internal fun TaskHeading(bucket: TaskFilter, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(when (bucket) {
            TaskFilter.OVERDUE -> Icons.Filled.Warning
            TaskFilter.DONE -> Icons.Filled.CheckCircle
            TaskFilter.TODAY -> Icons.Filled.Notifications
            else -> Icons.Filled.DateRange
        }, null, Modifier.size(16.dp), tint = taskTint(bucket))
        Text(stringResource(bucket.label), Modifier.weight(1f).semantics { heading() },
            fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = taskTint(bucket))
        Text(count.toString(), fontSize = 12.sp, color = Ink.TextSecondary)
    }
}

@Composable
internal fun FollowUpCard(row: CareEntity, name: String, bucket: TaskFilter, open: () -> Unit,
    sync: @Composable () -> Unit) {
    val data = JSONObject(row.fields)
    Surface(onClick = open, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = Color.White, contentColor = Ink.TextPrimary, border = BorderStroke(1.dp, Ink.Border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(data.optString("reason").ifBlank { stringResource(R.string.care_tasks) },
                    Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("›", fontSize = 20.sp, color = Ink.TextSecondary)
            }
            Text(name, fontSize = 13.sp, color = Ink.TextSecondary)
            Text(row.dueOn?.let { stringResource(R.string.studio_care_due, studioDate(it)) }
                ?: (stringResource(R.string.care_done) + " · " + studioDate(data.optString("completed_on"))),
                fontSize = 12.sp, color = taskTint(bucket), fontWeight = FontWeight.SemiBold)
            if (data.optBoolean("provisional")) Text(stringResource(R.string.care_provisional))
            sync()
        }
    }
}

@Composable
internal fun ReferralSteps(stage: String, stages: Map<String, Int>) {
    val current = stages.keys.indexOf(stage)
    if (current < 0) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        stages.values.forEachIndexed { index, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val active = index <= current
                Box(Modifier.size(24.dp).background(if (!active) Color(0xFFEEF3F1)
                    else if (stage == "closed") Ink.Success else Ink.PrimaryTeal, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text(if (index < current || stage == "closed") "✓" else (index + 1).toString(),
                        color = if (active) Color.White else Ink.TextSecondary, fontSize = 11.sp)
                }
                Text(stringResource(label), color = if (active) Ink.TextPrimary else Ink.TextSecondary,
                    fontSize = 11.sp, lineHeight = 15.sp, fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
internal fun TimelineCard(event: CareEvent, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(24.dp).fillMaxHeight()) {
            Spacer(Modifier.align(Alignment.Center).fillMaxHeight().width(2.dp).background(Ink.Border))
            Icon(when (event.record?.kind) {
                CareKind.VISIT.path -> Icons.Filled.Home
                CareKind.REFERRAL.path -> Icons.Filled.Send
                CareKind.TASK.path -> Icons.Filled.DateRange
                else -> Icons.Filled.Info
            }, null, Modifier.padding(top = 16.dp).size(24.dp).background(Ink.SoftTeal, CircleShape).padding(5.dp),
                tint = Ink.PrimaryTeal)
        }
        StudioCard(Modifier.weight(1f)) {
            Text(stringResource(event.label), fontSize = 14.sp, color = Ink.TextPrimary, fontWeight = FontWeight.Bold)
            if (event.date.isNotBlank()) Text(studioDate(event.date), fontSize = 12.sp, color = Ink.TextSecondary)
            event.measurement?.let { visit ->
                val muac = visit.muacMm?.let { " · " + stringResource(R.string.studio_muac_label) +
                    " " + stringResource(R.string.studio_mm_value, it) }.orEmpty()
                Text(stringResource(R.string.studio_local_visit, visit.weightKg, visit.lengthHeightCm) + muac)
            }
            if (event.summary.isNotBlank()) Text(event.summary, color = Ink.TextSecondary, fontSize = 13.sp)
            content()
        }
    }
}
