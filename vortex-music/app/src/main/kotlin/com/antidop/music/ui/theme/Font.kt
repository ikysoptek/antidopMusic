package com.antidop.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.antidop.music.R

// Outfit HANYA untuk layar Pengaturan dan Profil (lihat OutfitFontScope di
// bawah). Seluruh layar lain memakai font aslinya seperti sebelum build #61:
// typography global mengikuti pilihan font pengguna / bawaan sistem
// (FontFamily.Default untuk DEFAULT, lihat AntidopTheme + CustomFontManager).
val Outfit = FontFamily(
    Font(R.font.outfit, FontWeight.Light),
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
    Font(R.font.outfit, FontWeight.ExtraBold),
    Font(R.font.outfit, FontWeight.Black)
)

val Manrope = FontFamily(
    Font(R.font.manrope, FontWeight.Light),
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold),
    Font(R.font.manrope, FontWeight.Black)
)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Light),
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
    Font(R.font.space_grotesk, FontWeight.Black)
)

val DisplayFont = Outfit
val BodyFont = Outfit
val MonoFont = FontFamily.Monospace // For code and technical text

// Legacy compatibility
val bbhBartle = DisplayFont

/**
 * Scope font Outfit khusus Pengaturan + Profil.
 *
 * Typography lokal: semua peran memakai Outfit dengan weight seperti tampilan
 * Profil/Pengaturan build #62 (judul ExtraBold, subjudul Bold/SemiBold, isi
 * Medium); ukuran/lineHeight/letterSpacing mengikuti typography global yang
 * sedang aktif. Teks yang menyebut fontFamily eksplisit (mis. pratinjau font
 * di toko font) tetap memakai font eksplisitnya. Di luar scope ini tidak ada
 * perubahan apa pun dari font asli aplikasi.
 */
@Composable
fun OutfitFontScope(content: @Composable () -> Unit) {
    val base = MaterialTheme.typography
    val scoped = remember(base) {
        base.copy(
            displayLarge = base.displayLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            displayMedium = base.displayMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            displaySmall = base.displaySmall.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            headlineLarge = base.headlineLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            headlineMedium = base.headlineMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            headlineSmall = base.headlineSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold),
            titleLarge = base.titleLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold),
            titleMedium = base.titleMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold),
            titleSmall = base.titleSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold),
            bodyLarge = base.bodyLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.Medium),
            bodyMedium = base.bodyMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.Medium),
            bodySmall = base.bodySmall.copy(fontFamily = Outfit, fontWeight = FontWeight.Medium),
            labelLarge = base.labelLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold),
            labelMedium = base.labelMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold),
            labelSmall = base.labelSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold),
        )
    }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = scoped,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}
