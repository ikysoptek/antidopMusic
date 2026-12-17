package com.antidop.music.ui.theme

import androidx.compose.ui.graphics.Color
import com.antidop.music.ui.component.resolveReadableLogoColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastUtilsTest {

    @Test
    fun contrastRatio_pureWhiteAndBlack_isTwentyOne() {
        val ratio = contrastRatio(Color.White, Color.Black)
        assertEquals(21.0f, ratio, 0.1f)

        val sameColorRatio = contrastRatio(Color(0xFF3B82F6), Color(0xFF3B82F6))
        assertEquals(1.0f, sameColorRatio, 0.01f)
    }

    @Test
    fun onColorFor_extremeColors_meetsWcagNormalTextContrast() {
        // 1. Pure white (#FFFFFF) -> must select dark text with contrast >= 4.5:1
        val onWhite = onColorFor(Color.White)
        assertTrue(
            "Contrast on white was ${contrastRatio(onWhite, Color.White)}",
            contrastRatio(onWhite, Color.White) >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )

        // 2. Pure black (#000000) -> must select light text with contrast >= 4.5:1
        val onBlack = onColorFor(Color.Black)
        assertTrue(
            "Contrast on black was ${contrastRatio(onBlack, Color.Black)}",
            contrastRatio(onBlack, Color.Black) >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )

        // 3. Bright yellow (#FFFF00) -> must select dark text with contrast >= 4.5:1
        val brightYellow = Color(0xFFFFFF00)
        val onYellow = onColorFor(brightYellow)
        assertTrue(
            "Contrast on bright yellow was ${contrastRatio(onYellow, brightYellow)}",
            contrastRatio(onYellow, brightYellow) >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )

        // 4. Neon cyan/blue (#00E5FF) -> must select dark text with contrast >= 4.5:1
        val neonBlue = Color(0xFF00E5FF)
        val onNeonBlue = onColorFor(neonBlue)
        assertTrue(
            "Contrast on neon blue was ${contrastRatio(onNeonBlue, neonBlue)}",
            contrastRatio(onNeonBlue, neonBlue) >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )

        // 5. Mid-gray (#808080) -> must select highest-contrast pole (>= 4.5:1)
        val midGray = Color(0xFF808080)
        val onMidGray = onColorFor(midGray)
        assertTrue(
            "Contrast on mid-gray was ${contrastRatio(onMidGray, midGray)}",
            contrastRatio(onMidGray, midGray) >= WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )
    }

    @Test
    fun ensureContrast_adjustsLowContrastPairsToMeetThreshold() {
        // Light yellow text on white background starts with very poor contrast (~1.07:1)
        val brightYellow = Color(0xFFFFFF00)
        val adjustedOnWhite = ensureContrast(
            foreground = brightYellow,
            background = Color.White,
            minContrast = WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )
        assertTrue(
            "Adjusted yellow on white contrast should be >= 4.5",
            contrastRatio(adjustedOnWhite, Color.White) >= WCAG_MIN_CONTRAST_NORMAL_TEXT - 0.05f,
        )

        // Deep navy text on black background starts with poor contrast
        val deepNavy = Color(0xFF0B132B)
        val adjustedOnBlack = ensureContrast(
            foreground = deepNavy,
            background = Color.Black,
            minContrast = WCAG_MIN_CONTRAST_NORMAL_TEXT,
        )
        assertTrue(
            "Adjusted navy on black contrast should be >= 4.5",
            contrastRatio(adjustedOnBlack, Color.Black) >= WCAG_MIN_CONTRAST_NORMAL_TEXT - 0.05f,
        )

        // Logo color contrast (>= 3.0:1) on matching dark/light/gray surfaces
        val logoColor = Color(0xFF3B82F6)
        for (bg in listOf(Color.White, Color.Black, Color(0xFFFFFF00), Color(0xFF3B82F6), Color(0xFF808080))) {
            val readableLogo = resolveReadableLogoColor(desiredLogoColor = logoColor, backgroundColor = bg)
            val ratio = contrastRatio(readableLogo, bg)
            assertTrue(
                "Logo contrast on $bg was $ratio (expected >= 3.0)",
                ratio >= WCAG_MIN_CONTRAST_LARGE_TEXT_OR_ICON - 0.05f,
            )
        }
    }

    @Test
    fun clampExtremeSeedColor_preservesHueAndClampsExtremes() {
        val pureBlackSeed = clampExtremeSeedColor(Color.Black)
        val blackHsv = colorToHsv(pureBlackSeed)
        assertTrue("Pure black seed value should be raised >= 0.22", blackHsv[2] >= 0.21f)

        val pureWhiteSeed = clampExtremeSeedColor(Color.White)
        val whiteHsv = colorToHsv(pureWhiteSeed)
        assertTrue("Pure white seed value should be clamped <= 0.94", whiteHsv[2] <= 0.95f)
    }

    @Test
    fun hexParsingAndFormatting_roundTripsCorrectly() {
        val parsed = parseHexColor("#10B981")
        assertNotNull(parsed)
        assertEquals("#10B981", colorToHexString(parsed!!))

        val withoutHash = parseHexColor("EC4899")
        assertNotNull(withoutHash)
        assertEquals("#EC4899", colorToHexString(withoutHash!!))

        assertNull(parseHexColor("#GGGGGG"))
        assertNull(parseHexColor("#12345"))
    }
}
