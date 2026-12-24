package com.neoplayer.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Original rounded-stroke Android vectors, not bundled Apple SF Symbols. */
internal object DrawerGlyphs {
    private fun glyph(name: String, draw: PathBuilder.() -> Unit) = ImageVector.Builder(
        name, 24.dp, 24.dp, 24f, 24f
    ).apply {
        path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw)
    }.build()

    val Faders = glyph("DrawerFaders") {
        moveTo(5f, 3f); lineTo(5f, 8f); moveTo(5f, 12f); lineTo(5f, 21f)
        moveTo(12f, 3f); lineTo(12f, 14f); moveTo(12f, 18f); lineTo(12f, 21f)
        moveTo(19f, 3f); lineTo(19f, 6f); moveTo(19f, 10f); lineTo(19f, 21f)
        moveTo(3f, 8f); lineTo(7f, 8f); lineTo(7f, 12f); lineTo(3f, 12f); close()
        moveTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 18f); lineTo(10f, 18f); close()
        moveTo(17f, 6f); lineTo(21f, 6f); lineTo(21f, 10f); lineTo(17f, 10f); close()
    }
    val FolderPlus = glyph("DrawerFolderImport") {
        moveTo(3f, 6f); quadTo(3f, 4f, 5f, 4f); lineTo(9f, 4f); lineTo(11f, 7f)
        lineTo(19f, 7f); quadTo(21f, 7f, 21f, 9f); lineTo(21f, 18f)
        quadTo(21f, 20f, 19f, 20f); lineTo(5f, 20f); quadTo(3f, 20f, 3f, 18f); close()
        moveTo(12f, 10f); lineTo(12f, 17f); moveTo(8.5f, 13.5f); lineTo(15.5f, 13.5f)
    }
    val ScanWave = glyph("DrawerScanWave") {
        moveTo(2f, 10f); lineTo(2f, 14f); moveTo(6f, 6f); lineTo(6f, 18f)
        moveTo(10f, 3f); lineTo(10f, 11f); moveTo(14f, 5f); lineTo(14f, 9f)
        moveTo(21f, 15f); curveTo(21f, 9.7f, 13f, 9.7f, 13f, 15f)
        curveTo(13f, 20.3f, 21f, 20.3f, 21f, 15f)
        moveTo(20f, 18f); lineTo(23f, 21f)
    }
}
