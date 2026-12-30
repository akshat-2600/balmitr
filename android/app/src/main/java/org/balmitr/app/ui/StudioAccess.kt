package org.balmitr.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrColors as Ink

internal enum class AccessStep(val title: Int, val action: Int, val icon: Int) {
    Link(R.string.studio_link, R.string.studio_link_send, R.drawable.studio_phone),
    Pending(R.string.studio_waiting, R.string.studio_check_status, R.drawable.studio_hourglass),
    Confirm(R.string.studio_role, R.string.studio_continue, R.drawable.studio_shield),
    Expired(R.string.studio_expired, R.string.studio_relogin, R.drawable.studio_sync)
}

/** Present only server-provided information. No role selection or local authorization. */
@Composable
internal fun StudioAccess(
    step: AccessStep,
    message: String,
    back: () -> Unit,
    details: List<Pair<String, String>> = emptyList(),
    proceed: (() -> Unit)? = null
) {
    val pending = step == AccessStep.Pending
    val confirmation = step == AccessStep.Confirm
    val role = details.firstOrNull()?.second?.takeIf { confirmation }
    val align = if (confirmation) TextAlign.Start else TextAlign.Center
    Column(Modifier.fillMaxWidth().studioEnter(step),
        horizontalAlignment = if (confirmation) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(Modifier.padding(vertical = 10.dp).size(if (confirmation) 48.dp else 64.dp),
            shape = RoundedCornerShape(if (confirmation) 16.dp else 24.dp),
            border = if (pending) BorderStroke(1.dp, Color(0xFFF0D5A3)) else null,
            color = if (pending) Ink.SoftSaffron else Ink.SoftTeal) {
            Icon(painterResource(step.icon), null, Modifier.padding(if (confirmation) 12.dp else 16.dp),
                tint = if (pending) Color(0xFFA96508) else Ink.PrimaryTeal)
        }
        Text(stringResource(step.title), Modifier.widthIn(max = if (pending) 260.dp else 420.dp),
            fontSize = 22.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold, textAlign = align)
        if (message.isNotBlank()) Text(message, Modifier.widthIn(max = if (pending) 280.dp else 420.dp),
            textAlign = align, fontSize = 13.5.sp, lineHeight = 22.sp, color = Ink.TextSecondary)
        if (role != null) {
            Surface(Modifier.padding(vertical = 12.dp).fillMaxWidth(), color = Color.White,
                shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Ink.PrimaryTeal)) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(role, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        details.drop(1).forEach { (label, value) ->
                            Text("$value · $label", color = Ink.TextSecondary, fontSize = 13.sp)
                        }
                    }
                    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
                        drawCircle(Ink.PrimaryTeal, radius = size.minDimension * .45f,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        drawCircle(Ink.PrimaryTeal, radius = size.minDimension * .25f)
                    }
                }
            }
        } else if (details.isNotEmpty()) StudioCard {
            details.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, Modifier.weight(1f), color = Ink.TextSecondary)
                    Text(value, Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        val shape = RoundedCornerShape(16.dp)
        Button(onClick = { proceed?.invoke() }, enabled = proceed != null, modifier = wide, shape = shape) {
            if (pending) {
                Icon(painterResource(R.drawable.studio_sync), null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(if (role != null) stringResource(R.string.studio_open_role, role) else stringResource(step.action),
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        OutlinedButton(onClick = back, modifier = wide, shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Ink.TextPrimary),
            border = BorderStroke(1.dp, Ink.Border)) {
            Text(stringResource(if (pending) R.string.studio_other_account else R.string.design_back))
        }
    }
}
