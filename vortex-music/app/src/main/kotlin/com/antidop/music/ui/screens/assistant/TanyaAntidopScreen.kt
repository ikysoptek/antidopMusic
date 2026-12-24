/**
 * Antidop Musik Project (C) 2026
 *
 * Layar "Antidop AI": chat asisten navy — perintah lokal dijalankan mesin
 * deterministik (AssistantEngine), pertanyaan umum diteruskan ke AI milik
 * pengguna sendiri (AssistantLlm) bila API key sudah diatur. Riwayat chat
 * tersimpan lokal di HP.
 */

package com.antidop.music.ui.screens.assistant

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import com.antidop.music.constants.AccountNameKey
import com.antidop.music.constants.AiProviderKey
import com.antidop.music.constants.OpenRouterApiKey
import com.antidop.music.constants.OpenRouterBaseUrlKey
import com.antidop.music.constants.OpenRouterDefaultBaseUrl
import com.antidop.music.constants.OpenRouterDefaultModel
import com.antidop.music.constants.OpenRouterModelKey
import com.antidop.music.constants.ProfileLocalNameV2Key
import com.antidop.music.ui.mode.EXTRA_TARGET_MODE
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.delay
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
    val listState = rememberLazyListState()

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
        // Header: back lingkaran + judul + gear AI + hapus chat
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
            Box(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Navy.Accent),
            )
            Text(
                text = "Antidop AI",
                color = Navy.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 9.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
                        UserBubble(message.text)
                    } else {
                        AssistantCard(message) { action ->
                            send(action.command, showUserBubble = false)
                        }
                    }
                }
                if (awaitingReply) {
                    item(key = "typing") { TypingIndicator() }
                }
            }
        }

        // Input bawah pill + tombol kirim
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (hasSong) 88.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                        text = "Tanya atau suruh sesuatu",
                        color = Navy.TextSecondary,
                        fontSize = 15.sp,
                    )
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    textStyle = TextStyle(color = Navy.TextPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(Navy.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    maxLines = 4,
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val text = input
                            input = ""
                            send(text, showUserBubble = true)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (input.isBlank() || busy) {
                            Brush.linearGradient(listOf(Navy.Chip, Navy.Chip))
                        } else {
                            Brush.linearGradient(listOf(Navy.Accent, Color(0xFF7C5CFF)))
                        },
                    )
                    .clickable(enabled = input.isNotBlank() && !busy) {
                        val text = input
                        input = ""
                        send(text, showUserBubble = true)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Kirim",
                    tint = if (input.isBlank() || busy) Navy.TextSecondary else Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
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
 * Jawaban pertanyaan umum via LLM pengguna; jujur bila belum terhubung.
 * Selama streaming, [onStreaming] menerima kartu yang teksnya tumbuh dan
 * fungsi ini mengembalikan null. Bila tidak ada streaming yang tampil
 * (belum ada key / error sebelum token pertama / server non-streaming),
 * pesan final dikembalikan supaya pemanggil menampilkannya dengan
 * efek mengetik yang sama seperti jawaban lokal.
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
            text = "Pertanyaan umum seperti itu butuh AI, dan API key-nya belum diatur — aku tidak mau pura-pura menjawab.\n" +
                "Yang gratis: buat API key Gemini di Google AI Studio, tempel sekali di pengaturan AI, setelah itu pertanyaan umum kujawab langsung di sini. " +
                "Perintah lokal (putar lagu, lirik, timer, buka halaman) tetap jalan tanpa AI.",
            actions = listOf(
                AssistantAction("Atur API key Gemini", "__ai_dialog", primary = true),
                AssistantAction("Lagu teratas bulan ini", "lagu teratas bulan ini"),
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
        .filter { it.text.isNotBlank() && it.id != placeholder.id }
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
                AssistantAction("Atur API key", "__ai_dialog", primary = true),
                AssistantAction("Coba lagi", question),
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
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Box(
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
                .padding(horizontal = 16.dp, vertical = 11.dp),
        ) {
            Text(
                text = text,
                color = Color(0xFF0B1120),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantCard(message: AssistantMessage, onAction: (AssistantAction) -> Unit) {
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
                Text(
                    text = message.text,
                    color = Navy.TextPrimary.copy(alpha = 0.92f),
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }
            if (message.songs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    message.songs.forEachIndexed { index, song ->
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

@Composable
private fun AiConfigDialog(onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    var aiProvider by rememberPreference(AiProviderKey, defaultValue = "OpenRouter")
    var apiKey by rememberPreference(OpenRouterApiKey, defaultValue = "")
    var baseUrl by rememberPreference(OpenRouterBaseUrlKey, defaultValue = OpenRouterDefaultBaseUrl)
    var model by rememberPreference(OpenRouterModelKey, defaultValue = OpenRouterDefaultModel)

    var keyField by remember { mutableStateOf(apiKey) }
    var urlField by remember { mutableStateOf(baseUrl) }
    var modelField by remember { mutableStateOf(model) }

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
                Text(
                    text = "Paling gampang dan gratis: Gemini dari Google AI Studio. " +
                        "Buat API key gratis di aistudio.google.com/apikey, tempel sekali di bawah, selesai. " +
                        "Provider OpenAI-compatible lain juga bisa. Tersimpan lokal di HP ini saja; perintah lokal tetap jalan tanpa AI.",
                    color = Navy.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable {
                            urlField = AssistantLlm.GEMINI_OPENAI_BASE_URL
                            modelField = AssistantLlm.GEMINI_DEFAULT_MODEL
                        }
                        .padding(horizontal = 15.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "Pakai Gemini gratis (${AssistantLlm.GEMINI_DEFAULT_MODEL})",
                        color = Color(0xFF0B1120),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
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
                TextButton(onClick = onOpenSettings) {
                    Text("Buka Pengaturan AI", color = Navy.Accent)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    apiKey = keyField.trim()
                    baseUrl = urlField.trim().ifBlank { OpenRouterDefaultBaseUrl }
                    model = modelField.trim().ifBlank {
                        if (baseUrl.contains("generativelanguage.googleapis.com")) {
                            AssistantLlm.GEMINI_DEFAULT_MODEL
                        } else {
                            OpenRouterDefaultModel
                        }
                    }
                    aiProvider = when {
                        baseUrl.contains("generativelanguage.googleapis.com") -> "Gemini"
                        baseUrl.contains("openrouter.ai") -> "OpenRouter"
                        baseUrl.contains("api.openai.com") -> "OpenAI"
                        baseUrl.contains("perplexity.ai") -> "Perplexity"
                        baseUrl.contains("anthropic.com") -> "Claude"
                        baseUrl.contains("api.x.ai") -> "XAi"
                        else -> "Custom"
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
