package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.LocalNeoTheme

object NeoStudioIcons {
    val SidebarOutline: ImageVector by lazy {
        ImageVector.Builder(
            name = "SidebarOutline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 4f)
                lineTo(19f, 4f)
                quadTo(21f, 4f, 21f, 6f)
                lineTo(21f, 18f)
                quadTo(21f, 20f, 19f, 20f)
                lineTo(5f, 20f)
                quadTo(3f, 20f, 3f, 18f)
                lineTo(3f, 6f)
                quadTo(3f, 4f, 5f, 4f)
                close()
                moveTo(9.5f, 4f)
                lineTo(9.5f, 20f)
            }
        }.build()
    }

    val SidebarFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "SidebarFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                moveTo(5f, 3.2f)
                lineTo(19f, 3.2f)
                quadTo(21.8f, 3.2f, 21.8f, 6f)
                lineTo(21.8f, 18f)
                quadTo(21.8f, 20.8f, 19f, 20.8f)
                lineTo(5f, 20.8f)
                quadTo(2.2f, 20.8f, 2.2f, 18f)
                lineTo(2.2f, 6f)
                quadTo(2.2f, 3.2f, 5f, 3.2f)
                close()
                moveTo(10.2f, 5.2f)
                lineTo(19f, 5.2f)
                quadTo(19.8f, 5.2f, 19.8f, 6f)
                lineTo(19.8f, 18f)
                quadTo(19.8f, 18.8f, 19f, 18.8f)
                lineTo(10.2f, 18.8f)
                close()
            }
        }.build()
    }

    val LyricsQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "LyricsQuote",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 8f)
                lineTo(6.5f, 8f)
                quadTo(5f, 8f, 5f, 9.5f)
                lineTo(5f, 12.5f)
                quadTo(5f, 14f, 6.5f, 14f)
                lineTo(9.5f, 14f)
                lineTo(9.5f, 16f)
                quadTo(9.5f, 18f, 7f, 18.5f)
                moveTo(19f, 8f)
                lineTo(15.5f, 8f)
                quadTo(14f, 8f, 14f, 9.5f)
                lineTo(14f, 12.5f)
                quadTo(14f, 14f, 15.5f, 14f)
                lineTo(18.5f, 14f)
                lineTo(18.5f, 16f)
                quadTo(18.5f, 18f, 16f, 18.5f)
            }
        }.build()
    }

    val SlidersHorizontal: ImageVector by lazy {
        ImageVector.Builder(
            name = "SlidersHorizontal",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f); lineTo(10f, 7f)
                moveTo(14f, 7f); lineTo(20f, 7f)
                moveTo(12f, 4.8f); lineTo(12f, 9.2f)

                moveTo(4f, 12f); lineTo(14f, 12f)
                moveTo(18f, 12f); lineTo(20f, 12f)
                moveTo(16f, 9.8f); lineTo(16f, 14.2f)

                moveTo(4f, 17f); lineTo(7f, 17f)
                moveTo(11f, 17f); lineTo(20f, 17f)
                moveTo(9f, 14.8f); lineTo(9f, 19.2f)
            }
        }.build()
    }

    val Waveform: ImageVector by lazy {
        ImageVector.Builder(
            name = "Waveform",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 10f); lineTo(4f, 14f)
                moveTo(8f, 7f); lineTo(8f, 17f)
                moveTo(12f, 4f); lineTo(12f, 20f)
                moveTo(16f, 7f); lineTo(16f, 17f)
                moveTo(20f, 10f); lineTo(20f, 14f)
            }
        }.build()
    }

    val ShareNodes: ImageVector by lazy {
        ImageVector.Builder(
            name = "ShareNodes",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 8f)
                arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 8f)
                moveTo(6f, 14.5f)
                arcTo(2.5f, 2.5f, 0f, true, true, 5.99f, 14.5f)
                moveTo(18f, 19.5f)
                arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 19.5f)
                moveTo(8.3f, 10.9f); lineTo(15.7f, 6.9f)
                moveTo(8.3f, 13.1f); lineTo(15.7f, 17.1f)
            }
        }.build()
    }

    val UserPlus: ImageVector by lazy {
        ImageVector.Builder(
            name = "UserPlus",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 11f)
                arcTo(3.5f, 3.5f, 0f, true, true, 9.49f, 11f)
                moveTo(3.5f, 19f)
                quadTo(3.5f, 14.5f, 9.5f, 14.5f)
                quadTo(15.5f, 14.5f, 15.5f, 19f)
                moveTo(19f, 8f); lineTo(19f, 14f)
                moveTo(16f, 11f); lineTo(22f, 11f)
            }
        }.build()
    }

    val UploadArrow: ImageVector by lazy {
        ImageVector.Builder(
            name = "UploadArrow",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 15f); lineTo(12f, 4f)
                moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f)
                moveTo(4f, 16f); lineTo(4f, 18.5f)
                quadTo(4f, 20f, 5.5f, 20f)
                lineTo(18.5f, 20f)
                quadTo(20f, 20f, 20f, 18.5f)
                lineTo(20f, 16f)
            }
        }.build()
    }

    val SortSwap: ImageVector by lazy {
        ImageVector.Builder(
            name = "SortSwap",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 4f); lineTo(8f, 19f)
                moveTo(4.5f, 7.5f); lineTo(8f, 4f); lineTo(11.5f, 7.5f)
                moveTo(16f, 20f); lineTo(16f, 5f)
                moveTo(12.5f, 16.5f); lineTo(16f, 20f); lineTo(19.5f, 16.5f)
            }
        }.build()
    }

    val Headphones: ImageVector by lazy {
        ImageVector.Builder(
            name = "Headphones",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 15f)
                lineTo(4f, 12f)
                arcTo(8f, 8f, 0f, false, true, 20f, 12f)
                lineTo(20f, 15f)
                moveTo(4f, 14f)
                lineTo(6.5f, 14f)
                quadTo(8f, 14f, 8f, 15.5f)
                lineTo(8f, 18.5f)
                quadTo(8f, 20f, 6.5f, 20f)
                lineTo(5.5f, 20f)
                quadTo(4f, 20f, 4f, 18.5f)
                close()
                moveTo(20f, 14f)
                lineTo(17.5f, 14f)
                quadTo(16f, 14f, 16f, 15.5f)
                lineTo(16f, 18.5f)
                quadTo(16f, 20f, 17.5f, 20f)
                lineTo(18.5f, 20f)
                quadTo(20f, 20f, 20f, 18.5f)
                close()
            }
        }.build()
    }
}

/**
 * Sleek custom fluid track slider matching the adaptive glass UI in Neo Player screenshots.
 * Supports tap-to-seek, smooth horizontal dragging, and accessibility semantics.
 */
@Composable
fun FluidTrackSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    activeTrackColor: Color = com.neoplayer.app.ui.theme.LocalNeoTheme.current.activeAccent,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
    thumbColor: Color = MaterialTheme.colorScheme.onSurface,
    trackHeight: Dp = 4.5.dp,
    thumbRadius: Dp = 7.dp
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val coercedFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var widthPx by remember { mutableFloatStateOf(1f) }

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)

    fun updateFromPx(xPx: Float) {
        val frac = (xPx / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val r = currentRange
        currentOnValueChange(r.start + frac * (r.endInclusive - r.start))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                setProgress { target ->
                    currentOnValueChange(target.coerceIn(currentRange.start, currentRange.endInclusive))
                    currentOnFinished?.invoke()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    updateFromPx(offset.x)
                    currentOnFinished?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> updateFromPx(offset.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    },
                    onDragEnd = { currentOnFinished?.invoke() },
                    onDragCancel = { currentOnFinished?.invoke() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
            val trackH = trackHeight.toPx()
            val thumbR = thumbRadius.toPx()
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val cy = size.height / 2f
            val startX = thumbR
            val activeEndX = startX + usableW * coercedFraction

            // Inactive background track
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(startX, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Active filled track
            val fillW = (activeEndX - startX).coerceAtLeast(0f)
            if (fillW > 0.5f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(startX, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }

            // Soft outer halo on thumb
            drawCircle(
                color = thumbColor.copy(alpha = 0.22f),
                radius = thumbR * 1.45f,
                center = Offset(activeEndX, cy)
            )

            // Crisp solid thumb
            drawCircle(
                color = thumbColor,
                radius = thumbR,
                center = Offset(activeEndX, cy)
            )
        }
    }
}

/**
 * Clean fluid pill switch styled to match Neo Player's Chameleon Glass palette.
 */
@Composable
fun NeoFluidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val neo = LocalNeoTheme.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = neo.activeAccent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            uncheckedBorderColor = Color.Transparent
        )
    )
}
