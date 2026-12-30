package com.neoplayer.app.ui.components

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.neoplayer.app.ui.theme.*

data class GlassMenuAction(val label: String,val icon: ImageVector,val destructive: Boolean=false,val run: () -> Unit)

/** Popup belongs inside the overflow anchor Box. Its content is never in the recorded scene. */
@Composable
internal fun LiquidGlassPopover(expanded: Boolean,onDismiss: () -> Unit,quick: List<GlassMenuAction>,rows: List<GlassMenuAction>, accessory: (@Composable () -> Unit)? = null) {
    if(!expanded) return
    Popup(alignment=Alignment.TopEnd,onDismissRequest=onDismiss,properties=PopupProperties(focusable=true)) {
        val lightShell=LocalPlaybackShellLight.current || !LocalNeoTheme.current.isDark
        MaterialTheme(colorScheme=if(lightShell) neoLightColorScheme() else MaterialTheme.colorScheme) {
        val ink=MaterialTheme.colorScheme.onSurface
        val shape=RoundedCornerShape(24.dp)
        Column(Modifier.widthIn(min=240.dp,max=300.dp).width(280.dp).heightIn(max=560.dp)
            .shadow(20.dp,shape).clip(shape).refractiveBackdrop(24f,12f)
            .background(if(lightShell) Color.White.copy(alpha=.82f) else MaterialTheme.colorScheme.surface.copy(alpha=if(android.os.Build.VERSION.SDK_INT<31) .93f else .68f))
            .border(androidx.compose.ui.unit.Dp.Hairline,Color.White.copy(alpha=if(lightShell) .90f else .35f),shape)
            .verticalScroll(rememberScrollState()).padding(vertical=8.dp)) {
            accessory?.invoke()
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                quick.take(3).forEach { action ->
                    val interactions=remember { MutableInteractionSource() }
                    val pressed by interactions.collectIsPressedAsState()
                    val hovered by interactions.collectIsHoveredAsState()
                    Column(Modifier.weight(1f).heightIn(min=76.dp).hoverable(interactions).clickable(interactionSource=interactions,indication=null,role=Role.Button) { onDismiss();action.run() },
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Column(Modifier.size(58.dp).then(if(pressed || hovered) Modifier.shadow(8.dp,CircleShape).clip(CircleShape)
                            .refractiveBackdrop(29f,18f).background(Color.White.copy(alpha=.18f))
                            .border(androidx.compose.ui.unit.Dp.Hairline,Color.White.copy(alpha=.65f),CircleShape) else Modifier),
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            Icon(action.icon,null,Modifier.size(23.dp),tint=ink)
                            Text(action.label,fontSize=11.sp,color=ink)
                        }
                    }
                }
            }
            HorizontalDivider(thickness=.5.dp,color=ink.copy(alpha=.14f))
            rows.sortedBy { it.destructive }.forEachIndexed { index,action ->
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.Button) { onDismiss();action.run() }
                    .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    val tint=if(action.destructive) Color(0xFFFA2D48) else ink
                    Text(action.label,Modifier.weight(1f),fontSize=16.sp,color=tint)
                    Spacer(Modifier.width(12.dp))
                    Icon(action.icon,null,Modifier.size(20.dp),tint=tint)
                }
                if(index<rows.lastIndex) HorizontalDivider(Modifier.padding(start=16.dp),thickness=.5.dp,color=ink.copy(alpha=.12f))
            }
        }
    }
    }
}
