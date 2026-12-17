/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * 28 preset tema warna untuk Logo Antidop Musik, Splash Screen, dan aksen UI realtime.
 */
@Immutable
enum class AppLogoTheme(
    val displayName: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val glowColor: Color = primaryColor,
    val isGradient: Boolean = false,
) {
    MONOCHROME_WHITE(
        displayName = "Monokrom Putih",
        primaryColor = Color(0xFFFFFFFF),
        secondaryColor = Color(0xFFD4D8E2),
        glowColor = Color(0xFFE2E8F0),
    ),
    ELECTRIC_CYAN(
        displayName = "Electric Cyan",
        primaryColor = Color(0xFF38BDF8),
        secondaryColor = Color(0xFF7DD3FC),
        glowColor = Color(0xFF38BDF8),
    ),
    NEON_VIOLET(
        displayName = "Neon Violet",
        primaryColor = Color(0xFFA855F7),
        secondaryColor = Color(0xFFD8B4FE),
        glowColor = Color(0xFFC084FC),
    ),
    CRIMSON_RED(
        displayName = "Crimson Red",
        primaryColor = Color(0xFFF43F5E),
        secondaryColor = Color(0xFFFB7185),
        glowColor = Color(0xFFE11D48),
    ),
    AMBER_GOLD(
        displayName = "Amber Gold",
        primaryColor = Color(0xFFF59E0B),
        secondaryColor = Color(0xFFFCD34D),
        glowColor = Color(0xFFFBBF24),
    ),
    EMERALD(
        displayName = "Emerald",
        primaryColor = Color(0xFF10B981),
        secondaryColor = Color(0xFF6EE7B7),
        glowColor = Color(0xFF34D399),
    ),
    SAKURA_PINK(
        displayName = "Sakura Pink",
        primaryColor = Color(0xFFF472B6),
        secondaryColor = Color(0xFFFBCFE8),
        glowColor = Color(0xFFEC4899),
    ),
    MIDNIGHT_BLUE(
        displayName = "Midnight Blue",
        primaryColor = Color(0xFF3B82F6),
        secondaryColor = Color(0xFF93C5FD),
        glowColor = Color(0xFF2563EB),
    ),
    SUNSET_ORANGE(
        displayName = "Sunset Orange",
        primaryColor = Color(0xFFF97316),
        secondaryColor = Color(0xFFFDBA74),
        glowColor = Color(0xFFEA580C),
        isGradient = true,
    ),
    MINT(
        displayName = "Mint Breeze",
        primaryColor = Color(0xFF2DD4BF),
        secondaryColor = Color(0xFF99F6E4),
        glowColor = Color(0xFF14B8A6),
    ),
    OBSIDIAN_SILVER(
        displayName = "Obsidian Silver",
        primaryColor = Color(0xFFCBD5E1),
        secondaryColor = Color(0xFF94A3B8),
        glowColor = Color(0xFFE2E8F0),
    ),
    AURORA_GRADIENT(
        displayName = "Aurora Gradient",
        primaryColor = Color(0xFF22D3EE),
        secondaryColor = Color(0xFFA855F7),
        glowColor = Color(0xFF38BDF8),
        isGradient = true,
    ),
    CYBER_LIME(
        displayName = "Cyber Lime",
        primaryColor = Color(0xFFA3E635),
        secondaryColor = Color(0xFFD9F99D),
        glowColor = Color(0xFF84CC16),
    ),
    ROSE_GOLD(
        displayName = "Rose Gold",
        primaryColor = Color(0xFFE8A598),
        secondaryColor = Color(0xFFF5D0C5),
        glowColor = Color(0xFFE5989B),
        isGradient = true,
    ),
    COBALT_PULSE(
        displayName = "Cobalt Pulse",
        primaryColor = Color(0xFF6366F1),
        secondaryColor = Color(0xFFA5B4FC),
        glowColor = Color(0xFF4F46E5),
    ),
    MAGENTA_FLARE(
        displayName = "Magenta Flare",
        primaryColor = Color(0xFFE879F9),
        secondaryColor = Color(0xFFF43F5E),
        glowColor = Color(0xFFD946EF),
        isGradient = true,
    ),
    TEAL_GLACIER(
        displayName = "Teal Glacier",
        primaryColor = Color(0xFF06B6D4),
        secondaryColor = Color(0xFF67E8F9),
        glowColor = Color(0xFF0891B2),
    ),
    SOLAR_YELLOW(
        displayName = "Solar Yellow",
        primaryColor = Color(0xFFEAB308),
        secondaryColor = Color(0xFFFEF08A),
        glowColor = Color(0xFFFACC15),
    ),
    LAVENDER_MIST(
        displayName = "Lavender Mist",
        primaryColor = Color(0xFFC4B5FD),
        secondaryColor = Color(0xFFE9D5FF),
        glowColor = Color(0xFFA78BFA),
    ),
    CORAL_REEF(
        displayName = "Coral Reef",
        primaryColor = Color(0xFFFB7185),
        secondaryColor = Color(0xFFFDBA74),
        glowColor = Color(0xFFF43F5E),
        isGradient = true,
    ),
    ARCTIC_ICE(
        displayName = "Arctic Ice",
        primaryColor = Color(0xFFBAE6FD),
        secondaryColor = Color(0xFFE0F2FE),
        glowColor = Color(0xFF7DD3FC),
    ),
    VELVET_PLUM(
        displayName = "Velvet Plum",
        primaryColor = Color(0xFFC026D3),
        secondaryColor = Color(0xFFF0ABFC),
        glowColor = Color(0xFFA21CAF),
    ),
    COPPER_BRONZE(
        displayName = "Copper Bronze",
        primaryColor = Color(0xFFD97706),
        secondaryColor = Color(0xFFFDE68A),
        glowColor = Color(0xFFB45309),
        isGradient = true,
    ),
    NEON_PEACH(
        displayName = "Neon Peach",
        primaryColor = Color(0xFFFF8A65),
        secondaryColor = Color(0xFFFFCCBC),
        glowColor = Color(0xFFFF7043),
    ),
    ROYAL_INDIGO(
        displayName = "Royal Indigo",
        primaryColor = Color(0xFF818CF8),
        secondaryColor = Color(0xFF38BDF8),
        glowColor = Color(0xFF6366F1),
        isGradient = true,
    ),
    JADE_FOREST(
        displayName = "Jade Forest",
        primaryColor = Color(0xFF34D399),
        secondaryColor = Color(0xFF22D3EE),
        glowColor = Color(0xFF10B981),
        isGradient = true,
    ),
    PRISM_SPECTRUM(
        displayName = "Prism Spectrum",
        primaryColor = Color(0xFF38BDF8),
        secondaryColor = Color(0xFFF472B6),
        glowColor = Color(0xFFA855F7),
        isGradient = true,
    ),
    HYPER_TURQUOISE(
        displayName = "Hyper Turquoise",
        primaryColor = Color(0xFF00E5FF),
        secondaryColor = Color(0xFF1DE9B6),
        glowColor = Color(0xFF00E5FF),
        isGradient = true,
    );

    val accentColor: Color
        get() = primaryColor

    fun logoBrush(): Brush = Brush.linearGradient(
        colors = listOf(primaryColor, secondaryColor)
    )

    companion object {
        fun fromName(name: String?): AppLogoTheme {
            if (name.isNullOrBlank()) return ELECTRIC_CYAN
            return entries.firstOrNull { it.name == name } ?: ELECTRIC_CYAN
        }
    }
}

val LocalAppLogoTheme = staticCompositionLocalOf { AppLogoTheme.MONOCHROME_WHITE }
