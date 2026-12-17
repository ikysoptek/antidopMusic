package com.antidop.music.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antidop.music.utils.LauncherIconStyle

/** Emblem Vinyl Ring dengan warna & efek khas per [LauncherIconStyle]. Dipakai preview Theme Logo dan logo header. */
@Composable
fun AntidopStyledEmblem(style: LauncherIconStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.width / 108f
        val c = Offset(54f * u, 54f * u)
        val neon = style.group == "Precision Neon"
        val metal = style.group == "Obsidian & Metal"
        if (neon) {
            // glow luar ala neon
            for (i in 3 downTo 1) {
                drawCircle(
                    color = style.fgPrimary.copy(alpha = 0.10f * i),
                    radius = (28f + i * 4f) * u,
                    center = c,
                    style = Stroke(width = (3f + i * 2f) * u)
                )
            }
        }
        val outerBrush: Brush = if (metal) {
            Brush.linearGradient(
                colors = listOf(Color.White, style.fgPrimary, style.fgSecondary, style.fgPrimary),
                start = Offset(0f, 0f), end = Offset(size.width, size.height)
            )
        } else {
            Brush.linearGradient(
                colors = listOf(style.fgPrimary, style.fgSecondary),
                start = Offset(0f, 0f), end = Offset(size.width, size.height)
            )
        }
        drawArc(
            brush = outerBrush, startAngle = -90f, sweepAngle = 290f, useCenter = false,
            topLeft = Offset(c.x - 26f * u, c.y - 26f * u), size = Size(52f * u, 52f * u),
            style = Stroke(width = 2.6f * u, cap = StrokeCap.Round)
        )
        drawArc(
            color = style.fgSecondary, startAngle = 90f, sweepAngle = 250f, useCenter = false,
            topLeft = Offset(c.x - 17f * u, c.y - 17f * u), size = Size(34f * u, 34f * u),
            style = Stroke(width = 2f * u, cap = StrokeCap.Round)
        )
        if (style.isOutline) {
            drawCircle(style.fgPrimary.copy(alpha = 0.2f), radius = 9f * u, center = c)
            drawCircle(style.fgPrimary, radius = 9f * u, center = c, style = Stroke(width = 2f * u))
        } else {
            drawCircle(style.fgPrimary, radius = 9f * u, center = c)
        }
        drawCircle(style.bgStart, radius = 2.6f * u, center = c)
        val a = Math.toRadians(-90.0)
        drawCircle(
            style.fgSecondary, radius = 2.4f * u,
            center = Offset(c.x + (26f * u * Math.cos(a)).toFloat(), c.y + (26f * u * Math.sin(a)).toFloat())
        )
    }
}

/** Latar khas tiap gaya: neon grid, metallic sheen, frosted glass, retro vignette, dual-tone, dll. */
fun DrawScope.drawLogoStyleBackground(style: LauncherIconStyle) {
    val w = size.width
    val h = size.height
    when (style.group) {
        "Precision Neon" -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.fgPrimary.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.5f), radius = w * 0.65f
                )
            )
            val step = w / 6f
            for (i in 1..5) {
                drawLine(Color.White.copy(alpha = 0.06f), Offset(step * i, 0f), Offset(step * i, h), 1f)
                drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, step * i), Offset(w, step * i), 1f)
            }
        }
        "Obsidian & Metal" -> drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent),
                start = Offset(0f, 0f), end = Offset(w, h)
            )
        )
        "Precious Gems" -> {
            // facet kaca: highlight diagonal + sorot kiri atas
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.18f)),
                    start = Offset(0f, 0f), end = Offset(w, h)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                    center = Offset(w * 0.25f, h * 0.20f), radius = w * 0.55f
                )
            )
        }
        "Editorial Vintage" -> drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.32f)),
                center = Offset(w * 0.5f, h * 0.5f), radius = w * 0.72f
            )
        )
        else -> {
            // Aurora & Atmospheric: dua-nada lembut
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.fgSecondary.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(w * 0.75f, h * 0.25f), radius = w * 0.7f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(style.fgPrimary.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.2f, h * 0.85f), radius = w * 0.6f
                )
            )
        }
    }
}

/** Lencana header: dipakai AntidopGlassLogoBadge saat gaya Theme Logo aktif. */
@Composable
fun AntidopStyledLogoBadge(
    style: LauncherIconStyle,
    badgeSize: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(style.bgStart, style.bgEnd)))
            .border(
                1.dp,
                Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.34f), style.fgPrimary.copy(alpha = 0.40f), Color.White.copy(alpha = 0.08f))
                ),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawLogoStyleBackground(style) }
        AntidopStyledEmblem(style = style, modifier = Modifier.size(badgeSize * 0.82f))
    }
}
