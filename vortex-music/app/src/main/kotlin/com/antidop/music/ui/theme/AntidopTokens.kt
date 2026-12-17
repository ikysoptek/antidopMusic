package com.antidop.music.ui.theme

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Token desain "Editorial Obsidian": permukaan tonal, hairline tipis, radius tunggal.
 * Dipakai layar baru agar seluruh aplikasi satu bahasa desain.
 */
object AntidopTokens {
    val Bg = Color(0xFF060608)
    val Surface1 = Color(0xFF0B0C10)
    val Surface2 = Color(0xFF101217)
    val Surface3 = Color(0xFF171A21)

    val Hairline = Color.White.copy(alpha = 0.08f)
    val HairlineStrong = Color.White.copy(alpha = 0.12f)
    val HairlineWidth: Dp = 0.8.dp

    val RadiusS: Dp = 10.dp
    val RadiusM: Dp = 16.dp
    val RadiusL: Dp = 24.dp

    val TextPrimary = Color(0xFFF4F5F8)
    val TextSecondary = Color(0xFF9AA1AF)
}

/** Garis tepi hairline standar. */
fun Modifier.antidopHairline(shape: Shape, color: Color = AntidopTokens.Hairline): Modifier =
    this.border(AntidopTokens.HairlineWidth, color, shape)
