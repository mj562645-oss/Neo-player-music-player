package com.neoplayer.app.ui.components

import com.neoplayer.app.ui.stats.replayLabel
import java.util.Locale

/** No article removal. Keep digits/punctuation in # after A-Z, with stable identity tiebreakers at callers. */
internal fun displayLetter(raw: String): String = replayLabel(raw, "").firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
internal fun displayNameComparator(): Comparator<String> {
    val keys=HashMap<String,Pair<Int,String>>()
    fun key(raw: String)=keys.getOrPut(raw) {
        val label=replayLabel(raw,"").lowercase(Locale.ROOT)
        (if(label.firstOrNull()?.uppercaseChar()?.let { it in 'A'..'Z' } == true) 0 else 1) to label
    }
    return Comparator { a,b ->
        val left=key(a);val right=key(b)
        val bucket=left.first.compareTo(right.first)
        if(bucket!=0) bucket else left.second.compareTo(right.second)
    }
}
internal fun <T> displayComparator(name: (T)->String): Comparator<T> {
    val names=displayNameComparator()
    return Comparator { a,b -> names.compare(name(a),name(b)) }
}
