package dev.quando.client.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.quando.client.connection.DEFAULT_SERVER_HOST
import dev.quando.client.connection.DEFAULT_SERVER_PORT
import dev.quando.client.connection.ConnectionHistoryEntry
import dev.quando.client.connection.ServerAddress
import dev.quando.client.connection.parseServerAddress
import dev.quando.client.connection.utcDateText

/**
 * Connection dialog opened from the server status light (or the hamburger
 * menu) on native targets: enter a new host/port, or pick one of the
 * previously attempted connections. Each previous entry shows when it was
 * last attempted and — when the connection ever opened — the last success
 * date (`yyyy-MM-dd`, UTC).
 */
@Composable
fun ConnectionDialog(
    currentAddress: ServerAddress?,
    history: List<ConnectionHistoryEntry>,
    onDismiss: () -> Unit,
    onConnect: (ServerAddress) -> Unit,
) {
    val initialHost = currentAddress?.host ?: DEFAULT_SERVER_HOST
    val initialPortText = (currentAddress?.port ?: DEFAULT_SERVER_PORT).toString()
    var host by remember { mutableStateOf(initialHost) }
    var portText by remember { mutableStateOf(initialPortText) }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val address = parseServerAddress(host, portText)
        if (address == null) {
            validationError = "Enter a valid server address (port 1-65535)"
        } else {
            validationError = null
            onConnect(address)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Server connection") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it },
                    label = { Text("Port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                val error = validationError
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(text = error, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Previous connections",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                if (history.isEmpty()) {
                    Text(
                        text = "No previous connections yet",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    history.forEach { entry ->
                        PreviousConnectionRow(
                            entry = entry,
                            onClick = { onConnect(ServerAddress(entry.host, entry.port)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = ::submit) {
                Text("Connect")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun PreviousConnectionRow(
    entry: ConnectionHistoryEntry,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = "${entry.host}:${entry.port}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = buildString {
                append("Last tried ${utcDateText(entry.lastAttemptedAtMillis)}")
                val success = entry.lastSuccessAtMillis
                if (success != null) {
                    append(" · last success ${utcDateText(success)}")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ConfigListDialog(
    files: List<String>,
    activeFile: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open configuration") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (files.isEmpty()) {
                    Text("No configuration files found")
                } else {
                    files.forEach { file ->
                        val isActive = file == activeFile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(file) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isActive) "• $file (active)" else file,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun SaveAsDialog(
    currentFile: String,
    onDismiss: () -> Unit,
    onSaveAs: (String) -> Unit,
) {
    var filename by remember { mutableStateOf(currentFile.ifEmpty { "quando.yaml" }.substringBeforeLast(".")) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save configuration as") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = filename,
                    onValueChange = { filename = it },
                    label = { Text("Filename") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val name = filename.trim()
                if (name.isEmpty()) {
                    error = "Filename cannot be empty"
                } else {
                    error = null
                    onSaveAs(if (name.endsWith(".yaml", ignoreCase = true) || name.endsWith(".yml", ignoreCase = true)) name else "$name.yaml")
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun CopyLayoutDialog(
    files: List<String>,
    activeFile: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val targetFiles = files.filter { it != activeFile }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copy Layout from…") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (targetFiles.isEmpty()) {
                    Text("No other configuration files found")
                } else {
                    targetFiles.forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(file) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = file,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}