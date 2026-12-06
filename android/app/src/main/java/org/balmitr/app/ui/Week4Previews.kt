package org.balmitr.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.balmitr.app.R
import org.balmitr.app.ui.components.BalMitrChildListItem
import org.balmitr.app.ui.components.BalMitrMetricCard
import org.balmitr.app.ui.components.BalMitrStepIndicator
import org.balmitr.app.ui.components.BalMitrTextField
import org.balmitr.app.ui.theme.BalMitrTheme

/** Static, synthetic preview; it has no connection to a repository or account. */
@Preview(showBackground = true, widthDp = 320)
@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 393)
@Preview(showBackground = true, widthDp = 412)
@Composable
private fun WorkspaceComponentsPreview() {
    BalMitrTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.design_worker_home), style = MaterialTheme.typography.headlineMedium)
                BalMitrMetricCard(stringResource(R.string.design_registered_children), "1", stringResource(R.string.design_cached_records)) { }
                BalMitrChildListItem(stringResource(R.string.preview_synthetic_child), stringResource(R.string.design_status_synced))
                BalMitrStepIndicator(1, 4)
                BalMitrTextField("", {}, stringResource(R.string.design_child_name))
            }
        }
    }
}
