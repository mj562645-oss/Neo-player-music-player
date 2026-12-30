package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.theme.LocalNeoTheme

/** ContentUnavailableView-style content: no enclosing surface, badge, border or glass material. */
@Composable
internal fun EmptyMusicLibrary(isScanning: Boolean, onScan: () -> Unit, onChooseFiles: () -> Unit,
    modifier: Modifier = Modifier) {
    val neo = LocalNeoTheme.current
    val primary = if (neo.isDark) Color.White else Color.Black
    val symbol = if (neo.isDark) Color.White.copy(alpha = 0.32f) else Color(0xFF3C3C43).copy(alpha = 0.30f)
    val accentInk = if (neo.activeAccent.luminance() > 0.179f) Color(0xFF0E0E12) else Color.White
    BoxWithConstraints(modifier.fillMaxSize().testTag("empty_music_viewport")) {
        val viewportHeight = maxHeight
        // A short landscape viewport or large system type scrolls instead of clipping the actions.
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("empty_music_scroll")) {
            Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight).padding(horizontal = 20.dp, vertical = 20.dp)
                .testTag("empty_music_content"), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Canvas(Modifier.size(54.dp).testTag("empty_music_symbol")) {
                    val unit = size.minDimension / 54f
                    val stroke = Stroke(1.65f * unit)
                    // A light, outlined double note; intentionally not a colored tile or album placeholder.
                    drawLine(symbol, Offset(21f * unit, 38f * unit), Offset(21f * unit, 13f * unit), 1.65f * unit)
                    drawLine(symbol, Offset(42f * unit, 33f * unit), Offset(42f * unit, 8f * unit), 1.65f * unit)
                    drawLine(symbol, Offset(21f * unit, 13f * unit), Offset(42f * unit, 8f * unit), 1.65f * unit)
                    drawOval(symbol, Offset(7f * unit, 33f * unit), Size(14f * unit, 10f * unit), style = stroke)
                    drawOval(symbol, Offset(28f * unit, 28f * unit), Size(14f * unit, 10f * unit), style = stroke)
                }
                Spacer(Modifier.height(16.dp))
                Text("No Music in Library", color = primary, fontSize = 22.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("Music you add or download from your device will appear here.", Modifier.widthIn(max = 270.dp),
                    color = Color(0xFF8E8E93), fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Button(onClick = onScan, enabled = !isScanning, shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = neo.activeAccent, contentColor = accentInk,
                        disabledContainerColor = neo.activeAccent.copy(alpha = 0.65f), disabledContentColor = accentInk),
                    modifier = Modifier.height(44.dp).testTag("empty_scan_button")) {
                    if (isScanning) {
                        CircularProgressIndicator(Modifier.size(14.dp), color = accentInk, strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isScanning) "Scanning…" else "Scan for Music", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = onChooseFiles, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = neo.activeAccent),
                    modifier = Modifier.testTag("empty_import_button")) {
                    Text("Choose Audio Files…", fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
