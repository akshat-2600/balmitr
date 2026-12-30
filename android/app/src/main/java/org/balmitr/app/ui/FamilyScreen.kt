package org.balmitr.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.balmitr.app.R
import org.balmitr.app.data.*
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity

@Composable
internal fun FamilyConnectionNotice(link: LinkState, cached: Boolean, unreachable: Boolean) {
    val label = when {
        cached -> R.string.w11_cached
        link == LinkState.OFFLINE -> R.string.w11_offline
        unreachable -> R.string.w11_unreachable
        link == LinkState.LIMITED -> R.string.w11_limited
        else -> return
    }
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Text(stringResource(label), Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

@Composable
internal fun FamilyScreen(model: ChildViewModel, scope: ChildScope, pin: () -> Unit, signOut: () -> Unit) {
    val language = Language.current(LocalContext.current)
    val link = currentLink()
    var unreachable by remember(scope, language) { mutableStateOf(false) }
    var input by remember(scope) { mutableStateOf("") }
    var page by remember(scope, language) { mutableStateOf<FamilyPage?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val jobs = rememberCoroutineScope()
    suspend fun update(code: String? = null) {
        if (busy) return
        busy = true
        failed = false
        try {
            page = model.familyPage(scope, language, code)
            unreachable = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: java.io.IOException) {
            page = null
            unreachable = true
        } catch (_: Exception) {
            page = null
            unreachable = false
            failed = true
        } finally {
            busy = false
        }
    }
    LaunchedEffect(scope, language, link) {
        while (true) {
            update()
            delay(60000)
        }
    }
    var section by androidx.compose.runtime.saveable.rememberSaveable(scope.userId) { mutableStateOf("home") }
    LaunchedEffect(section) { input = "" }
    androidx.activity.compose.BackHandler(section != "home") { section = "home" }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        FamilyConnectionNotice(link, page?.offline == true, unreachable)
        Column(Modifier.weight(1f).fillMaxWidth().studioEnter(section).verticalScroll(key(section) { rememberScrollState() })
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (section == "home") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Brand()
                LanguageSwitch()
            }
            val children = page?.children.orEmpty()
            var selection by remember(scope, children) { mutableIntStateOf(0) }
            val selected = children.getOrNull(selection)
            val title = when (section) {
                "growth" -> R.string.studio_growth_charts
                "guidance" -> R.string.studio_nutrition_title
                "profile" -> R.string.studio_nav_settings
                else -> if (selected == null) R.string.w11_family else R.string.family_hello
            }
            if (section == "profile") StudioSettings(scope, null, busy, pin, signOut)
            else Text(stringResource(title), style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() })
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Text(stringResource(R.string.w11_failed), color = MaterialTheme.colorScheme.error)
            if (section != "profile" && page != null) {
                if (selected == null) Text(stringResource(R.string.w11_empty))
                else {
                    if (section == "home") Text(stringResource(R.string.family_intro, selected.name))
                    if (children.size > 1) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) { Text(selected.name) }
                            DropdownMenu(menu, { menu = false }) {
                                children.forEachIndexed { index, child ->
                                    DropdownMenuItem({ Text(child.name + " · " + stringResource(R.string.w11_months, child.months)) },
                                        { selection = index; menu = false })
                                }
                            }
                        }
                    }
                    FamilySummary(selected, section, { section = "growth" }, { section = "guidance" })
                }
            }
            if (section != "profile") OutlinedButton(onClick = { jobs.launch { update() } }, enabled = !busy) { Text(stringResource(R.string.week5_refresh)) }
            var linking by remember(scope, section) { mutableStateOf(false) }
            val canLink = section == "home" || section == "profile"
            if (canLink && selected != null) {
                TextButton({
                    linking = !linking
                    input = ""
                }) { Text(stringResource(if (linking) R.string.design_cancel else R.string.family_other)) }
            }
            if (canLink && (selected == null || linking)) {
                HorizontalDivider()
                StudioCard {
                    Text(stringResource(R.string.w11_account, scope.userId))
                    OutlinedTextField(value = input, onValueChange = {
                        input = it.uppercase().filter { c -> c in "0123456789ABCDEF" }.take(16)
                    }, label = { Text(stringResource(R.string.w11_code)) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Button(enabled = !busy && link != LinkState.OFFLINE && input.length == 16, onClick = {
                        val code = input
                        input = ""
                        jobs.launch { update(code); if (!failed && !unreachable) linking = false }
                    }) { Text(stringResource(R.string.w11_link)) }
                }
            }
        }
        StudioNavigation("caregiver", section) { section = it }
    }
}

@Composable
internal fun LinkPanel(model: ChildViewModel, scope: ChildScope, child: String) {
    var expanded by remember(child) { mutableStateOf(false) }
    var recipient by remember(child) { mutableStateOf("") }
    var code by remember(child) { mutableStateOf<String?>(null) }
    var status by remember(child) { mutableIntStateOf(0) }
    var busy by remember(child) { mutableStateOf(false) }
    val jobs = rememberCoroutineScope()
    fun submit(id: Long?) {
        busy = true
        code = null
        status = 0
        jobs.launch {
            try {
                code = model.manageLink(scope, child, id)
                if (id == null) status = R.string.w11_revoked
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = R.string.w11_failed
            } finally { busy = false }
        }
    }
    LaunchedEffect(code) {
        if (code != null) {
            delay(600000)
            code = null
        }
    }
    TextButton(enabled = !busy, onClick = { expanded = !expanded; code = null; status = 0 }) {
        Text(stringResource(R.string.w11_manage))
    }
    if (expanded) {
        Text(stringResource(R.string.w11_verify))
        OutlinedTextField(recipient, { recipient = it.filter { c -> c in '0'..'9' }.take(19) },
            enabled = !busy, label = { Text(stringResource(R.string.w11_recipient)) }, singleLine = true)
        val id = recipient.toLongOrNull()?.takeIf { it > 0 }
        Button(enabled = !busy && id != null, onClick = { id?.let { submit(it) } }) {
            Text(stringResource(R.string.w11_issue))
        }
        code?.let { Text(stringResource(R.string.w11_show, it)) }
        OutlinedButton(enabled = !busy, onClick = { submit(null) }) { Text(stringResource(R.string.w11_revoke)) }
        if (status != 0) Text(stringResource(status))
    }
}

@Composable
internal fun ProvisionalPanel(child: ChildEntity, visit: MeasurementEntity) {
    val assets = LocalContext.current.assets
    var scores by remember(child, visit) { mutableStateOf<LocalScores?>(null) }
    var failed by remember(child, visit) { mutableStateOf(false) }
    LaunchedEffect(child, visit) {
        scores = withContext(Dispatchers.Default) {
            runCatching { OfflineLms.load(assets).assess(child, visit) }.getOrNull()
        }
        failed = scores == null
    }
    Text(stringResource(R.string.w11_provisional), style = MaterialTheme.typography.titleSmall)
    scores?.let {
        Text(stringResource(R.string.w11_z, it.waz, it.haz, it.baz))
        it.whz?.let { whz -> Text(stringResource(R.string.w11_whz, whz)) }
    }
    if (failed) Text(stringResource(R.string.w11_wait))
}

@androidx.compose.ui.tooling.preview.Preview(locale = "hi", widthDp = 320)
@androidx.compose.ui.tooling.preview.Preview(locale = "hi", widthDp = 360)
@androidx.compose.ui.tooling.preview.Preview(locale = "hi", widthDp = 412)
@Composable
private fun FamilyPreview() {
    org.balmitr.app.ui.theme.BalMitrTheme {
        FamilySummary(FamilyChild("उदाहरण", 11, null, listOf(Reading("2026-10-01", 8.2),
            Reading("2026-11-01", 8.5)), emptyList()))
    }
}
