package org.balmitr.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.balmitr.app.R
import org.balmitr.app.data.*
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal fun currentMonth(): String {
    val now = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
    return String.format(Locale.US, "%04d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
}

internal fun shiftMonth(month: String, by: Int): String {
    val index = month.take(4).toInt() * 12 + month.takeLast(2).toInt() - 1 + by
    return String.format(Locale.US, "%04d-%02d", index / 12, index % 12 + 1)
}

@Composable
internal fun PeriodSelector(month: String, choose: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        TextButton({ choose(shiftMonth(month, -1)) }, enabled = month > "2000-01") {
            Text(stringResource(R.string.awc_previous))
        }
        Text(month, style = MaterialTheme.typography.titleMedium)
        TextButton({ choose(shiftMonth(month, 1)) }, enabled = month < currentMonth()) {
            Text(stringResource(R.string.awc_next))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnalyticsScreen(model: ChildViewModel, scope: ChildScope, back: () -> Unit, section: String = "home",
                             openReports: () -> Unit, openCentre: (CentreAccess) -> Unit) {
    BackHandler(onBack = back)
    var month by rememberSaveable { mutableStateOf(currentMonth()) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableIntStateOf(1) }
    var refresh by remember { mutableIntStateOf(0) }
    val access by SyncJobs.access.collectAsState()
    val query = DashboardQuery(month, filter, page)
    var data by remember(scope, query, access) { mutableStateOf<DashboardPage?>(null) }
    var loading by remember(scope, query, access) { mutableStateOf(true) }
    val sync by SyncJobs.progress.collectAsState()
    val revisions = scope.centres.filter { filter == null || it.id == filter }
        .map { sync[scope.userId to it.id]?.revision ?: 0L }
    var duration by rememberSaveable { mutableIntStateOf(5) }
    var format by rememberSaveable { mutableStateOf("all") }
    var order by remember { mutableIntStateOf(R.string.sup_lowest) }
    var drill by remember(scope, section, query, access) { mutableStateOf<String?>(null) }
    var denied by remember(scope, query, access) { mutableStateOf(false) }
    var historyCached by remember(scope, query, section, duration, refresh, revisions, access) { mutableStateOf(false) }
    var trend by remember(scope, query, access, duration, section, refresh, revisions) {
        mutableStateOf<List<CoverageMonth>>(emptyList())
    }
    val revoked = scope.role != "supervisor" || scope.centres.any { SyncJobs.revoked(scope, it) }
    LaunchedEffect(scope, query, refresh, access, revisions, revoked) {
        data = null
        denied = false
        loading = true
        drill = null
        if (revoked) return@LaunchedEffect
        data = try {
            withContext(Dispatchers.IO) { model.analytics.load(scope, query) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: AnalyticsDenied) {
            denied = true
            null
        } catch (_: Exception) { null }
        loading = false
    }
    val snapshot = data
    LaunchedEffect(snapshot, section, duration, query, scope, denied, revoked, refresh, access, revisions, loading) {
        if (denied || revoked || loading || snapshot == null) return@LaunchedEffect
        val ids = snapshot.rows.map { it.centre.id }.toSet()
        if (section == "home" && snapshot.rows.isNotEmpty()) {
            val series = mutableListOf(CoverageMonth(month, coverageTotals(snapshot.rows)))
            var useCache = snapshot.cached
            for (offset in 1 until duration) {
                val previous = shiftMonth(month, -offset)
                if (previous < "2000-01") break
                val history = if (snapshot.cached) null else try {
                    withContext(Dispatchers.IO) { model.analytics.matchingHistory(scope, query.copy(month = previous), ids) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: AnalyticsDenied) {
                    denied = true
                    data = null
                    return@LaunchedEffect
                } catch (_: Exception) { null }
                val matched = history?.rows
                useCache = useCache || history?.cached == true
                series.add(CoverageMonth(previous, matched?.let(::coverageTotals)))
            }
            trend = series.reversed()
            historyCached = useCache
            if (useCache) {
                delay(30000L)
                refresh++
                return@LaunchedEffect
            }
        }
        delay(if (snapshot.cached) 30000L else 300000L)
        refresh++
    }
    val all = stringResource(R.string.awc_all)
    val chosen = scope.centres.find { it.id == filter }
    var period by remember { mutableStateOf(false) }
    val isReports = section == "reports"
    val isHome = section == "home"
    val title = stringResource(when (section) {
        "centres" -> R.string.studio_nav_centres
        "reports" -> R.string.sup_reports
        else -> R.string.sup_overview
    })
    val screenModifier = Modifier.fillMaxSize().background(Ink.BackgroundIvory).statusBarsPadding().studioEnter(section)
    if (denied || revoked) {
        Column(screenModifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            StudioCard {
                Icon(Icons.Filled.Lock, null, Modifier.align(Alignment.CenterHorizontally)
                    .background(Color(0xFFFCEAEA), RoundedCornerShape(16.dp)).padding(12.dp), tint = Color(0xFFB32D2D))
                Text(stringResource(R.string.sup_denied), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.sup_restricted))
                OutlinedButton(back, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_back)) }
                if (!revoked) TextButton({ filter = null; page = 1; refresh++ }) { Text(stringResource(R.string.sup_reset)) }
            }
        }
        return
    }
    if (period) AlertDialog(onDismissRequest = { period = false },
        title = { Text(stringResource(R.string.sup_period)) }, text = {
            Column {
                PeriodSelector(month) { month = it; page = 1 }
                if (isHome) Row {
                    listOf(5, 3, 1).forEach { count ->
                        FilterChip(duration == count, { duration = count }, modifier = Modifier.weight(1f),
                            label = { Text(if (count == 1) monthLabel(month) else stringResource(R.string.sup_months, count)) })
                    }
                }
            }
        }, confirmButton = { TextButton({ period = false }) { Text(stringResource(R.string.awc_close)) } })
    PullToRefreshBox(isRefreshing = loading, onRefresh = { refresh++ }, modifier = screenModifier) {
        key(scope, section, query) {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(20.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(if (page > 1 || snapshot?.more == true) R.string.sup_page else R.string.sup_scope),
                                fontSize = 13.sp, color = Ink.TextSecondary)
                        }
                        IconButton({ refresh++ }, enabled = !loading) {
                            Icon(Icons.Filled.Refresh, stringResource(R.string.awc_refresh), tint = Ink.PrimaryTeal)
                        }
                    }
                }
                if (isReports) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to R.string.sup_all, "pdf" to R.string.sup_pdf, "csv" to R.string.sup_csv).forEach { (id, label) ->
                            FilterChip(format == id, { format = id }, { Text(stringResource(label)) },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ink.PrimaryTeal, selectedLabelColor = Color.White))
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SupervisorMenu(chosen?.name ?: all, listOf("" to all) + scope.centres.map { it.id to it.name },
                            Modifier.weight(1f)) { filter = it.takeIf { id -> id.isNotEmpty() }; page = 1 }
                        val first = shiftMonth(month, 1 - duration).coerceAtLeast("2000-01")
                        val periodText = if (isHome && duration > 1) stringResource(R.string.sup_range, monthLabel(first), monthLabel(month)) else monthLabel(month)
                        OutlinedButton({ period = true }, Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Ink.TextPrimary)) {
                            Text(periodText, Modifier.weight(1f), fontSize = 13.sp)
                            Icon(Icons.Filled.ArrowDropDown, null)
                        }
                    }
                }
                if (snapshot == null) {
                    if (!loading) item {
                        StudioCard {
                            Text(stringResource(R.string.awc_error), color = MaterialTheme.colorScheme.error)
                            OutlinedButton({ refresh++ }) { Text(stringResource(R.string.retry)) }
                        }
                    }
                } else {
                    if (snapshot.cached || historyCached) item { Text(stringResource(R.string.awc_cached)) }
                    if (snapshot.rows.isEmpty()) item { StudioEmpty(stringResource(R.string.awc_empty)) }
                    else if (isReports) {
                        items(snapshot.rows, key = { it.centre.id }) { stats ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (format != "csv") SupervisorReport(model.analytics, scope, stats.centre, month, false) { denied = true }
                                if (format != "pdf") SupervisorReport(model.analytics, scope, stats.centre, month, true) { denied = true }
                            }
                        }
                    } else {
                        if (isHome) {
                            item { CoverageHero(snapshot.rows) }
                            item { CoverageDistribution(coverageTotals(snapshot.rows)) }
                            item { if (trend.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth()) else MonthlyTrend(trend) }
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.sup_summary), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                SupervisorMenu(stringResource(order), listOf(R.string.sup_lowest, R.string.sup_gap, R.string.sup_name)
                                    .map { it.toString() to stringResource(it) }, Modifier.weight(1f)) { order = it.toInt() }
                            }
                        }
                        items(orderedCentres(snapshot.rows, order), key = { it.centre.id }) { stats ->
                            CentreSummaryCard(stats, month) { drill = stats.centre.id }
                        }
                    }
                    if (page > 1 || snapshot.more) item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ page-- }, enabled = page > 1) { Text(stringResource(R.string.awc_previous)) }
                            Text(stringResource(R.string.awc_page, page))
                            TextButton({ page++ }, enabled = snapshot.more && page < 100000) { Text(stringResource(R.string.awc_next)) }
                        }
                    }
                }
            }
        }
    }
    snapshot?.rows?.find { it.centre.id == drill }?.let { stats ->
        CentreSheet(stats, month, { drill = null }, {
            drill = null
            page = 1
            filter = stats.centre.id
            openReports()
        }, { drill = null; openCentre(stats.centre) })
    }
}

@Composable
internal fun DetailMetrics(stats: CentreStats) {
    Metric(R.string.awc_underweight, stats.waz)
    Metric(R.string.awc_stunting, stats.haz)
    Metric(R.string.awc_wasting, stats.whz)
    Metric(R.string.awc_overweight, stats.overweight)
    Text(stringResource(R.string.awc_flags, stats.obese, stats.oedema))
    Metric(R.string.awc_followup, stats.tasks)
    Metric(R.string.awc_referrals, stats.referrals)
    Text(stringResource(R.string.awc_trend, changeText(stats.trend)))
    Text(stringResource(R.string.awc_intervention, stats.treated, changeText(stats.interventions)))
    Text(stringResource(R.string.awc_note), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.awc_quality, stats.flagged, stats.visits))
    if (stats.digitPreference) Text(stringResource(R.string.awc_digit))
}

@Composable
private fun changeText(change: Change): String = change.delta?.let {
    stringResource(R.string.awc_pairs, NumberFormat.getNumberInstance().format(it), change.pairs)
} ?: stringResource(R.string.awc_no_data)

@Composable
internal fun Metric(label: Int, metric: Fraction) {
    val share = metric.share
    val value = if (share == null) stringResource(R.string.awc_no_data) else
        stringResource(R.string.awc_ratio, metric.count, metric.total,
            NumberFormat.getPercentInstance().apply { maximumFractionDigits = 2 }.format(share.toDouble()))
    val severe = if (share != null && metric.severe != null) stringResource(R.string.awc_severe, metric.severe) else ""
    Text(stringResource(R.string.awc_metric, stringResource(label), value, severe))
    if (share != null) LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth())
}
