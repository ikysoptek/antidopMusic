package com.antidop.music.tools

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.antidop.music.ui.theme.LocalSoftTheme
import com.antidop.music.ui.theme.SoftDisplayFont
import com.antidop.music.ui.theme.SoftMonoFont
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
// Hub: Unggulan + daftar beritme per kategori
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ToolsHubList(
    navController: NavController,
    tools: List<ToolDef>,
    showFeatured: Boolean,
    onResetFilter: () -> Unit,
) {
    val dark = vxDark()
    val accent = LocalAppLogoTheme.current.primaryColor
    val tileBg = if (dark) Color(0xFF101217) else Color(0xFFF1F2F6)
    val tileTop = if (dark) Color(0xFF171A21) else Color.White
    val hairline = vxFg().copy(alpha = 0.09f)
    val featured = remember(tools, showFeatured) {
        if (!showFeatured) emptyList()
        else listOf("editimg", "pinterest", "tiktok", "faceswap").mapNotNull { id -> tools.firstOrNull { it.id == id } }
    }
    val sections = remember(tools) {
        ToolsRegistry.groups.mapNotNull { g ->
            tools.filter { it.group == g }.takeIf { it.isNotEmpty() }?.let { g to it }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 220.dp)) {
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
            if (showFeatured) {
                item(key = "tools_editorial_header") {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp)) {
                        Text(
                            text = "KOLEKSI",
                            color = accent.copy(alpha = 0.9f), fontFamily = SoftMonoFont, fontWeight = FontWeight.Bold,
                            fontSize = 11.sp, letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Alat",
                            color = vxFg(), fontFamily = SoftDisplayFont, fontWeight = FontWeight.ExtraBold,
                            fontSize = 40.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.height(4.dp).width(44.dp).clip(RoundedCornerShape(50))
                                    .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.2f))))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "${tools.size} alat siap pakai",
                                color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            if (featured.isNotEmpty()) {
                item(key = "tools_featured") {
                    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                        Text(
                            text = "UNGGULAN",
                            color = vxSub(), fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp, letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(featured, key = { it.id }) { t ->
                                FeaturedToolCard(t, groupAccent(t.group), tileTop, tileBg, hairline) { navController.navigate("tools/${t.id}") }
                            }
                        }
                    }
                }
            }
            sections.forEach { (g, list) ->
                item(key = "hdr_${g.name}") {
                    val ga = groupAccent(g)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(ga.copy(alpha = 0.18f))
                                .border(0.8.dp, ga.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { ToolGroupGlyph(g, ga, Modifier.size(16.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = localizedToolGroupLabel(g),
                            color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp, maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(ga.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = list.size.toString(),
                                color = ga, fontFamily = SoftMonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp
                            )
                        }
                    }
                }
                val pairs = list.chunked(2)
                items(pairs.size, key = { r -> "toolrow_${g.name}_${pairs[r].first().id}" }) { r ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pairs[r].forEach { t ->
                            ToolGlassCard(t, groupAccent(t.group), Modifier.weight(1f)) { navController.navigate("tools/${t.id}") }
                        }
                        if (pairs[r].size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedToolCard(
    tool: ToolDef, accent: Color, tileTop: Color, tileBg: Color, hairline: Color, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .width(280.dp)
            .height(150.dp)
            .clip(shape)
            .background(tileBg)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.10f), Color.Transparent)))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.18f))))
            .border(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.8f), Color.White.copy(alpha = 0.06f))), shape)
            .clickable(onClick = onClick)
    ) {
        ToolGroupGlyph(
            tool.group, Color.White.copy(alpha = 0.14f),
            Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 12.dp).size(96.dp)
        )
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = localizedToolGroupLabel(tool.group).uppercase(),
                color = vxSub(), fontFamily = SoftMonoFont, fontWeight = FontWeight.Bold,
                fontSize = 10.sp, letterSpacing = 1.sp, maxLines = 1
            )
            Column {
                Text(
                    text = tool.title,
                    color = vxFg(), fontFamily = SoftDisplayFont, fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tool.desc,
                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp, lineHeight = 17.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.82f)
                )
            }
        }
    }
}

@Composable
private fun ToolListRow(tool: ToolDef, last: Boolean, tileBg: Color, hairline: Color, onClick: () -> Unit) {
    val chevron = vxSub().copy(alpha = 0.6f)
    val tileShape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(tileShape).background(tileBg).border(0.7.dp, hairline, tileShape),
                contentAlignment = Alignment.Center
            ) {
                ToolGroupGlyph(tool.group, vxFg().copy(alpha = 0.86f), Modifier.size(20.dp))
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
        if (!last) {
            Box(Modifier.padding(start = 74.dp, end = 20.dp).fillMaxWidth().height(0.6.dp).background(hairline))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Workspace
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ToolBadge(text: String) {
    val accent = LocalAppLogoTheme.current.primaryColor
    Row(
        Modifier
            .clip(CircleShape)
            .border(0.7.dp, vxFg().copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
        Text(text = text, color = vxSub(), fontFamily = SoftMonoFont, fontSize = 10.5.sp, maxLines = 1)
    }
}

@Composable
internal fun ToolImagePickZone(picked: PickedFile?, onClick: () -> Unit) {
    val dark = vxDark()
    val tileBg = if (dark) Color(0xFF101217) else Color(0xFFF1F2F6)
    val hairline = vxFg().copy(alpha = 0.09f)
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
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = picked?.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
        } else {
            val plusColor = vxFg().copy(alpha = 0.85f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).border(0.8.dp, hairline, CircleShape),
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

@Composable
internal fun ToolResultPlaceholder(loading: Boolean, processingText: String) {
    val dark = vxDark()
    val accent = LocalAppLogoTheme.current.primaryColor
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 170.dp)
            .clip(shape)
            .background((if (dark) Color(0xFF101217) else Color(0xFFF1F2F6)).copy(alpha = 0.6f))
            .border(0.8.dp, vxFg().copy(alpha = 0.07f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                Text(text = processingText, color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.sp)
            }
        } else {
            Text(text = "Hasil akan tampil di sini", color = vxSub().copy(alpha = 0.8f), fontFamily = SoftSansFont, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun ToolActionBar(enabled: Boolean, label: String, hint: String, onClick: () -> Unit) {
    val dark = vxDark()
    val soft = LocalSoftTheme.current
    val accent = LocalAppLogoTheme.current.primaryColor
    val onAccent = if (accent.luminance() > 0.5f) Color(0xFF0A0B0E) else Color.White
    val disabledBg = if (dark) Color(0xFF171A21) else Color(0xFFE6E8EE)
    val line = vxFg().copy(alpha = 0.08f)
    val bottomPad = maxOf(LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding(), 12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (soft) Color.Transparent else MaterialTheme.colorScheme.background)
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPad),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (enabled) accent else disabledBg)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (enabled) onAccent else vxSub(),
                fontFamily = SoftDisplayFont, fontWeight = FontWeight.Bold, fontSize = 16.sp
            )
        }
        if (hint.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint, color = vxSub(), fontFamily = SoftMonoFont, fontSize = 11.sp,
                textAlign = TextAlign.Center, maxLines = 2
            )
        }
    }
}


/** Kartu Liquid Glass alat: ikon kaca, judul, deskripsi singkat, efek tekan spring. */
@Composable
private fun ToolGlassCard(tool: ToolDef, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "toolCardPress"
    )
    Column(
        modifier = modifier
            .height(146.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Color(0xFF0D0F14).copy(alpha = 0.90f))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.04f), Color.Transparent)))
            .border(
                0.9.dp,
                Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), Color.White.copy(alpha = 0.04f))),
                shape
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.55f)))),
            contentAlignment = Alignment.Center
        ) {
            ToolGroupGlyph(tool.group, Color.White, Modifier.size(21.dp))
        }
        Column {
            Text(
                text = tool.title,
                color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = tool.desc,
                color = vxSub(), fontFamily = SoftSansFont, fontSize = 11.5.sp, lineHeight = 15.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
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
