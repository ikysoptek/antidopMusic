package com.antidop.music.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Liquid glass tanpa blur realtime: latar di belakang kartu digambar ulang
 * di dalam kartu, dibiaskan di cincin tepi (lensa cembung), diberi lapisan
 * warna tipis, kilau rim, dan bayangan yang hanya berada di LUAR bentuk
 * (tidak ada kotak gelap yang tembus dari dalam).
 *
 * [shift] = geseran latar relatif terhadap kartu (px), dibaca di fase draw
 * sehingga ikut Gerak 3D tanpa recompose.
 */
@Composable
internal fun Modifier.liquidGlass(
    backdrop: ImageBitmap?,
    rootSize: () -> IntSize,
    backdropScale: Float,
    radius: Dp,
    veil: List<Color>,
    position: () -> Offset,
    shift: () -> Offset,
): Modifier {
    // Blur kaca: kecilkan lalu besarkan bertahap, sekali per bitmap.
    val frosted = remember(backdrop) {
        backdrop?.let {
            val src = it.asAndroidBitmap()
            val ratio = src.height.toFloat() / src.width.coerceAtLeast(1)
            fun scaled(from: Bitmap, w: Int) =
                Bitmap.createScaledBitmap(from, w, (w * ratio).roundToInt().coerceAtLeast(1), true)
            scaled(scaled(scaled(scaled(src, 420), 160), 56), 216).asImageBitmap()
        }
    }
    return this
        .drawBehind {
            val r = radius.toPx()
            val outline = Path().apply {
                addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r)))
            }
            clipPath(outline, ClipOp.Difference) {
                val step = 2.dp.toPx()
                for (i in 1..12) {
                    val grow = i * step
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.085f * (1f - i / 13f)),
                        topLeft = Offset(-grow + step / 2, -grow + step / 2 + 7.dp.toPx()),
                        size = Size(size.width + 2 * grow - step, size.height + 2 * grow - step),
                        cornerRadius = CornerRadius(r + grow),
                        style = Stroke(step),
                    )
                }
            }
        }
        .drawWithContent {
            val r = radius.toPx()
            fun rounded(inset: Float) = Path().apply {
                addRoundRect(
                    RoundRect(
                        Rect(inset, inset, size.width - inset, size.height - inset),
                        CornerRadius((r - inset).coerceAtLeast(1f)),
                    )
                )
            }
            val outline = rounded(0f)
            clipPath(outline) {
                val root = rootSize()
                if (frosted != null && root.width > 0 && root.height > 0) {
                    val s = shift()
                    // Pusat: sedikit diperbesar.
                    drawBackdrop(frosted, root, backdropScale, position() - s, -8.dp.toPx())
                    // Cincin tepi: makin ke luar makin kuat membiaskan.
                    val rings = 8
                    val ring = 2.dp.toPx()
                    for (i in 0 until rings) {
                        val t = 1f - i / rings.toFloat()
                        val band = rounded(i * ring)
                        clipPath(rounded((i + 1) * ring), ClipOp.Difference) {
                            clipPath(band) {
                                drawBackdrop(
                                    frosted, root, backdropScale, position() - s,
                                    30.dp.toPx() * t * t - 8.dp.toPx() * (1f - t),
                                )
                            }
                        }
                    }
                }
                // Veil bertint cover adalah warna dominan kaca;
                // kilau putih di bawah ini sengaja tipis supaya
                // kartu tidak berubah jadi putih susu (keluhan
                // user: pill dominan putih, tidak nyambung cover).
                drawRect(Brush.verticalGradient(veil))
                // Kilau spekular pita atas + naungan lembut bawah:
                // permukaan kaca cembung menangkap cahaya dari atas,
                // bukan bidang datar berwarna. Tanpa RenderEffect,
                // jadi jalan sama di API 24+ (minSdk proyek).
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.16f),
                        0.18f to Color.White.copy(alpha = 0.05f),
                        0.42f to Color.Transparent,
                        0.82f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.12f),
                    )
                )
                // Pantulan diagonal tipis dari kiri-atas.
                drawRect(
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.09f),
                        0.35f to Color.Transparent,
                        0.75f to Color.Transparent,
                        1f to Color.White.copy(alpha = 0.08f),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                )
                // Pantulan lembut di dalam tepi.
                val edge = 2.dp.toPx()
                for (i in 0 until 5) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.10f * (1f - i / 5f)),
                        topLeft = Offset(i * edge, i * edge),
                        size = Size(size.width - 2 * i * edge, size.height - 2 * i * edge),
                        cornerRadius = CornerRadius((r - i * edge).coerceAtLeast(1f)),
                        style = Stroke(edge),
                    )
                }
            }
            drawContent()
            // Rim spekular: terang di kiri-atas dan kanan-bawah.
            val w = 1.6.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    0f to Color.White,
                    0.28f to Color.White.copy(alpha = 0.30f),
                    0.60f to Color.White.copy(alpha = 0.16f),
                    1f to Color.White.copy(alpha = 0.85f),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(r - w / 2),
                style = Stroke(w),
            )
        }
}

/**
 * Menggambar latar (crop memenuhi root) dalam koordinat lokal kartu.
 * [bend] > 0 memampatkan area di luar kartu ke dalam (bias lensa),
 * < 0 memperbesar.
 */
private fun DrawScope.drawBackdrop(
    bitmap: ImageBitmap,
    root: IntSize,
    backdropScale: Float,
    position: Offset,
    bend: Float,
) {
    val crop = max(
        root.width / bitmap.width.toFloat(),
        root.height / bitmap.height.toFloat(),
    ) * backdropScale
    val w = bitmap.width * crop
    val h = bitmap.height * crop
    val left = (root.width - w) / 2f - position.x
    val top = (root.height - h) / 2f - position.y
    val cx = size.width / 2f
    val cy = size.height / 2f
    val mx = cx / (cx + bend).coerceAtLeast(1f)
    val my = cy / (cy + bend).coerceAtLeast(1f)
    drawImage(
        image = bitmap,
        dstOffset = IntOffset(
            (cx + (left - cx) * mx).roundToInt(),
            (cy + (top - cy) * my).roundToInt(),
        ),
        dstSize = IntSize((w * mx).roundToInt(), (h * my).roundToInt()),
    )
}
