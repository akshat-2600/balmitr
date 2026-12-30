package org.balmitr.app.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrColors as Ink


internal fun studioChildId(child: org.balmitr.app.data.local.ChildEntity): String =
    (child.serverId ?: child.clientUuid).take(8)

@Composable internal fun studioChildAge(birth: String): String? {
    val age = ageInCompletedMonths(birth) ?: return null
    val years = age / 12
    val months = age % 12
    val y = pluralStringResource(R.plurals.design_age_years, years, years)
    val m = pluralStringResource(R.plurals.design_age_months, months, months)
    return when {
        years == 0 -> m
        months == 0 -> y
        else -> stringResource(R.string.design_age_join, y, m)
    }
}

@Composable internal fun studioDate(value: String): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return androidx.compose.runtime.remember(value, locale) {
        val parser = org.balmitr.app.data.careDateFormat()
        runCatching {
            java.text.SimpleDateFormat("dd MMM yyyy", locale).apply { timeZone = parser.timeZone }
                .format(requireNotNull(parser.parse(value)))
        }.getOrDefault(value)
    }
}

@Composable internal fun StudioReviewSection(title: Int, fields: List<Pair<Int, String>>, enabled: Boolean, edit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = edit, enabled = enabled) { Text(stringResource(R.string.studio_edit)) }
    }
    fields.forEach { (label, value) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(label), Modifier.weight(1f), fontSize = 13.sp, color = Ink.TextSecondary)
            Text(value.ifBlank { "—" }, Modifier.weight(1.4f), fontSize = 14.sp,
                textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun StudioBack(back: () -> Unit) {
    val label = stringResource(R.string.design_back)
    Surface(onClick = back, modifier = Modifier.size(44.dp).semantics { contentDescription = label },
        color = Color.White, border = BorderStroke(1.dp, Ink.Border), shape = RoundedCornerShape(16.dp)) {
        Box(contentAlignment = Alignment.Center) { Text("←", fontSize = 22.sp, color = Ink.TextPrimary) }
    }
}

@Composable
internal fun StudioTitle(title: String, subtitle: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioBack(back)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = Ink.TextSecondary)
        }
    }
}

@Composable
internal fun StudioSteps(step: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        listOf(R.string.studio_details, R.string.studio_guardian, R.string.studio_check).forEachIndexed { i, label ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 6.dp).weight(1f), color = Ink.Border)
            Box(Modifier.size(28.dp).background(when {
                i + 1 < step -> Ink.Success
                i + 1 == step -> Ink.PrimaryTeal
                else -> Color(0xFFEEF3F1)
            }, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                Text(if (i + 1 < step) "✓" else (i + 1).toString(), fontSize = 12.sp,
                    color = if (i < step) Color.White else Ink.TextSecondary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(5.dp))
            Text(stringResource(label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun StudioInitials(name: String, level: String?, large: Boolean = false) {
    val initials = name.trim().split(' ').filter(String::isNotBlank).take(2).joinToString("") { it.take(1) }
    val tint = when (level) {
        "high" -> Color(0xFFFCEAEA)
        "watch" -> Ink.SoftSaffron
        else -> Ink.SoftTeal
    }
    Box(Modifier.size(if (large) 64.dp else 48.dp).background(tint, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center) {
        Text(initials.uppercase(), fontWeight = FontWeight.Bold, fontSize = if (large) 20.sp else 14.sp)
    }
}

@Composable
internal fun StudioChildRow(name: String, info: String, level: String?, status: RecordStatus, guardian: String? = null, open: () -> Unit) {
    Surface(onClick = open, color = Color.White, border = BorderStroke(1.dp, Ink.Border),
        shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StudioInitials(name, level)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(info, fontSize = 12.sp, lineHeight = 17.sp, color = Ink.TextSecondary)
                if (level != null) {
                    val (label, tint) = when (level) {
                        "high" -> R.string.studio_priority_attention to Ink.Critical
                        "watch" -> R.string.studio_monitor to Ink.Warning
                        "low" -> R.string.w8_low to Ink.Success
                        else -> R.string.w8_unknown to Ink.TextSecondary
                    }
                    Text(stringResource(label), fontSize = 12.sp, color = tint, fontWeight = FontWeight.SemiBold)
                }
                if (!guardian.isNullOrBlank()) Text(guardian, fontSize = 11.5.sp, lineHeight = 16.sp, color = Ink.TextSecondary)
                if (level == null || status != RecordStatus.SYNCED) SyncBadge(status)
            }
            Text("›", color = Ink.TextSecondary, fontSize = 20.sp)
        }
    }
}

@Composable
internal fun StudioSegments(items: List<Pair<String, Int>>, current: String, select: (String) -> Unit) {
    StudioTextSegments(items.map { it.first to stringResource(it.second) }, current, select)
}

@Composable
internal fun StudioTextSegments(items: List<Pair<String, String>>, current: String, select: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().background(Color(0xFFEEF3F1), RoundedCornerShape(16.dp))
        .padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEach { (id, label) ->
            val selected = current == id
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                color = if (selected) Color.White else Color.Transparent) {
                Box(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .selectable(selected, role = Role.Tab) { select(id) }.padding(4.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, fontSize = 12.sp, lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        color = if (selected) Ink.TextPrimary else Ink.TextSecondary)
                }
            }
        }
    }
}

@Composable
internal fun RowScope.StudioMetric(label: Int, value: String) {
    Column(Modifier.weight(1f).background(Ink.BackgroundIvory, RoundedCornerShape(14.dp)).padding(10.dp)) {
        Text(stringResource(label), fontSize = 11.sp, lineHeight = 15.sp, color = Ink.TextSecondary)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp)
    }
}
