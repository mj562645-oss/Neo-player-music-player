package com.neoplayer.app.ui.replaystory

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class ReplaySlide { INTRO, TOTAL, ARTIST, SONGS, ALBUMS, GENRES, MONTHS, MILESTONES, PERSONALITY, FINALE }
internal data class ReplayUiState(val data: ReplayData, val slides: List<ReplaySlide>,val index: Int=0,
    val progress: Float=0f,val started: Boolean=false,val previewing: Boolean=false) {
    val slide: ReplaySlide get()=slides[index]
    val empty: Boolean get()=data.totalMinutes<=0 && data.totalSongs<=0
}
internal class ReplayStoryViewModel(repository: ReplayRepository) : ViewModel() {
    private val value=repository.read()
    private val mutable=MutableStateFlow(ReplayUiState(value,slides(value)))
    val uiState=mutable.asStateFlow()
    fun start() { mutable.value=mutable.value.copy(started=true); next() }
    fun next() { move(1) }
    fun previous() { move(-1) }
    fun goTo(index: Int) { if (index != mutable.value.index) move(index - mutable.value.index) }
    private fun move(delta: Int) {
        val s=mutable.value
        mutable.value=s.copy(index=(s.index+delta).coerceIn(0,s.slides.lastIndex),progress=0f,previewing=false)
    }
    fun previewing(value: Boolean) { mutable.value=mutable.value.copy(previewing=value) }
    fun tick(elapsedMs: Long, paused: Boolean) {
        val s=mutable.value
        if(paused || !s.started || s.previewing || s.slide==ReplaySlide.INTRO || s.slide==ReplaySlide.FINALE) return
        val progress=s.progress+elapsedMs.coerceIn(0,100)/7000f
        if(progress>=1) next() else mutable.value=s.copy(progress=progress)
    }
    companion object {
        fun slides(d: ReplayData): List<ReplaySlide> = buildList {
            add(ReplaySlide.INTRO)
            if(d.totalMinutes>0 || d.totalSongs>0) {
                add(ReplaySlide.TOTAL)
                if(d.topArtist!=null) add(ReplaySlide.ARTIST)
                if(d.topSongs.size>=3) add(ReplaySlide.SONGS)
                if(d.topAlbums.isNotEmpty()) add(ReplaySlide.ALBUMS)
                if(d.topGenres.isNotEmpty()) add(ReplaySlide.GENRES)
                if(d.monthly.any { it.minutes>0 }) add(ReplaySlide.MONTHS)
                if(d.milestones.isNotEmpty()) add(ReplaySlide.MILESTONES)
                if(d.personality!=null) add(ReplaySlide.PERSONALITY)
            }
            add(ReplaySlide.FINALE)
        }
    }
}
