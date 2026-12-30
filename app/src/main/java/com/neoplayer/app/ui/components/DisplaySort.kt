package com.neoplayer.app.ui.components

import com.neoplayer.app.ui.stats.replayLabel
import java.util.Locale

/** No article removal. Keep digits/punctuation in # after A-Z, with stable identity tiebreakers at callers. */
internal fun displayLetter(raw: String): String = replayLabel(raw, "").firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
internal fun displayNameComparator(): Comparator<String> = compareBy<String> { if(displayLetter(it)=="#") 1 else 0 }
    .thenBy { replayLabel(it,"").lowercase(Locale.ROOT) }
internal fun <T> displayComparator(name: (T)->String): Comparator<T> = Comparator { a,b -> displayNameComparator().compare(name(a),name(b)) }
