/**
 * Antidop Musik Project (C) 2026
 *
 * Isi ruang Dengar Bersama: lagu yang jalan (sinkron host), member,
 * Berikutnya (antrean), Minta lagu, Undang, pesan tersemat host,
 * obrolan khusus ruang, miniplayer pendengar.
 */

package com.antidop.music.dengarbersama

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHost = room.hostId == identity.userId

    var menuOpen by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showRequest by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<DbMessage?>(null) }
    var sending by remember { mutableStateOf(false) }
    var lastSentAt by remember { mutableLongStateOf(0L) }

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
                DengarBersamaClient.updateRoomPlayback(room.id, item.song, 0L, true)
            }.onSuccess {
                showQueue = false
                onRefresh()
            }.onFailure { if (it is Exception) fail(it) }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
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
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = DbMuted, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Diminta ${song.requestedByName}",
                            color = DbMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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

        // Member: mengelompok rapat (host paling depan), nama di bawah
        // avatar, host berlabel pill "Host" di bawah namanya.
        val orderedMembers = members.sortedByDescending { it.userId == room.hostId }
        val shownMembers = orderedMembers.take(7)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            shownMembers.forEach { member ->
                val isRoomHost = member.userId == room.hostId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(54.dp),
                ) {
                    Box {
                        DbAvatar(
                            name = member.username,
                            avatarUrl = if (member.userId == identity.userId) {
                                identity.localAvatarUri.ifBlank { member.avatarUrl }
                            } else {
                                member.avatarUrl
                            },
                            size = 44.dp,
                            borderId = borderIds[member.userId].orEmpty(),
                            onClick = { onProfileClick(member.userId) },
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
            if (members.size > shownMembers.size) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(54.dp)) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(DbGlassStrong)
                            .border(1.dp, DbStroke, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "+${members.size - shownMembers.size}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("lainnya", color = DbMuted, fontSize = 11.5.sp)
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

        // Obrolan ruang
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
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
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 6.dp),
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

        // Miniplayer ruang
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
            shape = RoundedCornerShape(26.dp),
            strong = true,
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = DbMuted, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song?.title ?: "Belum ada lagu",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "${members.size.coerceAtLeast(room.listenerCount)}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            song?.artist.orEmpty(),
                            color = DbMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = {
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
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Jeda" else "Putar",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                IconButton(
                    onClick = {
                        val next = queue.firstOrNull()
                        when {
                            !isHost -> toast(context, "Yang ngatur lagu host ruang ini.")
                            next == null -> toast(context, "Antrean kosong. Minta lagu dulu.")
                            else -> playQueueItemNow(next)
                        }
                    },
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Lagu berikutnya",
                        tint = Color.White,
                        modifier = Modifier.size(29.dp),
                    )
                }
            }
        }
    }

    if (showQueue) {
        DbQueueSheet(
            queue = queue,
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
                            picked.toMediaMetadata().toDbSong(identity.displayName),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbQueueSheet(
    queue: List<DbQueueItem>,
    isHost: Boolean,
    identity: DbIdentity,
    onPlayNow: (DbQueueItem) -> Unit,
    onRemove: (DbQueueItem) -> Unit,
    onRequest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                Text("${queue.size} lagu", color = DbMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            if (queue.isEmpty()) {
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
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
                            Text("Minta lagu", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 6.dp),
                ) {
                    itemsIndexed(queue, key = { _, item -> item.id }) { index, item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = isHost) { onPlayNow(item) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}",
                                color = DbMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(28.dp),
                                textAlign = TextAlign.Center,
                            )
                            Box(
                                Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(DbGlassStrong),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.song.thumbnailUrl.startsWith("http")) {
                                    AsyncImage(
                                        model = item.song.thumbnailUrl,
                                        contentDescription = item.song.title,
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
                                    item.song.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    item.song.artist,
                                    color = DbMuted,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Diminta ${item.username}",
                                    color = DbMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isHost || item.requestedBy == identity.userId) {
                                IconButton(onClick = { onRemove(item) }, modifier = Modifier.size(36.dp)) {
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
