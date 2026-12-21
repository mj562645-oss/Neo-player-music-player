package com.neoplayer.app.ui.viewmodel

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveringFlowTest {
    @Test fun `failed refresh preserves good output and later source update recovers`() = runTest {
        val output=mutableListOf<Int>();var failures=0
        flowOf(1,2,3).mapRecovering(onFailure={ failures++ }) { if(it==2) error("temporary");it*10 }.collect { output+=it }
        assertEquals(listOf(10,30),output);assertEquals(1,failures)
    }
    @Test fun `producer cancellation is never converted into empty success or warning`() = runTest {
        var failures=0
        try {
            flowOf(1).mapRecovering(onFailure={ failures++ }) { throw CancellationException("cancel") }.collect()
            fail("cancellation swallowed")
        } catch(_: CancellationException) { }
        assertEquals(0,failures)
    }
    @Test fun `downstream collector failure propagates without misreporting generation failure`() = runTest {
        var failures=0
        try {
            flowOf(1).mapRecovering(onFailure={ failures++ }) { it }.collect { error("collector") }
            fail("collector failure swallowed")
        } catch(error: IllegalStateException) { assertEquals("collector",error.message) }
        assertEquals(0,failures)
    }
    @Test fun `legitimate empty results are emitted unlike a failed refresh`() = runTest {
        val outputs=flowOf(1,2).mapRecovering(onFailure={ fail("unexpected error") }) { if(it==1) listOf(7) else emptyList() }.toList()
        assertEquals(listOf(listOf(7),emptyList<Int>()),outputs)
    }
}
