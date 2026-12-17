/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.poster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterBackgroundDefaultsTest {
    @Test
    fun defaultSolidPreset_isPureBlack() {
        assertTrue(SOLID_BG_PRESETS.isNotEmpty())
        assertEquals(0xFF000000.toInt(), SOLID_BG_PRESETS.first())
    }

    @Test
    fun mode2DefaultChoice_startsAtOriginalPhoto() {
        assertEquals(Mode2BackgroundChoice.ORIGINAL_PHOTO, Mode2BackgroundChoice.entries.first())
    }

    @Test
    fun originalAspectFallback_matchesNineBySixteenWithoutPhoto() {
        val defaultHeight = Math.round(1080f / PosterAspect.ORIGINAL.ratio)
        assertEquals(1920, defaultHeight)
    }
}
