package com.neoplayer.app.ui.components

import org.junit.Assert.*
import org.junit.Test

class CinematicLyricDepthTest {
    @Test fun `active line is fully opaque sharp and never inherits distant blur`() {
        assertEquals(1f, cinematicLyricAlpha(0, false), 0f)
        assertEquals(0f, cinematicLyricBlur(0, false), 0f)
    }

    @Test fun `context dissolves progressively with previous lines no brighter than upcoming`() {
        for (distance in 1..5) {
            assertTrue(cinematicLyricAlpha(distance, true) <= cinematicLyricAlpha(distance, false))
            assertTrue(cinematicLyricAlpha(distance, false) <= cinematicLyricAlpha(distance - 1, false))
            assertTrue(cinematicLyricBlur(distance, false) >= cinematicLyricBlur(distance - 1, false))
            assertTrue(cinematicLyricBlur(distance, false) <= 4f)
        }
    }

    @Test fun `reduced motion removes all context blur`() {
        for (distance in 0..10) assertEquals(0f, cinematicLyricBlur(distance, true), 0f)
    }
}
