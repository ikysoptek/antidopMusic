package com.antidop.music.ui.screens.wrapped

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antidop.music.R
import com.antidop.music.db.entities.Artist
import com.antidop.music.db.entities.SongWithStats
import com.antidop.music.ui.theme.SoftDisplayFont
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val StudioBgTop = Color(0xFFFAF9F6)
private val StudioBgBot = Color(0xFFECEBE6)
private val StudioInk = Color(0xFF14161A)
private val StudioMuted = Color(0xFF6B7280)
private val StudioEmerald = Color(0xFF16A34A)
private val StudioNeonGreen = Color(0xFF1ED760)
private val StudioIndigo = Color(0xFF4F46E5)

private fun fmtNum(v: Long): String = NumberFormat.getIntegerInstance(Locale("id", "ID")).format(v)
private fun fmtNum(v: Int): String = NumberFormat.getIntegerInstance(Locale("id", "ID")).format(v)
private fun currentYearInt(): Int = Calendar.getInstance().get(Calendar.YEAR)
private fun topPercentLabel(minutes: Long): String = when {
    minutes >= 30_000L -> "1%"
    minutes >= 15_000L -> "2%"
    minutes >= 5_000L -> "5%"
    minutes >= 1_000L -> "10%"
    else -> "15%"
}

private fun sTitle(s: SongWithStats): String = s.title
private fun sThumb(s: SongWithStats): String? = s.thumbnailUrl
private fun sArtist(s: SongWithStats): String = s.artistName.orEmpty().ifBlank { "Antidop Musik" }
private fun artistThumb(a: Artist?, fallbacks: Map<String, String>): String? {
    if (a == null) return null
    val direct = a.artist.thumbnailUrl
    return if (!direct.isNullOrBlank()) direct else fallbacks[a.id]
}

@Composable
private fun StudioLightBackdrop(modifier: Modifier = Modifier, darkWave: Boolean = false, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize().background(Brush.radialGradient(listOf(StudioBgTop, StudioBgBot), radius = 1600f))) {
        content()
        MiniWaveformFooter(
            color = if (darkWave) Color.White.copy(alpha = 0.55f) else StudioInk.copy(alpha = 0.45f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp)
        )
    }
}

@Composable
private fun MiniWaveformFooter(color: Color, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "wf")
    val phase by inf.animateFloat(0f, (2f * PI).toFloat(), infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "wfP")
    Canvas(modifier = modifier.width(120.dp).height(18.dp)) {
        val bars = 27; val step = size.width / bars; val midY = size.height / 2f
        for (i in 0 until bars) {
            val d = 1f - abs(i - bars / 2f) / (bars / 2f)
            val h = (2.5f + d * d * (0.25f + 0.75f * abs(sin(phase + i * 0.55f))) * (size.height * 0.85f)).coerceAtMost(size.height)
            val x = i * step + step / 2f
            drawLine(color, Offset(x, midY - h / 2f), Offset(x, midY + h / 2f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun SpinningVinylDisc(sizeDp: Dp, centerThumbUrl: String?, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "vSpin")
    val deg by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "vDeg")
    Box(modifier = modifier.size(sizeDp).graphicsLayer { rotationZ = deg }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Brush.sweepGradient(listOf(Color(0xFF0A0B0E), Color(0xFF23262F), Color(0xFF0B0C10), Color(0xFF282C36), Color(0xFF0A0B0E))), r, c)
            for (k in 1..6) drawCircle(Color.White.copy(alpha = 0.08f), r * (0.42f + k * 0.085f), c, style = Stroke(1.dp.toPx()))
            drawCircle(Color(0xFF1E293B), r * 0.34f, c)
        }
        if (!centerThumbUrl.isNullOrBlank()) {
            AsyncImage(model = centerThumbUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(sizeDp * 0.32f).clip(CircleShape).border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape))
        }
        Box(modifier = Modifier.size(sizeDp * 0.08f).clip(CircleShape).background(Color(0xFF0A0B0E)))
    }
}

@Composable
fun Wrapped3DIntroSlide(state: WrappedState, isVisible: Boolean) {
    val year = remember { currentYearInt() }
    val inf = rememberInfiniteTransition(label = "s1")
    val floatY by inf.animateFloat(-6f, 6f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "fy")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "s1e")
    StudioLightBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp).graphicsLayer {
                alpha = enter; scaleX = 0.90f + 0.10f * enter; scaleY = 0.90f + 0.10f * enter; translationY = floatY
            },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(116.dp).shadow(22.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF10131C)).border(2.dp, Color.White, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(painterResource(R.drawable.antidop_icon), contentDescription = "Antidop Musik", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(22.dp))
            Text("My Antidop\nWrapped", fontFamily = SoftDisplayFont, fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, color = StudioInk, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold)) { append("${fmtNum(state.totalMinutes)} Menit") }
                    append(", Top ${topPercentLabel(state.totalMinutes)} Global")
                },
                fontSize = 15.sp, color = StudioInk.copy(alpha = 0.85f), textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text("WRAPPED $year  ·  ANTIDOP MUSIC", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.4.sp, color = StudioMuted)
        }
    }
}

@Composable
fun Wrapped3DAlbumWallSlide(state: WrappedState, isVisible: Boolean) {
    val thumbs = remember(state.topSongs) { state.topSongs.mapNotNull { sThumb(it) }.distinct().ifEmpty { listOf("") } }
    val inf = rememberInfiniteTransition(label = "wall")
    val sway by inf.animateFloat(-3.5f, 3.5f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sw")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(800, easing = FastOutSlowInEasing), label = "wE")
    StudioLightBackdrop {
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                cameraDistance = 14f * density; rotationX = 16f + sway * 0.4f; rotationY = -14f + sway * 0.6f; rotationZ = -7f
                scaleX = 0.92f + 0.14f * enter; scaleY = 0.92f + 0.14f * enter; alpha = enter
            },
            contentAlignment = Alignment.Center
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in 0 until 5) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (col in 0 until 4) {
                            val url = thumbs[(row * 4 + col) % thumbs.size]
                            val isHero = (row == 1 || row == 2) && (col == 1 || col == 2)
                            Box(
                                modifier = Modifier.size(if (isHero) 96.dp else 78.dp)
                                    .graphicsLayer { alpha = if (isHero) 1f else 0.34f }
                                    .shadow(if (isHero) 22.dp else 2.dp, RoundedCornerShape(12.dp))
                                    .clip(RoundedCornerShape(12.dp)).background(Color(0xFF1D2028))
                            ) {
                                if (url.isNotBlank()) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else Image(painterResource(R.drawable.antidop_icon), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Wrapped3DMinutesSlide(state: WrappedState, isGlobalRankSlide: Boolean, isVisible: Boolean) {
    val year = remember { currentYearInt() }
    val thumbs = remember(state.topSongs) { state.topSongs.mapNotNull { sThumb(it) }.distinct() }
    val inf = rememberInfiniteTransition(label = "m3d")
    val drift by inf.animateFloat(-8f, 8f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "dr")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(650, easing = FastOutSlowInEasing), label = "me")
    val topPct = topPercentLabel(state.totalMinutes)
    val topArtistNames = remember(state.topArtists) { state.topArtists.take(3).joinToString(" · ") { it.artist.name }.ifBlank { "Antidop Musik" } }
    StudioLightBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
            listOf(
                Alignment.TopStart to Pair(24.dp, 88.dp), Alignment.TopEnd to Pair((-18).dp, 128.dp),
                Alignment.BottomStart to Pair(18.dp, (-110).dp), Alignment.BottomEnd to Pair((-16).dp, (-90).dp)
            ).forEachIndexed { idx, (align, off) ->
                val url = thumbs.getOrNull(idx)
                Box(
                    modifier = Modifier.align(align).offset(off.first, off.second + (drift * (if (idx % 2 == 0) 0.7f else -0.7f)).dp)
                        .size(if (idx % 2 == 0) 64.dp else 56.dp)
                        .graphicsLayer { rotationZ = if (idx % 2 == 0) -12f else 11f; alpha = 0.78f * enter }
                        .clip(RoundedCornerShape(10.dp)).blur(if (idx == 0 || idx == 3) 2.dp else 0.dp).background(Color(0xFF1F2430))
                ) { if (!url.isNullOrBlank()) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 28.dp, top = 160.dp)
                    .graphicsLayer { cameraDistance = 14f * density; rotationY = 12f; rotationZ = -4f; translationY = drift * 0.5f; alpha = enter }
                    .shadow(12.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(fmtNum(state.uniqueArtistCount), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = StudioInk)
                Text("artis didengarkan", fontSize = 10.sp, color = StudioMuted)
            }
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 26.dp, bottom = 165.dp)
                    .graphicsLayer { cameraDistance = 14f * density; rotationY = -12f; rotationZ = 3f; translationY = -drift * 0.5f; alpha = enter }
                    .shadow(12.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text("Antidop Musik • #1 Vibe", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = StudioInk)
                Text(topArtistNames, fontSize = 9.5.sp, color = StudioMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp).graphicsLayer {
                    cameraDistance = 14f * density; rotationX = 5f; rotationY = if (isGlobalRankSlide) -8f else 7f
                    rotationZ = if (isGlobalRankSlide) -2f else 1.5f; scaleX = 0.90f + 0.10f * enter; scaleY = 0.90f + 0.10f * enter; alpha = enter
                },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("antidopmusic.app/wrapped", fontSize = 10.5.sp, color = StudioMuted.copy(alpha = 0.8f), letterSpacing = 0.8.sp)
                Spacer(Modifier.height(14.dp))
                if (!isGlobalRankSlide) {
                    Text("${fmtNum(state.totalMinutes)} menit", fontSize = 36.sp, fontWeight = FontWeight.Black, color = StudioInk, textAlign = TextAlign.Center)
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = StudioEmerald, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold)) { append("mendengarkan ") }
                        withStyle(SpanStyle(color = StudioInk, fontWeight = FontWeight.Black)) { append("di $year") }
                    }, fontSize = 28.sp, textAlign = TextAlign.Center)
                } else {
                    Text("Top $topPct pendengar", fontSize = 34.sp, fontWeight = FontWeight.Black, color = StudioInk, textAlign = TextAlign.Center)
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = StudioEmerald, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold)) { append("melampaui ") }
                        withStyle(SpanStyle(color = StudioInk, fontWeight = FontWeight.Black)) { append("${fmtNum(state.uniqueSongCount)} lagu unik") }
                    }, fontSize = 24.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun Wrapped3DTop5SongsSlide(state: WrappedState, isVisible: Boolean) {
    val year = remember { currentYearInt() }
    val songs = remember(state.topSongs) { state.topSongs.take(5) }
    val inf = rememberInfiniteTransition(label = "t5")
    val pan by inf.animateFloat(-3.5f, 3.5f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pan")
    val activeCycle by inf.animateFloat(0f, 5f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "cyc")
    val activeRow = activeCycle.toInt().coerceIn(0, (songs.size - 1).coerceAtLeast(0))
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(650), label = "t5e")
    Box(
        modifier = Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF102819), Color(0xFF060A07)), radius = 1200f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).graphicsLayer {
                cameraDistance = 14f * density; rotationX = 8f; rotationY = 12f + pan * 0.5f; rotationZ = -4.5f + pan * 0.25f
                scaleX = 0.94f + 0.08f * enter; scaleY = 0.94f + 0.08f * enter; alpha = enter
            }.clip(RoundedCornerShape(24.dp)).background(Color(0xE60B120E)).border(1.dp, StudioNeonGreen.copy(alpha = 0.28f), RoundedCornerShape(24.dp)).padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.antidop_icon), null, modifier = Modifier.size(22.dp).clip(CircleShape))
                Box(Modifier.clip(CircleShape).background(StudioNeonGreen.copy(alpha = 0.16f)).border(1.dp, StudioNeonGreen, CircleShape).padding(horizontal = 10.dp, vertical = 3.dp)) {
                    Text("Following", color = StudioNeonGreen, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                Text("Antidop Musik · Wrapped $year", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("Popular", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            songs.forEachIndexed { idx, song ->
                val isHl = idx == activeRow || idx < 2
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (idx == activeRow) "ılı" else "${idx + 1}", color = if (isHl) StudioNeonGreen else Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                    AsyncImage(sThumb(song), null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.1f)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sTitle(song), color = if (isHl) StudioNeonGreen else Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sArtist(song), color = Color.White.copy(alpha = 0.58f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        MiniWaveformFooter(Color.White.copy(alpha = 0.55f), Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp))
    }
}

@Composable
fun Wrapped3DSocialCardSlide(state: WrappedState, isVisible: Boolean) {
    val year = remember { currentYearInt() }
    val inf = rememberInfiniteTransition(label = "soc")
    val tilt by inf.animateFloat(-3f, 3f, infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "st")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(700), label = "se")
    val heroThumb = artistThumb(state.topArtists.firstOrNull(), state.artistFallbackThumbs) ?: state.topSongs.firstOrNull()?.let { sThumb(it) }
    StudioLightBackdrop {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.fillMaxWidth(0.84f).graphicsLayer {
                    cameraDistance = 15f * density; rotationX = 5f; rotationY = -12f + tilt; rotationZ = -2.5f
                    scaleX = 0.90f + 0.10f * enter; scaleY = 0.90f + 0.10f * enter; alpha = enter
                }.shadow(26.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painterResource(R.drawable.antidop_icon), null, modifier = Modifier.size(28.dp).clip(CircleShape))
                        Column {
                            Text("Antidop Musik", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = StudioInk)
                            Text("Antidop Wrapped $year", fontSize = 9.5.sp, color = StudioMuted)
                        }
                    }
                    Text("•••", color = StudioMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF422C24), Color(0xFF1A1412), Color(0xFF0C0D10)))).padding(14.dp)
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AsyncImage(heroThumb, null, contentScale = ContentScale.Crop, modifier = Modifier.size(112.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.1f)))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Artis Teratas", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
                            state.topArtists.take(5).forEachIndexed { idx, a -> Text("${idx + 1} ${a.artist.name}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Lagu Teratas", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
                            state.topSongs.take(5).forEachIndexed { idx, s -> Text("${idx + 1} ${sTitle(s)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Menit", fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.65f)); Text(fmtNum(state.totalMinutes), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF8A65)) }
                        Column(horizontalAlignment = Alignment.End) { Text("Lagu Unik", fontSize = 8.5.sp, color = Color.White.copy(alpha = 0.65f)); Text(fmtNum(state.uniqueSongCount), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF8A65)) }
                    }
                    Text("ANTIDOP MUSIC  ·  WRAPPED $year", fontSize = 8.sp, letterSpacing = 1.4.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.End).padding(top = 6.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.favorite), null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                        Icon(painterResource(R.drawable.share), null, tint = StudioInk, modifier = Modifier.size(17.dp))
                    }
                    Text("Antidop Musik", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StudioMuted)
                }
                Text("${fmtNum(state.totalMinutes)} menit mendengarkan · Top ${topPercentLabel(state.totalMinutes)} global", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = StudioInk, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun HolographicArtistCard(artist: Artist?, thumb: String?, rankText: String, modifier: Modifier = Modifier) {
    val year = remember { currentYearInt() }
    Column(
        modifier = modifier.shadow(18.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFF3F4F6), Color(0xFFC7D2FE), Color(0xFF6366F1), Color(0xFF4338CA))))
            .border(1.2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(18.dp)).padding(10.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1E1B4B)), contentAlignment = Alignment.Center) {
            if (!thumb.isNullOrBlank()) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Image(painterResource(R.drawable.antidop_icon), null, modifier = Modifier.size(48.dp).clip(CircleShape))
        }
        Spacer(Modifier.height(8.dp))
        Text(artist?.artist?.name ?: "Antidop Artist", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TOP $rankText", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
            Text("$year WRAPPED", fontSize = 8.sp, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

@Composable
fun Wrapped3DArtistsRevealIntroSlide(state: WrappedState, isVisible: Boolean) {
    val inf = rememberInfiniteTransition(label = "ar")
    val fy by inf.animateFloat(-7f, 7f, infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "afy")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(650), label = "ae")
    val a1 = state.topArtists.getOrNull(0); val a2 = state.topArtists.getOrNull(1)
    StudioLightBackdrop {
        Box(Modifier.fillMaxSize()) {
            HolographicArtistCard(a1, artistThumb(a1, state.artistFallbackThumbs), "#1",
                Modifier.align(Alignment.TopStart).padding(start = 26.dp, top = 120.dp).width(126.dp).graphicsLayer { rotationZ = -10f; translationY = fy; alpha = 0.78f * enter })
            HolographicArtistCard(a2, artistThumb(a2, state.artistFallbackThumbs), "#2",
                Modifier.align(Alignment.BottomEnd).padding(end = 26.dp, bottom = 110.dp).width(126.dp).graphicsLayer { rotationZ = 8f; translationY = -fy; alpha = 0.85f * enter })
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp).graphicsLayer { alpha = enter; scaleX = 0.90f + 0.10f * enter; scaleY = 0.90f + 0.10f * enter },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.shadow(14.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.95f)).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(artistThumb(a1, state.artistFallbackThumbs), null, contentScale = ContentScale.Crop, modifier = Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFE5E7EB)))
                    Column {
                        Text("Antidop Musik · Top 0,05%", fontSize = 9.5.sp, color = StudioMuted)
                        Text("${a1?.artist?.name ?: "Artis Teratas"} · ${fmtNum(state.uniqueArtistCount)} Artis", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Image(painterResource(R.drawable.antidop_icon), null, modifier = Modifier.size(20.dp).clip(CircleShape))
                }
                Spacer(Modifier.height(26.dp))
                Text("${fmtNum(state.uniqueArtistCount)} Artis,", fontSize = 36.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold, color = StudioEmerald)
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = StudioInk, fontWeight = FontWeight.Black)) { append("lima ") }
                    withStyle(SpanStyle(color = StudioIndigo, fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold)) { append("teratasmu") }
                }, fontSize = 32.sp)
                Text("TERUNGKAP.", fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, color = StudioInk)
            }
        }
    }
}

@Composable
fun Wrapped3DHoloCardsSlide(state: WrappedState, isVisible: Boolean) {
    val inf = rememberInfiniteTransition(label = "holo")
    val sway by inf.animateFloat(-4f, 4f, infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hsw")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(700), label = "he")
    val a1 = state.topArtists.getOrNull(0); val a2 = state.topArtists.getOrNull(1); val a3 = state.topArtists.getOrNull(2)
    StudioLightBackdrop {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(310.dp).graphicsLayer { cameraDistance = 14f * density; rotationY = sway; alpha = enter }, contentAlignment = Alignment.Center) {
                HolographicArtistCard(a2, artistThumb(a2, state.artistFallbackThumbs), "#2", Modifier.offset((-118).dp, 12.dp).width(134.dp).graphicsLayer { rotationY = 22f; rotationZ = -6f; alpha = 0.86f })
                HolographicArtistCard(a3, artistThumb(a3, state.artistFallbackThumbs), "#3", Modifier.offset(124.dp, 14.dp).width(134.dp).graphicsLayer { rotationY = -22f; rotationZ = 6f; alpha = 0.82f })
                SpinningVinylDisc(178.dp, artistThumb(a1, state.artistFallbackThumbs), Modifier.offset(x = 84.dp))
                HolographicArtistCard(a1, artistThumb(a1, state.artistFallbackThumbs), "#1", Modifier.width(196.dp).graphicsLayer { rotationX = 4f; rotationY = -6f + sway * 0.5f })
            }
            Spacer(Modifier.height(22.dp))
            Text(a1?.artist?.name ?: "Artis Teratas", fontSize = 32.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Black, color = StudioIndigo, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = StudioInk, fontWeight = FontWeight.Bold)) { append("Top ") }
                withStyle(SpanStyle(color = StudioEmerald, fontWeight = FontWeight.Black)) { append("0,05% ") }
                withStyle(SpanStyle(color = StudioInk, fontWeight = FontWeight.Bold)) { append("pendengar · Antidop Musik") }
            }, fontSize = 18.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun Wrapped3DVinylSleeveSlide(state: WrappedState, isVisible: Boolean) {
    val year = remember { currentYearInt() }
    val inf = rememberInfiniteTransition(label = "vs")
    val sway by inf.animateFloat(-3f, 3f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "vsw")
    val enter by animateFloatAsState(if (isVisible) 1f else 0f, tween(700), label = "vse")
    val top1 = state.topArtists.firstOrNull()
    val thumb = artistThumb(top1, state.artistFallbackThumbs) ?: state.topSongs.firstOrNull()?.let { sThumb(it) }
    val topPct = topPercentLabel(state.totalMinutes)
    StudioLightBackdrop {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 112.dp).fillMaxWidth().graphicsLayer { rotationZ = -6f; scaleX = 1.15f }.background(Color.White.copy(alpha = 0.85f)).padding(vertical = 6.dp)) {
                Text("ANTIDOP MUSIC  ·  WRAPPED $year  ·  ${fmtNum(state.totalMinutes)} MENIT  ·  TOP $topPct GLOBAL", fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = StudioMuted, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp).fillMaxWidth().graphicsLayer { rotationZ = 5.5f; scaleX = 1.15f }.background(Color.White.copy(alpha = 0.85f)).padding(vertical = 6.dp)) {
                Text(state.topArtists.take(5).mapIndexed { i, a -> "#${i + 1} ${a.artist.name.uppercase()}" }.joinToString("  ·  ").ifBlank { "ANTIDOP MUSIC WRAPPED $year" }, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = StudioMuted, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp).graphicsLayer { cameraDistance = 14f * density; rotationX = 4f; rotationY = sway; scaleX = 0.92f + 0.08f * enter; scaleY = 0.92f + 0.08f * enter; alpha = enter },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Image(painterResource(R.drawable.antidop_icon), null, modifier = Modifier.size(16.dp).clip(CircleShape))
                            Text("My Antidop", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StudioMuted)
                        }
                        Text("WRAPPED\n$year", fontSize = 24.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, color = StudioInk)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(fmtNum(state.totalMinutes), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = StudioEmerald)
                        Text("TOP $topPct\nGLOBAL", fontSize = 20.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, color = StudioInk, textAlign = TextAlign.End)
                        Text("Antidop Musik", fontSize = 10.sp, color = StudioMuted)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(235.dp), contentAlignment = Alignment.CenterStart) {
                    SpinningVinylDisc(200.dp, thumb, Modifier.align(Alignment.CenterEnd).offset(x = (-10).dp))
                    Box(Modifier.size(216.dp).shadow(22.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Color(0xFF15171E))) {
                        if (!thumb.isNullOrBlank()) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))))
                        Box(Modifier.align(Alignment.TopEnd).size(86.dp)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val corner = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); close() }
                                drawPath(corner, Brush.linearGradient(listOf(Color(0xFFE5E7EB), Color.White)))
                                val fold = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                                drawPath(fold, Brush.linearGradient(listOf(Color(0xFF9CA3AF), Color(0xFFD1D5DB))))
                            }
                            Column(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 6.dp), horizontalAlignment = Alignment.End) {
                                Text("0,05%", fontSize = 11.sp, fontWeight = FontWeight.Black, color = StudioInk)
                                Text("ANTIDOP", fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = StudioIndigo)
                            }
                        }
                        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                            Text("#1 ARTIST · ANTIDOP MUSIC", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.78f))
                            Text((top1?.artist?.name ?: "ANTIDOP ARTIST").uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
