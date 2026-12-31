package com.neoplayer.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeModeSetting(mode: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    LiquidGlassCard(Modifier.fillMaxWidth().testTag("theme_mode_setting")) {
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("Appearance", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.Bold)
            val choices = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f) {
                choices.forEach { choice ->
                    FilterChip(selected=mode==choice, onClick={onSelect(choice)},
                        label={Text(choice.label)}, modifier=Modifier.fillMaxWidth()
                            .heightIn(min=48.dp).testTag("theme_mode_${choice.name.lowercase()}"))
                }
            } else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                choices.forEachIndexed { index, choice ->
                    SegmentedButton(selected=mode==choice, onClick={onSelect(choice)},
                        shape=SegmentedButtonDefaults.itemShape(index,3),
                        modifier=Modifier.testTag("theme_mode_${choice.name.lowercase()}")) { Text(choice.label) }
                }
            }
        }
    }
}
