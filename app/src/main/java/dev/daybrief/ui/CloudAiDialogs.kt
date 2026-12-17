package dev.daybrief.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.daybrief.data.CloudBrief
import dev.daybrief.data.CloudModel

/** Add, replace or remove the Google AI Studio (Gemini API) key. */
@Composable
fun GeminiKeyDialog(
    existingHint: String?,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keyInput by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val cleanKey = keyInput.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google AI Studio key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Create a free key at aistudio.google.com/apikey. It is encrypted in Android Keystore and sent " +
                        "only to Google's Gemini API, with your next upcoming event titles and dates, to write the outlook.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(if (existingHint != null) "Replace key ($existingHint)" else "API key") },
                    singleLine = true,
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (existingHint != null) TextButton(onClick = onRemove) { Text("Remove") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = { onSave(cleanKey) }, enabled = cleanKey.length >= 20) { Text("Save") }
        },
    )
}

/**
 * Picks the cloud model from the live AI Studio list, filtered to text models that can write the brief.
 * Auto-updating `-latest` aliases come first: Google keeps them pointing at a current model, so they
 * survive the frequent model retirements.
 */
@Composable
fun GeminiModelDialog(
    apiKey: String,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var models by remember { mutableStateOf<List<CloudModel>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(apiKey, attempt) {
        models = null
        error = null
        runCatching { CloudBrief.listModels(apiKey) }
            .onSuccess { models = it }
            .onFailure { error = CloudBrief.describe(it).first }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cloud model") },
        text = {
            val list = models
            when {
                error != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Couldn't load models: $error", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
                list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                list.isEmpty() -> Text(
                    "This key has no Gemini text models available right now.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Live list from Google, filtered to text models that can write the brief. " +
                            "Auto-updating models keep working when Google retires versions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (selected.isNotBlank() && list.none { it.id == selected }) {
                        Text(
                            "Your current model ($selected) is no longer offered; pick another.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    LazyColumn(Modifier.heightIn(max = 420.dp).selectableGroup()) {
                        items(list, key = { it.id }) { m ->
                            val isSelected = m.id == selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(m.id) })
                                    .padding(horizontal = 2.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = isSelected, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(m.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${m.tier.label} · ${m.id}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
