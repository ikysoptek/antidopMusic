/**
 * Antidop Musik Project (C) 2026
 *
 * Layar Dengar Bersama: tab Ruang | Obrolan umum (chat global), kartu profil,
 * daftar ruang aktif, buat/gabung ruang. Liquid glass gelap mengikuti
 * referensi pengguna. Ruang di dalam ada di DengarBersamaRoom.kt.
 */

package com.antidop.music.dengarbersama

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Whatshot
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.extensions.toMediaItem
import com.antidop.music.models.MediaMetadata
import com.antidop.music.playback.PlayerConnection
import com.antidop.music.playback.queues.ListQueue
import com.antidop.music.ui.component.ProfileBorderDecoration
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

// ---------------------------------------------------------------------------
// Warna & komponen kaca bersama
// ---------------------------------------------------------------------------

internal val DbBg = Color(0xFF0A0B0D)
internal val DbGlass = Color.White.copy(alpha = 0.07f)
internal val DbGlassStrong = Color.White.copy(alpha = 0.12f)
internal val DbStroke = Color.White.copy(alpha = 0.14f)
internal val DbMuted = Color.White.copy(alpha = 0.55f)
internal val DbAccent = Color(0xFFE5484D)

@Composable
internal fun DbBackground(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14161B), DbBg, Color(0xFF070708)),
                ),
            ),
    ) {
        // Glow ambient halus, satu layer statis.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(420.dp)
                .background(
                    Brush.radialGradient(
                        listOf(DbAccent.copy(alpha = 0.13f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        content()
    }
}

@Composable
internal fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var m = modifier
        .clip(shape)
        .background(if (strong) DbGlassStrong else DbGlass)
        .border(1.dp, DbStroke, shape)
    if (onClick != null) m = m.clickable { onClick() }
    Box(m) { content() }
}

@Composable
internal fun DbAvatar(
    name: String,
    avatarUrl: String,
    size: androidx.compose.ui.unit.Dp = 38.dp,
    borderId: String = "",
    onClick: (() -> Unit)? = null,
) {
    // Foto asli pengguna bisa datang sebagai URL http, data URI JPEG kecil
    // (PP lokal yang dipublish), atau URI lokal content/file untuk layar
    // sendiri. Gagal muat = inisial, tidak pernah ikon generik.
    var loadFailed by remember(avatarUrl) { mutableStateOf(false) }
    val dataBitmap = remember(avatarUrl) {
        if (avatarUrl.startsWith("data:image")) {
            runCatching {
                val base64 = avatarUrl.substringAfter(",", "")
                val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }
    // Footprint layout harus menampung sebagian besar luapan artwork border
    // (kanvas 2,2x foto, ujung sayap/ornamen sekitar 1,05x foto dari pusat).
    // Dulu footprint cuma 1,32x: luapan 0,44x per sisi gampang kepotong tepi
    // layar/clip parent (member ruang, sheet Anggota, bubble chat). Dengan
    // border footprint 1,62x (luapan tinggal 0,29x per sisi, ditampung
    // padding tepi tiap layar); tanpa border tetap 1,32x seperti semula
    // supaya baris polos (peminta lagu, daftar blokir) tidak berubah.
    val footprint = if (borderId.isNotBlank()) size * 1.62f else size * 1.32f
    Box(Modifier.size(footprint), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF3A3F4A), Color(0xFF1C1F26)),
                    ),
                )
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            when {
                dataBitmap != null -> Image(
                    bitmap = dataBitmap,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                avatarUrl.isNotBlank() && !loadFailed -> AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                )
                else -> {
                    val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
                    Text(
                        initial,
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.42f).sp,
                    )
                }
            }
        }
        if (borderId.isNotBlank()) {
            ProfileBorderDecoration(
                borderId = borderId,
                modifier = Modifier.requiredSize(size * 2.2f),
                animated = true,
            )
        }
    }
}

internal fun formatCount(value: Int): String =
    NumberFormat.getNumberInstance(Locale("id", "ID")).format(value)

internal fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

internal fun joinedLabel(iso: String): String {
    val ms = DengarBersamaClient.parseIsoMs(iso)
    if (ms == 0L) return ""
    val months = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = ms
    return "Bergabung ${months[cal.get(java.util.Calendar.MONTH)]} ${cal.get(java.util.Calendar.YEAR)}"
}

internal fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

internal fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Bagikan")) }
}

internal fun makeQrBitmap(content: String, sizePx: Int = 640): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bitmap.setPixel(
                x, y,
                if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE,
            )
        }
    }
    bitmap
}.getOrNull()

// ---------------------------------------------------------------------------
// Bubble pesan + input (dipakai obrolan umum & obrolan ruang)
// ---------------------------------------------------------------------------

@Composable
internal fun DbMessageBubble(
    message: DbMessage,
    isOwn: Boolean,
    borderId: String = "",
    ownName: String = "",
    ownAvatarUrl: String = "",
    ownBorderId: String = "",
    chatBorderId: String = "",
    canDelete: Boolean = isOwn,
    allowRoomCard: Boolean = true,
    roomCardActionLabel: String = "Gabung",
    onProfileClick: (String) -> Unit,
    onReply: (DbMessage) -> Unit,
    onDelete: ((DbMessage) -> Unit)?,
    onJoinRoom: ((DbMessage) -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isOwn) {
            DbAvatar(
                name = message.username,
                avatarUrl = message.avatarUrl,
                size = 34.dp,
                borderId = borderId,
                onClick = { onProfileClick(message.userId) },
            )
            // 12dp: ujung artwork border (sekitar 1,05x foto dari pusat)
            // tidak tertutup latar bubble yang digambar sesudah avatar.
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Column(
            Modifier.widthIn(max = 300.dp),
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
        ) {
            if (!isOwn) {
                Text(
                    message.username,
                    color = DbMuted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(start = 4.dp, bottom = 3.dp)
                        .clickable { onProfileClick(message.userId) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                ChatBubbleSurface(
                    style = ChatBubbleStyles.byId(chatBorderId),
                    isOwn = isOwn,
                    onClick = { menuOpen = true },
                    // Kartu ruang: kaca bersih, bukan fill/ornamen balon
                    // penuh; gaya balon hanya aksen garis tepi tipis.
                    roomCard = allowRoomCard && message.roomId != null,
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (message.replyUsername.isNotBlank()) {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Box(
                                    Modifier
                                        .width(3.dp)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = 0.75f)),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        message.replyUsername,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        message.replyBody,
                                        color = DbMuted,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                        }
                        if (allowRoomCard && message.roomId != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = DbMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("Dengar Bersama", color = DbMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                message.roomTitle,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (message.roomSong.isNotBlank()) {
                                Text(
                                    message.roomSong,
                                    color = DbMuted,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "@${message.roomHost.ifBlank { message.username }}",
                                color = DbMuted,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (message.body.isNotBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Text(message.body, color = Color.White, fontSize = 14.5.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .clickable { onJoinRoom?.invoke(message) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(roomCardActionLabel, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                            }
                        } else {
                            Text(message.body, color = Color.White, fontSize = 15.sp, lineHeight = 20.sp)
                        }
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Balas") },
                        leadingIcon = { Icon(Icons.Rounded.Reply, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onReply(message)
                        },
                    )
                    if (canDelete && onDelete != null) {
                        DropdownMenuItem(
                            text = { Text("Hapus") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDelete(message)
                            },
                        )
                    }
                }
            }
        }
        if (!isOwn) {
            Spacer(Modifier.weight(1f))
        } else {
            // Avatar sendiri + border terpasang, kelihatan di chat.
            // 12dp sama seperti sisi orang lain: artwork tidak tertutup bubble.
            Spacer(Modifier.width(12.dp))
            DbAvatar(
                name = ownName.ifBlank { message.username },
                avatarUrl = ownAvatarUrl.ifBlank { message.avatarUrl },
                size = 34.dp,
                borderId = ownBorderId,
                onClick = { onProfileClick(message.userId) },
            )
        }
    }
}

@Composable
internal fun DbChatInput(
    replyTo: DbMessage?,
    onCancelReply: () -> Unit,
    sending: Boolean,
    onSend: (String) -> Unit,
    extraAction: (@Composable () -> Unit)? = null,
    // Input sekarang selalu tepat di atas pill pemutar; inset bawah
    // (ime + navigation bar) diurus kolom induk yang memuat input+pill
    // sekaligus, supaya keyboard naik mengangkat keduanya dan input
    // tidak tertutup pill/keyboard. Parameter ini hanya untuk pemakaian
    // input berdiri sendiri tanpa pill di bawahnya.
    applyBottomInsets: Boolean = false,
) {
    var text by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (applyBottomInsets) {
                    Modifier.navigationBarsPadding().imePadding()
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (replyTo != null) {
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Membalas ${replyTo.username}",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            replyTo.body.ifBlank { replyTo.roomTitle },
                            color = DbMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onCancelReply, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Batal balas", tint = DbMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            extraAction?.invoke()
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 500) text = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tulis pesan", color = DbMuted) },
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = DbGlassStrong,
                    unfocusedContainerColor = DbGlass,
                    focusedBorderColor = DbStroke,
                    unfocusedBorderColor = DbStroke,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        val value = text.trim()
                        if (value.isNotEmpty() && !sending) {
                            onSend(value)
                            text = ""
                        }
                    },
                ),
                maxLines = 4,
            )
            Spacer(Modifier.width(8.dp))
            val canSend = text.isNotBlank() && !sending
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (canSend) Color.White else DbGlassStrong)
                    .border(1.dp, DbStroke, CircleShape)
                    .clickable(enabled = canSend) {
                        val value = text.trim()
                        if (value.isNotEmpty()) {
                            onSend(value)
                            text = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Kirim",
                        tint = if (canSend) Color.Black else DbMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Baris kecil "Diminta <nama>" dengan avatar peminta, dipakai header lagu
 * ruang dan sheet Berikutnya. Avatar kosong = inisial (DbAvatar).
 */
@Composable
internal fun DbRequesterLine(
    name: String,
    avatarUrl: String,
    suffix: String = "",
    fontSize: androidx.compose.ui.unit.TextUnit = 13.sp,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DbAvatar(name = name, avatarUrl = avatarUrl, size = 18.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            if (suffix.isBlank()) "Diminta $name" else "Diminta $name · $suffix",
            color = DbMuted,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Satu-satunya pill pemutar di Dengar Bersama (obrolan umum + ruang),
 * persis referensi: cover, judul, badge jumlah pendengar (khusus ruang),
 * artis, hati, play/pause, next. Pill global aplikasi disembunyikan
 * selama rute ini (MainActivity) supaya tidak dobel, dan input chat
 * selalu tepat di atas pill ini.
 *
 * Semua tombol nyata: hati membaca status suka dari database dan
 * men-toggle lewat MusicService.toggleLike (jalur yang sama dengan
 * miniplayer), play/pause + next diteruskan ke pemanggil (host ruang /
 * pemutar lokal). [likeSongId] hanya diisi bila lagu yang tampil memang
 * lagu yang sedang jalan di pemutar lokal — toggleLike bekerja pada lagu
 * lokal, jadi hati tidak ditampilkan bila keduanya beda (tidak ada
 * tombol palsu). Tanpa lagu sama sekali, kontrol tidak ditampilkan.
 */
@Composable
internal fun DbPlayerPill(
    title: String,
    artist: String,
    thumbnailUrl: String,
    isPlaying: Boolean,
    listenerCount: Int? = null,
    likeSongId: String? = null,
    onTogglePlay: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp),
        shape = RoundedCornerShape(28.dp),
        strong = true,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(DbGlassStrong),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnailUrl.startsWith("http")) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = DbMuted,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (listenerCount != null) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "$listenerCount",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(
                        artist,
                        color = DbMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (likeSongId != null) {
                val database = LocalDatabase.current
                val playerConnection = LocalPlayerConnection.current
                val librarySong by database.song(likeSongId)
                    .collectAsState(initial = null)
                val isLiked = librarySong?.song?.liked == true
                IconButton(
                    onClick = { playerConnection?.service?.toggleLike() },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Hapus dari disukai" else "Sukai lagu ini",
                        tint = if (isLiked) DbAccent else Color.White,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            if (onTogglePlay != null) {
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(42.dp)) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Jeda" else "Putar",
                        tint = Color.White,
                        modifier = Modifier.size(29.dp),
                    )
                }
            }
            if (onNext != null) {
                IconButton(onClick = onNext, modifier = Modifier.size(42.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Lagu berikutnya",
                        tint = Color.White,
                        modifier = Modifier.size(27.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DbErrorBox(message: String, onRetry: () -> Unit) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(message, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text("Coba lagi", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun DbErrorBanner(message: String, onRetry: () -> Unit) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(16.dp),
        strong = true,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text("Coba lagi", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Kartu profil
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbBannerImage(model: String, name: String) {
    val dataBitmap = remember(model) {
        if (model.startsWith("data:image")) {
            runCatching {
                val bytes = android.util.Base64.decode(
                    model.substringAfter(",", ""), android.util.Base64.DEFAULT,
                )
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }
    if (dataBitmap != null) {
        Image(
            bitmap = dataBitmap,
            contentDescription = name,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    } else {
        AsyncImage(
            model = model,
            contentDescription = name,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbProfileSheet(
    profile: DbProfile?,
    loading: Boolean,
    onDismiss: () -> Unit,
    isOwnProfile: Boolean = false,
    isBlocked: Boolean = false,
    onToggleBlock: (() -> Unit)? = null,
    localAvatarUrl: String = "",
    localBannerUrl: String = "",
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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (loading || profile == null) {
                Spacer(Modifier.height(28.dp))
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(14.dp))
                Text(
                    if (loading) "Memuat profil…" else "Profil belum tersedia.",
                    color = DbMuted,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(28.dp))
                return@Column
            }
            val bannerModel = localBannerUrl.ifBlank { profile.bannerUrl }
            if (bannerModel.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(DbGlassStrong),
                ) {
                    DbBannerImage(bannerModel, profile.displayName)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0xFF15171C).copy(alpha = 0.55f)),
                                ),
                            ),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            DbAvatar(
                name = profile.displayName.ifBlank { profile.username },
                avatarUrl = localAvatarUrl.ifBlank { profile.avatarUrl },
                size = 104.dp,
                borderId = profile.borderId,
            )
            // Luapan artwork bawah sekitar 30dp dari footprint: beri ruang
            // supaya ujung border tidak menimpa nama di bawahnya.
            Spacer(Modifier.height(28.dp))
            Text(
                profile.displayName.ifBlank { profile.username },
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (profile.bio.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    profile.bio,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text("@${profile.username}", color = DbMuted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            val joined = joinedLabel(profile.joinedAt)
            if (joined.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(joined, color = DbMuted, fontSize = 13.5.sp)
            }
            Spacer(Modifier.height(20.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Streak", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                            Text("Obor", color = DbMuted, fontSize = 13.sp)
                        }
                        Icon(
                            Icons.Rounded.Whatshot,
                            contentDescription = null,
                            tint = Color(0xFFFF7A1A),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${formatCount(profile.streak)} hari",
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Sebulan terakhir",
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${formatCount(profile.minutes30d)} menit",
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Diputar",
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${formatCount(profile.playsTotal)} kali",
                            color = Color.White,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (profile.topSongs.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(
                        "Lagu andalan",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text("30 hari", color = DbMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        profile.topSongs.take(5).forEachIndexed { index, song ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${index + 1}",
                                    color = DbMuted,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(26.dp),
                                    textAlign = TextAlign.Center,
                                )
                                Box(
                                    Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DbGlassStrong),
                                ) {
                                    if (song.thumbnailUrl.startsWith("http")) {
                                        AsyncImage(
                                            model = song.thumbnailUrl,
                                            contentDescription = song.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        song.artist,
                                        color = DbMuted,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (index < profile.topSongs.take(5).lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 94.dp)
                                        .height(1.dp)
                                        .background(Color.White.copy(alpha = 0.07f)),
                                )
                            }
                        }
                    }
                }
            }
            if (!isOwnProfile && onToggleBlock != null) {
                Spacer(Modifier.height(22.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFFE8262D).copy(alpha = if (isBlocked) 0.10f else 0.16f))
                        .border(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .clickable { onToggleBlock() }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = null,
                            tint = Color(0xFFFF8A8A),
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            if (isBlocked) "Buka blokir akun ini" else "Blokir akun ini",
                            color = Color(0xFFFF8A8A),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pesan dan ruang dari akun terblokir disembunyikan di perangkat ini.",
                    color = DbMuted,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sheet undang (kode + QR)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbInviteSheet(
    room: DbRoom,
    onShareToGlobal: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val qr = remember(room.code) { makeQrBitmap("ANTIDOP-RUANG:${room.code}") }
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
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Undang teman", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(5.dp))
            Text(
                room.title,
                color = DbMuted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .size(216.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (qr != null) {
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = "Kode QR ruang ${room.code}",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.Black, modifier = Modifier.size(72.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                room.code.chunked(4).joinToString(" "),
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("Kode ruang · ${room.listenerCount} pendengar", color = DbMuted, fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassSurface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    strong = true,
                    onClick = {
                        copyText(context, "Kode ruang", room.code)
                        toast(context, "Kode ruang disalin")
                    },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salin kode", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable {
                            shareText(
                                context,
                                "Masuk ruang dengar bareng \"${room.title}\" di Antidop Musik. Kode ruang: ${room.code}",
                            )
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Bagikan", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }
                }
            }
            if (onShareToGlobal != null) {
                Spacer(Modifier.height(10.dp))
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    onClick = onShareToGlobal,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kirim kartu ruang ke obrolan umum", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sheet aturan obrolan + akun yang diblokir (menu titik tiga header)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbRulesSheet(onDismiss: () -> Unit) {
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
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Aturan obrolan", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(16.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    listOf(
                        "Bersikap sopan ke sesama pendengar.",
                        "Jangan spam, promosi berulang, atau membanjiri obrolan.",
                        "Dilarang SARA, pelecehan, dan ujaran kebencian.",
                        "Host berhak menutup ruangnya kapan saja.",
                        "Developer bisa menghapus pesan yang melanggar aturan.",
                        "Akun yang mengganggu bisa kamu blokir dari kartu profilnya.",
                    ).forEachIndexed { index, rule ->
                        Row(
                            Modifier.padding(vertical = 11.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                "${index + 1}.",
                                color = DbMuted,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(28.dp),
                            )
                            Text(rule, color = Color.White, fontSize = 14.5.sp, lineHeight = 20.sp)
                        }
                        if (index < 5) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DbBlockedSheet(
    blocked: List<DbBlockedUser>,
    onUnblock: (DbBlockedUser) -> Unit,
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
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Akun yang diblokir", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Pesan dan ruang dari akun ini disembunyikan di perangkatmu.",
                color = DbMuted,
                fontSize = 13.5.sp,
            )
            Spacer(Modifier.height(16.dp))
            if (blocked.isEmpty()) {
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = null,
                            tint = DbMuted,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Belum ada akun yang diblokir. Blokir bisa dari kartu profil pengguna lain.",
                            color = DbMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        blocked.forEachIndexed { index, user ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DbAvatar(name = user.username, avatarUrl = user.avatarUrl, size = 42.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "@${user.username}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(1.dp, DbStroke, RoundedCornerShape(14.dp))
                                        .clickable { onUnblock(user) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    Text("Buka blokir", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (index < blocked.lastIndex) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Layar utama
// ---------------------------------------------------------------------------

internal fun MediaMetadata.toDbSong(
    requestedByName: String = "",
    requestedById: String = "",
    requestedByAvatar: String = "",
): DbSong = DbSong(
    id = id,
    title = title,
    artist = artists.joinToString(", ") { it.name },
    thumbnailUrl = thumbnailUrl.orEmpty(),
    durationSec = duration.coerceAtLeast(0),
    requestedByName = requestedByName,
    requestedById = requestedById,
    requestedByAvatar = requestedByAvatar,
)

internal fun DbSong.toMediaMetadata(): MediaMetadata = MediaMetadata(
    id = id,
    title = title,
    artists = listOf(MediaMetadata.Artist(id = null, name = artist)),
    duration = durationSec,
    thumbnailUrl = thumbnailUrl.ifBlank { null },
)

@Composable
fun DengarBersamaScreen(navController: NavController) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    // Lagu lokal untuk pill di bawah tab. produceState (bukan
    // collectAsState kondisional) supaya aman saat playerConnection
    // berubah dari null menjadi terisi setelah service terhubung.
    val localMetadata by produceState<MediaMetadata?>(
        initialValue = playerConnection?.mediaMetadata?.value,
        playerConnection,
    ) {
        playerConnection?.mediaMetadata?.collect { value = it }
    }
    val localPlaying by produceState(
        initialValue = playerConnection?.isPlaying?.value == true,
        playerConnection,
    ) {
        playerConnection?.isPlaying?.collect { value = it }
    }

    var identity by remember { mutableStateOf<DbIdentity?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var onlineCount by remember { mutableIntStateOf(1) }
    var realtimeConnected by remember { mutableStateOf(false) }

    val globalMessages = remember { mutableStateListOf<DbMessage>() }
    val rooms = remember { mutableStateListOf<DbRoom>() }
    var replyGlobal by remember { mutableStateOf<DbMessage?>(null) }
    var sendingGlobal by remember { mutableStateOf(false) }
    var lastSentAt by remember { mutableLongStateOf(0L) }

    var activeRoom by remember { mutableStateOf<DbRoom?>(null) }
    var viewingRoom by remember { mutableStateOf(false) }
    val members = remember { mutableStateListOf<DbMember>() }
    val queue = remember { mutableStateListOf<DbQueueItem>() }
    val roomMessages = remember { mutableStateListOf<DbMessage>() }

    var profileUserId by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<DbProfile?>(null) }
    var profileLoading by remember { mutableStateOf(false) }

    val blockedUsers = remember { mutableStateListOf<DbBlockedUser>() }
    var headerMenuOpen by remember { mutableStateOf(false) }
    var showRulesSheet by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    fun refreshBlocked() {
        blockedUsers.clear()
        blockedUsers.addAll(DengarBersamaClient.loadBlockedUsers(context))
    }
    LaunchedEffect(Unit) { refreshBlocked() }
    val blockedIds = blockedUsers.map { it.userId }.toSet()

    // Border terpasang tiap pengguna (dari profiles_public) untuk avatar
    // obrolan umum, obrolan ruang, dan baris member.
    val borderIds = remember { mutableStateMapOf<String, String>() }
    val chatBorderIds = remember { mutableStateMapOf<String, String>() }
    var showChatBorderPicker by remember { mutableStateOf(false) }
    val borderWantedIds = (
        globalMessages.map { it.userId } + roomMessages.map { it.userId } +
            members.map { it.userId } + listOfNotNull(identity?.userId)
        ).distinct()
    LaunchedEffect(borderWantedIds) {
        val missing = borderWantedIds.filter { it !in borderIds }
        if (missing.isNotEmpty()) {
            runCatching { DengarBersamaClient.fetchProfileDecor(missing) }
                .onSuccess { (avatarBorders, chatBorders) ->
                    // Tandai yang tidak ketemu sebagai kosong agar tidak
                    // diminta berulang-ulang.
                    missing.forEach { id ->
                        borderIds[id] = avatarBorders[id].orEmpty()
                        chatBorderIds[id] = chatBorders[id].orEmpty()
                    }
                }
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var inviteRoom by remember { mutableStateOf<DbRoom?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun fail(e: Exception) {
        val message = (e as? DbException)?.message ?: "Terjadi kesalahan. Coba lagi."
        if (globalMessages.isEmpty() && rooms.isEmpty()) loadError = message
        toast(context, message)
    }

    fun refreshGlobal() {
        scope.launch {
            runCatching { DengarBersamaClient.fetchGlobalMessages() }
                .onSuccess { fresh ->
                    globalMessages.clear()
                    globalMessages.addAll(fresh)
                    loadError = null
                }
                .onFailure { if (it is Exception) fail(it) }
        }
    }

    fun refreshRooms() {
        scope.launch {
            runCatching { DengarBersamaClient.fetchActiveRooms() }
                .onSuccess { fresh ->
                    rooms.clear()
                    rooms.addAll(fresh)
                    loadError = null
                }
                .onFailure { if (it is Exception) fail(it) }
        }
    }

    fun refreshRoomParts(roomId: String) {
        scope.launch {
            runCatching {
                val freshMembers = DengarBersamaClient.fetchMembers(roomId)
                members.clear()
                members.addAll(freshMembers)
            }
            runCatching {
                val freshQueue = DengarBersamaClient.fetchQueue(roomId)
                queue.clear()
                queue.addAll(freshQueue)
            }
            runCatching {
                val freshMessages = DengarBersamaClient.fetchRoomMessages(roomId)
                roomMessages.clear()
                roomMessages.addAll(freshMessages)
            }
        }
    }

    fun refreshActiveRoom(includeBackground: Boolean = false) {
        val room = activeRoom ?: return
        scope.launch {
            // Fetch ringan tanpa data URI latar: fungsi ini terpicu event
            // realtime rooms (termasuk publish playback host tiap +-10
            // detik) dan polling cadangan, jadi mengunduh latar beberapa
            // MB di sini akan boros kuota. Latar yang sudah diketahui
            // dipertahankan; perubahan latar diantar fetch penuh berkala
            // sinkron member (+-30 detik) dan fetch penuh saat masuk
            // ruang / override lokal host.
            runCatching {
                DengarBersamaClient.fetchRoom(room.id, includeBackground = includeBackground)
            }
                .onSuccess { fresh ->
                    if (fresh == null) {
                        if (identity != null && room.hostId != identity?.userId) {
                            toast(context, "Ruang sudah ditutup host.")
                        }
                        activeRoom = null
                        viewingRoom = false
                        members.clear()
                        queue.clear()
                        roomMessages.clear()
                    } else {
                        val prev = activeRoom
                        activeRoom = if (!fresh.backgroundKnown && prev != null &&
                            prev.id == fresh.id && prev.backgroundUrl.isNotBlank()
                        ) {
                            fresh.copy(
                                backgroundUrl = prev.backgroundUrl,
                                backgroundType = prev.backgroundType,
                                backgroundKnown = prev.backgroundKnown,
                            )
                        } else {
                            fresh
                        }
                    }
                }
        }
        refreshRoomParts(room.id)
    }

    fun enterRoom(room: DbRoom) {
        val me = identity ?: return
        busy = true
        scope.launch {
            runCatching { DengarBersamaClient.joinRoom(room.id, me) }
                .onSuccess {
                    val prevRoom = activeRoom
                    activeRoom = if (prevRoom != null && prevRoom.id == room.id &&
                        !room.backgroundKnown
                    ) {
                        room.copy(
                            backgroundUrl = prevRoom.backgroundUrl,
                            backgroundType = prevRoom.backgroundType,
                            backgroundKnown = prevRoom.backgroundKnown,
                        )
                    } else {
                        room
                    }
                    viewingRoom = true
                    refreshRoomParts(room.id)
                    refreshRooms()
                    // Daftar ruang tidak mengambil background_url (data URI
                    // besar); ambil baris penuh sekali supaya latar ruang
                    // langsung tampil untuk host maupun member.
                    scope.launch {
                        runCatching { DengarBersamaClient.fetchRoom(room.id) }
                            .onSuccess { fresh ->
                                if (fresh != null && activeRoom?.id == room.id) {
                                    activeRoom = fresh
                                }
                            }
                    }
                }
                .onFailure { if (it is Exception) fail(it) }
            busy = false
        }
    }

    fun leaveActiveRoom() {
        val room = activeRoom ?: return
        val me = identity ?: return
        val wasHost = room.hostId == me.userId
        activeRoom = null
        viewingRoom = false
        members.clear()
        queue.clear()
        roomMessages.clear()
        scope.launch {
            runCatching {
                if (wasHost) {
                    DengarBersamaClient.deleteRoom(room.id)
                } else {
                    DengarBersamaClient.leaveRoom(room.id, me.userId)
                }
            }
            refreshRooms()
        }
        toast(context, if (wasHost) "Ruang ditutup." else "Keluar dari ruang.")
    }

    fun openProfile(userId: String) {
        profileUserId = userId
        profile = null
        profileLoading = true
        scope.launch {
            runCatching { DengarBersamaClient.fetchProfile(userId) }
                .onSuccess { profile = it }
                .onFailure { profile = null }
            profileLoading = false
        }
    }

    // Muat identitas, publish profil, ambil data awal. Tiap bagian
    // independen: satu gagal (mis. GRANT belum ada) tidak mengosongkan
    // bagian lain, dan kerangka tab tetap tampil.
    fun retryLoad() {
        loading = true
        scope.launch {
            var firstError: String? = null
            val me = runCatching { DengarBersamaClient.loadIdentity(context) }
                .onFailure { e ->
                    if (e is Exception) firstError = (e as? DbException)?.message
                        ?: "Tidak bisa memuat Dengar Bersama. Periksa koneksi internetmu."
                }
                .getOrNull()
            if (me != null) {
                identity = me
                runCatching { DengarBersamaClient.publishProfile(context, database, me) }
                    .onFailure { e ->
                        if (e is Exception && firstError == null) {
                            firstError = (e as? DbException)?.message
                        }
                    }
            }
            runCatching { DengarBersamaClient.fetchGlobalMessages() }
                .onSuccess { fresh ->
                    globalMessages.clear()
                    globalMessages.addAll(fresh)
                }
                .onFailure { e ->
                    if (e is Exception && firstError == null) {
                        firstError = (e as? DbException)?.message
                            ?: "Tidak bisa memuat obrolan umum."
                    }
                }
            runCatching { DengarBersamaClient.fetchActiveRooms() }
                .onSuccess { fresh ->
                    rooms.clear()
                    rooms.addAll(fresh)
                }
                .onFailure { e ->
                    if (e is Exception && firstError == null) {
                        firstError = (e as? DbException)?.message
                            ?: "Tidak bisa memuat daftar ruang."
                    }
                }
            loadError = firstError
            loading = false
        }
    }

    LaunchedEffect(Unit) { retryLoad() }

    // Realtime + presence.
    val me = identity
    DisposableEffect(me?.userId) {
        if (me == null) {
            onDispose { }
        } else {
            val debounceJobs = mutableMapOf<String, Job>()
            fun debounced(table: String, action: () -> Unit) {
                debounceJobs[table]?.cancel()
                debounceJobs[table] = scope.launch {
                    delay(350)
                    action()
                }
            }
            val session = DengarBersamaClient.RealtimeSession(
                identity = me,
                onTableChange = { table ->
                    when (table) {
                        "global_messages" -> debounced(table) { refreshGlobal() }
                        "rooms" -> debounced(table) {
                            refreshRooms()
                            if (activeRoom != null) refreshActiveRoom()
                        }
                        "room_messages", "room_members", "room_queue" -> {
                            val room = activeRoom
                            if (room != null) debounced(table) { refreshRoomParts(room.id) }
                        }
                    }
                },
                onPresenceCount = { count ->
                    scope.launch(Dispatchers.Main) { onlineCount = count }
                },
                onConnectionChange = { connected ->
                    scope.launch(Dispatchers.Main) { realtimeConnected = connected }
                },
            )
            session.connect()
            val heartbeatJob = scope.launch {
                while (true) {
                    delay(25_000)
                    session.heartbeat()
                }
            }
            onDispose {
                heartbeatJob.cancel()
                debounceJobs.values.forEach { it.cancel() }
                session.close()
            }
        }
    }

    // Cadangan bila WebSocket gagal: segarkan pelan-pelan selama layar terbuka.
    LaunchedEffect(realtimeConnected) {
        if (realtimeConnected) return@LaunchedEffect
        while (true) {
            delay(6_000)
            if (!realtimeConnected && identity != null) {
                refreshGlobal()
                refreshRooms()
                if (activeRoom != null) refreshActiveRoom()
            }
        }
    }

    // Mesin sinkron ruang (host menerbitkan, member mengikuti).
    val roomNow = activeRoom
    if (me != null && roomNow != null && playerConnection != null) {
        DbRoomSync(
            identity = me,
            room = roomNow,
            queue = queue.toList(),
            playerConnection = playerConnection,
            memberCount = members.size,
            onRoomUpdated = { fresh ->
                // Fetch ringan sinkron member tidak membawa kolom latar:
                // pertahankan latar yang sudah diketahui. Fetch penuh
                // (backgroundKnown) tetap otoritatif, termasuk saat host
                // menghapus latar.
                val prev = activeRoom
                activeRoom = if (!fresh.backgroundKnown && prev != null &&
                    prev.id == fresh.id && prev.backgroundUrl.isNotBlank()
                ) {
                    fresh.copy(
                        backgroundUrl = prev.backgroundUrl,
                        backgroundType = prev.backgroundType,
                        backgroundKnown = prev.backgroundKnown,
                    )
                } else {
                    fresh
                }
            },
            onQueueChanged = { refreshRoomParts(roomNow.id) },
        )
    }

    DbBackground {
        if (viewingRoom && roomNow != null && me != null) {
            DengarBersamaRoomScreen(
                identity = me,
                room = roomNow,
                members = members.toList(),
                queue = queue.toList(),
                messages = roomMessages.filterNot { it.userId in blockedIds },
                borderIds = borderIds,
                chatBorderIds = chatBorderIds,
                playerConnection = playerConnection,
                onBack = { viewingRoom = false },
                onLeave = { leaveActiveRoom() },
                onProfileClick = { openProfile(it) },
                onInvite = { inviteRoom = roomNow },
                onRefresh = { refreshActiveRoom() },
                onBackgroundChanged = { refreshActiveRoom(includeBackground = true) },
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                // Header
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassSurface(shape = CircleShape, onClick = { navController.popBackStack() }) {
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
                        "Dengar Bersama",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        GlassSurface(shape = CircleShape, onClick = { headerMenuOpen = true }) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "Menu Dengar Bersama",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = headerMenuOpen,
                            onDismissRequest = { headerMenuOpen = false },
                            containerColor = Color(0xFF1B1E25),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Aturan obrolan", color = Color.White) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Info, contentDescription = null, tint = Color.White)
                                },
                                onClick = {
                                    headerMenuOpen = false
                                    showRulesSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Border chat", color = Color.White) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = Color.White)
                                },
                                onClick = {
                                    headerMenuOpen = false
                                    showChatBorderPicker = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Akun yang diblokir", color = Color.White) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Block, contentDescription = null, tint = Color.White)
                                },
                                onClick = {
                                    headerMenuOpen = false
                                    refreshBlocked()
                                    showBlockedSheet = true
                                },
                            )
                        }
                    }
                }

                // Tab Ruang | Obrolan umum
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(DbGlass)
                        .border(1.dp, DbStroke, RoundedCornerShape(26.dp))
                        .padding(4.dp),
                ) {
                    listOf("Ruang", "Obrolan umum").forEachIndexed { index, label ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (tab == index) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                                )
                                .clickable { tab = index }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Bar ruang aktif (lagi di dalam ruang tapi lihat tab lain)
                if (roomNow != null) {
                    Spacer(Modifier.height(10.dp))
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        strong = true,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    roomNow.title,
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    roomNow.currentSong?.let { "${it.title} · ${it.artist}" }
                                        ?: "${roomNow.listenerCount} pendengar",
                                    color = DbMuted,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { viewingRoom = true }) {
                                Text("Kembali", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { leaveActiveRoom() }) {
                                Text("Keluar", color = DbAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Kerangka tab SELALU tampil (tombol Buka ruang/Gabung dan
                // input obrolan bisa dipencet); error/loading jadi banner
                // kecil di atasnya, bukan layar kosong.
                Column(Modifier.weight(1f)) {
                    val currentError = loadError
                    if (currentError != null) {
                        DbErrorBanner(currentError) {
                            loadError = null
                            retryLoad()
                        }
                    } else if (loading) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Menghubungkan ke server…", color = DbMuted, fontSize = 13.sp)
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        if (tab == 0) DbRoomsTab(
                            rooms = rooms.filterNot { it.hostId in blockedIds },
                            busy = busy,
                            onCreate = { showCreateDialog = true },
                            onJoinCode = { showJoinDialog = true },
                            onOpenRoom = { room -> enterRoom(room) },
                        )
                        else DbGlobalTab(
                            identity = me,
                            borderIds = borderIds,
                            chatBorderIds = chatBorderIds,
                            activeRoomId = roomNow?.id,
                            onOpenActiveRoom = { viewingRoom = true },
                            messages = globalMessages.filterNot { it.userId in blockedIds },
                            onlineCount = onlineCount,
                            replyTo = replyGlobal,
                            onCancelReply = { replyGlobal = null },
                            sending = sendingGlobal,
                            canShareRoom = roomNow != null,
                            onShareRoom = {
                                val room = roomNow
                                val sender = me
                                if (room != null && sender != null) {
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastSentAt < 2_000) {
                                        toast(context, "Pelan-pelan ya, tunggu 2 detik.")
                                    } else {
                                        lastSentAt = nowMs
                                        sendingGlobal = true
                                        scope.launch {
                                            runCatching {
                                                DengarBersamaClient.sendGlobalMessage(
                                                    sender, "", roomCard = room,
                                                )
                                            }.onSuccess { refreshGlobal() }
                                                .onFailure { if (it is Exception) fail(it) }
                                            sendingGlobal = false
                                        }
                                    }
                                }
                            },
                            onSend = { text ->
                                val sender = me
                                if (sender != null) {
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastSentAt < 2_000) {
                                        toast(context, "Pelan-pelan ya, tunggu 2 detik.")
                                    } else {
                                        lastSentAt = nowMs
                                        sendingGlobal = true
                                        val reply = replyGlobal
                                        scope.launch {
                                            runCatching {
                                                DengarBersamaClient.sendGlobalMessage(
                                                    sender,
                                                    DengarBersamaClient.filterProfanity(text),
                                                    replyTo = reply,
                                                )
                                            }.onSuccess {
                                                replyGlobal = null
                                                refreshGlobal()
                                            }.onFailure { if (it is Exception) fail(it) }
                                            sendingGlobal = false
                                        }
                                    }
                                }
                            },
                            onReply = { replyGlobal = it },
                            onDelete = { message ->
                                scope.launch {
                                    runCatching { DengarBersamaClient.deleteGlobalMessage(message.id) }
                                        .onSuccess { refreshGlobal() }
                                        .onFailure { if (it is Exception) fail(it) }
                                }
                            },
                            onProfileClick = { openProfile(it) },
                            onJoinRoomCard = { message ->
                                val roomId = message.roomId
                                if (roomId != null) {
                                    busy = true
                                    scope.launch {
                                        runCatching { DengarBersamaClient.fetchRoom(roomId) }
                                            .onSuccess { room ->
                                                if (room == null) {
                                                    toast(context, "Ruang itu sudah ditutup.")
                                                } else {
                                                    enterRoom(room)
                                                }
                                            }
                                            .onFailure { if (it is Exception) fail(it) }
                                        busy = false
                                    }
                                }
                            },
                        )
                    }
                }

                // Satu pill pemutar untuk seluruh Dengar Bersama di luar
                // layar ruang (di dalam ruang pill-nya sendiri, ber-badge
                // pendengar). Pill global aplikasi disembunyikan selama
                // rute ini, jadi tidak dobel dan input tidak tertutup.
                val inRoomAsMember = roomNow != null && me != null &&
                    roomNow.hostId != me.userId
                DbPlayerPill(
                    title = localMetadata?.title ?: "Belum ada lagu",
                    artist = localMetadata?.artists
                        ?.joinToString(", ") { it.name }
                        ?: "Putar lagu dari Beranda",
                    thumbnailUrl = localMetadata?.thumbnailUrl.orEmpty(),
                    isPlaying = localPlaying,
                    likeSongId = localMetadata?.id,
                    onTogglePlay = if (localMetadata == null || playerConnection == null) {
                        null
                    } else {
                        {
                            if (inRoomAsMember) {
                                toast(context, "Yang ngatur lagu host ruang ini.")
                            } else {
                                playerConnection.togglePlayPause()
                            }
                        }
                    },
                    onNext = if (localMetadata == null || playerConnection == null) {
                        null
                    } else {
                        {
                            if (inRoomAsMember) {
                                toast(context, "Yang ngatur lagu host ruang ini.")
                            } else {
                                playerConnection.seekToNext()
                            }
                        }
                    },
                )
            }
        }
    }

    if (showCreateDialog) {
        DbTextDialog(
            title = "Buka ruang",
            label = "Nama ruang",
            placeholder = "mis. galau bareng",
            confirmText = "Buka ruang",
            onDismiss = { showCreateDialog = false },
            onConfirm = { title ->
                showCreateDialog = false
                val host = me
                if (host != null) {
                    busy = true
                    scope.launch {
                        val current = playerConnection?.mediaMetadata?.value
                        val position = runCatching {
                            playerConnection?.player?.currentPosition ?: 0L
                        }.getOrDefault(0L)
                        val playing = playerConnection?.isPlaying?.value == true
                        runCatching {
                            DengarBersamaClient.createRoom(
                                host, title, current?.toDbSong(), position, playing,
                            )
                        }.onSuccess { room ->
                            enterRoom(room)
                            inviteRoom = room
                        }.onFailure { if (it is Exception) fail(it) }
                        busy = false
                    }
                }
            },
        )
    }

    if (showJoinDialog) {
        DbTextDialog(
            title = "Gabung dengan kode",
            label = "Kode ruang",
            placeholder = "8 karakter, mis. AB3K9XYZ",
            confirmText = "Gabung",
            uppercase = true,
            onDismiss = { showJoinDialog = false },
            onConfirm = { code ->
                showJoinDialog = false
                busy = true
                scope.launch {
                    runCatching { DengarBersamaClient.fetchRoomByCode(code) }
                        .onSuccess { room ->
                            if (room == null) {
                                toast(context, "Kode ruang tidak ditemukan. Periksa lagi ya.")
                            } else {
                                enterRoom(room)
                            }
                        }
                        .onFailure { if (it is Exception) fail(it) }
                    busy = false
                }
            },
        )
    }

    inviteRoom?.let { room ->
        DbInviteSheet(
            room = room,
            onShareToGlobal = {
                inviteRoom = null
                val sender = me
                if (sender != null) {
                    scope.launch {
                        runCatching {
                            DengarBersamaClient.sendGlobalMessage(sender, "", roomCard = room)
                        }.onSuccess {
                            toast(context, "Kartu ruang terkirim ke obrolan umum.")
                            refreshGlobal()
                        }.onFailure { if (it is Exception) fail(it) }
                    }
                }
            },
            onDismiss = { inviteRoom = null },
        )
    }

    if (showRulesSheet) {
        DbRulesSheet(onDismiss = { showRulesSheet = false })
    }

    if (showBlockedSheet) {
        DbBlockedSheet(
            blocked = blockedUsers.toList(),
            onUnblock = { user ->
                DengarBersamaClient.unblockUser(context, user.userId)
                refreshBlocked()
                toast(context, "Blokir @${user.username} dibuka.")
            },
            onDismiss = { showBlockedSheet = false },
        )
    }

    if (showChatBorderPicker && me != null) {
        ChatBubbleStylePicker(
            currentId = me.chatBorderId.ifBlank { ChatBubbleStyles.NONE_ID },
            level = me.level,
            streakDays = me.streakDays,
            isDeveloper = me.isDeveloper,
            onDismiss = { showChatBorderPicker = false },
            onSave = { picked ->
                showChatBorderPicker = false
                DengarBersamaClient.saveChatBorderId(context, picked)
                val updated = me.copy(chatBorderId = picked)
                identity = updated
                chatBorderIds[me.userId] = picked
                scope.launch {
                    DengarBersamaClient.publishChatBorder(updated, picked)
                }
                toast(context, "Border chat diterapkan.")
            },
        )
    }

    if (profileUserId != null) {
        val targetId = profileUserId
        DbProfileSheet(
            profile = profile,
            loading = profileLoading,
            onDismiss = {
                profileUserId = null
                profile = null
            },
            isOwnProfile = targetId != null && targetId == identity?.userId,
            localAvatarUrl = if (targetId != null && targetId == identity?.userId) {
                identity?.localAvatarUri.orEmpty()
            } else {
                ""
            },
            localBannerUrl = if (targetId != null && targetId == identity?.userId) {
                identity?.localBannerUri.orEmpty()
            } else {
                ""
            },
            isBlocked = targetId != null && targetId in blockedIds,
            onToggleBlock = {
                val target = profile
                if (target != null) {
                    if (target.userId in blockedIds) {
                        DengarBersamaClient.unblockUser(context, target.userId)
                        toast(context, "Blokir @${target.username} dibuka.")
                    } else {
                        DengarBersamaClient.blockUser(
                            context,
                            DbBlockedUser(target.userId, target.username, target.avatarUrl),
                        )
                        toast(context, "@${target.username} diblokir. Pesan dan ruangnya disembunyikan.")
                    }
                    refreshBlocked()
                    profileUserId = null
                    profile = null
                }
            },
        )
    }
}

@Composable
internal fun DbTextDialog(
    title: String,
    label: String,
    placeholder: String,
    confirmText: String,
    uppercase: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1B1E25),
        title = { Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { value ->
                    text = if (uppercase) value.uppercase(Locale.US).take(12) else value.take(80)
                },
                label = { Text(label, color = DbMuted) },
                placeholder = { Text(placeholder, color = DbMuted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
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
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(confirmText, color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = DbMuted)
            }
        },
    )
}

// ---------------------------------------------------------------------------
// Tab Ruang
// ---------------------------------------------------------------------------

@Composable
internal fun DbRoomsTab(
    rooms: List<DbRoom>,
    busy: Boolean,
    onCreate: () -> Unit,
    onJoinCode: () -> Unit,
    onOpenRoom: (DbRoom) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White)
                    .clickable(enabled = !busy) { onCreate() }
                    .padding(vertical = 17.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buka ruang", color = Color.Black, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                strong = true,
                onClick = if (busy) null else onJoinCode,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 17.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("Gabung dengan kode", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Ruang aktif",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                // Ruang aman pill mode melayang tepi kiri (26dp): heading
                // tidak tertimpa pill saat posisinya sejajar tengah layar.
                modifier = Modifier.padding(start = 22.dp),
            )
        }
        if (rooms.isEmpty()) {
            item {
                Text(
                    "Belum ada ruang aktif.",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        items(rooms, key = { it.id }) { room ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = !busy) { onOpenRoom(room) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DbGlassStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumb = room.currentSong?.thumbnailUrl.orEmpty()
                    if (thumb.startsWith("http")) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = room.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = DbMuted, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        room.title,
                        color = Color.White,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "@${room.hostName} · ${room.listenerCount} pendengar",
                        color = DbMuted,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    room.currentSong?.let { song ->
                        Text(
                            "${song.title} · ${song.artist}",
                            color = DbMuted,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (room.isPlaying) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF35D07F)),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

// ---------------------------------------------------------------------------
// Tab Obrolan umum
// ---------------------------------------------------------------------------

@Composable
internal fun DbGlobalTab(
    identity: DbIdentity?,
    borderIds: Map<String, String> = emptyMap(),
    chatBorderIds: Map<String, String> = emptyMap(),
    activeRoomId: String? = null,
    onOpenActiveRoom: () -> Unit = {},
    messages: List<DbMessage>,
    onlineCount: Int,
    replyTo: DbMessage?,
    onCancelReply: () -> Unit,
    sending: Boolean,
    canShareRoom: Boolean,
    onShareRoom: () -> Unit,
    onSend: (String) -> Unit,
    onReply: (DbMessage) -> Unit,
    onDelete: (DbMessage) -> Unit,
    onProfileClick: (String) -> Unit,
    onJoinRoomCard: (DbMessage) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            "${formatCount(onlineCount.coerceAtLeast(1))} orang online",
            color = DbMuted,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp),
        )
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f)) {
                Text(
                    "Belum ada pesan.",
                    color = DbMuted,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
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
                    val ownMessage = identity != null && message.userId == identity.userId
                    DbMessageBubble(
                        message = message,
                        isOwn = ownMessage,
                        borderId = borderIds[message.userId].orEmpty(),
                        ownName = identity?.displayName.orEmpty(),
                        ownAvatarUrl = identity?.let { it.localAvatarUri.ifBlank { it.avatarUrl } }
                            .orEmpty(),
                        ownBorderId = identity?.borderId?.ifBlank { borderIds[identity.userId].orEmpty() }
                            ?: borderIds[message.userId].orEmpty(),
                        chatBorderId = if (ownMessage) {
                            identity?.chatBorderId.orEmpty()
                        } else {
                            chatBorderIds[message.userId].orEmpty()
                        },
                        canDelete = ownMessage || identity?.isDeveloper == true,
                        roomCardActionLabel = if (
                            message.roomId != null && message.roomId == activeRoomId
                        ) {
                            "Kembali"
                        } else {
                            "Gabung"
                        },
                        onProfileClick = onProfileClick,
                        onReply = onReply,
                        onDelete = onDelete,
                        onJoinRoom = { msg ->
                            if (msg.roomId != null && msg.roomId == activeRoomId) {
                                onOpenActiveRoom()
                            } else {
                                onJoinRoomCard(msg)
                            }
                        },
                    )
                }
            }
        }
        DbChatInput(
            replyTo = replyTo,
            onCancelReply = onCancelReply,
            sending = sending,
            onSend = onSend,
            extraAction = if (canShareRoom) {
                {
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(DbGlassStrong)
                            .border(1.dp, DbStroke, CircleShape)
                            .clickable { onShareRoom() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = "Kirim kartu ruang",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            } else {
                null
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Mesin sinkron ruang
// ---------------------------------------------------------------------------

@Composable
internal fun DbRoomSync(
    identity: DbIdentity,
    room: DbRoom,
    queue: List<DbQueueItem>,
    playerConnection: PlayerConnection,
    memberCount: Int,
    onRoomUpdated: (DbRoom) -> Unit,
    onQueueChanged: () -> Unit,
) {
    val isHost = room.hostId == identity.userId
    val queueState = rememberUpdatedStateCompat(queue)
    val memberCountState = rememberUpdatedStateCompat(memberCount)
    val roomState = rememberUpdatedStateCompat(room)

    if (isHost) {
        LaunchedEffect(room.id) {
            var lastSongId = ""
            var lastPlaying: Boolean? = null
            var lastPublishedAt = 0L
            var lastPublishedPosition = 0L
            var lastAdvanceAt = 0L
            var lastHeartbeatAt = 0L
            // Peminta lagu yang sedang jalan, dilacak per putaran lagu.
            // Dulu publish berkala mencari peminta di antrean SAAT ITU:
            // begitu lagu antrean diputar, itemnya ditandai played dan
            // hilang dari antrean, jadi publish berikutnya (<=10 detik)
            // menimpa requested_by_name jadi kosong dan label "Diminta X"
            // hilang dari header/Berikutnya. Sekarang peminta ditangkap
            // saat lagu mulai dan dipertahankan selama lagu itu jalan;
            // lagu pilihan host sendiri tetap tanpa label.
            var attributedSongId = ""
            var attributedAt = 0L
            var requesterName = ""
            var requesterId = ""
            var requesterAvatar = ""
            while (true) {
                delay(1_500)
                val metadata = playerConnection.mediaMetadata.value
                val playing = playerConnection.isPlaying.value
                val position = runCatching { playerConnection.player.currentPosition }
                    .getOrDefault(0L).coerceAtLeast(0L)
                val duration = runCatching { playerConnection.player.duration }
                    .getOrDefault(0L)
                val state = runCatching { playerConnection.player.playbackState }
                    .getOrDefault(0)
                val now = System.currentTimeMillis()

                // Lagu habis: ambil permintaan berikutnya dari antrean.
                val ended = state == androidx.media3.common.Player.STATE_ENDED ||
                    (duration > 0 && position >= duration - 700 && playing)
                val nextItem = queueState.value.firstOrNull()
                if (ended && nextItem != null && now - lastAdvanceAt > 4_000) {
                    lastAdvanceAt = now
                    runCatching {
                        DengarBersamaClient.markQueuePlayed(nextItem.id)
                        playerConnection.playQueue(
                            ListQueue(
                                title = room.title,
                                items = listOf(nextItem.song.toMediaMetadata().toMediaItem()),
                                startIndex = 0,
                                position = 0L,
                            ),
                        )
                        DengarBersamaClient.updateRoomPlayback(
                            room.id,
                            nextItem.song.copy(
                                requestedByName = nextItem.song.requestedByName
                                    .ifBlank { nextItem.username },
                                requestedById = nextItem.song.requestedById
                                    .ifBlank { nextItem.requestedBy },
                            ),
                            0L,
                            true,
                        )
                        attributedSongId = nextItem.song.id
                        attributedAt = now
                        requesterName = nextItem.username
                        requesterId = nextItem.requestedBy
                        requesterAvatar = nextItem.song.requestedByAvatar
                        lastSongId = nextItem.song.id
                        lastPlaying = true
                        lastPublishedAt = now
                        lastPublishedPosition = 0L
                        onQueueChanged()
                    }
                    continue
                }

                if (metadata == null) continue

                // Atribusi peminta untuk putaran lagu ini. Sumber, urut:
                // item antrean dengan lagu yang sama (host baru menekan
                // putar dari Berikutnya / lagu antrean mulai), lalu baris
                // ruang yang sudah terisi peminta (host masuk lagi /
                // aplikasi dibuka ulang di tengah lagu permintaan).
                // Atribusi kosong hanya boleh naik jadi terisi dalam 8
                // detik pertama lagu, supaya lagu pilihan host yang
                // kebetulan diminta orang lain di tengah jalan tidak
                // tiba-tiba berlabel "Diminta".
                if (metadata.id != attributedSongId) {
                    attributedSongId = metadata.id
                    attributedAt = now
                    requesterName = ""
                    requesterId = ""
                    requesterAvatar = ""
                }
                if (requesterName.isBlank() && now - attributedAt <= 8_000) {
                    val queueMatch = queueState.value
                        .firstOrNull { it.song.id == metadata.id }
                    val roomSong = roomState.value.currentSong
                    when {
                        queueMatch != null -> {
                            requesterName = queueMatch.username
                            requesterId = queueMatch.requestedBy
                            requesterAvatar = queueMatch.song.requestedByAvatar
                        }
                        roomSong != null && roomSong.id == metadata.id &&
                            roomSong.requestedByName.isNotBlank() -> {
                            requesterName = roomSong.requestedByName
                            requesterId = roomSong.requestedById
                            requesterAvatar = roomSong.requestedByAvatar
                        }
                    }
                }

                val expected = if (lastPlaying == true) {
                    lastPublishedPosition + (now - lastPublishedAt)
                } else {
                    lastPublishedPosition
                }
                val drift = abs(position - expected)
                val shouldPublish = metadata.id != lastSongId ||
                    playing != lastPlaying ||
                    drift > 3_000 ||
                    now - lastPublishedAt > 10_000
                if (shouldPublish) {
                    runCatching {
                        DengarBersamaClient.updateRoomPlayback(
                            room.id,
                            metadata.toDbSong(requesterName, requesterId, requesterAvatar),
                            position,
                            playing,
                        )
                    }.onSuccess {
                        lastSongId = metadata.id
                        lastPlaying = playing
                        lastPublishedAt = now
                        lastPublishedPosition = position
                    }
                }
                if (now - lastHeartbeatAt > 20_000) {
                    lastHeartbeatAt = now
                    runCatching {
                        DengarBersamaClient.heartbeatRoom(
                            room.id,
                            memberCountState.value.coerceAtLeast(1),
                        )
                    }
                }
            }
        }
    } else {
        // Member: ikuti lagu/posisi host.
        LaunchedEffect(room.id, room.currentSong?.id, room.isPlaying, room.startedAtMs) {
            val song = room.currentSong ?: return@LaunchedEffect
            val targetPosition = if (room.isPlaying && room.startedAtMs > 0) {
                room.positionMs + (System.currentTimeMillis() - room.startedAtMs)
            } else {
                room.positionMs
            }.coerceAtLeast(0L)
            val currentId = playerConnection.mediaMetadata.value?.id
            if (currentId != song.id) {
                runCatching {
                    playerConnection.playQueue(
                        ListQueue(
                            title = room.title,
                            items = listOf(song.toMediaMetadata().toMediaItem()),
                            startIndex = 0,
                            position = targetPosition,
                        ),
                    )
                    if (!room.isPlaying) {
                        delay(600)
                        runCatching { playerConnection.player.pause() }
                    }
                }
            } else {
                val position = runCatching { playerConnection.player.currentPosition }
                    .getOrDefault(0L)
                if (abs(position - targetPosition) > 2_500) {
                    runCatching { playerConnection.seekTo(targetPosition) }
                }
                val playingNow = playerConnection.isPlaying.value
                if (room.isPlaying && !playingNow) {
                    runCatching { playerConnection.player.play() }
                } else if (!room.isPlaying && playingNow) {
                    runCatching { playerConnection.player.pause() }
                }
            }
        }
        // Koreksi drift berkala tanpa fetch agresif. Fetch ringan tanpa
        // data URI latar (bisa beberapa MB) tiap 5 detik; fetch penuh
        // tiap +-30 detik supaya ganti/hapus latar host tetap sampai ke
        // member walau event realtime-nya terlewat, tanpa keluar ruang.
        LaunchedEffect(room.id) {
            var tick = 0
            while (true) {
                delay(5_000)
                tick++
                val fresh = runCatching {
                    DengarBersamaClient.fetchRoom(
                        room.id,
                        includeBackground = tick % 6 == 0,
                    )
                }.getOrNull()
                if (fresh != null) onRoomUpdated(fresh)
            }
        }
    }
}

@Composable
internal fun <T> rememberUpdatedStateCompat(value: T): androidx.compose.runtime.State<T> =
    androidx.compose.runtime.rememberUpdatedState(value)
