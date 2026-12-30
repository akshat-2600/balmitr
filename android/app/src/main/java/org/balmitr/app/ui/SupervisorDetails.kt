package org.balmitr.app.ui

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.ui.theme.BalMitrColors as Ink

@Composable
internal fun CentreSummaryCard(stats: CentreStats, month: String, open: () -> Unit) {
    val coverage = stats.coverage
    StudioCard(Modifier.clickable(onClick = open)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.studio_centres), null, Modifier.size(36.dp)
                .background(Ink.SoftTeal, RoundedCornerShape(12.dp)).padding(9.dp), tint = Ink.PrimaryTeal)
            Column(Modifier.weight(1f)) {
                Text(stats.centre.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(monthLabel(month), fontSize = 12.sp, color = Ink.TextSecondary)
            }
            Text(coverageText(coverage.share?.toDouble()), fontWeight = FontWeight.Bold, color = Ink.PrimaryTeal)
        }
        CoverageBar(coverage.share)
        Text(stringResource(R.string.sup_ratio, coverage.count, coverage.total), fontSize = 12.sp, color = Ink.TextSecondary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CentreSheet(stats: CentreStats, month: String, close: () -> Unit, reports: () -> Unit, children: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, containerColor = androidx.compose.ui.graphics.Color.White,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stats.centre.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(monthLabel(month), color = Ink.TextSecondary)
            Column(Modifier.fillMaxWidth().background(Ink.SoftTeal, RoundedCornerShape(16.dp)).padding(14.dp)) {
                Metric(R.string.awc_coverage, stats.coverage)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.awc_underweight to stats.waz, R.string.awc_stunting to stats.haz,
                    R.string.awc_wasting to stats.whz).forEach { (label, value) ->
                    StudioMetric(label, coverageText(value.share?.toDouble()))
                }
            }
            Button(reports, Modifier.fillMaxWidth()) { Text(stringResource(R.string.sup_view)) }
            OutlinedButton(children, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_children)) }
            HorizontalDivider()
            DetailMetrics(stats)
            OutlinedButton(close, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_close)) }
        }
    }
}

@Composable
internal fun SupervisorReport(repo: AnalyticsRepository, scope: ChildScope, centre: CentreAccess, month: String,
                              csv: Boolean, deny: () -> Unit) {
    val context = LocalContext.current
    val jobs = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val label = stringResource(if (csv) R.string.sup_export else R.string.awc_share)
    StudioCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.studio_reports), null, Modifier.size(40.dp)
                .background(Ink.SoftTeal, RoundedCornerShape(12.dp)).padding(10.dp), tint = Ink.PrimaryTeal)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (csv) R.string.sup_csv_report else R.string.sup_report),
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(centre.name + " · " + monthLabel(month), fontSize = 12.sp, color = Ink.TextSecondary)
                Text(stringResource(if (csv) R.string.sup_csv else R.string.sup_pdf), color = Ink.PrimaryTeal, fontSize = 12.sp)
            }
        }
        Text(stringResource(R.string.awc_private), fontSize = 12.sp, lineHeight = 16.sp)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) Text(stringResource(R.string.sup_failed), color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!csv) Box(Modifier.weight(1f)) {
                ReportButton(repo, scope, centre.id, month, null, previewOnly = true, enabled = !busy)
            }
            Button({
                busy = true
                failed = false
                jobs.launch {
                    try {
                        val intent = withContext(Dispatchers.IO) {
                            if (csv) csvShare(context, repo.exportCsv(scope, centre.id, month))
                            else {
                                val id = repo.generate(scope, centre.id, month, null)
                                reportShare(context, repo.download(scope, centre.id, id))
                            }
                        }
                        context.startActivity(Intent.createChooser(intent, label))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: AnalyticsDenied) {
                        deny()
                    } catch (_: Exception) {
                        failed = true
                    } finally { busy = false }
                }
            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), enabled = !busy, shape = RoundedCornerShape(16.dp)) {
                Text(stringResource(if (csv) R.string.sup_export else R.string.sup_share))
            }
        }
    }
}
