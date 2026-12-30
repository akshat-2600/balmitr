package org.balmitr.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import android.app.DatePickerDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
    var referralChild by remember(scope, centre, childId) { mutableStateOf<String?>(null) }
    val target = referralChild
    if (target != null && scope.role == "aww") {
        CareScreen(model, scope, centre, target, referrals = true) { referralChild = null }
        return
    }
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
    LazyColumn(modifier = Modifier.fillMaxSize().safeDrawingPadding().studioEnter(selected to level),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = back) { Text(stringResource(R.string.w8_back)) }
            Text(stringResource(if (selected == null) R.string.w8_attention else R.string.w8_detail),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(centre.name, style = MaterialTheme.typography.titleMedium)
            ConnectionNotice()
            Text(stringResource(R.string.w8_preview), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (data?.cached == true && data.rows.isNotEmpty()) {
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
            val counts = remember(data, before) { filterRisk(data.rows, null, before).groupingBy { it.level }.eachCount() }
            riskLevels.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { id ->
                        val fill = when (id) {
                            "high" -> 0xFFFCEAEA
                            "watch" -> 0xFFFDF2DF
                            "low" -> 0xFFE6F4EC
                            else -> 0xFFEEF3F1
                        }
                        Surface(onClick = { level = if (level == id) null else id },
                            modifier = Modifier.weight(1f), color = androidx.compose.ui.graphics.Color(fill),
                            border = BorderStroke(1.dp, if (level == id) Ink.PrimaryTeal else Ink.Border),
                            shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(14.dp)) {
                                Text(stringResource(when (id) {
                                    "high" -> R.string.studio_priority_attention
                                    "watch" -> R.string.studio_monitor
                                    else -> levelLabel(id)
                                }), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text((counts[id] ?: 0).toString(), fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                            }
                        }
                    }
                }
            }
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
            RiskCard(row, selected != null, referral = if (scope.role == "aww") {
                { referralChild = row.childId }
            } else null) { selected = row.childId }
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
internal fun RiskCard(row: RiskEntity, detail: Boolean, referral: (() -> Unit)? = null, open: () -> Unit) {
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Color.White,
        border = BorderStroke(1.dp, Ink.Border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioInitials(row.name, row.level)
                Column(Modifier.weight(1f)) {
                    Text(row.name, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    row.measured?.let { Text(stringResource(R.string.w8_date, studioDate(it)), fontSize = 12.sp, color = Ink.TextSecondary) }
                }
            }
            Text(stringResource(R.string.w8_method, row.version), style = MaterialTheme.typography.labelLarge)
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Ink.BackgroundIvory) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.w8_level, stringResource(levelLabel(row.level))),
                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        color = when (row.level) {
                            "high" -> Ink.Critical
                            "watch" -> Ink.Warning
                            else -> Ink.TextPrimary
                        })
                    Text(stringResource(trend), Modifier.weight(1f), fontSize = 12.sp, color = Ink.TextSecondary)
                }
            }
            factors.take(3).forEach { reason ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = Ink.PrimaryTeal)
                    Text(reason, fontSize = 13.sp, lineHeight = 19.sp, color = Ink.TextSecondary)
                }
            }
            val action = stringResource(if (detail) R.string.w8_factors else R.string.w8_detail)
            val spoken = if (detail) action else stringResource(R.string.w8_open, row.name)
            Button(onClick = { if (detail) explain = true else open() }, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                Text(action, if (detail) Modifier else Modifier.clearAndSetSemantics {})
            }
        }
    }
    if (detail) OutlinedCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(stringResource(R.string.w8_ml), Modifier.padding(16.dp))
    }
    if (explain) ModalBottomSheet(onDismissRequest = { explain = false }, containerColor = Color.White,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        val title = stringResource(R.string.w8_sheet)
        Column(Modifier.studioEnter(row.childId, sheet = true).semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(row.name, Modifier.semantics { heading() }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(row.childId.take(8), row.measured?.let {
                        stringResource(R.string.w8_date, studioDate(it))
                    }).joinToString(" · "), fontSize = 12.sp, color = Ink.TextSecondary)
                }
                FilledTonalIconButton(onClick = { explain = false }, shape = RoundedCornerShape(12.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Ink.BackgroundIvory)) {
                    Icon(Icons.Filled.Close, stringResource(R.string.studio_close_details))
                }
            }
            HorizontalDivider(color = Ink.Border)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(when (row.level) {
                    "high" -> R.string.studio_priority_attention
                    "watch" -> R.string.studio_monitor
                    else -> levelLabel(row.level)
                }), Modifier.weight(1f), fontWeight = FontWeight.Bold, color = when (row.level) {
                    "high" -> Ink.Critical
                    "watch" -> Ink.Warning
                    else -> Ink.PrimaryDark
                })
                Text(stringResource(trend), Modifier.weight(1f), textAlign = TextAlign.End, fontSize = 13.sp)
            }
            HorizontalDivider(color = Ink.Border)
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color(0xFFF4F7F6),
                border = BorderStroke(1.dp, Ink.Border)) {
                Text(stringResource(R.string.w8_method, row.version), Modifier.padding(14.dp), fontSize = 13.sp)
            }
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Ink.SoftSaffron,
                border = BorderStroke(1.dp, Color(0xFFF0D5A3)), contentColor = Color(0xFF804700)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.studio_risk_disclaimer), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(stringResource(R.string.w8_preview), fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
            Text(title, Modifier.semantics { heading() }, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (factors.isEmpty()) Text(stringResource(R.string.w8_none))
            factors.forEach { factor ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("•", color = Ink.PrimaryTeal)
                    Text(factor, fontSize = 13.sp, lineHeight = 19.sp, color = Ink.TextSecondary)
                }
            }
            if (referral != null) Button(onClick = { explain = false; referral() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
                Text(stringResource(R.string.studio_open_referrals))
            }
            TextButton(onClick = { explain = false }) { Text(stringResource(R.string.w8_back)) }
        }
    }
}
