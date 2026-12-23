/**
 * Antidop Musik Project (C) 2026
 *
 * Layar tool "Video Koran": hook kuning tetap di tengah, halaman koran strobe
 * di belakangnya (konsep "Newspaper Typography" — creator Razeerh, di-port
 * native Kotlin). Render 576x1024, 30 fps, ±21 detik, tersimpan ke Galeri.
 * Cooldown mengikuti gate Tools yang sama (RateLimiter, developer bebas).
 */
package com.antidop.music.tools.koran

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.constants.SongSortType
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyricvideo.LyricVideoShareUtils
import com.antidop.music.tools.RateLimiter
import com.antidop.music.tools.ToolActionBar
import com.antidop.music.tools.ToolSource
import com.antidop.music.tools.VxCard
import com.antidop.music.tools.VxChip
import com.antidop.music.tools.VxHeader
import com.antidop.music.tools.VxScreen
import com.antidop.music.tools.rememberToolAccountEmails
import com.antidop.music.tools.toolsHairline
import com.antidop.music.tools.toolsTileBg
import com.antidop.music.tools.vxFg
import com.antidop.music.tools.vxSub
import com.antidop.music.ui.theme.SoftMonoFont
import com.antidop.music.ui.theme.SoftSansFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class KoranSourceKind { CURRENT, DOWNLOAD, FILE }

@Composable
fun VideoKoranScreen(navController: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val accountEmails = rememberToolAccountEmails()
    val isDev = RateLimiter.isDeveloperAny(accountEmails)

    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState()
        ?: remember { mutableStateOf(null) })
    val lyricsEntity: com.antidop.music.db.entities.LyricsEntity? by
        (playerConnection?.currentLyrics?.collectAsState(initial = null)
            ?: remember { mutableStateOf(null) })
    val downloads by remember(database) {
        database.downloadedSongs(SongSortType.CREATE_DATE, true)
    }.collectAsState(initial = emptyList())

    var hook by remember { mutableStateOf("") }
    var hookEdited by remember { mutableStateOf(false) }
    var sourceKind by remember { mutableStateOf(KoranSourceKind.CURRENT) }
    var selectedDownloadId by remember { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }

    var rendering by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var resultUri by remember { mutableStateOf<Uri?>(null) }
    var renderJob by remember { mutableStateOf<Job?>(null) }
    var cooldown by remember { mutableLongStateOf(0L) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }

    // Default hook: baris lirik yang sedang berjalan (bila ada), selama belum diedit pengguna.
    LaunchedEffect(lyricsEntity, mediaMetadata?.id) {
        if (hookEdited) return@LaunchedEffect
        val raw = lyricsEntity?.lyrics?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val posMs = runCatching { playerConnection?.player?.currentPosition ?: 0L }.getOrDefault(0L)
        val line = withContext(Dispatchers.Default) {
            val entries = runCatching { LyricsUtils.parseLyrics(raw) }.getOrDefault(emptyList())
                .filter { it.text.isNotBlank() }
            (entries.lastOrNull { it.time <= posMs } ?: entries.firstOrNull())?.text?.trim()
        }
        if (!line.isNullOrBlank() && !hookEdited) hook = line.take(140)
    }

    // Pratinjau frame tengah, diperbarui saat hook berubah (debounce).
    LaunchedEffect(hook) {
        delay(350)
        preview = withContext(Dispatchers.Default) {
            runCatching { KoranRenderer.previewBitmap(hook) }.getOrNull()
        }
    }

    LaunchedEffect(accountEmails, rendering) {
        while (true) {
            cooldown = RateLimiter.remainingMs(ctx, ToolSource.SCRAPER, accountEmails)
            if (cooldown <= 0L && !rendering) break
            delay(500)
        }
    }

    DisposableEffect(Unit) {
        onDispose { renderJob?.cancel() }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedName = runCatching {
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (ni >= 0) c.getString(ni) else null
                    } else null
                }
            }.getOrNull() ?: "File audio terpilih"
        }
    }

    fun startRender() {
        error = null
        resultUri = null
        if (hook.isBlank()) {
            error = "Isi teks hook dulu ya."
            return
        }
        val current = mediaMetadata
        when (sourceKind) {
            KoranSourceKind.CURRENT -> if (current == null) {
                error = "Tidak ada lagu yang sedang diputar. Putar lagu dulu, atau pilih unduhan/file audio."
                return
            }
            KoranSourceKind.DOWNLOAD -> if (selectedDownloadId == null) {
                error = "Pilih lagu dari daftar unduhan dulu ya."
                return
            }
            KoranSourceKind.FILE -> if (pickedUri == null) {
                error = "Pilih file audio dulu ya."
                return
            }
        }
        if (RateLimiter.remainingMs(ctx, ToolSource.SCRAPER, accountEmails) > 0) return
        RateLimiter.mark(ctx, ToolSource.SCRAPER, accountEmails)
        rendering = true
        progress = 0f
        status = "Menyiapkan…"
        renderJob = scope.launch {
            try {
                val audio: KoranAudioSource = when (sourceKind) {
                    KoranSourceKind.FILE -> KoranAudioSource.FromUri(pickedUri!!)
                    KoranSourceKind.CURRENT, KoranSourceKind.DOWNLOAD -> {
                        val mediaId = if (sourceKind == KoranSourceKind.CURRENT) current!!.id else selectedDownloadId!!
                        val startMs = if (sourceKind == KoranSourceKind.CURRENT) {
                            val pos = runCatching { playerConnection?.player?.currentPosition ?: 0L }.getOrDefault(0L)
                            val durMs = (current?.duration?.toLong() ?: 0L) * 1000L
                            if (durMs > 21_000L) pos.coerceIn(0L, durMs - 21_000L) else 0L
                        } else 0L
                        status = "Menyiapkan audio lagu…"
                        val clip = try {
                            LyricVideoShareUtils.resolveAudioClip(
                                context = ctx,
                                mediaId = mediaId,
                                startTimeMs = startMs,
                                durationMs = 21_000L,
                                downloadCache = runCatching { playerConnection?.service?.downloadCache }.getOrNull(),
                                playerCache = runCatching { playerConnection?.service?.playerCache }.getOrNull(),
                                onProgress = { msg, frac ->
                                    status = msg
                                    progress = frac * 0.08f
                                },
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            throw KoranException(
                                "Audio lagu tidak bisa disiapkan (${e.message ?: "gagal mengunduh"}). " +
                                    "Coba lagi, atau pakai file audio dari perangkat."
                            )
                        }
                        KoranAudioSource.FromFile(clip)
                    }
                }
                val uri = KoranEncoder.render(ctx, hook, audio) { p, label ->
                    progress = p
                    status = label
                }
                resultUri = uri
                status = "Tersimpan di Galeri • Movies/Antidop Koran"
                Toast.makeText(ctx, "Video Koran tersimpan di Galeri", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                status = "Render dibatalkan."
                progress = 0f
            } catch (e: KoranException) {
                error = e.message
                status = ""
            } catch (e: Exception) {
                error = "Render gagal (${e.message ?: e.javaClass.simpleName}). Coba lagi ya."
                status = ""
            } finally {
                rendering = false
                renderJob = null
            }
        }
    }

    val waitSec = (cooldown + 999) / 1000
    val canRender = !rendering && cooldown <= 0L

    VxScreen {
        VxHeader("Video Koran", "Hook kuning • koran strobe • ±21 detik", onBack = { navController.popBackStack() })
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Pratinjau frame tengah
            item(key = "preview") {
                Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                    val bmp = preview
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Pratinjau Video Koran",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, toolsHairline(), RoundedCornerShape(18.dp)),
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(toolsTileBg()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Menyiapkan pratinjau…", color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Teks hook
            item(key = "hook") {
                Column {
                    KoranLabel("Teks hook (tetap di tengah, highlight kuning)")
                    Spacer(Modifier.height(8.dp))
                    VxCard(Modifier.fillMaxWidth()) {
                        Box(Modifier.padding(16.dp).heightIn(min = 64.dp)) {
                            if (hook.isEmpty()) {
                                Text(
                                    "Tulis hook kamu di sini…",
                                    color = vxSub().copy(alpha = 0.7f),
                                    fontFamily = SoftSansFont, fontSize = 15.sp,
                                )
                            }
                            BasicTextField(
                                value = hook,
                                onValueChange = {
                                    hook = it.take(200)
                                    hookEdited = true
                                },
                                textStyle = TextStyle(
                                    color = vxFg(), fontFamily = SoftSansFont,
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                ),
                                cursorBrush = SolidColor(Color(0xFFFFD60A)),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // Pilihan musik
            item(key = "source") {
                Column {
                    KoranLabel("Musik")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VxChip("Lagu Diputar", sourceKind == KoranSourceKind.CURRENT) { sourceKind = KoranSourceKind.CURRENT }
                        VxChip("Unduhan", sourceKind == KoranSourceKind.DOWNLOAD) { sourceKind = KoranSourceKind.DOWNLOAD }
                        VxChip("File Audio", sourceKind == KoranSourceKind.FILE) { sourceKind = KoranSourceKind.FILE }
                    }
                    Spacer(Modifier.height(10.dp))
                    when (sourceKind) {
                        KoranSourceKind.CURRENT -> VxCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                val cur = mediaMetadata
                                if (cur != null) {
                                    Text(
                                        cur.title, color = vxFg(), fontFamily = SoftSansFont,
                                        fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        cur.artists.joinToString { it.name }.ifBlank { "Antidop Musik" } +
                                            " • diambil dari posisi putar sekarang",
                                        color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        "Tidak ada lagu yang sedang diputar.",
                                        color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.5.sp,
                                    )
                                }
                            }
                        }
                        KoranSourceKind.FILE -> VxCard(Modifier.fillMaxWidth(), onClick = { picker.launch("audio/*") }) {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    if (pickedUri == null) "Pilih file audio…" else pickedName,
                                    color = vxFg(), fontFamily = SoftSansFont,
                                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (pickedUri == null) "MP3 / M4A / WAV dari perangkat" else "Ketuk untuk ganti file • diambil dari awal",
                                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                                )
                            }
                        }
                        KoranSourceKind.DOWNLOAD -> {
                            if (downloads.isEmpty()) {
                                VxCard(Modifier.fillMaxWidth()) {
                                    Text(
                                        "Belum ada lagu unduhan di app.",
                                        color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.5.sp,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (sourceKind == KoranSourceKind.DOWNLOAD && downloads.isNotEmpty()) {
                items(downloads, key = { it.song.id }) { item ->
                    val selected = selectedDownloadId == item.song.id
                    VxCard(Modifier.fillMaxWidth(), onClick = {
                        selectedDownloadId = item.song.id
                    }) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(20.dp).clip(CircleShape)
                                    .border(1.5.dp, if (selected) Color(0xFFFFD60A) else toolsHairline(), CircleShape)
                                    .background(if (selected) Color(0xFFFFD60A) else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Text("✓", color = Color(0xFF141414), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.song.title, color = vxFg(), fontFamily = SoftSansFont,
                                    fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    item.artists.joinToString { it.name }.ifBlank { "Antidop Musik" } + " • dari awal lagu",
                                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Catatan jujur soal durasi/audio
            item(key = "note") {
                Text(
                    "Durasi tetap ±21 detik (576×1024, 30 fps). Audio yang lebih panjang dipotong " +
                        "dengan fade out di akhir; yang lebih pendek diulang sampai penuh. " +
                        "Hasil tersimpan ke Galeri (Movies/Antidop Koran).",
                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp, lineHeight = 18.sp,
                )
            }

            // Progres / status / error / hasil
            if (rendering || status.isNotEmpty() || error != null || resultUri != null) {
                item(key = "status") {
                    VxCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (rendering) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        status.ifBlank { "Merender…" },
                                        color = vxFg(), fontFamily = SoftSansFont,
                                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "${(progress * 100).toInt()}%",
                                        color = vxSub(), fontFamily = SoftMonoFont,
                                        fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    )
                                }
                                Box(
                                    Modifier.fillMaxWidth().height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)).background(toolsTileBg()),
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp)).background(Color(0xFFFFD60A)),
                                    )
                                }
                            } else if (status.isNotEmpty()) {
                                Text(status, color = vxFg(), fontFamily = SoftSansFont, fontSize = 14.sp)
                            }
                            if (error != null) {
                                Text(error!!, color = Color(0xFFFF6B5E), fontFamily = SoftSansFont, fontSize = 13.5.sp)
                            }
                            if (resultUri != null && !rendering) {
                                Box(
                                    Modifier.fillMaxWidth().height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFFFD60A))
                                        .clickable {
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(resultUri, "video/mp4")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                ctx.startActivity(intent)
                                            }.onFailure {
                                                Toast.makeText(ctx, "Tidak ada app pemutar video yang bisa membuka hasil ini.", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Buka Hasil",
                                        color = Color(0xFF141414), fontFamily = SoftSansFont,
                                        fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_space") { Spacer(Modifier.height(8.dp)) }
        }

        if (rendering) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF3A2326))
                        .border(1.dp, Color(0xFFFF6B5E).copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .clickable {
                            status = "Membatalkan…"
                            renderJob?.cancel()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Batalkan Render",
                        color = Color(0xFFFF8A7A), fontFamily = SoftSansFont,
                        fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                    )
                }
            }
        } else {
            ToolActionBar(
                enabled = canRender,
                label = if (cooldown > 0) "Tunggu ${waitSec} dtk" else "Render Video Koran",
                hint = if (isDev || cooldown <= 0) "" else "Cooldown tools berlaku setelah render dimulai.",
                onClick = { startRender() },
            )
        }
    }
}

@Composable
private fun KoranLabel(text: String) {
    Text(
        text,
        color = vxSub(), fontFamily = SoftSansFont,
        fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp,
    )
}
