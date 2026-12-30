package com.neoplayer.app.ui.replaystory

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object ReplayTokens {
    val base=Color(0xFF0B0B0F)
    val accents=listOf(listOf(Color(0xFFFA2D48),Color(0xFFFF2D95)),listOf(Color(0xFF6C5CE7),Color(0xFF00D2FF)),
        listOf(Color(0xFFFFD166),Color(0xFFFF8A00)),listOf(Color(0xFF00E5A0),Color(0xFF0088FF)))
    val display=56.sp; val title=28.sp; val body=16.sp; val label=12.sp
    val corner=24.dp; val spacing=16.dp; val touch=48.dp
    const val transitionMs=350
    const val slideMs=7000L
    const val previewMs=15000L
}
