/**
 * Antidop Musik Project (C) 2026
 *
 * Layar "Antidop AI": chat asisten navy — perintah lokal dijalankan mesin
 * deterministik (AssistantEngine), pertanyaan umum diteruskan ke AI milik
 * pengguna sendiri (AssistantLlm, default preset Cuki Gemini) bila apikey
 * sudah diatur, dan foto terlampir diedit lewat backend yang sama dengan
 * Tools AI Edit Foto (EditImageScraper). Riwayat chat tersimpan lokal di HP.
 */

package com.antidop.music.ui.screens.assistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.antidop.music.LocalDatabase
import com.antidop.music.LocalPlayerConnection
import com.antidop.music.assistant.AssistantAction
import com.antidop.music.assistant.AssistantChatStore
import com.antidop.music.assistant.AssistantEngine
import com.antidop.music.assistant.AssistantLlm
import com.antidop.music.assistant.AssistantMessage
import com.antidop.music.assistant.AssistantReply
import com.antidop.music.assistant.AssistantSongRow
import coil3.compose.AsyncImage
import com.antidop.music.constants.AccountNameKey
import com.antidop.music.constants.CukiApiKey
import com.antidop.music.constants.AiProviderKey
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterDefaultBaseUrl
import com.antidop.music.constants.OpenRouterDefaultModel
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.constants.ProfileLocalNameV2Key
import com.antidop.music.tools.EditImageScraper
import com.antidop.music.tools.PickedFile
import com.antidop.music.tools.Uploader
import com.antidop.music.tools.enqueueDownload
import com.antidop.music.tools.guessFileName
import com.antidop.music.tools.saveImageToGallery
import com.antidop.music.tools.shareImageLink
import com.antidop.music.ui.component.AntidopLogoMark
import com.antidop.music.ui.mode.EXTRA_TARGET_MODE
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.launch
import java.time.LocalTime

private object Navy {
    val BgTop = Color(0xFF0A0F1E)
    val BgBottom = Color(0xFF0D1526)
    val Card = Color(0xFF151D31)
    val CardBorder = Color.White.copy(alpha = 0.07f)
    val Chip = Color(0xFF232E47)
    val TextPrimary = Color(0xFFF4F6FB)
    val TextSecondary = Color(0xFFA7B0C4)
    val Accent = Color(0xFF4DA3FF)
    val CircleBg = Color.White.copy(alpha = 0.06f)
    val CircleBorder = Color.White.copy(alpha = 0.14f)
}

@Composable
fun TanyaAntidopScreen(navController: NavController) {
    TanyaAntidopContent(navController)
}

@Composable
private fun TanyaAntidopContent(navController: NavController) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()

    val engine = remember(context, database, playerConnection) {
        AssistantEngine(context.applicationContext, database, playerConnection)
    }

    val messages = remember {
        mutableStateListOf<AssistantMessage>().apply {
            addAll(AssistantChatStore.load(context))
        }
    }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // True selama menunggu jawaban pertama muncul (titik-titik mengetik),
    // termasuk saat perintah datang dari chip tanpa bubble pengguna.
    var awaitingReply by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    // Foto terlampir yang belum dikirim (dari Photo Picker) + gambar hasil
    // yang sedang dilihat penuh.
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var fullImage by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) attachmentUri = uri
    }
    fun pickPhoto() {
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val localName by rememberPreference(ProfileLocalNameV2Key, defaultValue = "User")
    val accountName by rememberPreference(AccountNameKey, defaultValue = "")
    val displayName = remember(localName, accountName) {
        when {
            localName.isNotBlank() && localName != "User" -> localName
            accountName.isNotBlank() -> accountName
            else -> ""
        }
    }
    val metadataFlow = playerConnection?.mediaMetadata
        ?: kotlinx.coroutines.flow.MutableStateFlow<com.antidop.music.models.MediaMetadata?>(null)
    val currentMetadata by metadataFlow.collectAsState()
    val playbackStateFlow = playerConnection?.playbackState
        ?: kotlinx.coroutines.flow.MutableStateFlow(1)
    val playbackState by playbackStateFlow.collectAsState()
    // Miniplayer tampil bila ada lagu di pemutar; flow metadata saja bisa
    // tertinggal sesaat, jadi ikut state pemutar (2=buffering,3=ready,4=ended).
    val hasSong = currentMetadata != null || playbackState in 2..4

    fun persist() {
        AssistantChatStore.save(context, messages.toList())
    }

    fun applyEffects(reply: AssistantReply) {
        when {
            reply.navRoute == "__ai_dialog" -> showAiDialog = true
            reply.navRoute != null -> runCatching { navController.navigate(reply.navRoute) }
            reply.modeId != null -> openAssistantMode(context, reply.modeId)
        }
    }

    /**
     * Tampilkan jawaban asisten dengan efek mengetik halus: teks muncul
     * bertahap, kartu final (chip aksi/daftar lagu) utuh setelah animasi.
     * Jawaban navigasi tidak di-typewriter supaya perpindahan halaman
     * tidak terasa tertunda.
     */
    suspend fun revealMessage(message: AssistantMessage, typewriter: Boolean) {
        awaitingReply = false
        if (!typewriter || message.text.length < 24) {
            messages.add(message)
            persist()
            return
        }
        val partial = message.copy(text = "", actions = emptyList(), songs = emptyList())
        messages.add(partial)
        val total = message.text.length
        val step = maxOf(2, total / 42)
        var shown = 0
        while (shown < total) {
            shown = minOf(total, shown + step)
            // Jangan potong pasangan surrogate (emoji) di tengah.
            if (shown < total && message.text[shown - 1].isHighSurrogate()) shown++
            val idx = messages.indexOfFirst { it.id == message.id }
            if (idx < 0) break
            messages[idx] = partial.copy(text = message.text.substring(0, shown))
            if (shown < total) delay(26)
        }
        val idx = messages.indexOfFirst { it.id == message.id }
        if (idx >= 0) messages[idx] = message else messages.add(message)
        persist()
    }

    fun send(raw: String, showUserBubble: Boolean) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        if (showUserBubble) {
            messages.add(
                AssistantMessage(
                    id = System.nanoTime(),
                    fromUser = true,
                    text = text,
                ),
            )
            persist()
        }
        busy = true
        awaitingReply = true
        scope.launch {
            try {
                val startedAt = System.currentTimeMillis()
                val reply = runCatching { engine.handle(text) }.getOrNull()
                if (reply != null) {
                    // Beri indikator mengetik waktu tampil sebentar walau
                    // perintah lokal selesai seketika; pencarian katalog
                    // yang memang lama tidak ditambah jeda lagi.
                    val isNavigation = reply.navRoute != null || reply.modeId != null
                    val minTypingMs = if (isNavigation) 280L else 420L
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < minTypingMs) delay(minTypingMs - elapsed)
                    revealMessage(reply.message, typewriter = !isNavigation)
                    applyEffects(reply)
                } else {
                    val finalMessage = answerWithLlm(
                        context = context,
                        engine = engine,
                        history = messages.toList(),
                        question = text,
                        onStreaming = { streamed ->
                            awaitingReply = false
                            val idx = messages.indexOfFirst { it.id == streamed.id }
                            if (idx >= 0) messages[idx] = streamed else messages.add(streamed)
                        },
                    )
                    if (finalMessage != null) {
                        revealMessage(finalMessage, typewriter = true)
                    } else {
                        persist()
                    }
                }
            } finally {
                busy = false
                awaitingReply = false
            }
        }
    }


    /**
     * Edit foto terlampir memakai backend yang sama persis dengan Tools
     * AI Edit Foto (EditImageScraper.editPhoto) — bukan endpoint duplikat.
     * [readPicked] membaca file sumber; [localPath] salinan internal untuk
     * thumbnail bubble + coba lagi. Progres tampil sebagai kartu status.
     */
    fun runPhotoEdit(
        prompt: String,
        localPath: String?,
        showUserBubble: Boolean,
        readPicked: suspend () -> PickedFile,
    ) {
        if (busy) return
        busy = true
        awaitingReply = true
        scope.launch {
            val progressId = System.nanoTime()
            try {
                if (showUserBubble) {
                    messages.add(
                        AssistantMessage(
                            id = System.nanoTime(),
                            fromUser = true,
                            text = prompt,
                            imagePath = localPath,
                            editSourcePath = localPath,
                            editPrompt = prompt,
                        ),
                    )
                }
                messages.add(
                    AssistantMessage(
                        id = progressId,
                        fromUser = false,
                        title = "Mengedit foto…",
                        status = "Memproses",
                        text = "Foto dikirim ke AI Edit Foto yang sama dengan Tools. " +
                            "Biasanya 30 detik–3 menit, jangan tutup halaman ini.",
                        editSourcePath = localPath,
                        editPrompt = prompt,
                    ),
                )
                persist()
                awaitingReply = false
                val resultUrl = EditImageScraper.editPhoto(readPicked(), prompt)
                val done = AssistantMessage(
                    id = progressId,
                    fromUser = false,
                    title = "Edit foto selesai",
                    status = "Selesai",
                    text = "Ini hasilnya. Ketuk gambar untuk lihat penuh, atau simpan ke Galeri.",
                    imageUrl = resultUrl,
                    editSourcePath = localPath,
                    editPrompt = prompt,
                    actions = if (localPath != null) {
                        listOf(AssistantAction("Edit lagi foto ini", "__edit_again:$progressId"))
                    } else {
                        emptyList()
                    },
                )
                val idx = messages.indexOfFirst { it.id == progressId }
                if (idx >= 0) messages[idx] = done else messages.add(done)
            } catch (e: Exception) {
                val failed = AssistantMessage(
                    id = progressId,
                    fromUser = false,
                    title = "Edit foto gagal",
                    text = (e.message ?: "Backend edit foto tidak menjawab.") +
                        "\nFoto dan perintahmu tetap tersimpan di sini, bisa dicoba lagi.",
                    editSourcePath = localPath,
                    editPrompt = prompt,
                    actions = buildList {
                        if (localPath != null) {
                            add(AssistantAction("Coba lagi", "__edit_retry:$progressId", primary = true))
                        }
                        add(AssistantAction("Buka Tools AI Edit Foto", "__open_tool:editimg"))
                    },
                )
                val idx = messages.indexOfFirst { it.id == progressId }
                if (idx >= 0) messages[idx] = failed else messages.add(failed)
            } finally {
                busy = false
                awaitingReply = false
                persist()
            }
        }
    }

    /** Kirim foto dari Photo Picker: salin ke internal dulu untuk thumbnail. */
    fun sendPhotoEdit(prompt: String, uri: Uri) {
        if (busy) return
        busy = true
        awaitingReply = true
        scope.launch {
            val localPath = runCatching { copyAttachmentToInternal(context, uri) }.getOrNull()
            busy = false
            awaitingReply = false
            runPhotoEdit(prompt, localPath, showUserBubble = true) {
                Uploader.read(context, uri)
            }
        }
    }

    /** Tombol kirim / Enter: ada lampiran = edit foto, tanpa = chat biasa. */
    fun submitInput() {
        if (busy) return
        val text = input.trim()
        val attachment = attachmentUri
        if (attachment != null) {
            input = ""
            attachmentUri = null
            sendPhotoEdit(
                text.ifBlank { "Perbaiki dan percantik foto ini, hasil tetap natural." },
                attachment,
            )
        } else if (text.isNotEmpty()) {
            input = ""
            send(text, showUserBubble = true)
        }
    }

    /** Chip aksi: sebagian ditangani UI langsung, sisanya perintah mesin lokal. */
    fun onAssistantAction(action: AssistantAction) {
        val command = action.command
        when {
            command == "__ai_dialog" -> showAiDialog = true
            command == "__ai_settings" ->
                runCatching { navController.navigate("settings/ai") }
            command.startsWith("__open_tool:") ->
                runCatching { navController.navigate("tools/" + command.removePrefix("__open_tool:")) }
            command.startsWith("__edit_retry:") -> {
                val source = messages.firstOrNull {
                    it.id == command.removePrefix("__edit_retry:").toLongOrNull()
                }
                val path = source?.editSourcePath
                val prompt = source?.editPrompt
                if (path != null && prompt != null && File(path).exists()) {
                    runPhotoEdit(prompt, path, showUserBubble = false) {
                        pickedFileFromPath(path)
                    }
                }
            }
            command.startsWith("__edit_again:") -> {
                val source = messages.firstOrNull {
                    it.id == command.removePrefix("__edit_again:").toLongOrNull()
                }
                val path = source?.editSourcePath
                if (path != null && File(path).exists()) {
                    attachmentUri = Uri.fromFile(File(path))
                    input = ""
                }
            }
            else -> send(command, showUserBubble = false)
        }
    }

    // Migrasi satu kali ke preset default Cuki (lihat AssistantLlm).
    LaunchedEffect(Unit) { AssistantLlm.migrateToCukiDefault(context) }

    val lastTextLength = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(messages.size, awaitingReply, lastTextLength / 120) {
        val itemCount = messages.size + if (awaitingReply) 1 else 0
        if (itemCount > 0) {
            runCatching { listState.scrollToItem(itemCount - 1) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Navy.BgTop, Navy.BgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Header: back + logo aplikasi + nama/status Online + gear AI + hapus
        // chat. Tidak ada menu titik-titik di samping judul.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(onClick = { navController.navigateUp() }) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Navy.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            AntidopLogoMark(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(40.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            ) {
                Text(
                    text = "Antidop AI",
                    color = Navy.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2ECC71)),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Online",
                        color = Navy.TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            CircleButton(onClick = { showAiDialog = true }) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Pengaturan AI",
                    tint = Navy.TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            CircleButton(
                onClick = {
                    messages.clear()
                    AssistantChatStore.clear(context)
                },
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus chat",
                    tint = Navy.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (messages.isEmpty()) {
            GreetingBlock(
                displayName = displayName,
                onSuggestion = { send(it, showUserBubble = true) },
                onEditPhoto = { pickPhoto() },
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    if (message.fromUser) {
                        UserBubble(message) { fullImage = it }
                    } else {
                        AssistantCard(
                            message = message,
                            onAction = { action -> onAssistantAction(action) },
                            onImageClick = { fullImage = it },
                        )
                    }
                }
                if (awaitingReply) {
                    item(key = "typing") { TypingIndicator() }
                }
            }
        }

        // Bar lampiran foto: thumbnail + hapus sebelum kirim
        attachmentUri?.let { uri ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Navy.Card)
                    .border(1.dp, Navy.CardBorder, RoundedCornerShape(18.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = uri,
                    contentDescription = "Foto terlampir",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Navy.Chip),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = "Foto terlampir",
                        color = Navy.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Tulis perintah editnya di bawah, lalu kirim.",
                        color = Navy.TextSecondary,
                        fontSize = 12.5.sp,
                    )
                }
                CircleButton(onClick = { attachmentUri = null }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Hapus lampiran",
                        tint = Navy.TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // Input bawah: kamera (edit foto) + pill teks + tombol kirim
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (hasSong) 88.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Navy.Chip)
                    .border(
                        1.dp,
                        if (attachmentUri != null) Navy.Accent else Navy.CircleBorder,
                        CircleShape,
                    )
                    .clickable(enabled = !busy) { pickPhoto() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PhotoCamera,
                    contentDescription = "Lampirkan foto untuk diedit AI",
                    tint = if (attachmentUri != null) Navy.Accent else Navy.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF1B2438))
                    .border(1.dp, Navy.CircleBorder, RoundedCornerShape(28.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (input.isEmpty()) {
                    Text(
                        text = if (attachmentUri != null) {
                            "Tulis perintah edit foto…"
                        } else {
                            "Tanya atau suruh sesuatu"
                        },
                        color = Navy.TextSecondary,
                        fontSize = 15.sp,
                    )
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    textStyle = TextStyle(
                        color = Navy.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(Navy.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    maxLines = 4,
                    keyboardActions = KeyboardActions(onSend = { submitInput() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(10.dp))
            val canSend = !busy && (input.isNotBlank() || attachmentUri != null)
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (!canSend) {
                            Brush.linearGradient(listOf(Navy.Chip, Navy.Chip))
                        } else {
                            Brush.linearGradient(listOf(Navy.Accent, Color(0xFF7C5CFF)))
                        },
                    )
                    .clickable(enabled = canSend) { submitInput() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Kirim",
                    tint = if (!canSend) Navy.TextSecondary else Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }

    fullImage?.let { image ->
        FullImageDialog(image = image, onDismiss = { fullImage = null })
    }

    if (showAiDialog) {
        AiConfigDialog(
            onDismiss = { showAiDialog = false },
            onOpenSettings = {
                showAiDialog = false
                runCatching { navController.navigate("settings/ai") }
            },
        )
    }
}

/**
 * Jawaban pertanyaan umum via LLM (default Cuki Gemini: key bawaan
 * BuildConfig, apikey manual AiSettings sebagai override); jujur bila
 * dua-duanya kosong. Cuki tanpa streaming: indikator mengetik tampil
 * selama menunggu, lalu jawaban utuh di-typewriter oleh pemanggil.
 * Provider streaming lama tetap lewat [onStreaming].
 */
private suspend fun answerWithLlm(
    context: Context,
    engine: AssistantEngine,
    history: List<AssistantMessage>,
    question: String,
    onStreaming: (AssistantMessage) -> Unit,
): AssistantMessage? {
    val config = AssistantLlm.loadConfig(context)
    if (!config.isConfigured) {
        return AssistantMessage(
            id = System.nanoTime(),
            fromUser = false,
            title = "AI belum terhubung",
            text = if (config.isCuki) {
                "Pertanyaan umum seperti itu butuh AI. Build ini tidak membawa key Cuki bawaan " +
                    "dan apikey manual juga belum diisi — aku tidak mau pura-pura menjawab.\n" +
                    "Caranya: buka Pengaturan AI, preset-nya sudah Cuki Gemini, tempel apikey Cuki " +
                    "kamu sekali di kolom apikey (tersimpan lokal di HP ini), setelah itu pertanyaan " +
                    "umum kujawab langsung di sini. Perintah lokal (putar lagu, lirik, timer, buka " +
                    "halaman, edit foto) tetap jalan tanpa apikey."
            } else {
                "Pertanyaan umum seperti itu butuh AI, dan API key provider yang dipilih belum " +
                    "diatur — aku tidak mau pura-pura menjawab.\n" +
                    "Tempel API key-nya sekali di Pengaturan AI, atau ganti preset ke Cuki Gemini. " +
                    "Perintah lokal (putar lagu, lirik, timer, buka halaman, edit foto) tetap jalan tanpa AI."
            },
            actions = listOf(
                AssistantAction("Buka Pengaturan AI", "__ai_settings", primary = true),
                AssistantAction("Atur apikey di sini", "__ai_dialog"),
                AssistantAction("Bantuan", "bantuan"),
            ),
        )
    }

    val placeholder = AssistantMessage(
        id = System.nanoTime(),
        fromUser = false,
        text = "",
    )
    var streamed = false
    val systemPrompt = AssistantLlm.buildSystemPrompt(
        currentSongLine = engine.currentSongLine(),
        statsLine = runCatching { engine.statsLine() }.getOrNull(),
        profileLine = engine.profileLine(),
    )
    val turns = history
        .filter { it.text.isNotBlank() && it.id != placeholder.id && it.editPrompt == null && it.imageUrl == null }
        .map { it.fromUser to it.text }
        // Bubble pertanyaan saat ini sudah ada di history; jangan kirim dua kali.
        .let { list ->
            if (list.lastOrNull()?.let { it.first && it.second == question } == true) {
                list.dropLast(1)
            } else {
                list
            }
        }
    return try {
        val answer = AssistantLlm.chat(
            config = config,
            systemPrompt = systemPrompt,
            history = turns,
            userText = question,
            onPartial = { partial ->
                streamed = true
                onStreaming(placeholder.copy(text = partial))
            },
        )
        if (streamed) {
            onStreaming(placeholder.copy(text = answer))
            null
        } else {
            placeholder.copy(text = answer)
        }
    } catch (e: Exception) {
        val error = placeholder.copy(
            title = "AI tidak menjawab",
            text = (e.message ?: "Terjadi kesalahan saat menghubungi server AI.") +
                "\nPerintah lokal tetap bisa dipakai tanpa AI.",
            actions = listOf(
                AssistantAction("Coba lagi", question, primary = true),
                AssistantAction("Buka Pengaturan AI", "__ai_settings"),
                AssistantAction("Bantuan", "bantuan"),
            ),
        )
        if (streamed) {
            onStreaming(error)
            null
        } else {
            error
        }
    }
}

/** Buka mode aplikasi (pola sama seperti ModeAccess.openMode). */
private fun openAssistantMode(context: Context, modeId: String) {
    val intent = when (modeId) {
        "anime" -> Intent().setClassName(context, "com.antidop.music.AnimeActivity")
        "pine" -> Intent().setClassName(context, "com.antidop.music.PineDramaActivity")
        "melolo" -> Intent().setClassName(context, "com.antidop.music.MeloloActivity")
        "hatsu" -> Intent().setClassName(context, "com.antidop.music.HatsuActivity")
        "hd" -> Intent().setClassName(context, "com.antidop.music.CompressorActivity")
        else -> Intent().setClassName(context, "com.antidop.music.MainActivity")
            .putExtra(EXTRA_TARGET_MODE, modeId)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Navy.CircleBg)
            .border(1.dp, Navy.CircleBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GreetingBlock(
    displayName: String,
    onSuggestion: (String) -> Unit,
    onEditPhoto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..18 -> "Selamat sore"
        else -> "Selamat malam"
    }
    // Sapaan dua tingkat: salam kecil di atas, nama satu baris dengan
    // ukuran adaptif + ellipsis — nama panjang (mis. ada "|" dan kanji)
    // tidak lagi raksasa dan wrap berantakan.
    val headline = displayName.trim().ifBlank { greeting }
    val headlineSize = when {
        headline.length > 26 -> 20.sp
        headline.length > 20 -> 22.sp
        headline.length > 15 -> 25.sp
        else -> 28.sp
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (displayName.isNotBlank()) {
            Text(
                text = greeting,
                color = Navy.TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = headline,
            color = Navy.TextPrimary,
            fontSize = headlineSize,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = headlineSize * 1.18f,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Ada yang bisa aku bantu?",
            color = Navy.TextSecondary,
            fontSize = 15.5.sp,
        )
        Spacer(Modifier.height(22.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "Lagu apa ini",
                "Ke reff",
                "Timer tidur 30 menit",
                "Lagu teratas bulan ini",
                "Cara bikin poster",
            ).forEach { suggestion ->
                ActionChip(
                    action = AssistantAction(suggestion, suggestion.lowercase()),
                    onClick = { onSuggestion(suggestion) },
                )
            }
            ActionChip(
                action = AssistantAction("Edit foto pakai AI", ""),
                onClick = onEditPhoto,
            )
        }
    }
}

@Composable
private fun UserBubble(message: AssistantMessage, onImageClick: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp,
                    ),
                )
                .background(
                    Brush.verticalGradient(listOf(Color.White, Color(0xFFE7EDF9))),
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            message.imagePath?.let { path ->
                ChatImage(
                    model = File(path),
                    contentDescription = "Foto terlampir",
                    maxHeight = 320.dp,
                    modifier = Modifier.clickable { onImageClick(path) },
                )
            }
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    color = Color(0xFF0B1120),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

/**
 * Gambar di bubble chat: rasio asli utuh (Fit + aspectRatio dari ukuran
 * intrinsik), tidak di-crop. [model] URL hasil edit atau File lokal.
 */
@Composable
private fun ChatImage(
    model: Any,
    contentDescription: String?,
    maxHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    var ratio by remember(model.toString()) { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            onSuccess = { state ->
                val size = state.painter.intrinsicSize
                if (size.width > 0f && size.height > 0f &&
                    size.width.isFinite() && size.height.isFinite()
                ) {
                    ratio = size.width / size.height
                }
            },
            modifier = modifier
                .heightIn(max = maxHeight)
                .then(
                    ratio?.let {
                        Modifier.aspectRatio(it.coerceIn(0.2f, 5f), matchHeightConstraintsFirst = true)
                    } ?: Modifier.fillMaxWidth().heightIn(min = 160.dp)
                )
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.18f)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantCard(
    message: AssistantMessage,
    onAction: (AssistantAction) -> Unit,
    onImageClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Column(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp,
                    ),
                )
                .background(
                    Brush.verticalGradient(listOf(Navy.Card, Color(0xFF10182B))),
                )
                .border(
                    1.dp,
                    Navy.CardBorder,
                    RoundedCornerShape(
                        topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 13.dp),
        ) {
            if (!message.status.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Navy.Accent),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = message.status,
                        color = Navy.TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
            if (!message.title.isNullOrBlank()) {
                Text(
                    text = message.title,
                    color = Navy.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 21.sp,
                )
                if (message.text.isNotBlank() || message.songs.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (message.text.isNotBlank()) {
                MarkdownText(
                    text = message.text,
                    color = Navy.TextPrimary.copy(alpha = 0.92f),
                )
            }
            val resultImage = message.imageUrl ?: message.imagePath
            if (resultImage != null) {
                Spacer(Modifier.height(10.dp))
                ChatImage(
                    model = if (message.imageUrl != null) resultImage else File(resultImage),
                    contentDescription = "Hasil edit foto",
                    maxHeight = 420.dp,
                    modifier = Modifier.clickable { onImageClick(resultImage) },
                )
                if (message.imageUrl != null) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionChip(
                            action = AssistantAction("Download", "", primary = true),
                            onClick = {
                                enqueueDownload(
                                    context,
                                    message.imageUrl,
                                    guessFileName("edit-foto", message.imageUrl),
                                )
                            },
                        )
                        ActionChip(
                            action = AssistantAction("Simpan ke Galeri", ""),
                            onClick = {
                                scope.launch { saveImageToGallery(context, message.imageUrl) }
                            },
                        )
                        ActionChip(
                            action = AssistantAction("Bagikan", ""),
                            onClick = { shareImageLink(context, message.imageUrl) },
                        )
                    }
                }
            }
            if (message.songs.isNotEmpty()) {
                if (message.text.isNotBlank()) Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    message.songs.forEachIndexed { index, song ->
                        val command = song.command
                        if (command != null) {
                            // Pilihan hasil katalog: ketuk baris = putar lagu
                            // persis itu lewat perintah internalnya.
                            SongChoiceRow(
                                index = index,
                                song = song,
                                onClick = {
                                    onAction(AssistantAction(song.title, command))
                                },
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${index + 1}. ${song.title}",
                                        color = Navy.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (song.artist.isNotBlank()) {
                                        Text(
                                            text = song.artist,
                                            color = Navy.TextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "${song.count} kali",
                                    color = Navy.TextSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
            if (message.actions.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    message.actions.forEach { action ->
                        ActionChip(action = action, onClick = { onAction(action) })
                    }
                }
            }
        }
    }
}

/**
 * Baris pilihan lagu hasil katalog: judul + artis + durasi (m:ss, disembunyikan
 * bila tidak diketahui). Seluruh baris bisa diketuk untuk langsung memutarnya.
 */
@Composable
private fun SongChoiceRow(index: Int, song: AssistantSongRow, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Navy.Chip.copy(alpha = 0.55f))
            .border(1.dp, Navy.CardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${index + 1}. ${song.title}",
                color = Navy.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                song.artist.takeIf { it.isNotBlank() },
                song.durationSec?.takeIf { it > 0 }?.let { formatSongDuration(it) },
            ).joinToString(" • ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Navy.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Putar",
                color = Color(0xFF0B1120),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Durasi detik ke m:ss. Pemanggil menyembunyikan durasi <= 0 / tidak diketahui. */
private fun formatSongDuration(durationSec: Int): String =
    String.format(java.util.Locale.ROOT, "%d:%02d", durationSec / 60, durationSec % 60)

@Composable
private fun ActionChip(action: AssistantAction, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (action.primary) Color.White else Navy.Chip)
            .border(
                1.dp,
                if (action.primary) Color.Transparent else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 9.dp),
    ) {
        Text(
            text = action.label,
            color = if (action.primary) Color(0xFF0B1120) else Navy.TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TypingIndicator() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = Modifier
            .clip(
                RoundedCornerShape(
                    topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp,
                ),
            )
            .background(
                Brush.verticalGradient(listOf(Navy.Card, Color(0xFF10182B))),
            )
            .border(
                1.dp,
                Navy.CardBorder,
                RoundedCornerShape(
                    topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp,
                ),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 480, delayMillis = i * 150),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$i",
            )
            Box(
                modifier = Modifier
                    .offset(y = (-3f * phase).dp)
                    .size(8.dp)
                    .alpha(0.35f + 0.65f * phase)
                    .clip(CircleShape)
                    .background(Navy.TextPrimary),
            )
        }
    }
}


/** Lihat gambar penuh: cubit untuk zoom, geser untuk pan, X untuk tutup. */
@Composable
private fun FullImageDialog(image: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRemote = image.startsWith("http")
    var scale by remember(image) { mutableStateOf(1f) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale <= 1f) Offset.Zero else offset + panChange
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 48.dp),
            ) {
                AsyncImage(
                    model = if (isRemote) image else File(image),
                    contentDescription = "Gambar penuh",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        )
                        .transformable(transformState)
                        .clip(RoundedCornerShape(16.dp)),
                )
                if (isRemote) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip(
                            action = AssistantAction("Download", "", primary = true),
                            onClick = {
                                enqueueDownload(context, image, guessFileName("edit-foto", image))
                            },
                        )
                        ActionChip(
                            action = AssistantAction("Simpan ke Galeri", ""),
                            onClick = { scope.launch { saveImageToGallery(context, image) } },
                        )
                        ActionChip(
                            action = AssistantAction("Bagikan", ""),
                            onClick = { shareImageLink(context, image) },
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            ) {
                CircleButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Tutup",
                        tint = Navy.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Render markdown dasar jawaban AI di bubble: heading kecil, tebal, miring,
 * kode inline/blok, daftar bullet/nomor, kutipan, tautan. Penanda yang
 * belum berpasangan (efek typewriter) disembunyikan, bukan ditampilkan.
 */
@Composable
private fun MarkdownText(text: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val raw = lines[i].trimEnd()
            val line = raw.trim()
            when {
                line.startsWith("```") -> {
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        code.appendLine(lines[i])
                        i++
                    }
                    i++ // lewati penutup fence (atau akhir teks)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = code.toString().trimEnd(),
                            color = color,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp,
                        )
                    }
                }
                line.isBlank() -> i++
                line.matches(Regex("#{1,4}\\s+.*")) -> {
                    Text(
                        text = markdownInline(line.replace(Regex("^#{1,4}\\s+"), ""), color),
                        color = color,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp,
                    )
                    i++
                }
                line.matches(Regex("[-*•]\\s+.*")) -> {
                    Row {
                        Text("•  ", color = color, fontSize = 15.sp, lineHeight = 21.sp)
                        Text(
                            text = markdownInline(line.replace(Regex("^[-*•]\\s+"), ""), color),
                            color = color,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    i++
                }
                line.matches(Regex("\\d{1,2}[.)]\\s+.*")) -> {
                    val number = line.substringBefore(' ').trim()
                    Row {
                        Text("$number ", color = color, fontSize = 15.sp, lineHeight = 21.sp)
                        Text(
                            text = markdownInline(
                                line.replace(Regex("^\\d{1,2}[.)]\\s+"), ""),
                                color,
                            ),
                            color = color,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    i++
                }
                line.startsWith(">") -> {
                    Row {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .heightIn(min = 20.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Navy.Accent.copy(alpha = 0.7f)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = markdownInline(line.removePrefix(">").trim(), color),
                            color = color.copy(alpha = 0.85f),
                            fontSize = 15.sp,
                            fontStyle = FontStyle.Italic,
                            lineHeight = 21.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    i++
                }
                line.matches(Regex("-{3,}")) -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.14f)),
                    )
                    i++
                }
                else -> {
                    Text(
                        text = markdownInline(raw, color),
                        color = color,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                    )
                    i++
                }
            }
        }
    }
}

private fun removeLastOccurrence(text: String, marker: String): String {
    val idx = text.lastIndexOf(marker)
    return if (idx < 0) text else text.removeRange(idx, idx + marker.length)
}

/** Inline markdown: **tebal**, *miring*, `kode`, [label](url). */
private fun markdownInline(raw: String, baseColor: Color): AnnotatedString {
    var text = raw
    // Efek typewriter bisa memotong di tengah penanda; sembunyikan sisa
    // penanda tak berpasangan supaya tidak berkedip di bubble.
    if (text.split("**").size % 2 == 0) text = removeLastOccurrence(text, "**")
    if (text.count { it == '`' } % 2 == 1) text = removeLastOccurrence(text, "`")
    val pattern = Regex(
        "(\\*\\*|__)(.+?)\\1|`([^`]+)`|\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)" +
            "|\\*([^\\*\\n]+)\\*|(?<![\\w])_([^_\\n]+)_(?![\\w])",
    )
    return buildAnnotatedString {
        var last = 0
        pattern.findAll(text).forEach { match ->
            append(text.substring(last, match.range.first))
            val bold = match.groupValues[2]
            val code = match.groupValues[3]
            val linkLabel = match.groupValues[4]
            val italic = match.groupValues[6].ifEmpty { match.groupValues[7] }
            when {
                bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(bold)
                }
                code.isNotEmpty() -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        color = Navy.Accent,
                        background = Color.White.copy(alpha = 0.10f),
                    ),
                ) { append(code) }
                linkLabel.isNotEmpty() -> withStyle(
                    SpanStyle(
                        color = Color(0xFF7FB8FF),
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    ),
                ) { append(linkLabel) }
                italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(italic)
                }
            }
            last = match.range.last + 1
        }
        append(text.substring(last))
    }
}

/** Salin foto terlampir ke penyimpanan internal untuk thumbnail + coba lagi. */
private suspend fun copyAttachmentToInternal(context: Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        val ext = when (context.contentResolver.getType(uri)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> uri.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.lowercase()
                ?.takeIf { it in setOf("png", "webp", "jpg", "jpeg") }
                ?.replace("jpeg", "jpg")
                ?: "jpg"
        }
        val dir = File(context.filesDir, "assistant_images").apply { mkdirs() }
        val dest = File(dir, "edit_${System.currentTimeMillis()}.$ext")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Foto tidak bisa dibaca.")
        input.use { stream ->
            dest.outputStream().use { out -> stream.copyTo(out) }
        }
        dest.absolutePath
    }

/** Baca ulang foto sumber dari salinan internal (coba lagi / edit lagi). */
private suspend fun pickedFileFromPath(path: String): PickedFile =
    withContext(Dispatchers.IO) {
        val file = File(path)
        val mime = when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        PickedFile(file.name, mime, file.readBytes())
    }

@Composable
private fun AiConfigDialog(onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    var aiProvider by rememberPreference(AiProviderKey, defaultValue = AssistantLlm.PROVIDER_CUKI)
    var cukiApiKey by rememberPreference(CukiApiKey, defaultValue = "")
    var apiKey by rememberPreference(OpenRouterApiKey, defaultValue = "")
    var baseUrl by rememberPreference(OpenRouterBaseUrlKey, defaultValue = OpenRouterDefaultBaseUrl)
    var model by rememberPreference(OpenRouterModelKey, defaultValue = OpenRouterDefaultModel)
    val scope = rememberCoroutineScope()

    // Preset terpilih di dialog: cuki (default) / gemini / other.
    var preset by remember {
        mutableStateOf(
            when {
                aiProvider.equals(AssistantLlm.PROVIDER_CUKI, ignoreCase = true) -> "cuki"
                aiProvider.equals("Gemini", ignoreCase = true) ||
                    baseUrl.contains("generativelanguage.googleapis.com") -> "gemini"
                else -> "other"
            },
        )
    }
    var cukiField by remember { mutableStateOf(cukiApiKey) }
    var keyField by remember { mutableStateOf(apiKey) }
    var urlField by remember { mutableStateOf(baseUrl) }
    var modelField by remember { mutableStateOf(model) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val hasBuiltInCukiKey = com.antidop.music.BuildConfig.CUKI_API_KEY.isNotBlank()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Navy.TextPrimary,
        unfocusedTextColor = Navy.TextPrimary,
        focusedBorderColor = Navy.Accent,
        unfocusedBorderColor = Navy.CircleBorder,
        focusedLabelColor = Navy.Accent,
        unfocusedLabelColor = Navy.TextSecondary,
        cursorColor = Navy.Accent,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131B2E),
        title = {
            Text("Antidop AI", color = Navy.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "cuki" to "Cuki Gemini",
                        "gemini" to "Gemini",
                        "other" to "Lainnya",
                    ).forEach { (id, label) ->
                        ActionChip(
                            action = AssistantAction(label, "", primary = preset == id),
                            onClick = { preset = id; testResult = null },
                        )
                    }
                }
                when (preset) {
                    "cuki" -> {
                        Text(
                            text = when {
                                cukiField.isNotBlank() ->
                                    "Apikey manual kamu akan meng-override key bawaan. " +
                                        "Endpoint tetap api.cuki.biz.id, tersimpan lokal di HP ini saja."
                                hasBuiltInCukiKey ->
                                    "Key Cuki bawaan sudah aktif, Antidop AI langsung bisa dipakai. " +
                                        "Isi apikey kamu sendiri di bawah hanya bila ingin meng-override-nya."
                                else ->
                                    "Build ini tidak membawa key bawaan. Tempel apikey Cuki kamu " +
                                        "sekali di bawah (endpoint tetap api.cuki.biz.id, tersimpan " +
                                        "lokal di HP ini saja)."
                            },
                            color = Navy.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        OutlinedTextField(
                            value = cukiField,
                            onValueChange = { cukiField = it; testResult = null },
                            label = { Text("Apikey Cuki (override, opsional)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ActionChip(
                                action = AssistantAction(
                                    if (testing) "Menghubungi Cuki…" else "Uji koneksi",
                                    "",
                                ),
                                onClick = {
                                    if (!testing) {
                                        testing = true
                                        testResult = null
                                        scope.launch {
                                            testResult = try {
                                                val reply = AssistantLlm.testCuki(
                                                    cukiField.ifBlank {
                                                        com.antidop.music.BuildConfig.CUKI_API_KEY
                                                    },
                                                )
                                                "Terhubung. Cuki menjawab: $reply"
                                            } catch (e: Exception) {
                                                "Gagal: ${e.message ?: "kesalahan tidak dikenal"}"
                                            } finally {
                                                testing = false
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        testResult?.let {
                            Text(it, color = Navy.TextSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
                        }
                    }
                    "gemini" -> {
                        Text(
                            text = "Gemini resmi Google AI Studio (gratis). Buat API key di " +
                                "aistudio.google.com/apikey, tempel sekali di bawah. " +
                                "Model ${AssistantLlm.GEMINI_DEFAULT_MODEL}, tersimpan lokal di HP ini saja.",
                            color = Navy.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        OutlinedTextField(
                            value = keyField,
                            onValueChange = { keyField = it },
                            label = { Text("API key Gemini") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        Text(
                            text = "Provider OpenAI-compatible lain (OpenRouter/OpenAI/dll). " +
                                "Tersimpan lokal di HP ini saja.",
                            color = Navy.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        OutlinedTextField(
                            value = urlField,
                            onValueChange = { urlField = it },
                            label = { Text("Base URL") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = keyField,
                            onValueChange = { keyField = it },
                            label = { Text("API key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = modelField,
                            onValueChange = { modelField = it },
                            label = { Text("Model") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(
                    text = "Perintah lokal (putar lagu, lirik, timer, edit foto) tetap jalan tanpa AI.",
                    color = Navy.TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                )
                TextButton(onClick = onOpenSettings) {
                    Text("Buka Pengaturan AI", color = Navy.Accent)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (preset) {
                        "cuki" -> {
                            // Base URL/model preset lama tidak ditimpa.
                            cukiApiKey = cukiField.trim()
                            aiProvider = AssistantLlm.PROVIDER_CUKI
                        }
                        "gemini" -> {
                            apiKey = keyField.trim()
                            baseUrl = AssistantLlm.GEMINI_OPENAI_BASE_URL
                            if (!model.startsWith("gemini")) {
                                model = AssistantLlm.GEMINI_DEFAULT_MODEL
                            }
                            aiProvider = "Gemini"
                        }
                        else -> {
                            apiKey = keyField.trim()
                            baseUrl = urlField.trim().ifBlank { OpenRouterDefaultBaseUrl }
                            model = modelField.trim().ifBlank { OpenRouterDefaultModel }
                            aiProvider = when {
                                baseUrl.contains("generativelanguage.googleapis.com") -> "Gemini"
                                baseUrl.contains("openrouter.ai") -> "OpenRouter"
                                baseUrl.contains("api.openai.com") -> "OpenAI"
                                baseUrl.contains("perplexity.ai") -> "Perplexity"
                                baseUrl.contains("anthropic.com") -> "Claude"
                                baseUrl.contains("api.x.ai") -> "XAi"
                                else -> "Custom"
                            }
                        }
                    }
                    onDismiss()
                },
            ) {
                Text("Simpan", color = Navy.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = Navy.TextSecondary)
            }
        },
    )
}
