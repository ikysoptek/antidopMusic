/**
 * Antidop Musik Project (C) 2026
 *
 * Layar tool "Video Koran" (konsep "Newspaper Typography" — creator
 * Razeerh, di-port native Kotlin). Buka tool, edit teks, tekan Render:
 * musik default bawaan dipakai otomatis (diunduh sekali lalu di-cache).
 * Ganti musik (lagu diputar/unduhan/file) hanya opsi tambahan kecil.
 * Hasil 576x1024, 30 fps, ±21 detik, tersimpan ke Galeri
 * (Movies/Antidop Koran). Cooldown mengikuti gate Tools yang sama
 * (RateLimiter, developer bebas).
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
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.constants.SongSortType
import com.antidop.music.lyrics.LyricsUtils
import com.antidop.music.lyricvideo.LyricVideoShareUtils
import com.antidop.music.tools.RateLimiter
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
import com.antidop.music.ui.theme.LocalAppLogoTheme
import com.antidop.music.ui.theme.SoftMonoFont
import com.antidop.music.ui.theme.SoftSansFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class KoranMusicKind { DEFAULT, CURRENT, DOWNLOAD, FILE }

private const val DEFAULT_HOOK =
    "Fokus pada dirimu sendiri, jangan pernah terlena dengan hasrat dunia ini."

@Composable
fun VideoKoranScreen(navController: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val accountEmails = rememberToolAccountEmails()

    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState()
        ?: remember { mutableStateOf(null) })
    val lyricsEntity: com.antidop.music.db.entities.LyricsEntity? by
        (playerConnection?.currentLyrics?.collectAsState(initial = null)
            ?: remember { mutableStateOf(null) })
    val downloads by remember(database) {
        database.downloadedSongs(SongSortType.CREATE_DATE, true)
    }.collectAsState(initial = emptyList())

    var hook by remember { mutableStateOf(DEFAULT_HOOK) }
    var hookEdited by remember { mutableStateOf(false) }
    var musicKind by remember { mutableStateOf(KoranMusicKind.DEFAULT) }
    var showMusicOptions by remember { mutableStateOf(false) }
    var selectedDownloadId by remember { mutableStateOf<String?>(null) }
    var selectedDownloadTitle by remember { mutableStateOf("") }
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
    var fontsCached by remember { mutableStateOf(false) }
    var fontFallback by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        fontsCached = withContext(Dispatchers.IO) { KoranFonts.isCached(ctx) }
    }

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
        if (!line.isNullOrBlank() && !hookEdited) {
            hook = line.take(KoranSpec.HOOK_MAX_CHARS)
        }
    }

    // Pratinjau halaman front asli, diperbarui saat hook berubah (debounce).
    // Font asli dipakai bila sudah ter-cache; sebelum itu font sistem.
    LaunchedEffect(hook, fontsCached) {
        delay(350)
        preview = withContext(Dispatchers.Default) {
            runCatching {
                KoranRenderer.previewBitmap(hook, KoranFonts.cached(ctx))
            }.getOrNull()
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
            musicKind = KoranMusicKind.FILE
        } else if (pickedUri == null) {
            // Batal pilih file: balik ke musik bawaan, tanpa error.
            musicKind = KoranMusicKind.DEFAULT
        }
    }

    fun startRender() {
        error = null
        resultUri = null
        if (hook.isBlank()) {
            error = "Isi teksnya dulu ya."
            return
        }
        if (RateLimiter.remainingMs(ctx, ToolSource.SCRAPER, accountEmails) > 0) return
        RateLimiter.mark(ctx, ToolSource.SCRAPER, accountEmails)
        rendering = true
        progress = 0f
        status = "Menyiapkan…"
        // Musik pilihan yang belum lengkap (tidak ada lagu diputar / belum
        // pilih unduhan/file) otomatis jatuh ke musik bawaan — bukan error.
        val effectiveKind = when (musicKind) {
            KoranMusicKind.CURRENT -> if (mediaMetadata != null) musicKind else KoranMusicKind.DEFAULT
            KoranMusicKind.DOWNLOAD -> if (selectedDownloadId != null) musicKind else KoranMusicKind.DEFAULT
            KoranMusicKind.FILE -> if (pickedUri != null) musicKind else KoranMusicKind.DEFAULT
            KoranMusicKind.DEFAULT -> KoranMusicKind.DEFAULT
        }
        renderJob = scope.launch {
            try {
                val fonts = KoranFonts.ensure(ctx) { frac, label ->
                    status = label
                    progress = frac * 0.04f
                }
                fontsCached = fonts.authentic
                fontFallback = !fonts.authentic
                val audio: KoranAudioSource = when (effectiveKind) {
                    KoranMusicKind.DEFAULT -> {
                        val file = KoranDefaultMusic.ensure(ctx) { frac, label ->
                            status = label
                            progress = frac * 0.08f
                        }
                        KoranAudioSource.FromFile(file)
                    }
                    KoranMusicKind.FILE -> KoranAudioSource.FromUri(pickedUri!!)
                    KoranMusicKind.CURRENT, KoranMusicKind.DOWNLOAD -> {
                        val current = mediaMetadata
                        val mediaId = if (effectiveKind == KoranMusicKind.CURRENT) {
                            current!!.id
                        } else {
                            selectedDownloadId!!
                        }
                        val startMs = if (effectiveKind == KoranMusicKind.CURRENT) {
                            val pos = runCatching {
                                playerConnection?.player?.currentPosition ?: 0L
                            }.getOrDefault(0L)
                            val durMs = (current?.duration?.toLong() ?: 0L) * 1000L
                            if (durMs > 21_000L) pos.coerceIn(0L, durMs - 21_000L) else 0L
                        } else {
                            0L
                        }
                        status = "Menyiapkan audio lagu…"
                        val clip = try {
                            LyricVideoShareUtils.resolveAudioClip(
                                context = ctx,
                                mediaId = mediaId,
                                startTimeMs = startMs,
                                durationMs = 21_000L,
                                downloadCache = runCatching {
                                    playerConnection?.service?.downloadCache
                                }.getOrNull(),
                                playerCache = runCatching {
                                    playerConnection?.service?.playerCache
                                }.getOrNull(),
                                onProgress = { msg, frac ->
                                    status = msg
                                    progress = frac * 0.08f
                                },
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            throw KoranException(
                                "Audio lagu tidak bisa disiapkan. Coba lagi, atau pakai musik bawaan."
                            )
                        }
                        KoranAudioSource.FromFile(clip)
                    }
                }
                val uri = KoranEncoder.render(ctx, hook, audio, fonts) { p, label ->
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
                error = "Render gagal. Coba lagi ya."
                status = ""
            } finally {
                rendering = false
                renderJob = null
            }
        }
    }

    val waitSec = (cooldown + 999) / 1000
    val canRender = !rendering && cooldown <= 0L
    val musicLabel = when (musicKind) {
        KoranMusicKind.DEFAULT -> "Musik bawaan koran"
        KoranMusicKind.CURRENT -> mediaMetadata?.title ?: "Musik bawaan koran"
        KoranMusicKind.DOWNLOAD -> selectedDownloadTitle.ifBlank { "Musik bawaan koran" }
        KoranMusicKind.FILE -> pickedName.ifBlank { "Musik bawaan koran" }
    }

    VxScreen {
        VxHeader("Video Koran", null, onBack = { navController.popBackStack() })
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Pratinjau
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
                            Text(
                                "Menyiapkan pratinjau…",
                                color = vxSub(), fontFamily = SoftSansFont, fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            if (!fontsCached) {
                item(key = "font_note") {
                    Text(
                        if (fontFallback) {
                            "Font koran asli gagal diunduh — render memakai font sistem."
                        } else {
                            "Font koran asli diunduh sekali saat render pertama."
                        },
                        color = vxSub(), fontFamily = SoftSansFont, fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Teks hook — langsung bisa diedit
            item(key = "hook") {
                VxCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Box(Modifier.heightIn(min = 56.dp)) {
                            if (hook.isEmpty()) {
                                Text(
                                    "Tulis teks kamu di sini…",
                                    color = vxSub().copy(alpha = 0.7f),
                                    fontFamily = SoftSansFont, fontSize = 15.sp,
                                )
                            }
                            BasicTextField(
                                value = hook,
                                onValueChange = {
                                    hook = it.take(KoranSpec.HOOK_MAX_CHARS)
                                    hookEdited = true
                                },
                                textStyle = TextStyle(
                                    color = vxFg(), fontFamily = SoftSansFont,
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    lineHeight = 21.sp,
                                ),
                                cursorBrush = SolidColor(Color(0xFFF2EF67)),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Text(
                            "${hook.length}/${KoranSpec.HOOK_MAX_CHARS}",
                            color = vxSub().copy(alpha = 0.7f),
                            fontFamily = SoftMonoFont, fontSize = 11.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Musik: bawaan otomatis, ganti hanya opsi kecil
            item(key = "music") {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "♪  $musicLabel",
                            color = vxFg(), fontFamily = SoftSansFont,
                            fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (showMusicOptions) "Tutup" else "Ganti musik",
                            color = vxSub(), fontFamily = SoftSansFont,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showMusicOptions = !showMusicOptions }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    if (showMusicOptions) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VxChip("Bawaan", musicKind == KoranMusicKind.DEFAULT) {
                                musicKind = KoranMusicKind.DEFAULT
                            }
                            VxChip("Lagu Diputar", musicKind == KoranMusicKind.CURRENT) {
                                musicKind = KoranMusicKind.CURRENT
                            }
                            VxChip("Unduhan", musicKind == KoranMusicKind.DOWNLOAD) {
                                musicKind = KoranMusicKind.DOWNLOAD
                            }
                            VxChip("File Audio", musicKind == KoranMusicKind.FILE) {
                                picker.launch("audio/*")
                            }
                        }
                        when (musicKind) {
                            KoranMusicKind.CURRENT -> {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    mediaMetadata?.let {
                                        it.title + " • dari posisi putar sekarang"
                                    } ?: "Belum ada lagu diputar, render pakai musik bawaan.",
                                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            KoranMusicKind.FILE -> {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    pickedName.ifBlank { "Belum pilih file, render pakai musik bawaan." },
                                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { picker.launch("audio/*") },
                                )
                            }
                            KoranMusicKind.DOWNLOAD -> {
                                if (downloads.isEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "Belum ada unduhan, render pakai musik bawaan.",
                                        color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.5.sp,
                                    )
                                }
                            }
                            KoranMusicKind.DEFAULT -> Unit
                        }
                    }
                }
            }

            if (showMusicOptions && musicKind == KoranMusicKind.DOWNLOAD && downloads.isNotEmpty()) {
                items(downloads, key = { it.song.id }) { item ->
                    val selected = selectedDownloadId == item.song.id
                    VxCard(Modifier.fillMaxWidth(), onClick = {
                        selectedDownloadId = item.song.id
                        selectedDownloadTitle = item.song.title
                    }) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(20.dp).clip(CircleShape)
                                    .border(
                                        1.5.dp,
                                        if (selected) Color(0xFFF2EF67) else toolsHairline(),
                                        CircleShape,
                                    )
                                    .background(if (selected) Color(0xFFF2EF67) else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Text(
                                        "✓", color = Color(0xFF141414),
                                        fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                                    )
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
                                    item.artists.joinToString { it.name }.ifBlank { "Antidop Musik" },
                                    color = vxSub(), fontFamily = SoftSansFont, fontSize = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Progres / status / error / hasil
            if (rendering || status.isNotEmpty() || error != null || resultUri != null) {
                item(key = "status") {
                    VxCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (rendering) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        status.ifBlank { "Merender…" },
                                        color = vxFg(), fontFamily = SoftSansFont,
                                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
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
                                        Modifier.fillMaxWidth(progress.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFFF2EF67)),
                                    )
                                }
                            } else if (status.isNotEmpty()) {
                                Text(
                                    status, color = vxFg(),
                                    fontFamily = SoftSansFont, fontSize = 14.sp,
                                )
                            }
                            if (error != null) {
                                Text(
                                    error!!, color = vxSub(),
                                    fontFamily = SoftSansFont, fontSize = 13.5.sp,
                                )
                            }
                            if (resultUri != null && !rendering) {
                                Box(
                                    Modifier.fillMaxWidth().height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFF2EF67))
                                        .clickable {
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(resultUri, "video/mp4")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                ctx.startActivity(intent)
                                            }.onFailure {
                                                Toast.makeText(
                                                    ctx,
                                                    "Tidak ada app pemutar video yang bisa membuka hasil ini.",
                                                    Toast.LENGTH_LONG,
                                                ).show()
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

        // Tombol bawah: font premium normal (Plus Jakarta Sans ExtraBold),
        // bukan font tulisan tangan dari ToolActionBar bersama.
        val bottomPad = maxOf(
            LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding(),
            12.dp,
        )
        if (rendering) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPad),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(toolsTileBg())
                        .border(1.dp, toolsHairline(), RoundedCornerShape(18.dp))
                        .clickable {
                            status = "Membatalkan…"
                            renderJob?.cancel()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Batalkan Render",
                        color = vxFg(), fontFamily = SoftSansFont,
                        fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                        letterSpacing = 0.3.sp,
                    )
                }
            }
        } else {
            val accent = LocalAppLogoTheme.current.primaryColor
            val onAccent = if (accent.luminance() > 0.5f) Color(0xFF0A0B0E) else Color.White
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPad),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (canRender) accent else toolsTileBg())
                        .clickable(enabled = canRender) { startRender() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (cooldown > 0) "Tunggu ${waitSec} dtk" else "Render Video Koran",
                        color = if (canRender) onAccent else vxSub(),
                        fontFamily = SoftSansFont,
                        fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                        letterSpacing = 0.3.sp,
                    )
                }
            }
        }
    }
}
