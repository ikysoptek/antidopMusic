/**
 * Antidop Musik Project (C) 2026
 *
 * Splash screen: cincin sonar, lingkaran + monogram "A" yang tergambar bertahap (PathMeasure),
 * teks ANTIDOP / M U S I K, progress bar neon, lalu keluar dengan scale-up + fade.
 */

package com.antidop.music.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box as LayoutBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antidop.music.auth.AntidopAuthSfx
import com.antidop.music.ui.theme.AppLogoTheme
import com.antidop.music.ui.theme.LocalAppLogoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Cyan = Color(0xFF38BDF8)
private val Indigo = Color(0xFF818CF8)

@Composable
@Suppress("UNUSED_PARAMETER")
fun AntidopSplashOverlay(
    onFinished: () -> Unit,
    logoTheme: AppLogoTheme = LocalAppLogoTheme.current,
    modifier: Modifier = Modifier,
) {
    val easeOutExpo = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    val circleDraw = remember { Animatable(0f) }
    val letterDraw = remember { Animatable(0f) }
    val fillIn = remember { Animatable(0f) }
    val crossbar = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(14f) }
    val progress = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    val sonar = rememberInfiniteTransition(label = "sonar")
    val ring1 by sonar.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, easing = easeOutExpo), RepeatMode.Restart), label = "r1")
    val ring2 by sonar.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, delayMillis = 650, easing = easeOutExpo), RepeatMode.Restart), label = "r2")

    LaunchedEffect(Unit) {
        AntidopAuthSfx.splash()
        launch { glow.animateTo(1f, tween(900, easing = easeOutExpo)) }
        launch { circleDraw.animateTo(1f, tween(1100, easing = easeOutExpo)) }
        launch { delay(300); letterDraw.animateTo(1f, tween(1150, easing = easeOutExpo)) }
        launch { delay(1250); fillIn.animateTo(1f, tween(450)) }
        launch { delay(1350); crossbar.animateTo(1f, tween(380, easing = easeOutExpo)) }
        launch { delay(450); textAlpha.animateTo(1f, tween(600, easing = easeOutExpo)) }
        launch { delay(450); textOffsetY.animateTo(0f, tween(600, easing = easeOutExpo)) }
        launch { progress.animateTo(1f, tween(2200, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))) }
        delay(2450L)
        exit.animateTo(1f, tween(380, easing = easeOutExpo))
        onFinished()
    }

    LayoutBox(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = 1f - exit.value
                scaleX = 1f + 0.10f * exit.value
                scaleY = 1f + 0.10f * exit.value
            }
            .background(Brush.radialGradient(listOf(Color(0xFF0D1D33), Color(0xFF05070D)), radius = 1400f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Canvas(Modifier.size(240.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val unit = size.minDimension / 240f // 1 unit = 1dp pada kanvas 240dp
                val logo = 120.dp.toPx()
                val r = 52f / 120f * logo

                // Glow lembut di belakang logo
                drawCircle(
                    Brush.radialGradient(
                        listOf(Cyan.copy(alpha = 0.22f * glow.value), Indigo.copy(alpha = 0.07f * glow.value), Color.Transparent),
                        center = c, radius = logo * 1.1f,
                    ),
                    radius = logo * 1.1f, center = c,
                )

                // Dua cincin sonar
                drawSonar(c, logo, ring1, Cyan)
                drawSonar(c, logo, ring2, Indigo)

                // Lingkaran luar (tergambar mengelilingi dari atas)
                val circle = Path().apply { addOval(Rect(c, r)) }
                rotate(-90f, c) {
                    drawProgressivePath(circle, circleDraw.value, 4.dp.toPx(), glowAlpha = 0.5f * glow.value)
                }

                // Monogram A (koordinat viewBox 120 → logo px)
                fun pt(x: Float, y: Float) = Offset(c.x + (x - 60f) / 120f * logo, c.y + (y - 60f) / 120f * logo)
                val letter = Path().apply {
                    val p0 = pt(60f, 22f); moveTo(p0.x, p0.y)
                    val p1 = pt(90f, 92f); lineTo(p1.x, p1.y)
                    val p2 = pt(76f, 92f); lineTo(p2.x, p2.y)
                    val p3 = pt(60f, 52f); lineTo(p3.x, p3.y)
                    val p4 = pt(44f, 92f); lineTo(p4.x, p4.y)
                    val p5 = pt(30f, 92f); lineTo(p5.x, p5.y)
                    close()
                }
                if (fillIn.value > 0f) drawPath(letter, Cyan.copy(alpha = 0.14f * fillIn.value))
                drawProgressivePath(letter, letterDraw.value, 3.5f.dp.toPx(), glowAlpha = 0.45f * glow.value, white = true)

                // Garis palang cyan di tengah
                if (crossbar.value > 0f) {
                    val w = 24f / 120f * logo * crossbar.value
                    val h = 5f / 120f * logo
                    val tl = pt(60f, 70.5f)
                    drawRoundRect(
                        Cyan.copy(alpha = crossbar.value),
                        Offset(tl.x - w / 2f, tl.y - h / 2f), Size(w, h), CornerRadius(h / 2f),
                    )
                    drawRoundRect(
                        Cyan.copy(alpha = 0.35f * crossbar.value),
                        Offset(tl.x - w / 2f - 2 * unit, tl.y - h / 2f - 2 * unit), Size(w + 4 * unit, h + 4 * unit), CornerRadius(h),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                },
            ) {
                Text("ANTIDOP", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp)
                Spacer(Modifier.height(6.dp))
                Text("M U S I K", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 5.sp)
            }

            Spacer(Modifier.height(26.dp))
            Canvas(Modifier.width(150.dp).height(3.dp)) {
                drawRoundRect(Color.White.copy(alpha = 0.12f), size = size, cornerRadius = CornerRadius(size.height))
                val w = size.width * progress.value
                if (w > 0f) {
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Cyan, Indigo)),
                        size = Size(w, size.height), cornerRadius = CornerRadius(size.height),
                    )
                    drawCircle(Cyan.copy(alpha = 0.35f), size.height * 3f, Offset(w, size.height / 2f))
                }
            }
        }
    }
}

private fun DrawScope.drawSonar(center: Offset, logo: Float, p: Float, color: Color) {
    val radius = logo * (0.45f + 0.9f * p)
    drawCircle(color.copy(alpha = (1f - p) * 0.55f), radius, center, style = Stroke(1.6.dp.toPx()))
}

/** Menggambar sebagian path (0..1) dengan PathMeasure.getSegment + lapisan glow neon. */
private fun DrawScope.drawProgressivePath(
    path: Path,
    fraction: Float,
    strokeWidth: Float,
    glowAlpha: Float,
    white: Boolean = false,
) {
    if (fraction <= 0f) return
    val measure = PathMeasure().apply { setPath(path, false) }
    val seg = Path()
    measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), seg, true)
    val brush = if (white) Brush.linearGradient(listOf(Color.White, Color(0xFFBAE6FD)))
    else Brush.linearGradient(listOf(Cyan, Indigo))
    drawPath(seg, Cyan.copy(alpha = glowAlpha), style = Stroke(strokeWidth * 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(seg, brush, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
