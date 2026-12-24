package com.antidop.music.tools

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.R
import com.antidop.music.ui.theme.LocalAppLogoTheme
import com.antidop.music.ui.theme.SoftSansFont
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Ikon kategori (digambar Canvas, garis tipis seragam)
// ---------------------------------------------------------------------------------------------

private fun DrawScope.strokePoly(pts: List<Offset>, color: Color, w: Float, close: Boolean = false) {
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        if (close) close()
    }
    drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
internal fun ToolGroupGlyph(group: ToolGroup, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val w = 1.7f * u
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        val st = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (group) {
            ToolGroup.DOWNLOADER -> {
                strokePoly(listOf(o(12f, 4f), o(12f, 15f)), tint, w)
                strokePoly(listOf(o(7.5f, 10.5f), o(12f, 15f), o(16.5f, 10.5f)), tint, w)
                strokePoly(listOf(o(5f, 19.5f), o(19f, 19.5f)), tint, w)
            }
            ToolGroup.AI -> strokePoly(
                listOf(o(12f, 3f), o(14f, 10f), o(21f, 12f), o(14f, 14f), o(12f, 21f), o(10f, 14f), o(3f, 12f), o(10f, 10f)),
                tint, w, close = true
            )
            ToolGroup.UTILITAS -> {
                drawCircle(color = tint, radius = 3.2f * u, center = o(12f, 12f), style = st)
                for (k in 0 until 8) {
                    val a = k * (Math.PI / 4).toFloat()
                    drawLine(
                        tint,
                        o(12f + 6.5f * cos(a), 12f + 6.5f * sin(a)),
                        o(12f + 9f * cos(a), 12f + 9f * sin(a)),
                        w, StrokeCap.Round
                    )
                }
            }
            ToolGroup.BERITA -> {
                strokePoly(listOf(o(5f, 7f), o(19f, 7f)), tint, w)
                strokePoly(listOf(o(5f, 12f), o(19f, 12f)), tint, w)
                strokePoly(listOf(o(5f, 17f), o(14f, 17f)), tint, w)
            }
            ToolGroup.MAKER -> strokePoly(
                listOf(o(5f, 19f), o(6f, 15f), o(16f, 5f), o(19f, 8f), o(9f, 18f)),
                tint, w, close = true
            )
            ToolGroup.MEME -> {
                drawCircle(color = tint, radius = 8.5f * u, center = o(12f, 12f), style = st)
                drawCircle(color = tint, radius = 1f * u, center = o(9f, 10f))
                drawCircle(color = tint, radius = 1f * u, center = o(15f, 10f))
                drawArc(
                    color = tint, startAngle = 25f, sweepAngle = 130f, useCenter = false,
                    topLeft = o(7.5f, 8.5f), size = Size(9f * u, 8f * u), style = st
                )
            }
            ToolGroup.GAME -> {
                drawRoundRect(color = tint, topLeft = o(3f, 7.5f), size = Size(18f * u, 10f * u), cornerRadius = CornerRadius(5f * u, 5f * u), style = st)
                strokePoly(listOf(o(6.5f, 12.5f), o(10.5f, 12.5f)), tint, w)
                strokePoly(listOf(o(8.5f, 10.5f), o(8.5f, 14.5f)), tint, w)
                drawCircle(color = tint, radius = 1f * u, center = o(15.5f, 12.5f))
            }
            ToolGroup.INFO -> {
                drawCircle(color = tint, radius = 9f * u, center = o(12f, 12f), style = st)
                strokePoly(listOf(o(12f, 11f), o(12f, 16.5f)), tint, w)
                drawCircle(color = tint, radius = 1.1f * u, center = o(12f, 7.8f))
            }
            ToolGroup.RANDOM -> {
                drawRoundRect(color = tint, topLeft = o(4f, 4f), size = Size(16f * u, 16f * u), cornerRadius = CornerRadius(4f * u, 4f * u), style = st)
                drawCircle(color = tint, radius = 1.1f * u, center = o(9f, 9f))
                drawCircle(color = tint, radius = 1.1f * u, center = o(15f, 9f))
                drawCircle(color = tint, radius = 1.1f * u, center = o(9f, 15f))
                drawCircle(color = tint, radius = 1.1f * u, center = o(15f, 15f))
            }
            ToolGroup.STALKER -> {
                drawCircle(color = tint, radius = 5.5f * u, center = o(10.5f, 10.5f), style = st)
                strokePoly(listOf(o(14.6f, 14.6f), o(19.5f, 19.5f)), tint, w)
            }
            ToolGroup.PREMIUM -> {
                strokePoly(listOf(o(12f, 4f), o(19f, 10f), o(12f, 20f), o(5f, 10f)), tint, w, close = true)
                strokePoly(listOf(o(5f, 10f), o(19f, 10f)), tint, w)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Hub: daftar beritme per kategori
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ToolsHubList(
    navController: NavController,
    tools: List<ToolDef>,
    showHeader: Boolean,
    onResetFilter: () -> Unit,
) {
    val tileBg = toolsTileBg()
    val hairline = toolsHairline()
    val sections = remember(tools) {
        ToolsRegistry.groups.mapNotNull { g ->
            tools.filter { it.group == g }.takeIf { it.isNotEmpty() }?.let { g to it }
        }
    }

    // Padding bawah mengikuti chrome yang benar-benar tampil (insets dari
    // MainActivity: navbar + miniplayer bila ada + napas). Fixed 220dp lama
    // menyisakan ruang kosong besar, apalagi saat miniplayer absen.
    val bottomPad = maxOf(
        LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding(), 16.dp
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
        if (sections.isEmpty()) {
            item(key = "tools_empty") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.no_results_found),
                        color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
                    )
                    VxChip(stringResource(R.string.filter_all), true) { onResetFilter() }
                }
            }
        } else {
            if (showHeader) {
                item(key = "tools_header") {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
                        Text(
                            text = "Alat",
                            color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp, letterSpacing = (-0.5).sp
                        )
                    }
                }
            }
            sections.forEachIndexed { sectionIndex, (g, list) ->
                item(key = "section_${g.name}") {
                    Column(Modifier.padding(top = if (sectionIndex == 0 && showHeader) 14.dp else 22.dp)) {
                        ToolsSectionLabel(localizedToolGroupLabel(g), list.size)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(toolsCardBrush())
                                .border(1.dp, hairline, RoundedCornerShape(22.dp))
                        ) {
                            list.forEachIndexed { index, t ->
                                if (index > 0) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 68.dp, end = 16.dp)
                                            .height(1.dp)
                                            .background(hairline)
                                    )
                                }
                                ToolListRow(t, groupAccent(g), tileBg) { navController.navigate("tools/${t.id}") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsSectionLabel(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = vxSub(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp, maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = count.toString(),
            color = vxSub().copy(alpha = 0.75f), fontFamily = SoftSansFont,
            fontWeight = FontWeight.Bold, fontSize = 11.sp
        )
    }
}

@Composable
private fun ToolListRow(tool: ToolDef, accent: Color, tileBg: Color, onClick: () -> Unit) {
    val chevron = vxSub().copy(alpha = 0.55f)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tileBg),
            contentAlignment = Alignment.Center
        ) {
            if (tool.id == "video_koran") {
                // Ikon koran: halaman + masthead + kolom teks.
                Canvas(Modifier.size(21.dp)) {
                    val u = size.minDimension / 24f
                    val w = 1.7f * u
                    fun o(x: Float, y: Float) = Offset(x * u, y * u)
                    drawRoundRect(
                        color = accent, topLeft = o(4f, 3.5f), size = Size(13f * u, 17f * u),
                        cornerRadius = CornerRadius(1.5f * u, 1.5f * u),
                        style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    strokePoly(listOf(o(17f, 7f), o(20f, 7f), o(20f, 19f), o(17f, 20.5f)), accent, w)
                    strokePoly(listOf(o(6.5f, 7.5f), o(14.5f, 7.5f)), accent, w * 1.5f)
                    strokePoly(listOf(o(6.5f, 11.5f), o(14.5f, 11.5f)), accent, w)
                    strokePoly(listOf(o(6.5f, 15f), o(10f, 15f)), accent, w)
                    strokePoly(listOf(o(11.5f, 15f), o(14.5f, 15f)), accent, w)
                    strokePoly(listOf(o(6.5f, 18f), o(14.5f, 18f)), accent, w)
                }
            } else {
                ToolGroupGlyph(tool.group, accent, Modifier.size(21.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = tool.title,
                color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = tool.desc,
                color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.size(width = 7.dp, height = 12.dp)) {
            val w = 1.6.dp.toPx()
            drawLine(chevron, Offset(0f, 0f), Offset(size.width, size.height / 2f), w, StrokeCap.Round)
            drawLine(chevron, Offset(size.width, size.height / 2f), Offset(0f, size.height), w, StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Workspace
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ToolImagePickZone(picked: PickedFile?, onClick: () -> Unit) {
    val tileBg = toolsTileBg().copy(alpha = 0.55f)
    val hairline = toolsHairline()
    val shape = RoundedCornerShape(20.dp)
    val bmp = remember(picked) {
        picked?.let { pf ->
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(pf.bytes, 0, pf.bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(pf.bytes, 0, pf.bytes.size, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    if (bmp != null) {
        // Foto terpilih tampil utuh dengan rasio aslinya (Fit, tanpa crop):
        // tinggi mengikuti aspectRatio bitmap, dibatasi 520dp untuk foto
        // sangat tinggi supaya form tidak terdorong terlalu jauh.
        val ratio = if (bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else 1f
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(tileBg)
                .border(0.8.dp, hairline, shape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bmp,
                contentDescription = picked?.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .aspectRatio(ratio.coerceIn(0.2f, 5f), matchHeightConstraintsFirst = true)
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.tools_change),
                    color = Color.White, fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp
                )
            }
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(shape)
            .background(tileBg)
            .border(0.8.dp, hairline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        run {
            val plusColor = vxFg().copy(alpha = 0.85f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(toolsCardBg()).border(0.8.dp, hairline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(18.dp)) {
                        val w = 1.7.dp.toPx()
                        drawLine(plusColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), w, StrokeCap.Round)
                        drawLine(plusColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), w, StrokeCap.Round)
                    }
                }
                Text(
                    text = if (picked == null) stringResource(R.string.choose_from_library) else "✓ ${picked.name}",
                    color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        }
    }
}

/**
 * Panel hasil kosong / memuat. Mengisi ruang yang diberikan scaffold
 * (fillParentMaxHeight dari layar detail) supaya tidak ada kehampaan hitam
 * di bawah kartu kecil; ikon kategori + teks singkat di tengah panel kaca.
 */
@Composable
internal fun ToolResultPlaceholder(
    loading: Boolean,
    processingText: String,
    group: ToolGroup? = null,
    modifier: Modifier = Modifier,
) {
    val dark = vxDark()
    val accent = group?.let { groupAccent(it) } ?: LocalAppLogoTheme.current.primaryColor
    val glyphTint = if (dark) accent else lerp(accent, Color.Black, 0.38f)
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .heightIn(min = 240.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(toolsCardBg(), toolsCardBg().copy(alpha = 0.68f))))
            .border(1.dp, toolsHairline(), shape)
            .padding(horizontal = 28.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (dark) 0.15f else 0.13f))
                    .border(1.dp, accent.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = glyphTint
                    )
                    group != null -> ToolGroupGlyph(group, glyphTint, Modifier.size(30.dp))
                    else -> Canvas(Modifier.size(26.dp)) {
                        val w = 2.dp.toPx()
                        drawLine(glyphTint, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), w, StrokeCap.Round)
                        drawLine(glyphTint, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), w, StrokeCap.Round)
                    }
                }
            }
            Text(
                text = if (loading) processingText else "Hasil akan tampil di sini",
                color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp, textAlign = TextAlign.Center
            )
            Text(
                text = if (loading) "Tunggu sebentar." else "Tekan Jalankan untuk mulai.",
                color = vxSub(), fontFamily = SoftSansFont, fontWeight = FontWeight.Medium,
                fontSize = 13.sp, textAlign = TextAlign.Center
            )
        }
    }
}

/** Panel error setinggi ruang hasil: pesan di tengah, bukan kartu kecil di atas kehampaan. */
@Composable
internal fun ToolErrorCard(message: String, modifier: Modifier = Modifier) {
    val dark = vxDark()
    val red = if (dark) Color(0xFFF87171) else Color(0xFFDC2626)
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .heightIn(min = 200.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(toolsCardBg(), toolsCardBg().copy(alpha = 0.68f))))
            .border(1.dp, red.copy(alpha = 0.30f), shape)
            .padding(horizontal = 28.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(red.copy(alpha = 0.14f))
                    .border(1.dp, red.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("!", color = red, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
            }
            Text(
                text = message,
                color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Tombol aksi utama semua tool: gradasi aksen tema, font Plus Jakarta Sans
 * ExtraBold (bukan tulisan tangan), ikon play kecil saat siap dijalankan.
 * Latar transparan agar menyatu dengan gradasi navy scaffold.
 */
@Composable
internal fun ToolActionBar(enabled: Boolean, label: String, hint: String, onClick: () -> Unit) {
    val accent = LocalAppLogoTheme.current.primaryColor
    val onAccent = if (accent.luminance() > 0.5f) Color(0xFF0A0B0E) else Color.White
    val disabledBg = toolsTileBg()
    val line = toolsHairline()
    val shape = RoundedCornerShape(18.dp)
    val bottomPad = maxOf(LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding(), 12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPad),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .shadow(
                    elevation = if (enabled) 10.dp else 0.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = accent.copy(alpha = 0.35f),
                    spotColor = accent.copy(alpha = 0.35f)
                )
                .clip(shape)
                .background(
                    if (enabled) Brush.horizontalGradient(listOf(accent, lerp(accent, Color.Black, 0.14f)))
                    else Brush.horizontalGradient(listOf(disabledBg, disabledBg))
                )
                .border(1.dp, if (enabled) accent.copy(alpha = 0.35f) else line, shape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (enabled) {
                    Canvas(Modifier.size(13.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.18f, size.height * 0.08f)
                            lineTo(size.width * 0.92f, size.height * 0.5f)
                            lineTo(size.width * 0.18f, size.height * 0.92f)
                            close()
                        }
                        drawPath(path, onAccent)
                    }
                }
                Text(
                    text = label,
                    color = if (enabled) onAccent else vxSub(),
                    fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp, letterSpacing = 0.2.sp, maxLines = 1
                )
            }
        }
        if (hint.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = hint, color = vxSub(), fontFamily = SoftSansFont,
                fontWeight = FontWeight.Medium, fontSize = 11.5.sp,
                textAlign = TextAlign.Center, maxLines = 2
            )
        }
    }
}


/** Warna aksen per kategori alat. */
internal fun groupAccent(g: ToolGroup): Color = when (g) {
    ToolGroup.DOWNLOADER -> Color(0xFF2FD68A)
    ToolGroup.AI -> Color(0xFFA78BFA)
    ToolGroup.UTILITAS -> Color(0xFF5AA9FF)
    ToolGroup.BERITA -> Color(0xFFFFA24C)
    ToolGroup.MAKER -> Color(0xFFFF6FB0)
    ToolGroup.MEME -> Color(0xFFFFD84D)
    ToolGroup.GAME -> Color(0xFFFF6B5E)
    ToolGroup.INFO -> Color(0xFF4DD6E8)
    ToolGroup.RANDOM -> Color(0xFF3EE0B8)
    ToolGroup.STALKER -> Color(0xFF8C9BFF)
    ToolGroup.PREMIUM -> Color(0xFFFFC53D)
}

// Antidop Tools hub UI.
