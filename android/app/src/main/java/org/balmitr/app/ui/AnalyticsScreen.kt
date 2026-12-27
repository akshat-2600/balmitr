package org.balmitr.app.ui

import androidx.activity.compose.BackHandler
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
internal fun AnalyticsScreen(model: ChildViewModel, scope: ChildScope, back: () -> Unit,
                             openCentre: (CentreAccess) -> Unit) {
    BackHandler(onBack = back)
    var month by rememberSaveable { mutableStateOf(currentMonth()) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableIntStateOf(1) }
    var menu by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val query = DashboardQuery(month, filter, page)
    var data by remember(scope, query) { mutableStateOf<DashboardPage?>(null) }
    var loading by remember(scope, query) { mutableStateOf(true) }
    val access by SyncJobs.access.collectAsState()
    val sync by SyncJobs.progress.collectAsState()
    val revisions = scope.centres.filter { filter == null || it.id == filter }
        .map { sync[scope.userId to it.id]?.revision ?: 0L }
    LaunchedEffect(scope, query, refresh, access, revisions) {
        data = null
        loading = true
        data = try {
            withContext(Dispatchers.IO) { model.analytics.load(scope, query) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
        loading = false
        if (data != null) {
            delay(if (data?.cached == true) 30000L else 300000L)
            refresh++
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(back) { Text(stringResource(R.string.awc_back)) }
            TextButton({ refresh++ }, enabled = !loading) { Text(stringResource(R.string.awc_refresh)) }
        }
        Text(stringResource(R.string.awc_dashboard), style = MaterialTheme.typography.headlineSmall)
        PeriodSelector(month) { month = it; page = 1 }
        Box {
            OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) {
                Text(scope.centres.find { it.id == filter }?.name ?: stringResource(R.string.awc_all))
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.awc_all)) },
                    { filter = null; page = 1; menu = false })
                scope.centres.forEach { centre ->
                    DropdownMenuItem({ Text(centre.name) }, { filter = centre.id; page = 1; menu = false })
                }
            }
        }
        val snapshot = data
        PullToRefreshBox(isRefreshing = loading, onRefresh = { refresh++ }, modifier = Modifier.weight(1f)) {
            key(query) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)) {
                    if (snapshot == null) {
                        if (!loading) item { Text(stringResource(R.string.awc_error), color = MaterialTheme.colorScheme.error) }
                    } else {
                        if (snapshot.cached) item { Text(stringResource(R.string.awc_cached)) }
                        if (snapshot.rows.isEmpty()) item { Text(stringResource(R.string.awc_empty)) }
                        items(snapshot.rows, key = { it.centre.id }) { stats ->
                            CentreCard(stats, model.analytics, scope, month, openCentre)
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                TextButton({ page-- }, enabled = page > 1) { Text(stringResource(R.string.awc_previous)) }
                                Text(stringResource(R.string.awc_page, page))
                                TextButton({ page++ }, enabled = snapshot.more && page < 100000) {
                                    Text(stringResource(R.string.awc_next))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CentreCard(stats: CentreStats, repo: AnalyticsRepository, scope: ChildScope,
                       month: String, openCentre: (CentreAccess) -> Unit) {
    var expanded by rememberSaveable(stats.centre.id) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stats.centre.name, style = MaterialTheme.typography.titleLarge)
            Metric(R.string.awc_coverage, stats.coverage)
            Metric(R.string.awc_underweight, stats.waz)
            Metric(R.string.awc_stunting, stats.haz)
            Metric(R.string.awc_wasting, stats.whz)
            Metric(R.string.awc_overweight, stats.overweight)
            TextButton({ expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.awc_less else R.string.awc_details))
            }
            if (expanded) {
                HorizontalDivider()
                Text(stringResource(R.string.awc_flags, stats.obese, stats.oedema))
                Metric(R.string.awc_followup, stats.tasks)
                Metric(R.string.awc_referrals, stats.referrals)
                Text(stringResource(R.string.awc_trend, changeText(stats.trend)))
                Text(stringResource(R.string.awc_intervention, stats.treated, changeText(stats.interventions)))
                Text(stringResource(R.string.awc_note), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.awc_quality, stats.flagged, stats.visits))
                if (stats.digitPreference) Text(stringResource(R.string.awc_digit))
                ReportButton(repo, scope, stats.centre.id, month, null)
                OutlinedButton({ openCentre(stats.centre) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.awc_children))
                }
            }
        }
    }
}

@Composable
private fun changeText(change: Change): String = change.delta?.let {
    stringResource(R.string.awc_pairs, NumberFormat.getNumberInstance().format(it), change.pairs)
} ?: stringResource(R.string.awc_no_data)

@Composable
private fun Metric(label: Int, metric: Fraction) {
    val share = metric.share
    val value = if (share == null) stringResource(R.string.awc_no_data) else
        stringResource(R.string.awc_ratio, metric.count, metric.total,
            NumberFormat.getPercentInstance().apply { maximumFractionDigits = 2 }.format(share.toDouble()))
    val severe = if (share != null && metric.severe != null) stringResource(R.string.awc_severe, metric.severe) else ""
    Text(stringResource(R.string.awc_metric, stringResource(label), value, severe))
    if (share != null) LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth())
}
