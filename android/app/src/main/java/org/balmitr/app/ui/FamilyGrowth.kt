package org.balmitr.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.Reading
import org.balmitr.app.ui.theme.BalMitrColors as Ink
import kotlin.math.roundToInt

internal fun familyVisits(rows: List<Reading>, recent: Boolean): List<Reading> =
    rows.sortedBy { it.day }.let { if (recent) it.takeLast(3) else it }

@Composable
internal fun FamilyPlot(rows: List<Reading>, modifier: Modifier, selected: Int = -1, select: ((Int) -> Unit)? = null) {
    if (rows.isEmpty()) return
    val low = rows.minOf { it.kg }
    val high = rows.maxOf { it.kg }
    val span = (high - low).coerceAtLeast(0.4)
    val label = stringResource(R.string.w11_chart)
    val interaction = if (select == null) Modifier else Modifier.pointerInput(rows, select) {
        detectTapGestures { tap ->
            val margin = 10.dp.toPx()
            val x = (tap.x - margin) / (size.width - 2 * margin).coerceAtLeast(1f)
            select((x * rows.lastIndex).roundToInt().coerceIn(rows.indices))
        }
    }
    Canvas(modifier.then(interaction).semantics { contentDescription = label }) {
        val margin = 10.dp.toPx()
        if (select != null) repeat(4) { i ->
            val y = size.height * (i + 1) / 5
            drawLine(Ink.Border, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val points = rows.mapIndexed { index, visit ->
            val fraction = if (rows.size == 1) .5f else index.toFloat() / rows.lastIndex
            val dy = ((visit.kg - low - (high - low) / 2) / span).toFloat()
            Offset(margin + fraction * (size.width - margin * 2), size.height * (.5f - .65f * dy))
        }
        points.zipWithNext { a, b -> drawLine(Ink.PrimaryTeal, a, b, 2.dp.toPx()) }
        if (select != null || points.size == 1) points.forEachIndexed { i, p ->
            if (i == selected) drawCircle(Ink.SecondarySaffron, 8.dp.toPx(), p)
            drawCircle(Ink.PrimaryTeal, 5.dp.toPx(), p)
            if (i != selected) drawCircle(Color.White, 3.dp.toPx(), p)
        }
    }
}

@Composable
internal fun FamilyGrowth(growth: List<Reading>) {
    var recent by remember { mutableStateOf(false) }
    var table by remember { mutableStateOf(false) }
    val rows = remember(growth, recent) { familyVisits(growth, recent) }
    var index by remember(rows) { mutableIntStateOf(rows.lastIndex) }
    StudioCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.w11_chart), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (rows.isNotEmpty()) TextButton({ table = !table }, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.textButtonColors(containerColor = Ink.SoftTeal)) {
                Text(stringResource(if (table) R.string.studio_chart else R.string.studio_plot_table))
            }
        }
        if (rows.isEmpty()) {
            Text(stringResource(R.string.week5_empty))
            return@StudioCard
        }
        StudioSegments(listOf("all" to R.string.studio_plot_all, "recent" to R.string.studio_recent),
            if (recent) "recent" else "all") { recent = it == "recent" }
        if (table) {
            rows.forEachIndexed { i, reading ->
                HorizontalDivider(color = Ink.Border)
                Text(stringResource(R.string.w11_reading, studioDate(reading.day), reading.kg),
                    Modifier.fillMaxWidth().clickable { index = i; table = false }.heightIn(min = 48.dp).padding(10.dp),
                    fontWeight = if (i == index) FontWeight.Bold else FontWeight.Normal)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton({ index-- }, enabled = index > 0) {
                    Icon(Icons.Filled.ArrowBack, stringResource(R.string.studio_plot_prev))
                }
                Text(stringResource(R.string.family_point, index + 1, rows.size), fontSize = 13.sp)
                IconButton({ index++ }, enabled = index < rows.lastIndex) {
                    Icon(Icons.Filled.ArrowForward, stringResource(R.string.studio_plot_next))
                }
            }
            Column(Modifier.fillMaxWidth().background(Ink.BackgroundIvory, RoundedCornerShape(16.dp))
                .padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(studioDate(rows[index].day), fontSize = 13.sp)
                Text(stringResource(R.string.family_kg, rows[index].kg), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            FamilyPlot(rows, Modifier.fillMaxWidth().height(174.dp), index) { index = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(studioDate(rows.first().day), fontSize = 11.sp)
                if (rows.size > 1) Text(studioDate(rows.last().day), fontSize = 11.sp)
            }
            Text(stringResource(R.string.studio_plot_tip), color = Ink.TextSecondary, fontSize = 12.sp)
        }
    }
}
