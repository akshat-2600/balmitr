package org.balmitr.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.balmitr.app.R
import org.balmitr.app.ui.theme.BalMitrTheme

@Composable
fun BalMitrTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, visualTransformation: VisualTransformation = VisualTransformation.None, keyboardOptions: KeyboardOptions = KeyboardOptions.Default, trailingIcon: @Composable (() -> Unit)? = null) {
    OutlinedTextField(value = value, onValueChange = onValueChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(), singleLine = true, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, trailingIcon = trailingIcon)
}

@Composable
fun BalMitrButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth()) { Text(label) }
}

@Composable
fun BalMitrCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { Text(title); content() } }
}

@Composable fun LoadingState() { CircularProgressIndicator(); Text(stringResource(R.string.loading)) }
@Composable fun EmptyState(message: String) { Text(message) }
@Composable fun ErrorState(message: String, onRetry: () -> Unit) { Column { Text(message); BalMitrButton(stringResource(R.string.retry), onRetry) } }

@Preview(showBackground = true)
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
