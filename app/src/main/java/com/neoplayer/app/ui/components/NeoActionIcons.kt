package com.neoplayer.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Original Neo geometry. Names describe actions; no proprietary symbol/font assets. */
internal object NeoActionIcons {
    private fun glyph(name: String, filled: Boolean = false, draw: PathBuilder.() -> Unit) =
        ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
            path(fill=if(filled) SolidColor(Color.White) else null,stroke=SolidColor(Color.White),
                strokeLineWidth=1.9f,strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round,pathBuilder=draw)
        }.build()
    val Check by lazy { glyph("NeoCheck") { moveTo(6f,12f);lineTo(10f,16f);lineTo(18f,8f) } }
    val Close by lazy { glyph("NeoClose") { moveTo(7f,7f);lineTo(17f,17f);moveTo(17f,7f);lineTo(7f,17f) } }
    val Play by lazy { glyph("NeoPlay",true) { moveTo(7f,4f);lineTo(20f,12f);lineTo(7f,20f);close() } }
    // Original rounded solid geometry matching the supplied transport silhouette.
    val Backward by lazy { glyph("NeoBackward",true) {
        moveTo(11f,5f);lineTo(2f,11.4f);quadTo(1.2f,12f,2f,12.6f);lineTo(11f,19f);close()
        moveTo(22f,5f);lineTo(13f,11.4f);quadTo(12.2f,12f,13f,12.6f);lineTo(22f,19f);close()
    } }
    val Forward by lazy { glyph("NeoForward",true) {
        moveTo(2f,5f);lineTo(11f,11.4f);quadTo(11.8f,12f,11f,12.6f);lineTo(2f,19f);close()
        moveTo(13f,5f);lineTo(22f,11.4f);quadTo(22.8f,12f,22f,12.6f);lineTo(13f,19f);close()
    } }
    val Pause by lazy { glyph("NeoPause",true) {
        moveTo(5f,3f);lineTo(8f,3f);quadTo(9f,3f,9f,4f);lineTo(9f,20f);quadTo(9f,21f,8f,21f)
        lineTo(5f,21f);quadTo(4f,21f,4f,20f);lineTo(4f,4f);quadTo(4f,3f,5f,3f);close()
        moveTo(16f,3f);lineTo(19f,3f);quadTo(20f,3f,20f,4f);lineTo(20f,20f);quadTo(20f,21f,19f,21f)
        lineTo(16f,21f);quadTo(15f,21f,15f,20f);lineTo(15f,4f);quadTo(15f,3f,16f,3f);close()
    } }
    val PlayNext by lazy { glyph("NeoPlayNext") {
        moveTo(4f,5f);lineTo(20f,5f);moveTo(4f,10f);lineTo(13f,10f);moveTo(4f,15f);lineTo(11f,15f)
        moveTo(15f,12f);lineTo(21f,16f);lineTo(15f,20f);close()
    } }
    val Queue by lazy { glyph("NeoQueue") {
        moveTo(4f,5f);lineTo(20f,5f);moveTo(4f,11f);lineTo(20f,11f);moveTo(4f,17f);lineTo(12f,17f)
        moveTo(18f,15f);lineTo(18f,21f);moveTo(15f,18f);lineTo(21f,18f)
    } }
    val Playlist by lazy { glyph("NeoPlaylist") {
        moveTo(4f,4f);lineTo(15f,4f);moveTo(4f,9f);lineTo(13f,9f);moveTo(4f,14f);lineTo(10f,14f)
        moveTo(17f,10f);lineTo(17f,20f);moveTo(12f,15f);lineTo(22f,15f)
    } }
    private fun star(filled: Boolean)=glyph("NeoStar$filled",filled) {
        moveTo(12f,3f);lineTo(14.7f,8.5f);lineTo(21f,9.4f);lineTo(16.5f,13.8f);lineTo(17.6f,20f)
        lineTo(12f,17.1f);lineTo(6.4f,20f);lineTo(7.5f,13.8f);lineTo(3f,9.4f);lineTo(9.3f,8.5f);close()
    }
    val Star by lazy { star(false) }; val StarFilled by lazy { star(true) }
    val Trash by lazy { glyph("NeoTrash") {
        moveTo(4f,6f);lineTo(20f,6f);moveTo(9f,6f);lineTo(9f,3f);lineTo(15f,3f);lineTo(15f,6f)
        moveTo(6f,6f);lineTo(7f,21f);lineTo(17f,21f);lineTo(18f,6f)
        moveTo(10f,10f);lineTo(10f,17f);moveTo(14f,10f);lineTo(14f,17f)
    } }
    private fun PathBuilder.ring() { moveTo(21f,12f);arcTo(9f,9f,0f,true,true,3f,12f);arcTo(9f,9f,0f,true,true,21f,12f);close() }
    val Ellipsis by lazy { glyph("NeoEllipsis") { moveTo(5f,12f);lineTo(5.1f,12f);moveTo(12f,12f);lineTo(12.1f,12f);moveTo(19f,12f);lineTo(19.1f,12f) } }
    val More by lazy { glyph("NeoMore") {
        ring();moveTo(7f,12f);lineTo(7.1f,12f);moveTo(12f,12f);lineTo(12.1f,12f);moveTo(17f,12f);lineTo(17.1f,12f)
    } }
    val Minus by lazy { glyph("NeoMinusCircle") { ring();moveTo(8f,12f);lineTo(16f,12f) } }
    val Share by lazy { glyph("NeoShare") {
        moveTo(8f,7f);lineTo(12f,3f);lineTo(16f,7f);moveTo(12f,3f);lineTo(12f,15f)
        moveTo(6f,10f);lineTo(4f,10f);lineTo(4f,21f);lineTo(20f,21f);lineTo(20f,10f);lineTo(18f,10f)
    } }
    val Moon by lazy { glyph("NeoMoon") {
        moveTo(20f,15f);curveTo(10f,19f,5f,10f,10f,3f);curveTo(-2f,6f,3f,25f,16f,21f);lineTo(20f,15f)
    } }
    val Edit by lazy { glyph("NeoEdit") { moveTo(4f,20f);lineTo(5f,14f);lineTo(16f,3f);lineTo(21f,8f);lineTo(10f,19f);close();moveTo(14f,5f);lineTo(19f,10f) } }
    val Sparkles by lazy { glyph("NeoSparkles") {
        moveTo(12f,3f);lineTo(14.5f,9.5f);lineTo(21f,12f);lineTo(14.5f,14.5f);lineTo(12f,21f);lineTo(9.5f,14.5f);lineTo(3f,12f);lineTo(9.5f,9.5f);close()
        moveTo(4f,2f);lineTo(4f,6f);moveTo(2f,4f);lineTo(6f,4f)
    } }
    val Person by lazy { glyph("NeoPerson") { ring();moveTo(15f,8f);arcTo(3f,3f,0f,true,true,9f,8f);arcTo(3f,3f,0f,true,true,15f,8f);moveTo(6f,18f);curveTo(6f,12f,18f,12f,18f,18f) } }
    val Album by lazy { glyph("NeoAlbum") { moveTo(7f,3f);lineTo(21f,3f);lineTo(21f,17f);moveTo(3f,7f);lineTo(17f,7f);lineTo(17f,21f);lineTo(3f,21f);close() } }
    val AudioOutput by lazy { glyph("NeoAudioOutput") {
        moveTo(7f,21f);lineTo(12f,14f);lineTo(17f,21f);close()
        moveTo(5f,17f);curveTo(-3f,6f,9f,-2f,17f,3f);curveTo(24f,7f,24f,12f,19f,17f)
        moveTo(8f,14f);curveTo(3f,7f,12f,2f,17f,7f);curveTo(19f,9f,19f,12f,16f,14f)
    } }
    val Lyrics by lazy { glyph("NeoLyrics") {
        moveTo(5f,3f);lineTo(19f,3f);quadTo(21f,3f,21f,5f);lineTo(21f,15f);quadTo(21f,17f,19f,17f);lineTo(10f,17f);lineTo(5f,21f);lineTo(5f,17f);quadTo(3f,17f,3f,15f);lineTo(3f,5f);quadTo(3f,3f,5f,3f)
        moveTo(8f,8f);lineTo(8f,12f);lineTo(10f,10f);moveTo(14f,8f);lineTo(14f,12f);lineTo(16f,10f)
    } }
}
