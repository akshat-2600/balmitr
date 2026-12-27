package org.balmitr.app.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.data.local.RiskEntity
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun levelLabel(level: String?) = when (level) {
    "high" -> R.string.w8_high
    "watch" -> R.string.w8_watch
    "low" -> R.string.w8_low
    "unknown" -> R.string.w8_unknown
    else -> R.string.w8_all
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RiskScreen(model: ChildViewModel, scope: ChildScope, centre: CentreAccess,
                        childId: String? = null, onBack: () -> Unit) {
    var selected by rememberSaveable(scope.userId, centre.id, childId) { mutableStateOf(childId) }
    var level by rememberSaveable { mutableStateOf<String?>(null) }
    var before by rememberSaveable { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var snapshot by remember(scope, centre, attempt) { mutableStateOf<RiskSnapshot?>(null) }
    var failed by remember(scope, centre, attempt) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val revision = centreProgress(scope, centre)?.revision
    LaunchedEffect(scope, centre, attempt, lifecycle, revision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    val fresh = model.loadRisk(scope, centre)
                    snapshot = fresh
                    failed = false
                    delay(60_000L)
                }
            } catch (e: CancellationException) {
                snapshot = null
                throw e
            } catch (_: Exception) {
                snapshot = null
                failed = true
            }
        }
    }
    val back: () -> Unit = { if (selected != null && childId == null) selected = null else onBack() }
    BackHandler(onBack = back)
    val context = LocalContext.current
    val data = snapshot
    val rows = remember(data, level, before, selected) {
        if (selected != null) data?.rows.orEmpty().filter { it.childId == selected }
        else filterRisk(data?.rows.orEmpty(), level, before)
    }
    LazyColumn(modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = back) { Text(stringResource(R.string.w8_back)) }
            Text(stringResource(if (selected == null) R.string.w8_attention else R.string.w8_detail),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(centre.name, style = MaterialTheme.typography.titleMedium)
            ConnectionNotice()
            Text(stringResource(R.string.w8_preview), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (data?.cached == true) {
                Text(stringResource(R.string.w8_cached,
                    DateFormat.getDateTimeInstance().format(Date(data.rows.first().fetchedAt))),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error)
            }
            val loading = stringResource(R.string.w8_loading)
            if (data == null && !failed) LinearProgressIndicator(Modifier.fillMaxWidth().semantics {
                contentDescription = loading
            })
            else TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.w8_reload)) }
            if (failed) Text(stringResource(R.string.w8_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (data != null && selected == null) item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<String?>(null) + riskLevels).forEach { option ->
                    FilterChip(selected = level == option, onClick = { level = option },
                        label = { Text(stringResource(levelLabel(option))) })
                }
            }
            TextButton(onClick = {
                val now = Calendar.getInstance()
                DatePickerDialog(context, { _, y, m, d ->
                    before = String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, d)
                }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
            }) { Text(if (before == null) stringResource(R.string.w8_pick)
                      else stringResource(R.string.w8_before, before.orEmpty())) }
            if (before != null) TextButton(onClick = { before = null }) { Text(stringResource(R.string.w8_clear)) }
        }
        if (data != null && rows.isEmpty()) item {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.w8_empty), Modifier.padding(16.dp))
            }
        }
        items(rows, key = { it.childId }) { row ->
            RiskCard(row, selected != null) { selected = row.childId }
        }
    }
}

private fun factorLabel(code: String): Int? = when (code) {
    "SAM" -> R.string.w8_flag_sam
    "MAM" -> R.string.w8_flag_mam
    "severely_underweight" -> R.string.w8_flag_severely_underweight
    "moderately_underweight" -> R.string.w8_flag_moderately_underweight
    "severely_stunted" -> R.string.w8_flag_severely_stunted
    "stunted" -> R.string.w8_flag_stunted
    "overweight" -> R.string.w8_flag_overweight
    "obese" -> R.string.w8_flag_obese
    "WEIGHT_LOSS" -> R.string.w8_flag_weight_loss
    "WEIGHT_UNCHANGED" -> R.string.w8_flag_weight_unchanged
    "GROWTH_FALTERING_SUSPECTED" -> R.string.w8_flag_growth_faltering_suspected
    "STATUS_WORSENED" -> R.string.w8_flag_status_worsened
    "CHECK_MEASUREMENT" -> R.string.w8_flag_check_measurement
    "NOT_ENOUGH_DATA" -> R.string.w8_flag_not_enough_data
    "OVERDUE_FOLLOW_UP" -> R.string.w8_flag_overdue_follow_up
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RiskCard(row: RiskEntity, detail: Boolean, open: () -> Unit) {
    var explain by remember(row.childId, row.factorsJson, row.version) { mutableStateOf(false) }
    val context = LocalContext.current
    val factors = remember(row.factorsJson, context) {
        row.factors().map { (code, text) ->
            factorLabel(code)?.let { context.getString(it) } ?: text
        }
    }
    val trend = when (row.direction) {
        "up" -> R.string.w8_up
        "down" -> R.string.w8_down
        "steady" -> R.string.w8_steady
        else -> R.string.w8_no_trend
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(row.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.w8_method, row.version), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.w8_level, stringResource(levelLabel(row.level))),
                style = MaterialTheme.typography.titleMedium)
            row.measured?.let { Text(stringResource(R.string.w8_date, it)) }
            Text(stringResource(trend))
            factors.take(2).forEach { Text(it) }
            val action = stringResource(if (detail) R.string.w8_factors else R.string.w8_detail)
            val spoken = if (detail) action else stringResource(R.string.w8_open, row.name)
            TextButton(onClick = { if (detail) explain = true else open() },
                modifier = Modifier.semantics { contentDescription = spoken }) {
                Text(action, if (detail) Modifier else Modifier.clearAndSetSemantics {})
            }
        }
    }
    if (detail) OutlinedCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(stringResource(R.string.w8_ml), Modifier.padding(16.dp))
    }
    if (explain) ModalBottomSheet(onDismissRequest = { explain = false }) {
        val title = stringResource(R.string.w8_sheet)
        Column(Modifier.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.w8_method, row.version))
            if (factors.isEmpty()) Text(stringResource(R.string.w8_none))
            factors.forEach { Text(it) }
            Text(stringResource(R.string.w8_preview))
            TextButton(onClick = { explain = false }) { Text(stringResource(R.string.w8_back)) }
        }
    }
}
