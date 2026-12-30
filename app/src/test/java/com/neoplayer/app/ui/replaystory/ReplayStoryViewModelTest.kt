package com.neoplayer.app.ui.replaystory

import org.junit.Assert.*
import org.junit.Test

class ReplayStoryViewModelTest {
    @Test fun `sample includes exactly ten slides`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository())
        assertEquals(10,vm.uiState.value.slides.size)
        assertEquals(ReplaySlide.INTRO,vm.uiState.value.slide)
        vm.start();assertEquals(ReplaySlide.TOTAL,vm.uiState.value.slide)
    }
    @Test fun `empty data always begins and ends without fabricated highlights`() {
        val vm=ReplayStoryViewModel(LocalReplayRepository(ReplayData(2026,0,0,0)))
        assertEquals(listOf(ReplaySlide.INTRO,ReplaySlide.FINALE),vm.uiState.value.slides)
        vm.start();vm.next();assertEquals(ReplaySlide.FINALE,vm.uiState.value.slide)
        vm.previous();vm.previous();assertEquals(ReplaySlide.INTRO,vm.uiState.value.slide)
    }
    @Test fun `timer pauses for preview and hold and advances at seven seconds`() {
        val vm=ReplayStoryViewModel(SampleReplayRepository());vm.start()
        repeat(100) { vm.tick(100,true) };assertEquals(0f,vm.uiState.value.progress)
        vm.previewing(true);repeat(100) {vm.tick(100,false)};assertEquals(0f,vm.uiState.value.progress)
        vm.previewing(false);repeat(71) {vm.tick(100,false)}
        assertEquals(ReplaySlide.ARTIST,vm.uiState.value.slide)
    }
    @Test fun `sparse songs hide extra list and percentile is never inferred`() {
        val d=SampleReplayRepository().read().copy(topSongs=listOf(ReplaySong("Only song","Artist",null,2)))
        assertFalse(ReplayStoryViewModel.slides(d).contains(ReplaySlide.SONGS))
        assertNull(d.topArtist?.percentile)
    }
}
