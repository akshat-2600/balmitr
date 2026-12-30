package org.balmitr.app.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.balmitr.app.R
import org.balmitr.app.data.*

@Composable
internal fun ChildReport(repo: AnalyticsRepository, scope: ChildScope, centre: String, child: String) {
    var month by rememberSaveable(child) { mutableStateOf(currentMonth()) }
    Text(stringResource(R.string.awc_child_pdf), style = MaterialTheme.typography.titleMedium)
    PeriodSelector(month) { month = it }
    ReportButton(repo, scope, centre, month, child)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportButton(repo: AnalyticsRepository, scope: ChildScope, centre: String,
                          month: String, child: String?, previewOnly: Boolean = false, enabled: Boolean = true) {
    var open by remember(scope, centre, month, child) { mutableStateOf(false) }
    val title = stringResource(if (child == null) R.string.awc_pdf else R.string.awc_child_pdf)
    if (previewOnly) OutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.large, enabled = enabled) { Text(stringResource(R.string.sup_preview)) }
    else Button({ open = true }, Modifier.fillMaxWidth(), enabled = enabled) { Text(title) }
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val context = LocalContext.current
        var id by remember { mutableStateOf<String?>(null) }
        var bytes by remember { mutableStateOf<ByteArray?>(null) }
        var page by remember { mutableIntStateOf(0) }
        var preview by remember(page) { mutableStateOf<PreviewPage?>(null) }
        var failed by remember { mutableStateOf(false) }
        var sharing by remember { mutableStateOf(false) }
        LaunchedEffect(page, sharing) {
            try {
                val job = id ?: repo.generate(scope, centre, month, child).also { id = it }
                if (sharing) {
                    val intent = withContext(Dispatchers.IO) {
                        reportShare(context, repo.download(scope, centre, job))
                    }
                    context.startActivity(Intent.createChooser(intent, title))
                    open = false
                } else {
                    val file = bytes ?: withContext(Dispatchers.IO) {
                        repo.download(scope, centre, job)
                    }.also { bytes = it }
                    preview = withContext(Dispatchers.IO) { previewPage(context, file, page) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
                bytes = null
                preview = null
            }
        }
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                val sheet = preview
                when {
                    failed -> Text(stringResource(R.string.awc_pdf_error), color = MaterialTheme.colorScheme.error)
                    sheet == null || sharing -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.awc_loading))
                    }
                    else -> {
                        var zoomed by remember { mutableStateOf(false) }
                        TextButton({ zoomed = !zoomed }) {
                            Text(stringResource(if (zoomed) R.string.awc_fit else R.string.awc_zoom))
                        }
                        Box(if (zoomed) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                            val width = if (zoomed) Modifier.width(880.dp) else Modifier.fillMaxWidth()
                            Image(sheet.bitmap.asImageBitmap(), stringResource(R.string.awc_sheet, page + 1, sheet.total),
                                modifier = width.aspectRatio(1190f / 1684f))
                        }
                        if (sheet.total > 1) Row {
                            TextButton({ page-- }, enabled = page > 0) { Text(stringResource(R.string.awc_previous)) }
                            TextButton({ page++ }, enabled = page + 1 < sheet.total) { Text(stringResource(R.string.awc_next)) }
                        }
                        Text(stringResource(R.string.awc_private), style = MaterialTheme.typography.bodySmall)
                        Button({ sharing = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.awc_share)) }
                    }
                }
                TextButton({ open = false }) { Text(stringResource(R.string.awc_close)) }
            }
        }
    }
}
