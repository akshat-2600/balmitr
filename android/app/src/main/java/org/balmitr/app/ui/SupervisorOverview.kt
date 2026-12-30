package org.balmitr.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import java.text.DateFormatSymbols
import java.text.NumberFormat

internal data class CoverageTotals(val measured: Long, val total: Long) {
    val remaining get() = total - measured
    val share get() = if (total == 0L) null else measured.toDouble() / total
}

internal fun coverageTotals(rows: List<CentreStats>) = CoverageTotals(
    rows.sumOf { it.coverage.count.toLong() }, rows.sumOf { it.coverage.total.toLong() })

internal fun orderedCentres(rows: List<CentreStats>, order: Int) = when (order) {
    R.string.sup_name -> rows.sortedBy { it.centre.name.lowercase() }
    R.string.sup_gap -> rows.sortedByDescending { it.coverage.total - it.coverage.count }
    else -> rows.sortedBy { it.coverage.share ?: Float.POSITIVE_INFINITY }
}

@Composable
internal fun monthLabel(month: String, short: Boolean = false): String {
    val locale = LocalConfiguration.current.locales[0]
    val name = DateFormatSymbols.getInstance(locale).shortMonths[month.takeLast(2).toInt() - 1]
    return if (short) name else name + " " + month.take(4)
}

@Composable
internal fun coverageText(value: Double?): String = value?.let {
    NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0]).format(it)
} ?: stringResource(R.string.awc_no_data)

@Composable
internal fun SupervisorMenu(label: String, options: List<Pair<String, String>>, modifier: Modifier = Modifier,
                            select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(onClick = { expanded = true }, color = Color.White, shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Ink.Border)) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 17.sp)
                Icon(Icons.Filled.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { (id, name) ->
                DropdownMenuItem({ Text(name) }, { expanded = false; select(id) })
            }
        }
    }
}

@Composable
internal fun CoverageBar(value: Float?, hero: Boolean = false) {
    val tint = if (hero || (value ?: 0f) < .8f) Color(0xFFF5A623) else Ink.PrimaryTeal
    Box(Modifier.fillMaxWidth().height(if (hero) 10.dp else 8.dp).clip(RoundedCornerShape(8.dp))
        .background(if (hero) Color.White.copy(alpha = .15f) else Color(0xFFECF2F0))) {
        if (value != null && value > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(value).background(tint, RoundedCornerShape(8.dp)))
    }
}

@Composable
internal fun CoverageHero(rows: List<CentreStats>) {
    val totals = coverageTotals(rows)
    Surface(Modifier.fillMaxWidth(), color = Color(0xFF065C57), contentColor = Color.White, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.sup_coverage), fontSize = 13.sp)
                    Text(coverageText(totals.share), fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.sup_ratio, totals.measured, totals.total), fontSize = 13.sp)
                }
                Icon(painterResource(R.drawable.studio_growth), null, Modifier.size(44.dp)
                    .background(Color.White.copy(alpha = .12f), RoundedCornerShape(14.dp)).padding(11.dp), tint = Ink.SecondarySaffron)
            }
            CoverageBar(totals.share?.toFloat(), true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                listOf(Triple(R.drawable.studio_centres, R.string.studio_nav_centres, rows.size.toString()),
                    Triple(R.drawable.studio_children, R.string.studio_nav_children, totals.total.toString()),
                    Triple(R.drawable.studio_hourglass, R.string.sup_missing, totals.remaining.toString())).forEach { (icon, label, value) ->
                    Column(Modifier.weight(1f).fillMaxHeight().background(Color.White.copy(alpha = .1f), RoundedCornerShape(16.dp)).padding(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(icon), null, Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(stringResource(label), fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoverageDistribution(totals: CoverageTotals) {
    StudioCard {
        Text(stringResource(R.string.sup_distribution), fontWeight = FontWeight.Bold)
        if (totals.share == null) Text(stringResource(R.string.awc_no_data)) else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                        val ring = Stroke(width = 10.dp.toPx())
                        drawCircle(Color(0xFFF5A623), style = ring)
                        drawArc(Ink.PrimaryTeal, -90f, 360f * (totals.share ?: 0.0).toFloat(), false, style = ring)
                    }
                    Text(totals.total.toString(), fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(R.string.sup_measured to totals.measured, R.string.sup_missing to totals.remaining).forEach { (label, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(if (label == R.string.sup_measured) Ink.PrimaryTeal else Ink.SecondarySaffron,
                                RoundedCornerShape(10.dp)))
                            Text(stringResource(label), Modifier.weight(1f).padding(horizontal = 6.dp), fontSize = 12.sp)
                            Text(count.toString(), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

internal data class CoverageMonth(val month: String, val values: CoverageTotals?)

@Composable
internal fun MonthlyTrend(points: List<CoverageMonth>) {
    var table by rememberSaveable { mutableStateOf(false) }
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    StudioCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sup_trend), fontWeight = FontWeight.Bold)
                Text(if (points.size == 1) monthLabel(points.first().month) else
                    stringResource(R.string.sup_range, monthLabel(points.first().month), monthLabel(points.last().month)),
                    fontSize = 12.sp, color = Ink.TextSecondary)
            }
            TextButton({ table = !table }, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.textButtonColors(containerColor = Ink.SoftTeal)) {
                Text(stringResource(if (table) R.string.sup_chart else R.string.sup_table))
            }
        }
        if (table) {
            Row {
                listOf(R.string.sup_month, R.string.sup_measured, R.string.sup_missing).forEach {
                    Text(stringResource(it), Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            points.forEach { point ->
                HorizontalDivider(color = Ink.Border)
                Row(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(monthLabel(point.month), Modifier.weight(1f), fontSize = 12.sp)
                    Text(point.values?.measured?.toString() ?: "—", Modifier.weight(1f), color = Ink.PrimaryTeal)
                    Text(point.values?.remaining?.toString() ?: "—", Modifier.weight(1f))
                }
            }
        } else {
            val current = points[selected]
            Text(current.values?.let { stringResource(R.string.sup_legend, monthLabel(current.month), it.measured, it.remaining) }
                ?: stringResource(R.string.awc_no_data), Modifier.fillMaxWidth().background(Ink.BackgroundIvory,
                RoundedCornerShape(12.dp)).padding(10.dp), fontSize = 12.sp)
            val peak = points.maxOf { it.values?.total ?: 0L }.coerceAtLeast(1L)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
                points.forEachIndexed { index, point ->
                    val values = point.values
                    val date = monthLabel(point.month)
                    val description = values?.let { stringResource(R.string.sup_legend, date, it.measured, it.remaining) }
                        ?: (date + " " + stringResource(R.string.awc_no_data))
                    Column(Modifier.width(48.dp).background(if (index == selected) Ink.SoftTeal else Color.Transparent,
                        RoundedCornerShape(12.dp)).clickable { selected = index }.semantics { contentDescription = description }
                        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.height(102.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (values == null) Text("—") else {
                                listOf(values.measured to Ink.PrimaryTeal, values.remaining to Ink.SecondarySaffron).forEach { (n, tint) ->
                                    Box(Modifier.width(11.dp).height((100f * n / peak).dp).background(tint, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)))
                                }
                            }
                        }
                        Text(monthLabel(point.month, true), fontSize = 11.sp)
                    }
                }
            }
        }
        if (!table) {
            HorizontalDivider(color = Ink.Border)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(R.string.sup_measured to Ink.PrimaryTeal, R.string.sup_missing to Ink.SecondarySaffron).forEach { (label, tint) ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(tint, RoundedCornerShape(6.dp)))
                        Text(stringResource(label), Modifier.padding(start = 5.dp), fontSize = 12.sp)
                    }
                }
            }
        }
        if (points.any { it.values == null }) Text(stringResource(R.string.sup_unavailable), fontSize = 12.sp)
    }
}
