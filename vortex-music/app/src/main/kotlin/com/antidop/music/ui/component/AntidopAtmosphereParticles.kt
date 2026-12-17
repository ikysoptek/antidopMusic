package com.antidop.music.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin
import kotlin.random.Random

private data class StarNode(
    val xRatio: Float,
    val yRatio: Float,
    val radius: Float,
    val phase: Float,
    val speed: Float
)

private data class MeteorNode(
    var xRatio: Float,
    var yRatio: Float,
    val speedX: Float,
    val speedY: Float,
    val length: Float,
    val alpha: Float,
    var delaySec: Float
)

private data class SakuraPetal(
    var xRatio: Float,
    var yRatio: Float,
    val size: Float,
    val fallSpeed: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    var angle: Float,
    val rotSpeed: Float,
    val alpha: Float
)

@Composable
fun AntidopAtmosphereParticles(
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    modifier: Modifier = Modifier,
) {
    // Dihormati oleh pengaturan Performa (efek "Partikel atmosfer").
    if (!com.antidop.music.ui.screens.settings.vx.rememberPerfEffect(
            com.antidop.music.ui.screens.settings.vx.PerfEffect.PARTICLES
        )
    ) return
    var frameTimeSec by remember { mutableLongStateOf(0L) }
    val stars = remember {
        // Grid-jitter: bagi layar ke 14x10 sel lalu acak di dalam sel agar merata kiri-kanan-atas-bawah.
        List(140) { i ->
            val col = i % 14
            val row = (i / 14) % 10
            StarNode(
                xRatio = ((col + Random.nextFloat()) / 14f).coerceIn(0f, 1f),
                yRatio = ((row + Random.nextFloat()) / 10f).coerceIn(0f, 1f),
                radius = 0.9f + Random.nextFloat() * 2.1f,
                phase = Random.nextFloat() * 6.28f,
                speed = 0.8f + Random.nextFloat() * 1.6f
            )
        }
    }
    val meteors = remember {
        List(16) { idx ->
            MeteorNode(
                xRatio = (idx + Random.nextFloat()) / 16f * 1.3f,
                yRatio = Random.nextFloat() * 0.9f,
                speedX = -0.18f - Random.nextFloat() * 0.14f,
                speedY = 0.25f + Random.nextFloat() * 0.16f,
                length = 75f + Random.nextFloat() * 85f,
                alpha = 0.45f + Random.nextFloat() * 0.40f,
                delaySec = Random.nextFloat() * 1.5f
            )
        }
    }
    val petals = remember {
        List(80) {
            SakuraPetal(
                xRatio = Random.nextFloat(),
                yRatio = Random.nextFloat(),
                size = 8f + Random.nextFloat() * 8f,
                fallSpeed = 0.035f + Random.nextFloat() * 0.035f,
                swayAmp = 0.02f + Random.nextFloat() * 0.025f,
                swayFreq = 1.2f + Random.nextFloat() * 1.0f,
                angle = Random.nextFloat() * 360f,
                rotSpeed = (Random.nextFloat() - 0.5f) * 45f,
                alpha = 0.45f + Random.nextFloat() * 0.40f
            )
        }
    }
    val petalPath = remember { Path() }

    LaunchedEffect(isDarkTheme) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos == 0L) lastNanos = nanos
                val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = nanos
                frameTimeSec = nanos / 1_000_000L

                if (isDarkTheme) {
                    meteors.forEach { m ->
                        if (m.delaySec > 0f) {
                            m.delaySec -= dt
                        } else {
                            m.xRatio += m.speedX * dt
                            m.yRatio += m.speedY * dt
                            if (m.yRatio > 1.15f || m.xRatio < -0.25f) {
                                if (Random.nextFloat() < 0.4f) {
                                    // masuk dari tepi kanan agar sisi kanan/tengah juga terisi
                                    m.xRatio = 1.10f
                                    m.yRatio = Random.nextFloat() * 0.6f
                                } else {
                                    m.xRatio = 0.15f + Random.nextFloat() * 1.20f
                                    m.yRatio = -0.10f
                                }
                                m.delaySec = 0.2f + Random.nextFloat() * 1.2f
                            }
                        }
                    }
                } else {
                    petals.forEach { p ->
                        p.yRatio += p.fallSpeed * dt
                        p.angle = (p.angle + p.rotSpeed * dt) % 360f
                        if (p.yRatio > 1.08f) {
                            p.yRatio = -0.08f
                            p.xRatio = Random.nextFloat()
                        }
                    }
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = frameTimeSec / 1000f
        val w = size.width
        val h = size.height

        if (isDarkTheme) {
            stars.forEach { s ->
                val twinkle = 0.25f + 0.65f * ((sin(t * s.speed + s.phase) + 1f) * 0.5f)
                drawCircle(
                    color = Color.White.copy(alpha = twinkle * 0.85f),
                    radius = s.radius,
                    center = Offset(s.xRatio * w, s.yRatio * h)
                )
            }
            meteors.forEach { m ->
                if (m.delaySec <= 0f) {
                    val head = Offset(m.xRatio * w, m.yRatio * h)
                    val tail = Offset(head.x + m.length * 0.72f, head.y - m.length * 0.92f)
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = m.alpha),
                                Color(0xFF93C5FD).copy(alpha = m.alpha * 0.35f),
                                Color.Transparent
                            ),
                            start = head,
                            end = tail
                        ),
                        start = head,
                        end = tail,
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = m.alpha),
                        radius = 2.4f,
                        center = head
                    )
                }
            }
        } else {
            petals.forEach { p ->
                val swayX = sin(t * p.swayFreq + p.yRatio * 6f) * p.swayAmp
                val cx = ((p.xRatio + swayX) * w).coerceIn(-30f, w + 30f)
                val cy = p.yRatio * h
                val sz = p.size

                rotate(degrees = p.angle, pivot = Offset(cx, cy)) {
                    petalPath.reset()
                    petalPath.moveTo(cx, cy - sz)
                    petalPath.cubicTo(
                        cx + sz * 0.85f, cy - sz * 0.4f,
                        cx + sz * 0.75f, cy + sz * 0.65f,
                        cx, cy + sz * 0.9f
                    )
                    petalPath.cubicTo(
                        cx - sz * 0.75f, cy + sz * 0.65f,
                        cx - sz * 0.85f, cy - sz * 0.4f,
                        cx, cy - sz
                    )
                    petalPath.close()
                    drawPath(
                        path = petalPath,
                        color = Color(0xFFF9A8D4).copy(alpha = p.alpha)
                    )
                }
            }
        }
    }
}
