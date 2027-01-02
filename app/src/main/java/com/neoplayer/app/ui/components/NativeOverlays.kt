package com.neoplayer.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neoplayer.app.ui.theme.LocalNeoTheme

internal val NativeCoral=Color(0xFFFA2D48)
@Composable internal fun nativeSheetColor()=if(LocalNeoTheme.current.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
@Composable internal fun nativeGroupColor()=if(LocalNeoTheme.current.isDark) Color(0xFF2C2C2E) else Color.White

/** The callbacks remain owned by each feature; drawing an alert never dispatches an action. */
@Composable
internal fun NativeAlertDialog(onDismissRequest: () -> Unit,confirmButton: @Composable () -> Unit,
    modifier: Modifier=Modifier,dismissButton: (@Composable () -> Unit)?=null,
    title: (@Composable () -> Unit)?=null,text: (@Composable () -> Unit)?=null,
    stackedActions: Boolean=false) {
    val dark=LocalNeoTheme.current.isDark
    val ink=if(dark) Color.White else Color(0xFF1C1C1E)
    Dialog(onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        MaterialTheme(colorScheme=MaterialTheme.colorScheme.copy(primary=NativeCoral,onSurface=ink,error=NativeCoral),
            typography=MaterialTheme.typography.copy(labelLarge=TextStyle(fontSize=17.sp,fontWeight=FontWeight.SemiBold))) {
            Column(modifier.widthIn(max=300.dp).width(280.dp).heightIn(max=620.dp).statusBarsPadding().navigationBarsPadding()
                .clip(RoundedCornerShape(16.dp)).background(if(dark) Color(0xFF252528) else Color(0xFFF9F9FB))
                .border(androidx.compose.ui.unit.Dp.Hairline,Color.White.copy(alpha=.16f),RoundedCornerShape(16.dp))) {
                Column(Modifier.fillMaxWidth().weight(1f,fill=false).padding(16.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    title?.let { ProvideTextStyle(TextStyle(color=ink,fontSize=17.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)) { it() } }
                    text?.let { Box(Modifier.heightIn(max=420.dp)) { ProvideTextStyle(TextStyle(color=ink,fontSize=13.sp,textAlign=TextAlign.Center)) { it() } } }
                }
                HorizontalDivider(thickness=.5.dp,color=ink.copy(alpha=.16f))
                if(stackedActions) {
                    NativeAlertSlot(Modifier.fillMaxWidth(),confirmButton)
                    if(dismissButton!=null) { HorizontalDivider(thickness=.5.dp,color=ink.copy(alpha=.16f));NativeAlertSlot(Modifier.fillMaxWidth(),dismissButton) }
                } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    if(dismissButton!=null) {
                        NativeAlertSlot(Modifier.weight(1f),dismissButton)
                        VerticalDivider(thickness=.5.dp,color=ink.copy(alpha=.16f))
                    }
                    NativeAlertSlot(Modifier.weight(1f),confirmButton)
                }
            }
        }
    }
}
@Composable private fun NativeAlertSlot(modifier: Modifier,content: @Composable () -> Unit) {
    Layout(content=content,modifier=modifier.heightIn(min=48.dp)) { children,constraints ->
        val placeables=children.map { it.measure(constraints.copy(minWidth=constraints.maxWidth,minHeight=0)) }
        val height=placeables.sumOf { it.height }.coerceAtLeast(constraints.minHeight)
        layout(constraints.maxWidth,height) { var y=0;placeables.forEach { it.placeRelative(0,y);y+=it.height } }
    }
}

@Composable internal fun NativeFormSection(label: String,content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(label,Modifier.padding(start=16.dp),fontSize=12.sp,color=Color(0xFF8E8E93))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(nativeGroupColor()),content=content)
    }
}
@Composable internal fun NativeInlineField(label: String,value: String,onValueChange: (String)->Unit,divider: Boolean=true) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.width(90.dp),fontSize=15.sp,color=Color(0xFF8E8E93))
        BasicTextField(value,onValueChange,Modifier.weight(1f),singleLine=true,
            textStyle=TextStyle(color=MaterialTheme.colorScheme.onSurface,fontSize=16.sp,textAlign=TextAlign.End),
            cursorBrush=SolidColor(NativeCoral))
    }
    if(divider) HorizontalDivider(Modifier.padding(start=16.dp),thickness=.5.dp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
}

@Composable internal fun NativeSheetChrome(onDismiss: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp),contentAlignment=Alignment.Center) {
        Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF8E8E93).copy(alpha=.5f)))
        IconButton(onDismiss,Modifier.align(Alignment.CenterEnd).padding(end=8.dp).size(48.dp)) {
            Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFF787880).copy(alpha=.16f)),contentAlignment=Alignment.Center) {
                Icon(NeoActionIcons.Close,"Close sheet",Modifier.size(18.dp))
            }
        }
    }
}

/** Anchored single-column menus. No service setup, action rewriting or outlined tile grids. */
@Composable internal fun NativeMenu(expanded: Boolean,onDismissRequest: () -> Unit,modifier: Modifier=Modifier,
    shape: androidx.compose.ui.graphics.Shape=RoundedCornerShape(14.dp),
    containerColor: Color=if(LocalNeoTheme.current.isDark) Color(0xFF1C1C1E) else Color.White,
    content: @Composable ColumnScope.() -> Unit) {
    if(!expanded) return
    androidx.compose.ui.window.Popup(alignment=Alignment.TopEnd,onDismissRequest=onDismissRequest,
        properties=androidx.compose.ui.window.PopupProperties(focusable=true)) {
        Column(modifier.widthIn(min=220.dp,max=300.dp).heightIn(max=520.dp).clip(shape).background(containerColor)
            .verticalScroll(rememberScrollState()).padding(vertical=6.dp),content=content)
    }
}

@Composable internal fun NativeAlertAction(onClick: () -> Unit,modifier: Modifier=Modifier,enabled: Boolean=true,content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min=48.dp).then(Modifier.clickable(enabled=enabled,role=androidx.compose.ui.semantics.Role.Button,onClick=onClick))
        .padding(horizontal=12.dp,vertical=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
        ProvideTextStyle(TextStyle(color=NativeCoral,fontSize=17.sp,fontWeight=FontWeight.SemiBold)) { content() }
    }
    HorizontalDivider(thickness=.5.dp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.12f))
}

@Composable internal fun NativeTextField(value: String,onValueChange: (String)->Unit,modifier: Modifier=Modifier,
    label: (@Composable () -> Unit)?=null,singleLine: Boolean=false,minLines: Int=1,maxLines: Int=Int.MAX_VALUE) {
    TextField(value,onValueChange,modifier=modifier,label=label,singleLine=singleLine,minLines=minLines,maxLines=maxLines,
        shape=RoundedCornerShape(10.dp),colors=TextFieldDefaults.colors(
            focusedContainerColor=nativeGroupColor(),unfocusedContainerColor=nativeGroupColor(),
            focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
}
