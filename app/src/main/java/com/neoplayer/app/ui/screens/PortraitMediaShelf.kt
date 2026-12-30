package com.neoplayer.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val LocalEditorialCardWidth = staticCompositionLocalOf<Dp?> { null }

/** A bounded Home section, never the full library. Portrait uses symmetric columns; wide keeps
 * the existing lazy horizontal shelf. Shared item lambdas preserve the original song actions.
 */
internal class MediaShelfScope {
    val cards = mutableListOf<Pair<Any, @Composable () -> Unit>>()
    fun item(key: Any? = null, content: @Composable () -> Unit) { cards += (key ?: cards.size) to content }
    fun <T> items(list: List<T>, key: (T) -> Any, content: @Composable (T) -> Unit) {
        list.forEach { value -> item(key(value)) { content(value) } }
    }
}

@Composable
internal fun PortraitMediaShelf(portrait: Boolean, tag: String, content: MediaShelfScope.() -> Unit) {
    val shelf = MediaShelfScope().apply(content)
    if (!portrait) {
        LazyRow(Modifier.fillMaxWidth().testTag(tag), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            shelf.cards.forEach { (id, card) -> item(key = id) { card() } }
        }
    } else BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(tag)) {
        val columns = if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.5f) 1 else 2
        val width = (maxWidth - 14.dp * (columns - 1)) / columns
        CompositionLocalProvider(LocalEditorialCardWidth provides width) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                shelf.cards.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { (id, card) -> key(id) { Box(Modifier.width(width)) { card() } } }
                    }
                }
            }
        }
    }
}
