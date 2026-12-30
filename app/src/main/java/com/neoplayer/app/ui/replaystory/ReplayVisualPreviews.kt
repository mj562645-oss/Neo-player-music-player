package com.neoplayer.app.ui.replaystory

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig

@Preview(name="Phone",widthDp=390,heightDp=844,uiMode=Configuration.UI_MODE_NIGHT_YES)
@Preview(name="Unfolded",widthDp=720,heightDp=800,uiMode=Configuration.UI_MODE_NIGHT_YES)
@Preview(name="Tablet landscape",widthDp=1280,heightDp=800,uiMode=Configuration.UI_MODE_NIGHT_YES)
@Preview(name="Phone landscape",widthDp=844,heightDp=390,uiMode=Configuration.UI_MODE_NIGHT_YES)
@Preview(name="Large text 200%",widthDp=390,heightDp=844,fontScale=2f,uiMode=Configuration.UI_MODE_NIGHT_YES)
@Preview(name="Light",widthDp=390,heightDp=844,uiMode=Configuration.UI_MODE_NIGHT_NO)
internal annotation class ReplayDevicesPreview

@ReplayDevicesPreview
@Composable
internal fun AdaptiveArtworkStoryPreview() {
    val dark=isSystemInDarkTheme()
    val vm=remember { ReplayStoryViewModel(SampleReplayRepository()).apply { start() } }
    NeoPlayerTheme(NeoThemeConfig(darkTheme=dark,reducedMotion=true)) {
        ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
    }
}
@ReplayDevicesPreview
@Composable
internal fun ArtworkGlassControlsPreview() {
    val backdrop=ReplayBackdrop(light=!isSystemInDarkTheme())
    ReplayBackdropProvider(backdrop,false) {
        Box(Modifier.fillMaxSize()) {
            ReplayArtworkBackground(backdrop,Modifier.matchParentSize())
            Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
                Text("NEO REPLAY",color=backdrop.ink)
                Text("Preview control",Modifier.liquidGlass().padding(16.dp),color=backdrop.ink)
                Text("Solid fallback",Modifier.liquidGlass(tint=backdrop.canvas.copy(alpha=.92f)).padding(16.dp),color=backdrop.ink)
            }
        }
    }
}
