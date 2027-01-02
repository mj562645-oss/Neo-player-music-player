package com.neoplayer.app.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Same explicit boundary for selection and single-song entry points; no action on dismissal. */
@Composable
fun FileOperationDialog(
    count: Int,
    titles: List<String>,
    onRemove: () -> Unit,
    onDelete: () -> Unit,
    onTrash: (() -> Unit)?,
    onDismiss: () -> Unit,
    enabled: Boolean=true
) {
    com.neoplayer.app.ui.components.NativeAlertDialog(
        stackedActions = true,
        modifier = Modifier.testTag("file_operation_confirmation"),
        onDismissRequest = onDismiss,
        title = { Text("Manage $count song(s)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(titles.take(3).joinToString(", ") + if (count > 3) " and ${count - 3} more" else "")
                Text("Remove from Neo hides these songs persistently. Audio files, playlist links and history are kept. Restore removed songs in Settings.")
                Text("Delete from device permanently erases the audio files. This cannot be undone. Android may ask for permission; failed or denied files stay in Neo.")
                if (Build.VERSION.SDK_INT >= 30 && onTrash != null)
                    Text("Move to device trash uses Android's recoverable trash where supported. Restore before expiry using your device's Files app; retention depends on the device.")
            }
        },
        confirmButton = {
            Column {
                NativeAlertAction(modifier = Modifier.testTag("file_operation_delete"), enabled=enabled,onClick = onDelete) {
                    Text("Delete $count from device", color = MaterialTheme.colorScheme.error)
                }
                if (Build.VERSION.SDK_INT >= 30 && onTrash != null) NativeAlertAction(enabled=enabled,onClick = onTrash) { Text("Move $count to device trash") }
                NativeAlertAction(modifier = Modifier.testTag("file_operation_remove"), enabled=enabled,onClick = onRemove) { Text("Remove $count from Neo") }
            }
        },
        dismissButton = { NativeAlertAction(onClick = onDismiss) { Text("Cancel") } }
    )
}
