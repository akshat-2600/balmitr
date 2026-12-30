package org.balmitr.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.CardText
import org.balmitr.app.data.FamilyChild
import org.balmitr.app.ui.theme.BalMitrColors as Ink

@Composable
internal fun FamilySummary(child: FamilyChild, section: String = "home", viewGrowth: (() -> Unit)? = null,
                           viewGuidance: (() -> Unit)? = null) = key(child) {
    val rows = remember(child.growth) { familyVisits(child.growth, false) }
    val latest = rows.lastOrNull()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (section != "home") Text(child.name + " · " + stringResource(R.string.w11_months, child.months),
            color = Ink.TextSecondary, fontSize = 13.sp)
        when (section) {
            "growth" -> FamilyGrowth(rows)
            "guidance" -> FamilyGuidance(child.guidance, false)
            else -> {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Ink.SoftTeal,
                    border = BorderStroke(1.dp, Color(0xFFC6E2DA))) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(4.dp)) {
                                StudioInitials(child.name, null)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(child.name, Modifier.semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.w11_months, child.months) + " · " + stringResource(R.string.family_readonly),
                                    fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                        if (latest != null) {
                            StudioCard {
                                Text(stringResource(R.string.studio_latest_weight), fontSize = 13.sp)
                                Text(stringResource(R.string.family_kg, latest.kg), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(stringResource(R.string.family_last, studioDate(latest.day)), fontSize = 12.sp)
                        } else Text(stringResource(R.string.week5_empty))
                        if (viewGrowth != null) Button(viewGrowth, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(16.dp)) {
                            Icon(painterResource(R.drawable.studio_growth), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.family_progress))
                        }
                    }
                }
                if (latest != null) StudioCard(if (viewGrowth == null) Modifier else Modifier.clickable(onClick = viewGrowth)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.w11_chart), fontSize = 12.sp, color = Ink.PrimaryDark)
                            Text(rows.takeLast(2).map { stringResource(R.string.family_kg, it.kg) }.joinToString(" → "),
                                fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(studioDate(latest.day), fontSize = 12.sp, color = Ink.TextSecondary)
                        }
                        FamilyPlot(rows, Modifier.width(100.dp).height(46.dp))
                    }
                }
                StudioCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.studio_tasks), null, Modifier.size(46.dp)
                            .background(Ink.SoftSaffron, RoundedCornerShape(16.dp)).padding(12.dp), tint = Ink.Warning)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.family_visit), color = Ink.Warning, fontSize = 13.sp)
                            Text(child.next?.let { studioDate(it) } ?: stringResource(R.string.w11_unscheduled),
                                fontWeight = FontWeight.Bold)
                            if (child.next != null) Text(stringResource(R.string.family_bring), fontSize = 12.sp,
                                lineHeight = 17.sp, color = Ink.TextSecondary)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.w11_guidance), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    if (viewGuidance != null) TextButton(viewGuidance) { Text(stringResource(R.string.studio_view_all)) }
                }
                FamilyGuidance(child.guidance, true)
                FamilySupport()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.studio_shield), null, Modifier.size(16.dp), tint = Ink.PrimaryTeal)
                    Text(stringResource(R.string.family_safety), fontSize = 12.sp, lineHeight = 17.sp, color = Ink.TextSecondary)
                }
            }
        }
    }
}

internal fun matchingGuidance(cards: List<CardText>, query: String): List<CardText> {
    val term = query.trim()
    return cards.filter { it.title.contains(term, true) || it.body.contains(term, true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FamilyGuidance(cards: List<CardText>, compact: Boolean) {
    var query by remember(cards) { mutableStateOf("") }
    var opened by remember(cards) { mutableStateOf<CardText?>(null) }
    if (cards.isEmpty()) {
        Text(stringResource(R.string.w11_unavailable))
        return
    }
    if (!compact) OutlinedTextField(query, { query = it.take(120) }, Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), singleLine = true, label = { Text(stringResource(R.string.family_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, null) })
    val matches = if (compact) cards.take(3) else matchingGuidance(cards, query)
    if (matches.isEmpty()) StudioEmpty(stringResource(R.string.family_none))
    matches.forEachIndexed { index, card ->
        val featured = !compact && index == 0
        if (!compact && index == 1) Text(stringResource(R.string.family_more), fontWeight = FontWeight.Bold)
        Surface(onClick = { opened = card }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            color = if (featured) Ink.SoftTeal else Color.White, border = BorderStroke(1.dp, Ink.Border)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.studio_guidance), null, Modifier.size(52.dp)
                        .background(Ink.SoftSaffron, RoundedCornerShape(18.dp)).padding(13.dp), tint = Ink.PrimaryDark)
                    Column(Modifier.weight(1f)) {
                        if (featured) Text(stringResource(R.string.family_featured), fontSize = 12.sp, color = Ink.PrimaryDark)
                        Text(card.title, fontWeight = FontWeight.Bold)
                        if (compact) Text(stringResource(R.string.family_read), color = Ink.PrimaryDark, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.ArrowForward, null, Modifier.size(17.dp))
                }
                if (!compact) {
                    Text(card.body, fontSize = 14.sp, lineHeight = 21.sp)
                    Text(stringResource(R.string.w11_source, card.source, card.reviewer), color = Ink.TextSecondary,
                        fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
        }
    }
    opened?.let { card ->
        ModalBottomSheet(onDismissRequest = { opened = null }, containerColor = Color.White) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(card.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(card.body)
                Text(stringResource(R.string.w11_source, card.source, card.reviewer), color = Ink.TextSecondary)
                OutlinedButton({ opened = null }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_close)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FamilySupport() {
    var open by remember { mutableStateOf(false) }
    StudioCard(Modifier.clickable { open = true }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Info, null, Modifier.size(48.dp).background(Ink.SoftTeal, RoundedCornerShape(16.dp))
                .padding(13.dp), tint = Ink.PrimaryTeal)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.family_support), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.family_tips), fontSize = 13.sp, lineHeight = 18.sp, color = Ink.TextSecondary)
            }
            Icon(Icons.Filled.ArrowForward, null, Modifier.size(17.dp))
        }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.family_support), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.family_contact))
            Text(stringResource(R.string.family_link))
            Text(stringResource(R.string.family_safety))
            Button({ open = false }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_close)) }
        }
    }
}
