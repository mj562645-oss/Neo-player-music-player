package com.neoplayer.app.ui.theme

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*

/** One Home artwork seed for every browse destination, including separate modal windows. */
internal val LocalBrowseArtwork = staticCompositionLocalOf<String?> { null }

@Composable
internal fun BrowseBackground(modifier: Modifier = Modifier) {
    // Collection art must never change the browse canvas or its foreground polarity.
    CompositionLocalProvider(LocalArtworkColors provides null) {
        AmbientChromaticCanvas(
            modifier = modifier,
            artworkUri = LocalBrowseArtwork.current,
            baseColorOverride = MaterialTheme.colorScheme.background
        )
    }
}

/** Fade the image itself away, rather than painting an opaque canvas over the Home backdrop. */
internal fun browseHeroFadeStops(): Array<Pair<Float, Color>> = arrayOf(
    0f to Color.White, 0.55f to Color.White, 1f to Color.Transparent
)

internal fun Modifier.browseHeroFade(): Modifier = drawWithContent {
    // Isolate DstIn explicitly: it must mask only the image, never erase the shared canvas.
    // saveLayer also works on software Canvas (e.g. native-canvas screenshot capture).
    val canvas = drawContext.canvas
    canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), Paint())
    try {
        drawContent()
        drawRect(
            Brush.verticalGradient(*browseHeroFadeStops()),
            blendMode = BlendMode.DstIn
        )
    } finally {
        canvas.restore()
    }
}

/** A modal has its own window: redraw the same Home canvas, not a flat surface or local palette. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = contentColor,
        dragHandle = null,
        contentWindowInsets = contentWindowInsets
    ) {
        Box {
            BrowseBackground(Modifier.matchParentSize())
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                dragHandle?.invoke()
                content()
            }
        }
    }
}

/** Fixed physical feather rather than a percentage of the artwork height. */
internal fun Modifier.editorialDissolve(feather: androidx.compose.ui.unit.Dp): Modifier = drawWithContent {
    val canvas=drawContext.canvas
    canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero,size),Paint())
    try {
        drawContent()
        drawRect(Brush.verticalGradient(listOf(Color.White,Color.Transparent),
            startY=(size.height-feather.toPx()).coerceAtLeast(0f),endY=size.height),blendMode=BlendMode.DstIn)
    } finally { canvas.restore() }
}
