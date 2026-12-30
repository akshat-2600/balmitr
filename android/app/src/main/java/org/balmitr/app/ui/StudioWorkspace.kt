package org.balmitr.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.data.local.CareEntity
import org.balmitr.app.ui.theme.BalMitrColors as Ink

internal enum class StudioTab(val route: String, val label: Int, val icon: Int) {
    Home("home", R.string.studio_nav_home, R.drawable.studio_home),
    Children("children", R.string.studio_nav_children, R.drawable.studio_children),
    Tasks("tasks", R.string.studio_nav_tasks, R.drawable.studio_tasks),
    Food("nutrition", R.string.studio_nav_nutrition, R.drawable.studio_nutrition),
    Growth("growth", R.string.studio_nav_growth, R.drawable.studio_growth),
    Guidance("guidance", R.string.studio_nav_guidance, R.drawable.studio_guidance),
    Overview("home", R.string.studio_nav_overview, R.drawable.studio_overview),
    Centres("centres", R.string.studio_nav_centres, R.drawable.studio_centres),
    Reports("reports", R.string.studio_nav_reports, R.drawable.studio_reports),
    Settings("profile", R.string.studio_nav_settings, R.drawable.studio_settings)
}

internal fun studioTabs(role: String) = run {
    when (role) {
        "caregiver" -> listOf(StudioTab.Home, StudioTab.Growth, StudioTab.Guidance, StudioTab.Settings)
        "supervisor" -> listOf(StudioTab.Overview, StudioTab.Centres, StudioTab.Reports, StudioTab.Settings)
        "aww", "admin" -> listOf(StudioTab.Home, StudioTab.Children, StudioTab.Tasks, StudioTab.Food)
        else -> emptyList()
    }
}

@Composable
internal fun StudioNavigation(role: String, current: String, select: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
        HorizontalDivider(color = Ink.Border)
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            studioTabs(role).forEach { item ->
                val active = current == item.route
                val tint by animateColorAsState(if (active) Ink.PrimaryDark else Ink.TextSecondary, label = "tab")
                val fill by animateColorAsState(if (active) Ink.SoftTeal else Color.Transparent, label = "pill")
                Column(Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
                    .selectable(active, role = Role.Tab) { select(item.route) }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.background(fill, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Icon(painterResource(item.icon), null, Modifier.size(19.dp), tint = tint)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(item.label), color = tint, fontSize = 11.sp, lineHeight = 14.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun StudioHeader(title: String, centre: String?, settings: () -> Unit, sync: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Brand()
            if (centre != null) Text(centre, color = Ink.TextSecondary, style = MaterialTheme.typography.bodySmall)

        }
        if (sync != null) Surface(onClick = sync, shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Ink.Border), color = Color.White) {
            Icon(painterResource(R.drawable.studio_sync), stringResource(R.string.studio_sync_status_title),
                Modifier.padding(14.dp).size(20.dp))
        }
        Surface(onClick = settings, shape = RoundedCornerShape(12.dp), color = Ink.PrimaryDark) {
            Icon(painterResource(R.drawable.studio_settings), stringResource(R.string.studio_nav_settings),
                Modifier.padding(14.dp).size(20.dp), tint = Color.White)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp)
        Text(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(java.util.Date()),
            color = Ink.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
internal fun StudioDashboard(state: ChildScreenState, risk: RiskSnapshot?, tasks: List<CareEntity>?,
    visits: List<org.balmitr.app.data.local.MeasurementEntity>?,
    children: () -> Unit, attention: () -> Unit, followUp: () -> Unit, profile: (String) -> Unit, shortcuts: @Composable () -> Unit) {
    val visible = state.children.filter { it.centreServerId == state.centre?.id && it.deletedAt == null }
    val eligible = visible.filter { it.consentStatus == "recorded" && it.serverId != null }.associateBy { requireNotNull(it.serverId) }
    val flags = risk?.rows?.filter { it.centreId == state.centre?.id && it.childId in eligible &&
        it.level in setOf("high", "watch") }?.sortedBy { it.level != "high" }
    val today = careDateFormat().format(java.util.Date())
    val local = visible.filter { it.consentStatus == "recorded" }.associateBy { it.clientUuid }
    val recent = visits?.filter { it.childClientUuid in local }
    val measured = recent?.count { it.measurementDate.startsWith(today.take(7)) }
    val due = tasks?.filter { it.centreId == state.centre?.id && it.kind == CareKind.TASK.path &&
        it.childId in eligible && it.dueOn == today }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Ink.PrimaryDark, contentColor = Color.White) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.studio_registered_children), color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                    Text(visible.size.toString(), fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold)
                    Text(if (measured == null || visible.isEmpty()) stringResource(R.string.design_cached_records)
                        else stringResource(R.string.studio_local_month, measured,
                            kotlin.math.round(100.0 * measured / visible.size).toInt()),
                        fontSize = 12.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = .85f))
                }
                Box(Modifier.size(76.dp, 68.dp).background(Ink.PrimaryTeal, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.studio_dashboard_growth), null, Modifier.fillMaxSize())
                }
            }
            Button(children, Modifier.fillMaxWidth().heightIn(min = 46.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(Color.White, Ink.PrimaryDark)) {
                Text(stringResource(R.string.studio_view_children), fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text("↗")
            }
        }
    }
    @Composable fun Section(label: Int, open: () -> Unit, rows: List<DashboardRow>?, empty: Int) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (label != R.string.studio_activity) TextButton(open) {
                Text(stringResource(if (label == R.string.studio_today) R.string.studio_open_tasks else R.string.studio_view_all))
            }
        }
        Surface(Modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Ink.Border)) {
            Column {
                if (rows.isNullOrEmpty()) Text(stringResource(if (rows == null) R.string.studio_unavailable else empty),
                    Modifier.padding(16.dp), color = Ink.TextSecondary)
                else rows.take(3).forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = Color(0xFFEEF3F1))
                    Row(Modifier.fillMaxWidth().clickable { profile(row.child.clientUuid) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (row.level != null) StudioInitials(row.child.name, row.level)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp)
                            Text(row.subtitle, color = when (row.level) {
                                "high" -> Ink.Critical
                                "watch" -> Ink.Warning
                                else -> Ink.TextSecondary
                            }, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        if (row.level != null) Text("›", color = Ink.TextSecondary)
                        row.date?.let { Text(it, color = if (label == R.string.studio_today) Ink.Warning else Ink.TextSecondary,
                            fontSize = 12.sp, modifier = Modifier.widthIn(max = 96.dp)) }
                    }
                }
            }
        }
    }
    Section(R.string.studio_attention, attention, flags?.take(3)?.map { flag ->
        val child = eligible.getValue(flag.childId)
        DashboardRow(child, child.name, stringResource(if (flag.level == "high") R.string.studio_priority_attention
            else R.string.studio_monitor), level = flag.level)
    }, R.string.studio_no_flags)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val formatter = java.text.SimpleDateFormat("dd MMM yyyy", locale).apply { timeZone = careDateFormat().timeZone }
    fun displayDate(value: String) = runCatching {
        formatter.format(requireNotNull(careDateFormat().parse(value)))
    }.getOrDefault(value)
    Section(R.string.studio_today, followUp, due?.take(3)?.map { task ->
        val child = eligible.getValue(task.childId)
        val reason = runCatching { org.json.JSONObject(task.fields).optString("reason") }.getOrNull()
        DashboardRow(child, reason?.takeIf { it.isNotBlank() } ?: stringResource(R.string.care_tasks),
            child.name, date = displayDate(today))
    }, R.string.studio_no_tasks)
    shortcuts()
    Section(R.string.studio_activity, children, recent?.take(2)?.map { visit ->
        val child = local.getValue(visit.childClientUuid)
        DashboardRow(child, child.name, stringResource(R.string.studio_local_visit, visit.weightKg, visit.lengthHeightCm),
            date = displayDate(visit.measurementDate))
    }, R.string.studio_no_activity)
}

private data class DashboardRow(
    val child: org.balmitr.app.data.local.ChildEntity,
    val title: String,
    val subtitle: String,
    val level: String? = null,
    val date: String? = null
)
