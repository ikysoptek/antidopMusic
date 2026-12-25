/**
 * Antidop Musik Project (C) 2026
 *
 * Isi ruang Dengar Bersama: lagu yang jalan (sinkron host), member,
 * Berikutnya (antrean), Minta lagu, Undang, pesan tersemat host,
 * obrolan khusus ruang, miniplayer pendengar.
 */

package com.antidop.music.dengarbersama

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.antidop.innertube.YouTube
import com.antidop.innertube.models.SongItem
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.models.toMediaMetadata
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.playback.queues.ListQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DengarBersamaRoomScreen(
    identity: DbIdentity,
    room: DbRoom,
    members: List<DbMember>,
    queue: List<DbQueueItem>,
    messages: List<DbMessage>,
    borderIds: Map<String, String> = emptyMap(),
    chatBorderIds: Map<String, String> = emptyMap(),
    playerConnection: PlayerConnection?,
    onBack: () -> Unit,
    onLeave: () -> Unit,
    onProfileClick: (String) -> Unit,
    onInvite: () -> Unit,
    onRefresh: () -> Unit,
    // Setelah host ganti/hapus latar: fetch penuh (termasuk kolom latar)
    // supaya state ruang otoritatif, bukan hanya override lokal.
    onBackgroundChanged: () -> Unit = onRefresh,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHost = room.hostId == identity.userId

    var menuOpen by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showRequest by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<DbMessage?>(null) }
    var sending by remember { mutableStateOf(false) }
    var lastSentAt by remember { mutableLongStateOf(0L) }

    // Latar ruang: nilai dari server (room.backgroundUrl/Type) yang
    // diperbarui realtime/polling untuk semua member. Setelah host
    // mengganti, override lokal membuat latar langsung berubah di layar
    // host tanpa menunggu fetch berikutnya; override dibuang begitu
    // server mengembalikan nilai yang sama.
    var backgroundOverride by remember(room.id) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    var backgroundBusy by remember { mutableStateOf(false) }
    val backgroundUrl = backgroundOverride?.first ?: room.backgroundUrl
    val backgroundType = backgroundOverride?.second ?: room.backgroundType
    LaunchedEffect(room.backgroundUrl, room.backgroundType) {
        val override = backgroundOverride
        if (override != null &&
            override.first == room.backgroundUrl &&
            override.second == room.backgroundType
        ) {
            backgroundOverride = null
        }
    }

    val isPlayingState = playerConnection?.isPlaying?.collectAsState()
    val isPlaying = isPlayingState?.value ?: room.isPlaying
    var positionMs by remember { mutableLongStateOf(room.positionMs) }
    var durationMs by remember { mutableLongStateOf((room.currentSong?.durationSec ?: 0) * 1000L) }

    LaunchedEffect(room.id, room.currentSong?.id) {
        while (true) {
            val playerPosition = runCatching { playerConnection?.player?.currentPosition }
                .getOrNull()
            val playerDuration = runCatching { playerConnection?.player?.duration }
                .getOrNull()
            positionMs = playerPosition?.coerceAtLeast(0L) ?: room.positionMs
            durationMs = when {
                playerDuration != null && playerDuration > 0 -> playerDuration
                (room.currentSong?.durationSec ?: 0) > 0 -> room.currentSong!!.durationSec * 1000L
                else -> 0L
            }
            delay(500)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    fun fail(e: Exception) {
        toast(context, (e as? DbException)?.message ?: "Terjadi kesalahan. Coba lagi.")
    }

    // Pilih foto/GIF/video latar dari galeri (khusus host; menunya hanya
    // tampil untuk host). Batas ukuran ditegakkan di
    // DengarBersamaClient.encodeRoomBackground dengan pesan jelas.
    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null && isHost && !backgroundBusy) {
            backgroundBusy = true
            toast(context, "Mengunggah latar ruang…")
            scope.launch {
                runCatching {
                    val (dataUri, type) =
                        DengarBersamaClient.encodeRoomBackground(context, uri)
                    DengarBersamaClient.setRoomBackground(room.id, dataUri, type)
                    dataUri to type
                }.onSuccess { applied ->
                    backgroundOverride = applied
                    toast(context, "Latar ruang diganti. Semua member melihatnya.")
                    onBackgroundChanged()
                }.onFailure { if (it is Exception) fail(it) }
                backgroundBusy = false
            }
        }
    }

    fun playQueueItemNow(item: DbQueueItem) {
        if (!isHost || playerConnection == null) return
        scope.launch {
            runCatching {
                DengarBersamaClient.markQueuePlayed(item.id)
                playerConnection.playQueue(
                    ListQueue(
                        title = room.title,
                        items = listOf(item.song.toMediaMetadata().toMediaItem()),
                        startIndex = 0,
                        position = 0L,
                    ),
                )
                // Lagu antrean lama mungkin belum membawa data peminta di
                // JSON lagunya; lengkapi dari baris antrean supaya label
                // "Diminta <nama>" langsung benar sejak lagu mulai.
                val playedSong = item.song.copy(
                    requestedByName = item.song.requestedByName.ifBlank { item.username },
                    requestedById = item.song.requestedById.ifBlank { item.requestedBy },
                )
                DengarBersamaClient.updateRoomPlayback(room.id, playedSong, 0L, true)
            }.onSuccess {
                showQueue = false
                onRefresh()
            }.onFailure { if (it is Exception) fail(it) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (backgroundUrl.isNotBlank()) {
            DbRoomBackground(
                dataUri = backgroundUrl,
                type = backgroundType,
                modifier = Modifier.fillMaxSize(),
            )
            // Overlay gelap: teks obrolan tetap terbaca di atas latar
            // seterang apa pun.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.52f),
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )
        }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Header judul ruang
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(shape = CircleShape, onClick = onBack) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            Text(
                room.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            )
            Box {
                GlassSurface(shape = CircleShape, onClick = { menuOpen = true }) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu ruang", tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Undang teman") },
                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onInvite()
                        },
                    )
                    if (isHost) {
                        // Latar ruang hanya host yang bisa ganti/hapus;
                        // member tidak melihat menu ini sama sekali.
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (backgroundBusy) {
                                        "Mengunggah latar…"
                                    } else {
                                        "Ganti latar ruang"
                                    },
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                            enabled = !backgroundBusy,
                            onClick = {
                                menuOpen = false
                                backgroundPicker.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                                    ),
                                )
                            },
                        )
                        if (backgroundUrl.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Hapus latar") },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                enabled = !backgroundBusy,
                                onClick = {
                                    menuOpen = false
                                    backgroundBusy = true
                                    scope.launch {
                                        runCatching {
                                            DengarBersamaClient.setRoomBackground(room.id, "", "")
                                        }.onSuccess {
                                            backgroundOverride = "" to ""
                                            toast(context, "Latar ruang dihapus.")
                                            onBackgroundChanged()
                                        }.onFailure { if (it is Exception) fail(it) }
                                        backgroundBusy = false
                                    }
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (room.pinnedMessage.isBlank()) "Sematkan pesan" else "Ubah pesan tersemat") },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                showPinDialog = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (isHost) "Tutup ruang" else "Keluar ruang") },
                        leadingIcon = { Icon(Icons.Rounded.ExitToApp, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            showLeaveDialog = true
                        },
                    )
                }
            }
        }

        // Lagu yang jalan
        val song = room.currentSong
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DbGlassStrong),
                contentAlignment = Alignment.Center,
            ) {
                if (song != null && song.thumbnailUrl.startsWith("http")) {
                    AsyncImage(
                        model = song.thumbnailUrl,
                        contentDescription = song.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DbMuted, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song?.title ?: "Belum ada lagu",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song?.artist ?: "Host belum memutar lagu",
                    color = DbMuted,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (song != null && song.requestedByName.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    val requesterAvatar = members.firstOrNull {
                        (song.requestedById.isNotBlank() && it.userId == song.requestedById) ||
                            it.username == song.requestedByName
                    }?.avatarUrl?.ifBlank { song.requestedByAvatar }
                        ?: song.requestedByAvatar
                    DbRequesterLine(
                        name = song.requestedByName,
                        avatarUrl = requesterAvatar,
                        fontSize = 13.5.sp,
                    )
                }
            }
        }

        // Progress
        Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            val fraction = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(formatClock(positionMs), color = DbMuted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                Text(formatClock(durationMs), color = DbMuted, fontSize = 12.5.sp)
            }
        }

        // Member: maks 7 avatar + lingkaran "+N lainnya" seukuran avatar
        // (host paling depan, mahkota + label Host), nama terpotong rapi
        // di bawah avatar. Ketuk baris/avatar/+N membuka sheet Anggota;
        // kartu profil dibuka dari sheet itu. Kolom memakai weight bila
        // ramai supaya 7 avatar + "+N" muat sebaris tanpa terpotong
        // layar (dulu lebar tetap 54dp x 8 kolom meluber).
        val orderedMembers = members.sortedByDescending { it.userId == room.hostId }
        val shownMembers = orderedMembers.take(7)
        val extraMembers = members.size - shownMembers.size
        val memberSlots = shownMembers.size + if (extraMembers > 0) 1 else 0
        // Kolom member TIDAK boleh di-clip: artwork border avatar meluap
        // jauh keluar footprint (ujung sayap sekitar 1,05x foto dari pusat)
        // dan dulu kepotong tepi kolom 56dp + tepi layar. Member sedikit:
        // kolom lebar 76dp (nama muat, sayap utuh). Member ramai: avatar
        // mengecil mengikuti lebar slot supaya kanvas border member pertama
        // tetap muat dari tepi layar, bukan kepotong.
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            val slots = memberSlots.coerceAtLeast(1)
            val slotWidth = (maxWidth - 4.dp * (slots - 1)) / slots
            val wideColumns = memberSlots in 1..4 &&
                maxWidth >= 76.dp * memberSlots + 4.dp * (memberSlots - 1)
            val avatarSize = if (wideColumns) {
                42.dp
            } else {
                minOf(42.dp, (slotWidth / 2 + 12.dp) / 1.1f)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top,
            ) {
            shownMembers.forEach { member ->
                val isRoomHost = member.userId == room.hostId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = (if (wideColumns) Modifier.width(76.dp) else Modifier.weight(1f))
                        .clickable { showMembers = true }
                        .padding(vertical = 2.dp),
                ) {
                    Box {
                        DbAvatar(
                            name = member.username,
                            avatarUrl = if (member.userId == identity.userId) {
                                identity.localAvatarUri.ifBlank { member.avatarUrl }
                            } else {
                                member.avatarUrl
                            },
                            size = avatarSize,
                            borderId = borderIds[member.userId].orEmpty(),
                            onClick = { showMembers = true },
                        )
                        if (isRoomHost) {
                            Text(
                                "♛",
                                color = Color(0xFFFFC94D),
                                fontSize = 15.sp,
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        member.username,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                    )
                    if (isRoomHost) {
                        Spacer(Modifier.height(3.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFFC94D).copy(alpha = 0.18f))
                                .border(
                                    1.dp,
                                    Color(0xFFFFC94D).copy(alpha = 0.55f),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "Host",
                                color = Color(0xFFFFD97A),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
            if (extraMembers > 0) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = (if (wideColumns) Modifier.width(76.dp) else Modifier.weight(1f))
                        .clickable { showMembers = true }
                        .padding(vertical = 2.dp),
                ) {
                    // Lingkaran +N seukuran lingkaran avatar, di
                    // tengah kotak setinggi area avatar DbAvatar.
                    Box(
                        Modifier.size(avatarSize * 1.62f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, DbStroke, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+$extraMembers",
                                color = Color.White,
                                fontSize = if (avatarSize < 42.dp) 11.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "lainnya",
                        color = DbMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                    )
                }
            }
            if (members.isEmpty()) {
                Text(
                    "${room.listenerCount} pendengar",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            }
        }

        // Aksi Berikutnya / Minta lagu / Undang
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DbRoomAction(
                icon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) },
                label = "Berikutnya",
                badge = queue.size,
                onClick = { showQueue = true },
            )
            DbRoomAction(
                icon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp)) },
                label = "Minta lagu",
                badge = 0,
                onClick = { showRequest = true },
            )
            DbRoomAction(
                icon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp)) },
                label = "Undang",
                badge = 0,
                onClick = onInvite,
            )
        }

        // Obrolan ruang. Padding kiri 38dp = ruang aman pill mode melayang
        // tepi kiri (26dp) supaya heading tidak tertimpa pill; akses pemilih
        // mode tetap ada, pill-nya tidak dihilangkan/digeser.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 38.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Obrolan ruang",
                color = Color.White,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${members.size.coerceAtLeast(room.listenerCount)} di ruang",
                color = DbMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (room.pinnedMessage.isNotBlank()) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                strong = true,
            ) {
                Row(
                    Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        if (room.pinnedBy.isNotBlank()) {
                            Text(
                                room.pinnedBy,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(room.pinnedMessage, color = Color.White.copy(alpha = 0.88f), fontSize = 13.5.sp)
                    }
                    if (isHost) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        DengarBersamaClient.setPinnedMessage(room.id, "", "")
                                    }.onSuccess { onRefresh() }
                                        .onFailure { if (it is Exception) fail(it) }
                                }
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Lepas sematan", tint = DbMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (messages.isEmpty()) {
            Box(Modifier.weight(1f)) {
                Text(
                    "Belum ada obrolan di ruang ini.",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    // Kiri 38dp: sejajar heading, aman dari pill mode melayang.
                    modifier = Modifier.padding(start = 38.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                // 16dp atas/bawah: artwork border avatar pesan pertama &
                // terakhir tidak kepotong batas LazyColumn.
                contentPadding = PaddingValues(vertical = 16.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    val ownMessage = message.userId == identity.userId
                    DbMessageBubble(
                        message = message,
                        isOwn = ownMessage,
                        borderId = borderIds[message.userId].orEmpty(),
                        ownName = identity.displayName,
                        ownAvatarUrl = identity.localAvatarUri.ifBlank { identity.avatarUrl },
                        ownBorderId = identity.borderId.ifBlank { borderIds[identity.userId].orEmpty() },
                        chatBorderId = if (ownMessage) {
                            identity.chatBorderId
                        } else {
                            chatBorderIds[message.userId].orEmpty()
                        },
                        canDelete = ownMessage || identity.isDeveloper,
                        allowRoomCard = false,
                        onProfileClick = onProfileClick,
                        onReply = { replyTo = it },
                        onDelete = { msg ->
                            scope.launch {
                                runCatching { DengarBersamaClient.deleteRoomMessage(msg.id) }
                                    .onSuccess { onRefresh() }
                                    .onFailure { if (it is Exception) fail(it) }
                            }
                        },
                    )
                }
            }
        }

        DbChatInput(
            applyBottomInsets = false,
            replyTo = replyTo,
            onCancelReply = { replyTo = null },
            sending = sending,
            onSend = { text ->
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastSentAt < 2_000) {
                    toast(context, "Pelan-pelan ya, tunggu 2 detik.")
                } else {
                    lastSentAt = nowMs
                    sending = true
                    val reply = replyTo
                    scope.launch {
                        runCatching {
                            DengarBersamaClient.sendRoomMessage(
                                identity,
                                room.id,
                                DengarBersamaClient.filterProfanity(text),
                                reply,
                            )
                        }.onSuccess {
                            replyTo = null
                            onRefresh()
                        }.onFailure { if (it is Exception) fail(it) }
                        sending = false
                    }
                }
            },
        )

        // Satu pill pemutar ruang, tepat di bawah input chat. Pill
        // global aplikasi disembunyikan selama rute Dengar Bersama
        // (MainActivity), jadi tidak ada pill dobel. Badge = jumlah
        // pendengar di ruang; hati hanya tampil bila lagu ruang memang
        // lagu yang jalan di pemutar lokal (toggleLike bekerja di sana).
        val localMetadata = playerConnection?.mediaMetadata
            ?.collectAsState()?.value
        DbPlayerPill(
            title = song?.title ?: localMetadata?.title ?: "Belum ada lagu",
            artist = song?.artist
                ?: localMetadata?.artists?.joinToString(", ") { it.name }
                ?: "Host belum memutar lagu",
            thumbnailUrl = song?.thumbnailUrl
                ?: localMetadata?.thumbnailUrl.orEmpty(),
            isPlaying = isPlaying,
            listenerCount = members.size.coerceAtLeast(room.listenerCount),
            likeSongId = localMetadata?.id?.takeIf { song == null || it == song.id },
            onTogglePlay = {
                if (!isHost) {
                    toast(context, "Yang ngatur lagu host ruang ini.")
                } else if (playerConnection != null) {
                    runCatching {
                        if (isPlaying) {
                            playerConnection.player.pause()
                        } else {
                            playerConnection.player.play()
                        }
                    }
                }
            },
            onNext = {
                val next = queue.firstOrNull()
                when {
                    !isHost -> toast(context, "Yang ngatur lagu host ruang ini.")
                    next == null -> toast(context, "Antrean kosong. Minta lagu dulu.")
                    else -> playQueueItemNow(next)
                }
            },
        )
    }
    }

    if (showMembers) {
        DbMembersSheet(
            members = members,
            hostId = room.hostId,
            listenerCount = room.listenerCount,
            identity = identity,
            borderIds = borderIds,
            onProfileClick = { userId ->
                showMembers = false
                onProfileClick(userId)
            },
            onDismiss = { showMembers = false },
        )
    }

    if (showQueue) {
        DbQueueSheet(
            queue = queue,
            currentSong = room.currentSong,
            members = members,
            isHost = isHost,
            identity = identity,
            onPlayNow = { playQueueItemNow(it) },
            onRemove = { item ->
                scope.launch {
                    runCatching { DengarBersamaClient.removeQueueItem(item.id) }
                        .onSuccess { onRefresh() }
                        .onFailure { if (it is Exception) fail(it) }
                }
            },
            onRequest = {
                showQueue = false
                showRequest = true
            },
            onDismiss = { showQueue = false },
        )
    }

    if (showRequest) {
        DbRequestSheet(
            onPick = { picked ->
                showRequest = false
                scope.launch {
                    runCatching {
                        DengarBersamaClient.requestSong(
                            room.id,
                            identity,
                            picked.toMediaMetadata().toDbSong(
                                requestedByName = identity.displayName,
                                requestedById = identity.userId,
                                requestedByAvatar = identity.avatarUrl,
                            ),
                            (System.currentTimeMillis() / 1000L).toInt(),
                        )
                    }.onSuccess {
                        toast(context, "Lagumu masuk antrean.")
                        onRefresh()
                    }.onFailure { if (it is Exception) fail(it) }
                }
            },
            onDismiss = { showRequest = false },
        )
    }

    if (showPinDialog) {
        DbTextDialog(
            title = "Sematkan pesan",
            label = "Pesan tersemat",
            placeholder = "mis. yang baru join req aja, langsung di-acc admin",
            confirmText = "Sematkan",
            onDismiss = { showPinDialog = false },
            onConfirm = { text ->
                showPinDialog = false
                scope.launch {
                    runCatching {
                        DengarBersamaClient.setPinnedMessage(
                            room.id,
                            DengarBersamaClient.filterProfanity(text),
                            identity.displayName,
                        )
                    }.onSuccess { onRefresh() }
                        .onFailure { if (it is Exception) fail(it) }
                }
            },
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = Color(0xFF1B1E25),
            title = {
                Text(
                    if (isHost) "Tutup ruang?" else "Keluar ruang?",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    if (isHost) {
                        "Ruang ditutup untuk semua pendengar dan antrean lagu dihapus."
                    } else {
                        "Kamu keluar dari ruang ini. Lagu yang jalan tetap berputar di HP-mu."
                    },
                    color = DbMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeave()
                    },
                ) {
                    Text(if (isHost) "Tutup ruang" else "Keluar", color = DbAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Batal", color = DbMuted)
                }
            },
        )
    }
}

@Composable
internal fun DbRoomAction(
    icon: @Composable () -> Unit,
    label: String,
    badge: Int,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            GlassSurface(shape = CircleShape, strong = true, onClick = onClick) {
                Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    icon()
                }
            }
            if (badge > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(DbAccent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("$badge", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Sheet Anggota sesuai referensi: judul "Anggota" + "N pendengar" kanan
 * atas, daftar avatar+nama yang bisa di-scroll, host berlabel "Host" di
 * bawah namanya. Ketuk anggota membuka kartu profilnya.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbMembersSheet(
    members: List<DbMember>,
    hostId: String,
    listenerCount: Int,
    identity: DbIdentity,
    borderIds: Map<String, String> = emptyMap(),
    onProfileClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ordered = members.sortedByDescending { it.userId == hostId }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF15171C),
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Anggota",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${members.size.coerceAtLeast(listenerCount)} pendengar",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(14.dp))
            if (ordered.isEmpty()) {
                Text(
                    "Belum ada data anggota. Coba lagi sebentar.",
                    color = DbMuted,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 540.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    // Padding atas/bawah menampung luapan artwork border
                    // avatar baris pertama & terakhir (tidak kepotong
                    // batas LazyColumn).
                    contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
                ) {
                    items(ordered, key = { it.userId }) { member ->
                        // Row TIDAK di-clip: clip lama memotong artwork
                        // border yang meluap keluar footprint avatar.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onProfileClick(member.userId) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DbAvatar(
                                name = member.username,
                                avatarUrl = if (member.userId == identity.userId) {
                                    identity.localAvatarUri.ifBlank { member.avatarUrl }
                                } else {
                                    member.avatarUrl
                                },
                                size = 48.dp,
                                borderId = borderIds[member.userId].orEmpty(),
                                onClick = { onProfileClick(member.userId) },
                            )
                            Spacer(Modifier.width(13.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    member.username,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (member.userId == hostId) {
                                    Text(
                                        "Host",
                                        color = DbMuted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sheet Berikutnya sesuai referensi: judul + "N lagu" kanan atas, bagian
 * "Lagu sekarang" (cover, judul, artis, avatar kecil + Diminta <nama>),
 * lalu antrean baris polos tanpa cover: judul tebal, di bawahnya avatar
 * kecil peminta + "Diminta <nama> · <artis>". Host tetap bisa ketuk
 * baris untuk memutar sekarang dan menghapus antrean (ikon sampah).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbQueueSheet(
    queue: List<DbQueueItem>,
    currentSong: DbSong?,
    members: List<DbMember>,
    isHost: Boolean,
    identity: DbIdentity,
    onPlayNow: (DbQueueItem) -> Unit,
    onRemove: (DbQueueItem) -> Unit,
    onRequest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun avatarFor(userId: String, name: String, fallback: String): String =
        members.firstOrNull {
            (userId.isNotBlank() && it.userId == userId) || it.username == name
        }?.avatarUrl?.ifBlank { fallback } ?: fallback

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF15171C),
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Berikutnya",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${queue.size} lagu",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(16.dp))

            if (currentSong != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(66.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(DbGlassStrong),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (currentSong.thumbnailUrl.startsWith("http")) {
                            AsyncImage(
                                model = currentSong.thumbnailUrl,
                                contentDescription = currentSong.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = DbMuted,
                                modifier = Modifier.size(27.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Lagu sekarang",
                            color = DbMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            currentSong.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            currentSong.artist,
                            color = DbMuted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (currentSong.requestedByName.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            DbRequesterLine(
                                name = currentSong.requestedByName,
                                avatarUrl = avatarFor(
                                    currentSong.requestedById,
                                    currentSong.requestedByName,
                                    currentSong.requestedByAvatar,
                                ),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.09f)),
                )
                Spacer(Modifier.height(8.dp))
            }

            if (queue.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Antrean masih kosong.",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Minta lagu biar urutan berikutnya terisi.",
                        color = DbMuted,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .clickable { onRequest() }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Text(
                            "Minta lagu",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = 6.dp),
                ) {
                    items(queue, key = { it.id }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = isHost) { onPlayNow(item) }
                                .padding(horizontal = 6.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.song.title,
                                    color = Color.White,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                DbRequesterLine(
                                    name = item.username,
                                    avatarUrl = avatarFor(
                                        item.requestedBy,
                                        item.username,
                                        item.song.requestedByAvatar,
                                    ),
                                    suffix = item.song.artist,
                                    fontSize = 13.5.sp,
                                )
                            }
                            if (isHost || item.requestedBy == identity.userId) {
                                IconButton(
                                    onClick = { onRemove(item) },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Hapus dari antrean",
                                        tint = DbMuted,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (isHost) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ketuk lagu untuk memutarnya sekarang.",
                        color = DbMuted,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }
    }
}

/**
 * Latar ruang dari data URI pilihan host, di belakang seluruh isi ruang
 * (overlay gelap digambar pemanggil di atasnya):
 *  - foto: bitmap JPEG hasil resize
 *  - GIF: AnimatedImageDrawable bawaan Android (API 28+), loop; di bawah
 *    itu frame pertama saja. Coil di proyek tidak terbukti membawa
 *    decoder GIF, jadi tidak bergantung padanya.
 *  - video: ExoPlayer terpisah dari pemutar musik, muted + loop, data
 *    URI di-decode sekali ke file cache supaya pemutaran stabil.
 * Gagal decode = latar bawaan tetap tampil (tidak crash, tidak kosong
 * aneh di tengah obrolan).
 */
@Composable
internal fun DbRoomBackground(
    dataUri: String,
    type: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    when (type) {
        "video" -> {
            val videoFile by produceState<File?>(initialValue = null, dataUri) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = DengarBersamaClient.decodeDataUriBytes(dataUri)
                            ?: return@runCatching null
                        val dir = File(context.cacheDir, "db_room_bg").apply { mkdirs() }
                        val name = "bg_${dataUri.hashCode().toString(16)}_${bytes.size}.mp4"
                        val file = File(dir, name)
                        if (!file.exists() || file.length() != bytes.size.toLong()) {
                            file.writeBytes(bytes)
                        }
                        // Bersihkan latar lama supaya cache tidak menumpuk.
                        dir.listFiles()?.forEach {
                            if (it.name != name) runCatching { it.delete() }
                        }
                        file
                    }.getOrNull()
                }
            }
            val file = videoFile
            if (file != null) {
                val player = remember(file.absolutePath) {
                    ExoPlayer.Builder(context).build().apply {
                        volume = 0f
                        repeatMode = Player.REPEAT_MODE_ALL
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) {
                    onDispose { player.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { it.player = player },
                    onRelease = { it.player = null },
                    modifier = modifier.background(Color.Black),
                )
            } else {
                Box(modifier.background(Color.Black))
            }
        }
        "gif" -> {
            val drawable by produceState<android.graphics.drawable.Drawable?>(
                initialValue = null,
                dataUri,
            ) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = DengarBersamaClient.decodeDataUriBytes(dataUri)
                            ?: return@runCatching null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            ImageDecoder.decodeDrawable(
                                ImageDecoder.createSource(ByteBuffer.wrap(bytes)),
                            )
                        } else {
                            val bitmap = android.graphics.BitmapFactory
                                .decodeByteArray(bytes, 0, bytes.size)
                                ?: return@runCatching null
                            android.graphics.drawable.BitmapDrawable(
                                context.resources,
                                bitmap,
                            )
                        }
                    }.getOrNull()
                }
            }
            val gif = drawable
            if (gif != null) {
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }
                    },
                    update = { view ->
                        if (view.drawable !== gif) {
                            view.setImageDrawable(gif)
                            (gif as? AnimatedImageDrawable)?.apply {
                                repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                                start()
                            }
                        }
                    },
                    onRelease = { view ->
                        (view.drawable as? AnimatedImageDrawable)?.stop()
                        view.setImageDrawable(null)
                    },
                    modifier = modifier.background(Color.Black),
                )
            } else {
                Box(modifier.background(Color.Black))
            }
        }
        else -> {
            val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                initialValue = null,
                dataUri,
            ) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = DengarBersamaClient.decodeDataUriBytes(dataUri)
                            ?: return@runCatching null
                        android.graphics.BitmapFactory
                            .decodeByteArray(bytes, 0, bytes.size)
                            ?.asImageBitmap()
                    }.getOrNull()
                }
            }
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = modifier.background(Color.Black),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(modifier.background(Color.Black))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbRequestSheet(
    onPick: (SongItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty() || searching) return
        searching = true
        searchError = null
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    YouTube.search(q, YouTube.SearchFilter.FILTER_SONG)
                        .getOrNull()?.items
                        ?.filterIsInstance<SongItem>()
                        ?.filter { !it.isEpisode }
                        ?.distinctBy { it.id }
                        .orEmpty()
                }.getOrDefault(emptyList())
            }
            results = found
            searched = true
            searching = false
            if (found.isEmpty()) {
                searchError = "Tidak ketemu. Coba judul + nama artisnya."
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF15171C),
        contentColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("Minta lagu", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Cari judul atau artis", color = DbMuted) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = DbMuted, modifier = Modifier.size(20.dp))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DbGlassStrong,
                        unfocusedContainerColor = DbGlass,
                        focusedBorderColor = DbStroke,
                        unfocusedBorderColor = DbStroke,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.White,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .clickable(enabled = !searching) { runSearch() }
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (searching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Cari", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                searching -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                results.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(bottom = 6.dp),
                    ) {
                        items(results, key = { it.id }) { song ->
                            val meta = remember(song.id) { song.toMediaMetadata() }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPick(song) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(DbGlassStrong),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val thumb = meta.thumbnailUrl.orEmpty()
                                    if (thumb.startsWith("http")) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = song.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DbMuted, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        song.artists.joinToString(", ") { it.name },
                                        color = DbMuted,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Minta lagu ini", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                searched -> {
                    Text(
                        searchError ?: "Tidak ada hasil.",
                        color = DbMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                }
                else -> {
                    Text(
                        "Cari lagu, ketuk hasilnya, lagu masuk antrean ruang dengan namamu.",
                        color = DbMuted,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
            }
        }
    }
}
