package com.neoplayer.app.ui.stage

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/** Offline visual harness. Deliberately silent: production supplies its focus-aware preview hook. */
@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun NeoStageFoundationPreview() {
    val backdrop = remember {
        val bitmap = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(36,38,44))
        AdaptiveElementBackdrop(bitmap)
    }
    val silent = remember { object : EditorialPreviewHook {
        override fun previewMonth(index: Int) = Unit
        override fun stop() = Unit
    } }
    MaterialTheme {
        EditorialReplayPoster("Your Year\nin Neo", "142 hrs", "2026 · All Time · This Month",
            backdrop, ReplayLinerNotes(), listOf(.1f,.3f,.2f,.6f,.8f,.5f,.4f,.7f,1f,.8f,.6f,.9f),
            silent, Modifier.fillMaxSize(), reduceEffects=true)
    }
}
