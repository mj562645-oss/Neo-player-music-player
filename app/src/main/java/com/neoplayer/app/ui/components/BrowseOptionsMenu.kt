package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.viewmodel.SortField

/** Shell-owned options survive paging; the visible library page supplies its song actions. */
class BrowseOptionsState {
    var expanded by mutableStateOf(false)
    var sortField by mutableStateOf(SortField.DATE_ADDED)
    var sortDescending by mutableStateOf(true)
    var grid by mutableStateOf(false)
    var libraryActive by mutableStateOf(false)
    var selectionActive by mutableStateOf(false)
    // Callbacks are deliberately not snapshot state. Opening the menu reads the latest page actions.
    var fixSongs: (() -> Unit)? = null
    var selectSongs: (() -> Unit)? = null
}

@Composable
internal fun BrowseOptionsMenu(state: BrowseOptionsState, onScan: () -> Unit, onImport: () -> Unit,
    onFix: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        IconButton(onClick = { state.expanded = true }, modifier = Modifier.size(38.dp)
            .liquidGlass(CircleShape).testTag("library_more_button")) {
            Icon(Icons.Filled.MoreHoriz, "Library options", Modifier.size(18.dp))
        }
        com.neoplayer.app.ui.components.NativeMenu(expanded = state.expanded, onDismissRequest = { state.expanded = false }) {
            DropdownMenuItem(text = { Text("Rescan Music Library") }, modifier = Modifier.testTag("library_scan_button"),
                onClick = { state.expanded = false; onScan() })
            DropdownMenuItem(text = { Text("Fix All Songs") }, modifier = Modifier.testTag("library_autofix_all_button"),
                onClick = { state.expanded = false; (state.fixSongs ?: onFix)() })
            DropdownMenuItem(text = { Text("Import Music") }, modifier = Modifier.testTag("library_pick_saf_button"),
                onClick = { state.expanded = false; onImport() })
            if (state.libraryActive) {
                DropdownMenuItem(text = { Text(if (state.selectionActive) "Cancel selection" else "Select songs") },
                    onClick = { state.expanded = false; state.selectSongs?.invoke() })
                SortField.entries.forEach { field ->
                    DropdownMenuItem(text = { Text("Sort: ${field.label}") },
                        trailingIcon = { if(state.sortField==field) Icon(NeoActionIcons.Check,"Selected",tint=NativeCoral) },
                        onClick = { state.sortField = field; state.expanded = false })
                }
                DropdownMenuItem(text = { Text(if (state.sortDescending) "Oldest first" else "Newest first") },
                    onClick = { state.sortDescending = !state.sortDescending; state.expanded = false })
                DropdownMenuItem(text = { Text(if (state.grid) "List View" else "Grid View") },
                    onClick = { state.grid = !state.grid; state.expanded = false })
            }
        }
    }
}
