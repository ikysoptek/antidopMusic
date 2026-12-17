package com.antidop.music.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color

/** 33 Theme Logo (tanpa sayap). [accent] = nama AppLogoTheme yang ikut dipasang sebagai aksen app. */
enum class LauncherIconStyle(
    val displayName: String,
    val group: String,
    val bgStart: Color,
    val bgEnd: Color,
    val fgPrimary: Color,
    val fgSecondary: Color,
    val isOutline: Boolean,
    val accent: String,
) {
    MONOCHROME("Onyx", "Obsidian & Metal", Color(0xFF08080A), Color(0xFF08080A), Color(0xFFFFFFFF), Color(0xFFA8B0BF), false, "MONOCHROME_WHITE"),
    CHROME_METALLIC("Chrome", "Obsidian & Metal", Color(0xFF232A36), Color(0xFF0F131A), Color(0xFFF4F7FB), Color(0xFF8A96A8), false, "OBSIDIAN_SILVER"),
    EXECUTIVE_SILVER("Platinum", "Obsidian & Metal", Color(0xFF15181E), Color(0xFF242932), Color(0xFFE8EBF0), Color(0xFF9AA3B2), false, "OBSIDIAN_SILVER"),
    NEUMORPHISM("Graphite", "Obsidian & Metal", Color(0xFF2A2D33), Color(0xFF1A1C20), Color(0xFFC9CED8), Color(0xFF6B7280), false, "OBSIDIAN_SILVER"),
    TITANIUM("Titanium", "Obsidian & Metal", Color(0xFF3A3F47), Color(0xFF22262C), Color(0xFFD8DDE6), Color(0xFF8F99A8), true, "OBSIDIAN_SILVER"),
    GUNMETAL("Gunmetal", "Obsidian & Metal", Color(0xFF1B2530), Color(0xFF0F161E), Color(0xFF9FB4C8), Color(0xFF5C7690), false, "TEAL_GLACIER"),
    CARBON("Carbon", "Obsidian & Metal", Color(0xFF0E0F11), Color(0xFF050506), Color(0xFFD1D5DB), Color(0xFF4B5563), true, "MONOCHROME_WHITE"),
    CYBERPUNK("Ultraviolet", "Precision Neon", Color(0xFF0C0820), Color(0xFF1B1040), Color(0xFFA78BFA), Color(0xFF6D28D9), true, "NEON_VIOLET"),
    NEON_GLOW("Lime Signal", "Precision Neon", Color(0xFF050A06), Color(0xFF0B1A0D), Color(0xFFB6F23A), Color(0xFF4D7C0F), true, "CYBER_LIME"),
    CYAN_GRID("Cyan Grid", "Precision Neon", Color(0xFF04080F), Color(0xFF0A1A2B), Color(0xFF5EEAD4), Color(0xFF0891B2), true, "HYPER_TURQUOISE"),
    MAGENTA_LINE("Magenta Line", "Precision Neon", Color(0xFF12060F), Color(0xFF2A0B22), Color(0xFFF472B6), Color(0xFFBE185D), true, "MAGENTA_FLARE"),
    SOLAR_ORANGE("Solar Orange", "Precision Neon", Color(0xFF120A04), Color(0xFF2B1708), Color(0xFFFB923C), Color(0xFFC2410C), true, "SUNSET_ORANGE"),
    ICE_BLUE("Ice Blue", "Precision Neon", Color(0xFF07101A), Color(0xFF10263A), Color(0xFFBAE6FD), Color(0xFF38BDF8), true, "ARCTIC_ICE"),
    GLASSMORPHISM("Amethyst", "Precious Gems", Color(0xFF2E1065), Color(0xFF5B21B6), Color(0xFFEDE9FE), Color(0xFFC4B5FD), false, "NEON_VIOLET"),
    MATERIAL_DESIGN("Sapphire", "Precious Gems", Color(0xFF0B1F4D), Color(0xFF1E40AF), Color(0xFFDBEAFE), Color(0xFF60A5FA), false, "MIDNIGHT_BLUE"),
    EMERALD_GEM("Emerald", "Precious Gems", Color(0xFF04271E), Color(0xFF065F46), Color(0xFFD1FAE5), Color(0xFF34D399), false, "EMERALD"),
    RUBY("Ruby", "Precious Gems", Color(0xFF3B0610), Color(0xFF881337), Color(0xFFFFE4E6), Color(0xFFFB7185), false, "CRIMSON_RED"),
    TOPAZ("Topaz", "Precious Gems", Color(0xFF3A2205), Color(0xFF92400E), Color(0xFFFEF3C7), Color(0xFFFBBF24), false, "AMBER_GOLD"),
    OPAL("Opal", "Precious Gems", Color(0xFF0F2A33), Color(0xFF3B6B73), Color(0xFFF0FDFA), Color(0xFFA5F3FC), false, "MINT"),
    DIAMOND("Diamond", "Precious Gems", Color(0xFF0B1220), Color(0xFF1E293B), Color(0xFFFFFFFF), Color(0xFFBAE6FD), false, "ARCTIC_ICE"),
    VINTAGE_RETRO("Ivory Press", "Editorial Vintage", Color(0xFFF1E8D4), Color(0xFFD9C7A3), Color(0xFF2B1D12), Color(0xFF8A5A2B), false, "COPPER_BRONZE"),
    GOLDEN_LUXURY("Brass", "Editorial Vintage", Color(0xFF0A0908), Color(0xFF1C1917), Color(0xFFE2B866), Color(0xFF8A6A2B), false, "AMBER_GOLD"),
    FLAT_NAVY_CREAM("Midnight Navy", "Editorial Vintage", Color(0xFF0C1A3A), Color(0xFF14285C), Color(0xFFFDF3D8), Color(0xFFC9A24A), false, "ROYAL_INDIGO"),
    SLATE_GOLD("Slate Gold", "Editorial Vintage", Color(0xFF2B3544), Color(0xFF1A212C), Color(0xFFD4AF37), Color(0xFF7A6420), true, "SOLAR_YELLOW"),
    CORPORATE_BLUE("Ink Blue", "Editorial Vintage", Color(0xFF0B1730), Color(0xFF14306B), Color(0xFFE0E9FF), Color(0xFF7FA2F0), false, "MIDNIGHT_BLUE"),
    SEPIA_VINYL("Sepia Vinyl", "Editorial Vintage", Color(0xFF3B2A1E), Color(0xFF1E140D), Color(0xFFF0DCC0), Color(0xFFB07A45), false, "COPPER_BRONZE"),
    BORDEAUX("Bordeaux", "Editorial Vintage", Color(0xFF3A0A16), Color(0xFF1C0509), Color(0xFFF6D9C4), Color(0xFFC2536B), false, "VELVET_PLUM"),
    CLAY_3D("Dusk", "Aurora & Atmospheric", Color(0xFF3B1D4A), Color(0xFFE0663F), Color(0xFFFFF1E6), Color(0xFFFFC9A8), false, "CORAL_REEF"),
    PLAYFUL_2D("Ember", "Aurora & Atmospheric", Color(0xFF2A0A06), Color(0xFF7A1D0B), Color(0xFFFFD9B0), Color(0xFFFF6B3D), false, "NEON_PEACH"),
    AURORA_BOREALIS("Aurora Borealis", "Aurora & Atmospheric", Color(0xFF04141F), Color(0xFF0F3D3A), Color(0xFF7CF7C4), Color(0xFF8B5CF6), false, "AURORA_GRADIENT"),
    NEBULA("Nebula", "Aurora & Atmospheric", Color(0xFF120A2E), Color(0xFF3A0E4F), Color(0xFFF0ABFC), Color(0xFF6366F1), false, "PRISM_SPECTRUM"),
    LAGOON("Lagoon", "Aurora & Atmospheric", Color(0xFF03232B), Color(0xFF0B5E66), Color(0xFFCCFBF1), Color(0xFF2DD4BF), false, "JADE_FOREST"),
    MOONLIT("Moonlit", "Aurora & Atmospheric", Color(0xFF0A0E1F), Color(0xFF1B2447), Color(0xFFE6ECFF), Color(0xFF8EA2D9), false, "LAVENDER_MIST"),
}

object LauncherIconManager {
    private const val PREFS_NAME = "antidop_launcher_icon_prefs"
    private const val KEY_STYLE = "selected_launcher_style"
    private const val ALIAS_PREFIX = "com.antidop.music.LauncherStyleAlias_"

    private fun aliasFor(style: LauncherIconStyle): String = ALIAS_PREFIX + style.name

    fun getCurrentStyle(context: Context): LauncherIconStyle {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STYLE, LauncherIconStyle.MONOCHROME.name)
        return LauncherIconStyle.entries.firstOrNull { it.name == saved } ?: LauncherIconStyle.MONOCHROME
    }

    fun applyLauncherStyle(context: Context, selected: LauncherIconStyle) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STYLE, selected.name)
            .apply()

        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val targetAlias = aliasFor(selected)

            // Aktifkan target lebih dulu agar launcher tidak pernah kehilangan entry.
            try {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, targetAlias),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            } catch (_: Exception) {}

            listOf("$pkg.MainActivityAlias", "$pkg.MainActivityStatic").forEach { oldName ->
                try {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, oldName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                } catch (_: Exception) {}
            }

            LauncherIconStyle.entries.forEach { style ->
                val cls = aliasFor(style)
                if (cls == targetAlias) return@forEach
                try {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, cls),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
}
