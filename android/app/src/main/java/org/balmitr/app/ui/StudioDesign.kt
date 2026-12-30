package org.balmitr.app.ui

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.balmitr.app.R
import org.balmitr.app.data.Language
import org.balmitr.app.ui.theme.BalMitrColors as Ink

@Composable
internal fun Modifier.studioEnter(key: Any, sheet: Boolean = false): Modifier {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(if (sheet) 220 else 180, easing = CubicBezierEasing(.16f, 1f, .3f, 1f)))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (if (sheet) 20.dp else 6.dp).toPx() * (1 - progress.value)
    }
}

@Composable
internal fun Brand(light: Boolean = false, splash: Boolean = false) {
    val mark: @Composable () -> Unit = {
        Image(painterResource(if (light) R.drawable.studio_logo_light else R.drawable.studio_logo),
            stringResource(R.string.design_logo_description), Modifier.size(if (splash) 62.dp else 30.dp))
    }
    val name: @Composable () -> Unit = {
        Text(buildAnnotatedString {
            append("Bal")
            withStyle(SpanStyle(color = if (light) Color(0xFFFDE3B0) else Ink.PrimaryTeal)) { append("Mitr") }
        }, color = if (light) Color.White else Ink.TextPrimary, fontWeight = FontWeight.ExtraBold,
            fontSize = if (splash) 34.sp else 19.sp, letterSpacing = if (splash) (-1.02).sp else (-.475).sp)
    }
    if (splash) Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).background(Color.White.copy(alpha = .12f), RoundedCornerShape(28.dp))
            .border(1.dp, Color.White.copy(alpha = .2f), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            mark()
        }
        Spacer(Modifier.height(24.dp))
        name()
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        mark()
        name()
    }
}

@Composable
internal fun LanguageSwitch(fullWidth: Boolean = false) {
    val activity = LocalContext.current as? android.app.Activity ?: return
    if (fullWidth) {
        SettingsChoice(listOf(R.string.prefs_english, R.string.studio_hi),
            if (Language.current(activity) == "hi") R.string.studio_hi else R.string.prefs_english) {
            Language.select(activity, if (it == R.string.studio_hi) "hi" else "en")
            activity.recreate()
        }
        return
    }
    Row(Modifier.background(Color(0xFFEEF3F1), RoundedCornerShape(12.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf("en" to R.string.studio_en, "hi" to R.string.studio_hi).forEach { (code, name) ->
            val selected = Language.current(activity) == code
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                .background(if (selected) Color.White else Color.Transparent)
                .selectable(selected, role = Role.Tab) {
                    if (!selected) {
                        Language.select(activity, code)
                        activity.recreate()
                    }
                }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(name), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected) Ink.TextPrimary else Ink.TextSecondary)
            }
        }
    }
}

@Composable
internal fun StudioCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Ink.Border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun StudioLoading(announce: Boolean = true) {
    val loadingLabel = stringResource(R.string.loading)
    val transition = rememberInfiniteTransition(label = "loading")
    val x by transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300,
        easing = CubicBezierEasing(.42f, 0f, .58f, 1f))), label = "shimmer")
    val fill = Modifier.drawShimmer { x }
    StudioCard(Modifier.semantics { if (announce) contentDescription = loadingLabel }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).then(fill))
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(.72f).height(14.dp).then(fill))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(.48f).height(12.dp).then(fill))
            }
            Box(Modifier.width(62.dp).height(12.dp).then(fill))
        }
    }
}

private fun Modifier.drawShimmer(offset: () -> Float): Modifier = this.then(
    Modifier.drawBehind {
        val start = size.width * offset()
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFEFF3F1), Color(0xFFE3EAE7), Color(0xFFEFF3F1)),
            androidx.compose.ui.geometry.Offset(start, 0f),
            androidx.compose.ui.geometry.Offset(start + size.width.coerceAtLeast(1f), 0f)),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
    }
)

@Composable
internal fun StudioEmpty(message: String) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.studio_seed), null, Modifier.size(80.dp))
        Text(message, color = Ink.TextSecondary, textAlign = TextAlign.Center)
    }
}

internal val LocalStudioLargeText = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun RosterFeedback(failed: Boolean, retry: () -> Unit, reset: (() -> Unit)?, register: (() -> Unit)?) {
    Surface(Modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, if (failed) Color(0xFFF0C8C8) else Ink.Border)) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (failed) Icon(androidx.compose.material.icons.Icons.Filled.Warning, null,
                Modifier.size(48.dp).background(Color(0xFFFCEAEA), RoundedCornerShape(14.dp)).padding(12.dp), tint = Ink.Critical)
            else Image(painterResource(R.drawable.studio_seed), null, Modifier.size(76.dp))
            Text(stringResource(if (failed) R.string.prefs_unavailable else R.string.prefs_no_records),
                Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(stringResource(when {
                failed -> R.string.prefs_retry_hint
                reset != null && register != null -> R.string.prefs_empty_hint
                reset != null -> R.string.design_no_matching
                else -> R.string.design_empty_children
            }), fontSize = 13.sp, lineHeight = 19.sp, color = Ink.TextSecondary, textAlign = TextAlign.Center)
            if (failed) OutlinedButton(retry, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.retry)) }
            else {
                if (register != null) Button(register, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.studio_register_child))
                }
                if (reset != null) TextButton(reset) { Text(stringResource(R.string.prefs_reset)) }
            }
        }
    }
}
