package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neoplayer.app.ui.theme.refractiveBackdrop

/** System settings own media routing: connected outputs are not claimed as active routes. */
@Composable
internal fun AudioOutputPopover(outputs: List<String>,onDismiss: () -> Unit,onSettings: () -> Unit) {
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        val shape=RoundedCornerShape(26.dp)
        val ink=MaterialTheme.colorScheme.onSurface
        val coral=Color(0xFFFA2D48)
        Column(Modifier.widthIn(max=300.dp).fillMaxWidth(.88f).heightIn(max=520.dp)
            .shadow(18.dp,shape).clip(shape).refractiveBackdrop(28f,12f)
            .background(if(!com.neoplayer.app.ui.theme.LocalNeoTheme.current.isDark) Color.White.copy(alpha=.82f) else MaterialTheme.colorScheme.surface.copy(alpha=if(android.os.Build.VERSION.SDK_INT<31) .93f else .72f))
            .border(androidx.compose.ui.unit.Dp.Hairline,Color.White.copy(alpha=.4f),shape)
            .verticalScroll(rememberScrollState()).padding(vertical=8.dp)) {
            Text("SPEAKERS & DEVICES",Modifier.padding(horizontal=16.dp,vertical=12.dp),fontSize=13.sp,
                fontWeight=FontWeight.SemiBold,letterSpacing=1.sp,color=Color(0xFF8E8E93))
            outputs.distinct().forEach { label ->
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.Button,onClick=onSettings)
                    .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(if(label=="Phone Speaker") Icons.Filled.Smartphone else Icons.Filled.Headphones,null,Modifier.size(20.dp),tint=ink)
                    Spacer(Modifier.width(12.dp))
                    Text(label,Modifier.weight(1f),fontSize=16.sp,color=ink)
                }
                HorizontalDivider(Modifier.padding(start=16.dp),thickness=.5.dp,color=ink.copy(alpha=.12f))
            }
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(role=Role.Button,onClick=onSettings)
                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("Bluetooth Settings…",Modifier.weight(1f),color=coral,fontSize=16.sp)
                Icon(Icons.Filled.ChevronRight,null,Modifier.size(18.dp),tint=coral)
            }
        }
    }
}
