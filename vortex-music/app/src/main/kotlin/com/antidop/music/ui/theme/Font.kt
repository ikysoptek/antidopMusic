package com.antidop.music.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.antidop.music.R

// Font smooth halaman Profil: ProfileScreen tidak menyebut fontFamily eksplisit,
// teksnya mewarisi typography global (DisplayFont/BodyFont) dengan weight
// ExtraBold (judul/nama), Bold, SemiBold, dan Medium (isi). Font global aplikasi
// dikunci ke keluarga yang sama supaya semua layar konsisten dengan Profil.
val Outfit = FontFamily(
    Font(R.font.outfit, FontWeight.Light),
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
    Font(R.font.outfit, FontWeight.ExtraBold),
    Font(R.font.outfit, FontWeight.Black)
)

/** Font global aplikasi = font smooth Profil (Outfit). Semua peran UI memakai ini. */
val ProfileFont = Outfit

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

val DisplayFont = ProfileFont
val BodyFont = ProfileFont
// Angka/label teknis juga font Profil; pakai fontFeatureSettings "tnum" bila perlu tabular.
val MonoFont = ProfileFont

// Legacy compatibility
val bbhBartle = DisplayFont
