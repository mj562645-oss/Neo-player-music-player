package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

/** Normalized 24-unit geometry; deliberately bold with rounded 2.4-unit strokes. */
@Composable
internal fun OpticalDockIcon(kind: String, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (kind) {
                "home" -> drawPath(Path().apply {
                    moveTo(2f, 11f); lineTo(10f, 3.5f); quadraticTo(12f, 1.5f, 14f, 3.5f)
                    lineTo(22f, 11f); quadraticTo(23f, 13f, 20f, 13f); lineTo(20f, 20f)
                    quadraticTo(20f, 22f, 18f, 22f); lineTo(14f, 22f); lineTo(14f, 15f)
                    lineTo(10f, 15f); lineTo(10f, 22f); lineTo(6f, 22f); quadraticTo(4f, 22f, 4f, 20f)
                    lineTo(4f, 13f); quadraticTo(1f, 13f, 2f, 11f); close()
                }, tint)
                "stats" -> listOf(10f, 15f, 20f).forEachIndexed { index, height ->
                    drawRoundRect(tint, Offset(3f + index * 7f, 22f - height), Size(5f, height), CornerRadius(2f))
                }
                "radar", "radio" -> {
                    drawCircle(tint, 2.4f, Offset(12f, 12f))
                    for (r in listOf(6f, 10f)) for (angle in listOf(-55f, 125f))
                        drawArc(tint, angle, 110f, false, Offset(12f - r, 12f - r), Size(r * 2, r * 2), style = stroke)
                }
                "library" -> {
                    drawLine(tint, Offset(5f, 2f), Offset(20f, 2f), 2.4f, StrokeCap.Round)
                    drawRoundRect(tint, Offset(3f, 6f), Size(18f, 16f), CornerRadius(3f), style = stroke)
                    drawPath(Path().apply { moveTo(14f, 17f); lineTo(14f, 10f); lineTo(18f, 9f) }, tint, style = stroke)
                    drawOval(tint, Offset(9f, 16f), Size(5f, 4f))
                }
                else -> {
                    drawCircle(tint, 7f, Offset(10f, 10f), style = stroke)
                    drawLine(tint, Offset(15.5f, 15.5f), Offset(22f, 22f), 2.6f, StrokeCap.Round)
                }
            }
        }
    }
}
