package org.balmitr.app.ui

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.balmitr.app.R
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.GrowthAssessmentEntity
import org.balmitr.app.data.local.GrowthCurveEntity
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

internal data class ReferencePoint(val x: Double, val values: List<Double>)
internal data class ObservedPoint(val x: Double, val y: Double, val date: String, val z: Double?, val status: String?)
internal data class ChartData(val reference: List<ReferencePoint>, val observed: List<ObservedPoint>)

internal fun chartData(curve: GrowthCurveEntity, assessments: List<GrowthAssessmentEntity>): ChartData? = try {
    val rows = JSONArray(curve.pointsJson)
    val reference = (0 until rows.length()).map { i ->
        val row = rows.getJSONObject(i); val sd = row.getJSONObject("sd")
        ReferencePoint(row.getDouble("x"), listOf(-3, -2, 0, 2, 3).map { sd.getDouble(it.toString()) })
    }
    if (reference.size < 2 || reference.any { !it.x.isFinite() || it.values.any { n -> !n.isFinite() || n <= 0 } } ||
        reference.zipWithNext().any { it.first.x >= it.second.x }) throw IllegalArgumentException("Invalid reference data")
    val key = when (curve.indicator) { "wfa" -> "waz"; "lhfa" -> "haz"; else -> "whz" }
    val observed = assessments.mapNotNull { event ->
        if (event.referenceVersion != curve.referenceVersion || event.engineVersion != curve.engineVersion || event.childSex != curve.sex) return@mapNotNull null
        val result = JSONObject(event.resultJson)
        val checksums = result.optJSONObject("reference_checksums") ?: return@mapNotNull null
        if (checksums.optString(curve.indicator) != curve.tableSha256) return@mapNotNull null
        val indicator = result.getJSONObject("indicators").getJSONObject(key)
        if (indicator.optString("reference") != "who2006" ||
            (key == "whz" && indicator.optString("table") != curve.indicator)) return@mapNotNull null
        val measurement = result.getJSONObject("measurement")
        val x = if (key == "whz") measurement.getDouble("length_height_cm_used") else result.getDouble("age_days")
        val y = if (key == "haz") measurement.getDouble("length_height_cm_used") else measurement.getDouble("weight_kg")
        val z = if (indicator.isNull("z")) null else indicator.getDouble("z")
        if (!x.isFinite() || !y.isFinite() || y <= 0 || (z != null && !z.isFinite()) || x !in reference.first().x..reference.last().x) null
        else ObservedPoint(x, y, event.measurementDate, z, if (indicator.isNull("status")) null else indicator.optString("status"))
    }.sortedBy { it.x }
    ChartData(reference, observed)
} catch (_: Exception) { null }

internal fun chartWindow(data: ChartData, recent: Boolean): ChartData {
    if (!recent) return data
    // Choose visits chronologically, then plot them in axis order.
    return data.copy(observed = data.observed.sortedBy { it.date }.takeLast(3).sortedBy { it.x })
}

@Composable
internal fun GrowthTable(visits: List<ObservedPoint>, unit: String, selected: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        listOf(R.string.studio_plot_date, R.string.studio_plot_value, R.string.studio_plot_z).forEachIndexed { i, title ->
            Text(stringResource(title), Modifier.weight(if (i == 0) 1.4f else 1f),
                fontWeight = FontWeight.SemiBold, color = Ink.TextSecondary, fontSize = 12.sp,
                textAlign = if (i == 2) TextAlign.End else TextAlign.Start)
        }
    }
    visits.forEachIndexed { i, point ->
        HorizontalDivider(color = Ink.Border)
        Row(Modifier.fillMaxWidth().background(if (i == selected) Ink.SoftTeal else Color.White)
            .clickable { select(i) }.heightIn(min = 52.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1.4f)) {
                Text(studioDate(point.date), fontSize = 12.sp)
                point.status?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 11.sp, color = Ink.TextSecondary) }
            }
            Text(point.y.toString() + " " + unit, Modifier.weight(1f), fontSize = 12.sp)
            Text(point.z?.toString() ?: "—", Modifier.weight(1f), textAlign = TextAlign.End,
                color = Ink.PrimaryTeal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
fun GrowthPanel(scope: ChildScope, centre: CentreAccess, child: ChildEntity, model: GrowthViewModel = viewModel()) {
    val state by model.state.collectAsState()
    var indicator by rememberSaveable(child.clientUuid) { mutableStateOf("wfa") }
    var recent by rememberSaveable(child.clientUuid) { mutableStateOf(false) }
    var table by rememberSaveable(child.clientUuid) { mutableStateOf(false) }
    var references by rememberSaveable(child.clientUuid) { mutableStateOf(true) }
    var selected by remember(child.clientUuid, child.dateOfBirth, state.curve, state.assessments, indicator) { mutableStateOf<ObservedPoint?>(null) }
    LaunchedEffect(child.clientUuid, scope.userId, centre.id, indicator, child.sex) {
        model.load(scope, centre, child.clientUuid, indicator, child.sex, refresh = false)
    }
    DisposableEffect(model) { onDispose { model.clearSensitiveState() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioSegments(listOf("wfa" to R.string.week6_wfa, "lhfa" to R.string.week6_lhfa,
            "wfl" to R.string.week6_wfl, "wfh" to R.string.week6_wfh), indicator) {
            indicator = it
            selected = null
        }
        Text(stringResource(R.string.week6_review_pending), color = MaterialTheme.colorScheme.tertiary)
        if (state.busy) CircularProgressIndicator(Modifier.size(24.dp))
        if (state.refreshFailed) Text(stringResource(R.string.week6_refresh_failed), color = MaterialTheme.colorScheme.error)
        if (state.showingCachedData && (state.curve != null || state.assessments.isNotEmpty())) Text(stringResource(R.string.week6_cached), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val curve = state.curve?.takeIf { it.indicator == indicator && it.sex == child.sex }
        val chart = remember(curve, state.assessments, recent, child.clientUuid, child.dateOfBirth) {
            if (curve == null) null else chartData(curve, state.assessments.filter {
                it.childClientUuid == child.clientUuid && it.childDateOfBirth == child.dateOfBirth
            })?.let { data ->
                chartWindow(data, recent)
            }
        }
        if (curve == null) Text(stringResource(R.string.week6_no_curve))
        else if (chart == null) Text(stringResource(R.string.week6_invalid_curve), color = MaterialTheme.colorScheme.error)
        else {
            val visits = remember(chart) { chart.observed.sortedBy { it.date } }
            var index by remember(visits, indicator, recent) { mutableIntStateOf(visits.lastIndex) }
            val active = visits.getOrNull(index)
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(when (indicator) {
                            "wfa" -> R.string.week6_wfa
                            "lhfa" -> R.string.week6_lhfa
                            "wfl" -> R.string.week6_wfl
                            else -> R.string.week6_wfh
                        }), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.studio_plot_count, visits.size, curve.yUnit),
                            fontSize = 11.sp, color = Ink.TextSecondary)
                    }
                    FilledTonalButton(onClick = { table = !table }, shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Ink.SoftTeal, contentColor = Ink.PrimaryDark)) {
                        Text(stringResource(if (table) R.string.studio_chart else R.string.studio_plot_table), fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!recent, { recent = false }, { Text(stringResource(R.string.studio_plot_all)) })
                    FilterChip(recent, { recent = true }, { Text(stringResource(R.string.studio_plot_three)) })
                    if (active != null && !table) {
                        IconButton({ index-- }, enabled = index > 0) {
                            val label = stringResource(R.string.studio_plot_prev)
                            Text("‹", Modifier.semantics { contentDescription = label }, fontSize = 23.sp)
                        }
                        Text(stringResource(R.string.studio_plot_selected, index + 1, visits.size), fontSize = 12.sp)
                        IconButton({ index++ }, enabled = index < visits.lastIndex) {
                            val label = stringResource(R.string.studio_plot_next)
                            Text("›", Modifier.semantics { contentDescription = label }, fontSize = 23.sp)
                        }
                    }
                }
                if (active == null) Text(stringResource(R.string.week6_no_points))
                if (table) {
                    GrowthTable(visits, curve.yUnit, index) { i -> index = i; selected = visits[i] }
                } else {
                    if (active != null) Surface(onClick = { selected = active }, color = Ink.BackgroundIvory,
                        border = BorderStroke(1.dp, Ink.Border), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(Modifier.weight(1.4f)) {
                                Text(studioDate(active.date), fontSize = 12.sp)
                                Text(active.y.toString() + " " + curve.yUnit, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                active.status?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp) }
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.studio_plot_z), fontSize = 11.sp)
                                Text(active.z?.toString() ?: "—", fontWeight = FontWeight.Bold, color = Ink.PrimaryTeal)
                            }
                        }
                    }
                    Text(stringResource(R.string.week6_axis, curve.xUnit, curve.yUnit), fontSize = 12.sp)
                    ChartCanvas(chart, references, active) { point ->
                        index = visits.indexOfFirst { it === point }.coerceAtLeast(0)
                    }
                    if (active != null) Text(stringResource(R.string.studio_plot_tip), fontSize = 11.sp, color = Ink.TextSecondary)
                    val values = chart.reference.flatMap { it.values } + chart.observed.map { it.y }
                    Text(stringResource(R.string.week6_chart_bounds, chart.reference.first().x.toString(),
                        chart.reference.last().x.toString(), values.minOrNull().toString(), values.maxOrNull().toString()),
                        style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = Ink.Border)
                    Row(Modifier.fillMaxWidth().toggleable(references, role = Role.Checkbox) { references = it },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(references, null)
                        Text(stringResource(R.string.studio_reference), fontSize = 13.sp)
                    }
                    if (references) Text(stringResource(R.string.week6_legend), fontSize = 12.sp)
                }
            }
        }
        OutlinedButton(enabled = !state.busy && child.serverId != null, onClick = {
            model.load(scope, centre, child.clientUuid, indicator, child.sex, refresh = true)
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.week6_refresh_growth)) }
    }
    selected?.takeIf { point -> state.assessments.any { it.childClientUuid == child.clientUuid && it.measurementDate == point.date } }?.let { point ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(stringResource(R.string.week6_point_details)) },
            text = { Column {
                Text(stringResource(R.string.week6_point_date, point.date))
                Text(stringResource(R.string.week6_point_value, point.y.toString(), state.curve?.yUnit ?: ""))
                Text(stringResource(R.string.week6_point_z, point.z?.toString() ?: stringResource(R.string.week6_unavailable)))
                Text(stringResource(R.string.week6_point_status, point.status ?: stringResource(R.string.week6_unavailable)))
                Text(stringResource(R.string.week6_review_pending))
            } }, confirmButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.week6_close)) } })
    }
}

@Composable
private fun ChartCanvas(data: ChartData, references: Boolean, active: ObservedPoint?, onSelect: (ObservedPoint) -> Unit) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val rangeX = data.reference.first().x to data.reference.last().x
    val values = data.reference.flatMap { it.values } + data.observed.map { it.y }
    val minY = values.minOrNull() ?: return
    val maxY = values.maxOrNull() ?: return
    if (maxY <= minY || rangeX.second <= rangeX.first) return
    val refColor = MaterialTheme.colorScheme.outline
    val medianColor = MaterialTheme.colorScheme.onSurfaceVariant
    val pointColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val accessibility = stringResource(R.string.week6_chart_accessibility, data.observed.size)
    val touchRadius = with(LocalDensity.current) { 24.dp.toPx() }
    fun position(x: Double, y: Double, width: Float, height: Float): Offset = Offset(
        (((x - rangeX.first) / (rangeX.second - rangeX.first)) * width).toFloat(),
        (height - ((y - minY) / (maxY - minY) * height)).toFloat())
    val reveal = remember(data) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(reveal) {
        reveal.animateTo(1f, androidx.compose.animation.core.tween(180,
            easing = androidx.compose.animation.core.CubicBezierEasing(.16f, 1f, .3f, 1f)))
    }
    Canvas(Modifier.fillMaxWidth().height(260.dp).onSizeChanged { canvasSize = it }
        .semantics { contentDescription = accessibility }
        .pointerInput(data, canvasSize, onSelect) {
            detectTapGestures { tap ->
                val nearest = data.observed.minByOrNull { p -> val pos = position(p.x, p.y, canvasSize.width.toFloat(), canvasSize.height.toFloat()); hypot(pos.x - tap.x, pos.y - tap.y) }
                if (nearest != null) {
                    val pos = position(nearest.x, nearest.y, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                    if (hypot(pos.x - tap.x, pos.y - tap.y) <= touchRadius) onSelect(nearest)
                }
            }
        }) {
        for (i in 0..4) drawLine(gridColor, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), strokeWidth = 1.dp.toPx())
        if (references) for (line in 0..4) data.reference.zipWithNext().forEach { (a, b) ->
            drawLine(if (line == 2) medianColor else refColor, position(a.x, a.values[line], size.width, size.height),
                position(b.x, b.values[line], size.width, size.height), strokeWidth = if (line == 2) 2.dp.toPx() else 1.dp.toPx())
        }
        clipRect(right = size.width * reveal.value) {
            data.observed.zipWithNext().forEach { (a, b) -> drawLine(pointColor, position(a.x, a.y, size.width, size.height), position(b.x, b.y, size.width, size.height), strokeWidth = 2.dp.toPx()) }
            data.observed.forEach { point ->
                val centre = position(point.x, point.y, size.width, size.height)
                val focused = point === active
                if (focused) {
                    drawLine(Ink.SecondarySaffron, Offset(centre.x, 0f), Offset(centre.x, size.height),
                        strokeWidth = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                    drawCircle(pointColor.copy(alpha = .16f), 10.dp.toPx(), centre)
                }
                drawCircle(pointColor, (if (focused) 6.dp else 5.dp).toPx(), centre)
                drawCircle(if (focused) Ink.SecondarySaffron else Color.White, (if (focused) 4.dp else 3.dp).toPx(), centre)
            }
        }
    }
}
