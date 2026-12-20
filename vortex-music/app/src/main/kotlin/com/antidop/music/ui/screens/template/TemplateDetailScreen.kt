/*
 * Antidop Musik (C) 2026 - Detail template: pratinjau video asli, info slot, lagu, terkait.
 */
package com.antidop.music.ui.screens.template

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.TemplateDetail
import com.antidop.music.template.TemplateViralScraper
import java.net.URLEncoder

private val Lime = Color(0xFFC8F542)

private fun downloadPreview(context: Context, url: String, name: String) {
    runCatching {
        val req = DownloadManager.Request(Uri.parse(url))
            .setMimeType("video/mp4")
            .setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MOVIES, "Antidop Template/$name")
        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        Toast.makeText(context, "Mengunduh $name", Toast.LENGTH_SHORT).show()
    }.onFailure { Toast.makeText(context, "Gagal memulai unduhan", Toast.LENGTH_SHORT).show() }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TemplateDetailScreen(navController: NavController, templateId: String) {
    val context = LocalContext.current
    var reload by remember { mutableStateOf(0) }
    val detail by produceState<TemplateDetail?>(initialValue = null, templateId, reload) {
        value = runCatching { TemplateViralScraper.detail(templateId) }.getOrNull()
    }
    var loadedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(detail) { if (detail != null) loadedOnce = true }
    var muted by remember { mutableStateOf(true) }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.popBackStack() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                "Detail template", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp)
            )
        }
        val d = detail
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Lime)
                    Spacer(Modifier.height(12.dp))
                    Text("Memuat template #$templateId…", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(Lime).clickable {
                            navController.navigate("template_web/" + URLEncoder.encode("${TemplateViralScraper.BASE}/t/$templateId", "UTF-8"))
                        }.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) { Text("Buka halaman template", color = Color(0xFF16200A), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Spacer(Modifier.height(8.dp))
                    Text("Coba lagi", color = Lime, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { reload++ }.padding(8.dp))
                }
            }
            return@Column
        }
        val t = d.item
        val ratio = if (t.width != null && t.height != null && t.height > 0) t.width.toFloat() / t.height else 9f / 16f
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = bottomPad + 24.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(0.4f, 1.8f)).clip(RoundedCornerShape(22.dp)).background(Color.Black)
            ) {
                AsyncImage(model = t.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(t.previewUrl))
                            setOnPreparedListener { mp -> mp.isLooping = true; mp.setVolume(0f, 0f); start() }
                        }
                    },
                    update = { v ->
                        runCatching { v.setOnPreparedListener { mp -> mp.isLooping = true; val vol = if (muted) 0f else 1f; mp.setVolume(vol, vol); v.start() } }
                    }
                )
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(10.dp).size(38.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)).clickable { muted = !muted },
                    contentAlignment = Alignment.Center
                ) { Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                t.title.ifBlank { "Template #${t.id}" }, color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp, fontWeight = FontWeight.ExtraBold
            )
            Text(
                "oleh ${d.author}" + (d.tiktokUsername?.let { "  •  @$it" } ?: ""),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f), fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            val chips = buildList {
                add(t.appLabel)
                if (t.tier.isNotBlank()) add(t.tier.uppercase())
                if (t.ai) add("AI")
                t.slots?.takeIf { it > 0 }?.let { add("$it slot foto") }
                fmtDuration(t.durationS)?.let { add(it) }
                if (t.width != null && t.height != null) add("${t.width}×${t.height}") else if (t.ratio.isNotBlank()) add(t.ratio)
            }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chips.forEach { c ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text(c, color = MaterialTheme.colorScheme.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Lime)
                        .clickable { navController.navigate("template_web/" + URLEncoder.encode(t.pageUrl, "UTF-8")) }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF16200A))
                    Spacer(Modifier.width(6.dp))
                    Text("Pakai template", color = Color(0xFF16200A), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
                        .clickable { downloadPreview(context, t.previewUrl, "template-${t.id}.mp4") }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.width(6.dp))
                    Text("Pratinjau", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            if (d.songs.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Lagu", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                d.songs.forEach { s ->
                    Text("• $s", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
            if (d.related.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Template terkait", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(d.related) { r ->
                        Box(
                            Modifier.width(120.dp).aspectRatio(0.62f).clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                                .clickable { navController.navigate("template_detail/" + URLEncoder.encode(r.id, "UTF-8")) }
                        ) {
                            AsyncImage(model = r.coverUrl, contentDescription = r.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
                            Text(
                                r.title.ifBlank { "#${r.id}" }, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
