package com.neoplayer.app.data.local

import org.junit.Assert.*
import org.junit.Test

class LocalProfileTest {
    @Test fun `handles are editable normalized device only labels`() {
        assertEquals("renee", LocalProfileRepository.suggestedHandle("Renée"))
        assertEquals("neo.fan_2", LocalProfileRepository.suggestedHandle("@Neo.Fan_2"))
        assertEquals("neolistener", LocalProfileRepository.suggestedHandle("Neo Listener"))
    }
    @Test fun `blank and non latin handles get a safe local default`() {
        assertEquals("neo.listener", LocalProfileRepository.suggestedHandle(""))
        assertEquals("neo.listener", LocalProfileRepository.suggestedHandle("!!!"))
        assertTrue(LocalProfileRepository.suggestedHandle("a".repeat(80)).length <= 30)
    }
}
