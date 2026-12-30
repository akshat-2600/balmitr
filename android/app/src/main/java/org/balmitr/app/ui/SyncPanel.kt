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

private fun ConnectivityManager.readLink(): LinkState {
    val active = activeNetwork
    val caps = getNetworkCapabilities(active)
    return classifyLink(active != null, caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        caps?.linkDownstreamBandwidthKbps ?: 0)
}

private fun links(context: Context) = callbackFlow<LinkState> {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    fun refresh() { trySend(manager.readLink()) }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            refresh()
        }
    }
    manager.registerDefaultNetworkCallback(callback)
    refresh()
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

@Composable
internal fun currentLink(): LinkState {
    val context = LocalContext.current.applicationContext
    val initial = remember(context) {
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).readLink()
    }
    return remember(context) { links(context) }.collectAsState(initial = initial).value
}

@Composable
internal fun centreProgress(scope: ChildScope?, centre: CentreAccess?): SyncProgress? {
    val all by SyncJobs.progress.collectAsState()
    val access by SyncJobs.access.collectAsState()
    if (scope == null || centre == null || centre !in scope.centres) return null
    val auth = access
    if (auth != null && (auth.owner != scope.userId || auth.generation != scope.session.generation ||
            centre.id !in auth.centres)) return null
    return all[scope.userId to centre.id]?.takeIf { it.generation == scope.session.generation }
}

@Composable
internal fun ConnectionNotice(link: LinkState = currentLink()) {
    if (link == LinkState.CONNECTED) return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.studio_cloud),
                null, Modifier.size(40.dp))
            Text(stringResource(if (link == LinkState.OFFLINE) R.string.sync_offline else R.string.sync_limited),
                Modifier.weight(1f).padding(12.dp), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }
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
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sync_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            ConnectionNotice(link)
            if (progress != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioMetric(R.string.design_status_pending, pending.toString())
                StudioMetric(R.string.sync_failed, failed.toString())
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (running) {
                    Text(stringResource(R.string.sync_running))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (pending > 0) SyncBadge(RecordStatus.PENDING, stringResource(R.string.sync_pending_count, pending))
                if (failed > 0) {
                    SyncBadge(RecordStatus.FAILED, stringResource(R.string.sync_failed_count, failed))
                    val issues = progress?.issues?.values.orEmpty()
                    if ("conflict" in issues) ConflictReview()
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
            Button(onClick = sync, shape = RoundedCornerShape(16.dp),
                enabled = canStartSync(progress, link, busy),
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

/** A conflict count cannot authorize replacement of an individual record. */
@Composable
internal fun ConflictReview(
    deviceSummary: String? = null,
    serverSummary: String? = null,
    keepDevice: (() -> Unit)? = null,
    useServer: (() -> Unit)? = null
) {
    val comparable = !deviceSummary.isNullOrBlank() && !serverSummary.isNullOrBlank()
    StudioCard {
        Text(stringResource(R.string.sync_conflict), style = MaterialTheme.typography.titleMedium)
        if (comparable) {
            Text(stringResource(R.string.studio_sync_local), style = MaterialTheme.typography.labelLarge)
            Text(deviceSummary.orEmpty())
            HorizontalDivider()
            Text(stringResource(R.string.studio_sync_remote), style = MaterialTheme.typography.labelLarge)
            Text(serverSummary.orEmpty())
        } else Text(stringResource(R.string.studio_sync_locked))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ keepDevice?.invoke() }, Modifier.weight(1f), enabled = comparable && keepDevice != null) {
                Text(stringResource(R.string.studio_keep))
            }
            Button({ useServer?.invoke() }, Modifier.weight(1f), enabled = comparable && useServer != null) {
                Text(stringResource(R.string.studio_server))
            }
        }
    }
}
