package org.balmitr.app.ui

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

@Composable
fun GrowthPanel(scope: ChildScope, centre: CentreAccess, child: ChildEntity, model: GrowthViewModel = viewModel()) {
    val state by model.state.collectAsState()
    var indicator by rememberSaveable(child.clientUuid) { mutableStateOf("wfa") }
    var selected by remember { mutableStateOf<ObservedPoint?>(null) }
    LaunchedEffect(child.clientUuid, scope.userId, centre.id, indicator, child.sex) {
        model.load(scope, centre, child.clientUuid, indicator, child.sex, refresh = false)
    }
    DisposableEffect(model) { onDispose { model.clearSensitiveState() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("wfa" to R.string.week6_wfa, "lhfa" to R.string.week6_lhfa, "wfl" to R.string.week6_wfl,
                "wfh" to R.string.week6_wfh).forEach { (id, label) ->
                FilterChip(selected = indicator == id, onClick = { indicator = id; selected = null }, label = { Text(stringResource(label)) })
            }
        }
        Text(stringResource(R.string.week6_review_pending), color = MaterialTheme.colorScheme.tertiary)
        if (state.busy) CircularProgressIndicator(Modifier.size(24.dp))
        if (state.refreshFailed) Text(stringResource(R.string.week6_refresh_failed), color = MaterialTheme.colorScheme.error)
        if (state.showingCachedData && (state.curve != null || state.assessments.isNotEmpty())) Text(stringResource(R.string.week6_cached), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val curve = state.curve
        val chart = remember(curve, state.assessments) { if (curve == null) null else chartData(curve, state.assessments) }
        if (curve == null) Text(stringResource(R.string.week6_no_curve))
        else if (chart == null) Text(stringResource(R.string.week6_invalid_curve), color = MaterialTheme.colorScheme.error)
        else {
            Text(stringResource(R.string.week6_axis, curve.xUnit, curve.yUnit), style = MaterialTheme.typography.bodyMedium)
            val fetched = remember(curve.fetchedAt) { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(curve.fetchedAt)) }
            Text(stringResource(R.string.week6_reference_meta, curve.referenceVersion, curve.tableSha256, fetched), style = MaterialTheme.typography.bodySmall)
            val plotValues = chart.reference.flatMap { it.values } + chart.observed.map { it.y }
            val low = plotValues.minOrNull() ?: 0.0
            val high = plotValues.maxOrNull() ?: 0.0
            Text(stringResource(R.string.week6_chart_bounds, chart.reference.first().x.toString(), chart.reference.last().x.toString(), low.toString(), high.toString()), style = MaterialTheme.typography.bodySmall)
            ChartCanvas(chart, onSelect = { selected = it })
            Text(stringResource(R.string.week6_legend), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.week6_measurement_table), style = MaterialTheme.typography.titleMedium)
            if (chart.observed.isEmpty()) Text(stringResource(R.string.week6_no_points))
            chart.observed.forEach { point ->
                OutlinedButton(onClick = { selected = point }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.week6_point_row, point.date, point.y.toString(), curve.yUnit), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                }
                point.status?.takeIf { it.isNotBlank() }?.let { status ->
                    AssistChip(onClick = { selected = point }, label = { Text(stringResource(R.string.week6_point_status, status)) })
                }
            }
        }
        OutlinedButton(enabled = !state.busy && child.serverId != null, onClick = {
            model.load(scope, centre, child.clientUuid, indicator, child.sex, refresh = true)
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.week6_refresh_growth)) }
    }
    selected?.let { point ->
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
private fun ChartCanvas(data: ChartData, onSelect: (ObservedPoint) -> Unit) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val rangeX = data.reference.first().x to data.reference.last().x
    val values = data.reference.flatMap { it.values } + data.observed.map { it.y }
    val minY = values.minOrNull() ?: return
    val maxY = values.maxOrNull() ?: return
    if (maxY <= minY || rangeX.second <= rangeX.first) return
    val refColor = MaterialTheme.colorScheme.outline
    val medianColor = MaterialTheme.colorScheme.secondary
    val pointColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val accessibility = stringResource(R.string.week6_chart_accessibility, data.observed.size)
    val touchRadius = with(LocalDensity.current) { 24.dp.toPx() }
    fun position(x: Double, y: Double, width: Float, height: Float): Offset = Offset(
        (((x - rangeX.first) / (rangeX.second - rangeX.first)) * width).toFloat(),
        (height - ((y - minY) / (maxY - minY) * height)).toFloat())
    Canvas(Modifier.fillMaxWidth().height(260.dp).onSizeChanged { canvasSize = it }
        .semantics { contentDescription = accessibility }
        .pointerInput(data, canvasSize) {
            detectTapGestures { tap ->
                val nearest = data.observed.minByOrNull { p -> val pos = position(p.x, p.y, canvasSize.width.toFloat(), canvasSize.height.toFloat()); hypot(pos.x - tap.x, pos.y - tap.y) }
                if (nearest != null) {
                    val pos = position(nearest.x, nearest.y, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                    if (hypot(pos.x - tap.x, pos.y - tap.y) <= touchRadius) onSelect(nearest)
                }
            }
        }) {
        for (i in 0..4) drawLine(gridColor, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), strokeWidth = 1.dp.toPx())
        for (line in 0..4) data.reference.zipWithNext().forEach { (a, b) ->
            drawLine(if (line == 2) medianColor else refColor, position(a.x, a.values[line], size.width, size.height),
                position(b.x, b.values[line], size.width, size.height), strokeWidth = if (line == 2) 2.dp.toPx() else 1.dp.toPx())
        }
        data.observed.zipWithNext().forEach { (a, b) -> drawLine(pointColor, position(a.x, a.y, size.width, size.height), position(b.x, b.y, size.width, size.height), strokeWidth = 2.dp.toPx()) }
        data.observed.forEach { drawCircle(pointColor, radius = 4.dp.toPx(), center = position(it.x, it.y, size.width, size.height)) }
    }
}
