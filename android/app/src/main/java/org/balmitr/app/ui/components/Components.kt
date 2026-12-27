package org.balmitr.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme

@Composable
fun BalMitrTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, visualTransformation: VisualTransformation = VisualTransformation.None, keyboardOptions: KeyboardOptions = KeyboardOptions.Default, trailingIcon: @Composable (() -> Unit)? = null) {
    OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label) }, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp), singleLine = true, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, trailingIcon = trailingIcon)
}

@Composable
fun BalMitrLabeledField(value: String, onValueChange: (String) -> Unit, label: String, placeholder: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(value, onValueChange, placeholder = { Text(placeholder) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface))
    }
}

@Composable
fun BalMitrButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(26.dp)) { Text(label) }
}

@Composable
fun BalMitrCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text(title); content() } }
}

@Composable fun LoadingState() { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text(stringResource(R.string.loading)) } }
@Composable fun EmptyState(message: String) { Text(message) }
@Composable fun ErrorState(message: String, onRetry: () -> Unit) { Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Text(message, color = MaterialTheme.colorScheme.error); BalMitrButton(stringResource(R.string.retry), onRetry) } }

@Composable fun BalMitrOutlinedButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(26.dp)) { Text(label) }
}

@Composable fun BalMitrMetricCard(title: String, value: String, subtitle: String, showAction: Boolean = true, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(value, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.displaySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (showAction) TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.view_records)) }
            }
        }
    }
}

@Composable fun BalMitrChildListItem(name: String, subtitle: String, badge: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) { Text(name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("").ifEmpty { "?" }, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotEmpty()) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            badge?.invoke()
        }
    }
}

@Composable fun BalMitrQuickAction(label: String, symbol: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.heightIn(min = 94.dp).clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(symbol, color = MaterialTheme.colorScheme.primary) }
            }
            Spacer(Modifier.height(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable fun BalMitrPasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    BalMitrTextField(value, onValueChange, label, visualTransformation = PasswordVisualTransformation())
}

@Composable fun BalMitrSearchBar(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(value, onValueChange, placeholder = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface))
}

@Composable fun BalMitrDateField(value: String, label: String, chooseLabel: String, onChoose: () -> Unit) {
    Column {
        OutlinedTextField(value, {}, label = { Text(label) }, readOnly = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp))
        TextButton(onClick = onChoose, modifier = Modifier.heightIn(min = 48.dp)) { Text(chooseLabel) }
    }
}

@Composable fun BalMitrStepIndicator(step: Int, total: Int) {
    require(total > 0 && step in 1..total)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { index ->
            LinearProgressIndicator(progress = { if (index < step) 1f else 0f }, modifier = Modifier.weight(1f).height(4.dp))
        }
    }
}

@Composable fun BalMitrTopAppBar(title: String, supporting: String = "") {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        if (supporting.isNotBlank()) Text(supporting, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable fun BalMitrBottomNavigation(selected: String, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.heightIn(min = 80.dp)) {
        listOf("home" to R.string.design_home, "children" to R.string.design_children, "profile" to R.string.design_profile).forEach { (key, label) ->
            NavigationBarItem(selected = selected == key, onClick = { onSelect(key) },
                icon = { Icon(when (key) { "home" -> Icons.Filled.Home; "children" -> Icons.Filled.List; else -> Icons.Filled.Person }, contentDescription = null) },
                label = { Text(stringResource(label)) })
        }
    }
}

@Composable fun BalMitrEmptyState(message: String) { EmptyState(message) }
@Composable fun BalMitrErrorState(message: String, onRetry: () -> Unit) { ErrorState(message, onRetry) }
@Composable fun BalMitrLoadingState() { LoadingState() }

@Composable fun BalMitrConfirmationDialog(title: String, message: String, confirmLabel: String, cancelLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(cancelLabel) } })
}

@Preview(showBackground = true, widthDp = 320)
@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 393)
@Preview(showBackground = true, widthDp = 412)
@Composable
private fun ComponentsPreview() {
    BalMitrTheme {
        Column(Modifier.padding(16.dp)) {
            BalMitrTextField("", {}, stringResource(R.string.username))
            BalMitrCard(stringResource(R.string.example_card_title)) { EmptyState(stringResource(R.string.example_empty)) }
            ErrorState(stringResource(R.string.example_error), {})
            LoadingState()
        }
    }
}
