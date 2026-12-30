package com.neoplayer.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.stats.ReplayRhythmPoint
import kotlin.math.roundToInt

/** Borderless coral rhythm graph: no live blur; glow is a few bounded translucent strokes. */
@Composable
internal fun ReplayListeningRhythm(points: List<ReplayRhythmPoint>) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableIntStateOf(points.indices.maxByOrNull { points[it].minutes } ?: 0) }
    val ink = MaterialTheme.colorScheme.onSurface
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val value = points[selected]
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Listening rhythm", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("${value.label} · ${value.minutes} minutes", modifier = Modifier.testTag("replay_rhythm_tooltip"),
            color = ink, style = MaterialTheme.typography.bodyMedium)
        Canvas(Modifier.fillMaxWidth().height(180.dp).testTag("replay_rhythm")
            .semantics {
                contentDescription = "Listening rhythm. " + points.joinToString { "${it.label}: ${it.minutes} minutes" }
                stateDescription = "${value.label}, ${value.minutes} minutes"
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..points.lastIndex.toFloat(), (points.size - 2).coerceAtLeast(0))
                setProgress { selected = it.roundToInt().coerceIn(points.indices); true }
            }.pointerInput(points, rtl) {
                detectTapGestures { position ->
                    val progress = (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    selected = ((if (rtl) 1f - progress else progress) * points.lastIndex).roundToInt()
                }
            }.pointerInput(points, rtl) {
                fun select(x: Float) {
                    val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    selected = ((if (rtl) 1f - fraction else fraction) * points.lastIndex).roundToInt()
                }
                detectHorizontalDragGestures(onDragStart = { select(it.x) }) { change, _ ->
                    change.consume(); select(change.position.x)
                }
            }) {
            val inset = 8.dp.toPx()
            val peak = points.maxOf { it.minutes }.coerceAtLeast(1)
            fun point(index: Int): Offset {
                val fraction = index.toFloat() / points.lastIndex.coerceAtLeast(1)
                return Offset(inset + (size.width - 2 * inset) * (if (rtl) 1f - fraction else fraction),
                    size.height - inset - (size.height - inset * 3) * points[index].minutes.toFloat() / peak)
            }
            drawRect(Brush.radialGradient(listOf(ReplayCoral.copy(alpha = .14f), Color.Transparent),
                center = Offset(size.width / 2, size.height * .7f), radius = size.width.coerceAtLeast(1f) * .7f))
            val path = Path().apply {
                val first = point(0); moveTo(first.x, first.y)
                for (index in 1..points.lastIndex) {
                    val from = point(index - 1); val to = point(index); val mid = (from.x + to.x) / 2
                    cubicTo(mid, from.y, mid, to.y, to.x, to.y)
                }
            }
            listOf(14f to .04f, 9f to .08f, 5f to .12f, 2.5f to 1f).forEach { (width, alpha) ->
                drawPath(path, ReplayCoral.copy(alpha = alpha), style = Stroke(width.dp.toPx(), cap = StrokeCap.Round))
            }
            val marker = point(selected)
            drawLine(ink.copy(alpha = .3f), Offset(marker.x, inset), Offset(marker.x, size.height), 1.dp.toPx())
            drawCircle(ReplayCoral.copy(alpha = .2f), 10.dp.toPx(), marker)
            drawCircle(ink, 4.dp.toPx(), marker)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(points.first(), points[points.size / 2], points.last()).forEach { Text(it.label, color = ink, fontSize = 12.sp) }
        }
    }
}
