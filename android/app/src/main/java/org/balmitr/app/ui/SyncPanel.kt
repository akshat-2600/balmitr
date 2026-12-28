package org.balmitr.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.balmitr.app.R
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.SyncJobs
import org.balmitr.app.data.SyncProgress
import org.balmitr.app.ui.theme.BalMitrTheme
import java.text.DateFormat
import java.util.Date

internal enum class LinkState { OFFLINE, LIMITED, CONNECTED }

internal fun classifyLink(available: Boolean, validated: Boolean, downstream: Int): LinkState = when {
    !available -> LinkState.OFFLINE
    !validated || downstream in 1..255 -> LinkState.LIMITED
    else -> LinkState.CONNECTED
}

private fun links(context: Context) = callbackFlow<LinkState> {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    fun refresh() {
        val active = manager.activeNetwork
        val caps = manager.getNetworkCapabilities(active)
        trySend(classifyLink(active != null, caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            caps?.linkDownstreamBandwidthKbps ?: 0))
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(classifyLink(true, capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                capabilities.linkDownstreamBandwidthKbps))
        }
    }
    manager.registerDefaultNetworkCallback(callback)
    refresh()
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

@Composable
internal fun currentLink(): LinkState {
    val context = LocalContext.current.applicationContext
    return remember(context) { links(context) }.collectAsState(initial = LinkState.CONNECTED).value
}

@Composable
internal fun centreProgress(scope: ChildScope?, centre: CentreAccess?): SyncProgress? {
    val all by SyncJobs.progress.collectAsState()
    return if (scope == null || centre == null) null else all[scope.userId to centre.id]
}

@Composable
internal fun ConnectionNotice(link: LinkState = currentLink()) {
    if (link == LinkState.CONNECTED) return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(if (link == LinkState.OFFLINE) R.string.sync_offline else R.string.sync_limited),
            Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
    }
}

internal enum class RecordStatus { PENDING, SYNCED, FAILED }

internal fun SyncProgress?.recordStatus(kind: String, id: String, pending: Boolean): RecordStatus = when {
    !pending -> RecordStatus.SYNCED
    this?.issues?.containsKey(kind to id) == true -> RecordStatus.FAILED
    else -> RecordStatus.PENDING
}

@Composable
internal fun SyncBadge(status: RecordStatus, label: String? = null) {
    val colors = MaterialTheme.colorScheme
    val text = label ?: stringResource(when (status) {
        RecordStatus.FAILED -> R.string.sync_failed
        RecordStatus.PENDING -> R.string.design_status_pending
        RecordStatus.SYNCED -> R.string.design_status_synced
    })
    Surface(shape = RoundedCornerShape(12.dp), color = when (status) {
        RecordStatus.FAILED -> colors.error
        RecordStatus.PENDING -> colors.tertiaryContainer
        RecordStatus.SYNCED -> colors.primaryContainer
    }) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = when (status) {
                RecordStatus.FAILED -> colors.onError
                RecordStatus.PENDING -> colors.onSurface
                RecordStatus.SYNCED -> colors.onPrimaryContainer
            }, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun SyncPanel(progress: SyncProgress?, link: LinkState, busy: Boolean, sync: () -> Unit) {
    val running = progress?.phase == "running"
    val failed = progress?.failed ?: 0
    val pending = progress?.pending ?: 0
    val last = progress?.lastSync
    OutlinedCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sync_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            ConnectionNotice(link)
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (running) {
                    Text(stringResource(R.string.sync_running))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (pending > 0) SyncBadge(RecordStatus.PENDING, stringResource(R.string.sync_pending_count, pending))
                if (failed > 0) {
                    SyncBadge(RecordStatus.FAILED, stringResource(R.string.sync_failed_count, failed))
                    val issues = progress?.issues?.values.orEmpty()
                    if ("conflict" in issues) Text(stringResource(R.string.sync_conflict))
                    if ("denied" in issues && progress?.phase != "denied") Text(stringResource(R.string.sync_denied))
                    if ("invalid" in issues || issues.isEmpty()) Text(stringResource(R.string.sync_review))
                }
                if (progress?.phase == "retry") Text(stringResource(R.string.sync_retry))
                if (progress?.phase == "denied") Text(stringResource(R.string.sync_denied))
                if (!running && progress?.assessmentsPending == true && progress.phase != "denied")
                    Text(stringResource(R.string.sync_assessments_pending))
                if (!running && failed == 0 && pending == 0 && last != null &&
                    progress?.phase == "idle" && !progress.assessmentsPending)
                    SyncBadge(RecordStatus.SYNCED)
                Text(if (last == null) stringResource(R.string.sync_never) else
                    stringResource(R.string.sync_last, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(last))),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = sync,
                enabled = !busy && !running && link != LinkState.OFFLINE && progress?.phase != "denied",
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sync_now))
            }
        }
    }
}

@Preview(widthDp = 320, fontScale = 2f, locale = "hi")
@Preview(widthDp = 360)
@Preview(widthDp = 393)
@Preview(widthDp = 412)
@Composable
private fun SyncPreview() {
    BalMitrTheme {
        SyncPanel(SyncProgress("attention", 2, 1, null, mapOf(("child" to "synthetic") to "conflict")),
            LinkState.OFFLINE, false) {}
    }
}
