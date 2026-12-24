/**
 * Antidop Musik Project (C) 2026
 *
 * UI Tools. Otomatis mengikuti tema aktif: Pastel Notebook (LocalSoftTheme) atau Kaca (Liquid Glass).
 * Font: Plus Jakarta Sans untuk semua teks UI (judul, hasil, tombol); JetBrains Mono hanya blok kode.
 */
package com.antidop.music.tools

import android.widget.Toast
import java.net.URL
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.provider.MediaStore
import android.os.Build
import android.content.Context
import android.content.ContentValues
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.antidop.music.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.constants.AccountEmailKey
import com.antidop.music.constants.AntidopAccountIdKey
import com.antidop.music.constants.SpotifyAccountEmailKey
import com.antidop.music.ui.theme.LocalSoftTheme
import com.antidop.music.ui.theme.SoftMonoFont
import com.antidop.music.ui.theme.SoftNotebookBackground
import com.antidop.music.ui.theme.SoftPalette
import com.antidop.music.ui.theme.SoftSansFont
import com.antidop.music.ui.theme.AntidopObsidianGlass
import com.antidop.music.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Primitif tema
// ---------------------------------------------------------------------------------------------

@Composable
internal fun vxDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
internal fun vxFg(): Color = if (LocalSoftTheme.current) SoftPalette.ink(vxDark()) else MaterialTheme.colorScheme.onSurface

@Composable
internal fun vxSub(): Color = vxFg().copy(alpha = 0.68f)

/** Palet Tools: gradasi navy dalam (bukan hitam polos), kartu kaca membulat. */
@Composable
internal fun toolsPageBrush(): Brush = if (vxDark()) {
    Brush.verticalGradient(listOf(Color(0xFF121B2E), Color(0xFF0B101D), Color(0xFF090D16)))
} else {
    Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFEEF2F7)))
}

@Composable
internal fun toolsCardBg(): Color = if (vxDark()) Color(0xFF171C26) else Color.White

@Composable
internal fun toolsCardBrush(): Brush = if (vxDark()) {
    Brush.verticalGradient(listOf(Color(0xFF1A2130), Color(0xFF151B28)))
} else {
    Brush.verticalGradient(listOf(Color.White, Color(0xFFF9FBFD)))
}

@Composable
internal fun toolsTileBg(): Color = if (vxDark()) Color(0xFF232B3A) else Color(0xFFE8EDF4)

@Composable
internal fun toolsHairline(): Color = vxFg().copy(alpha = if (vxDark()) 0.09f else 0.08f)

/** Semua identitas akun login tersimpan; developer dikenali dari mana pun (seperti Profile). */
@Composable
internal fun rememberToolAccountEmails(): List<String> {
    val antidopId by rememberPreference(AntidopAccountIdKey, "")
    val ytEmail by rememberPreference(AccountEmailKey, "")
    val spotifyEmail by rememberPreference(SpotifyAccountEmailKey, "")
    return remember(antidopId, ytEmail, spotifyEmail) { listOf(antidopId, ytEmail, spotifyEmail) }
}

@Composable
internal fun VxCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accentCyan: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val borderColor = if (accentCyan) {
        (if (vxDark()) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep).copy(alpha = 0.55f)
    } else toolsHairline()
    val base = modifier
        .clip(shape)
        .background(toolsCardBrush())
        .border(1.dp, borderColor, shape)
    Box(if (onClick != null) base.clickable(onClick = onClick) else base) { content() }
}

@Composable
internal fun VxChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val accent = if (vxDark()) Color(0xFF2563EB) else Color(0xFF1D4ED8)
    val bg by animateColorAsState(
        targetValue = if (selected) accent else toolsCardBg(),
        animationSpec = tween(180),
        label = "vxChipBg"
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) accent else toolsHairline(), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else vxSub(),
            fontFamily = SoftSansFont,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1
        )
    }
}

@Composable
internal fun VxScreen(solid: Boolean = false, asTab: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val soft = LocalSoftTheme.current
    Box(Modifier.fillMaxSize().then(if (!soft) Modifier.background(toolsPageBrush()) else Modifier)) {
        if (soft) SoftNotebookBackground(isDark = vxDark(), modifier = Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().then(if (asTab) Modifier.padding(top = 64.dp) else Modifier)) { content() }
    }
}

@Composable
internal fun VxHeader(title: String, subtitle: String?, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(toolsCardBg())
                .border(1.dp, toolsHairline(), CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Text("←", color = vxFg(), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title, color = vxFg(), fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp, letterSpacing = (-0.3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(1.dp))
                Text(
                    subtitle, color = vxSub(), fontFamily = SoftSansFont, fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

private fun toolGroupAccentColor(group: ToolGroup, isDark: Boolean): Color = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)

// ---------------------------------------------------------------------------------------------
// Hub
// ---------------------------------------------------------------------------------------------

@Composable
internal fun localizedToolGroupLabel(group: ToolGroup): String = when (group.name) {
    "DOWNLOADER" -> stringResource(R.string.tools_group_downloader)
    "AI" -> stringResource(R.string.tools_group_ai)
    "UTILITAS" -> stringResource(R.string.tools_group_utilitas)
    "BERITA" -> stringResource(R.string.tools_group_berita)
    "MAKER" -> stringResource(R.string.tools_group_maker)
    "MEME" -> stringResource(R.string.tools_group_meme)
    "GAME" -> stringResource(R.string.tools_group_game)
    "INFO" -> stringResource(R.string.tools_group_info)
    "RANDOM" -> stringResource(R.string.tools_group_random)
    "STALKER" -> stringResource(R.string.tools_group_stalker)
    "PREMIUM" -> stringResource(R.string.tools_group_premium)
    else -> group.label
}

@Composable
fun ToolsHubScreen(navController: NavController, asTab: Boolean = false) {
    val isDark = vxDark()
    val isSoft = LocalSoftTheme.current
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    var selectedGroup by remember { mutableStateOf<ToolGroup?>(null) }
    var filterQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }

    val displayedTools = remember(selectedGroup, filterQuery) {
        val base = (if (selectedGroup == null) ToolsRegistry.all else ToolsRegistry.inGroup(selectedGroup!!))
            .distinctBy { it.id }
            .distinctBy { it.title.trim().lowercase() }
        val q = filterQuery.trim()
        val filtered = if (q.isEmpty()) base else base.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.desc.contains(q, ignoreCase = true) ||
                it.group.label.contains(q, ignoreCase = true)
        }
        filtered.sortedBy { it.title.lowercase() }
    }
    val rows = remember(displayedTools) { displayedTools.chunked(2) }

    val searchBorderColor by animateColorAsState(
        targetValue = if (isSearchFocused) cyanAccent.copy(alpha = 0.80f) else toolsHairline(),
        animationSpec = tween(200),
        label = "toolsSearchBorder"
    )
    VxScreen(asTab = asTab) {
        if (!asTab) VxHeader(stringResource(R.string.tools_header_title), null, onBack = { navController.popBackStack() })

        // Bilah cari: kartu navy rata, konsisten grup kartu Pengaturan
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(toolsCardBrush())
                .border(1.dp, searchBorderColor, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.search),
                contentDescription = null,
                tint = if (isSearchFocused || filterQuery.isNotEmpty()) cyanAccent else vxSub(),
                modifier = Modifier.size(18.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (filterQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search),
                        color = vxSub(),
                        fontFamily = SoftSansFont,
                        fontSize = 13.5.sp,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = vxFg(),
                        fontFamily = SoftSansFont,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(if (isSoft) vxFg() else cyanAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isSearchFocused = it.isFocused }
                )
            }
            if (filterQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
                        .clickable { filterQuery = "" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        tint = vxFg(),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VxChip(stringResource(R.string.filter_all), selectedGroup == null) { selectedGroup = null }
            ToolsRegistry.groups.forEach { g ->
                VxChip(localizedToolGroupLabel(g), g == selectedGroup) { selectedGroup = g }
            }
        }

        Spacer(Modifier.height(12.dp))

        ToolsHubList(
            navController = navController,
            tools = displayedTools,
            showHeader = selectedGroup == null && filterQuery.isBlank(),
            onResetFilter = { filterQuery = ""; selectedGroup = null }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------------------------

@Composable
fun ToolDetailScreen(navController: NavController, toolId: String) {
    val tool = ToolsRegistry.byId[toolId]
    if (tool == null) { LaunchedEffect(Unit) { navController.popBackStack() }; return }
    // Tool berlayar khusus (bukan form generik): Video Koran.
    if (tool.id == "video_koran") {
        com.antidop.music.tools.koran.VideoKoranScreen(navController)
        return
    }

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountEmails = rememberToolAccountEmails()
    val isDev = RateLimiter.isDeveloperAny(accountEmails)

    val values = remember { mutableStateMapOf<String, String>().apply { tool.fields.forEach { if (it.default.isNotEmpty()) put(it.key, it.default) } } }
    val files = remember { mutableStateMapOf<String, PickedFile>() }
    var picking by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var blocks by remember { mutableStateOf<List<Block>>(emptyList()) }
    var cooldown by remember { mutableLongStateOf(0L) }

    LaunchedEffect(accountEmails, loading) {
        while (true) {
            cooldown = RateLimiter.remainingMs(ctx, tool.source, accountEmails)
            if (cooldown <= 0L && !loading) break
            delay(500)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val key = picking
        if (uri != null && key != null) scope.launch {
            runCatching { Uploader.read(ctx, uri) }
                .onSuccess { files[key] = it }
                .onFailure { Toast.makeText(ctx, it.message ?: ctx.getString(R.string.error_file_read), Toast.LENGTH_SHORT).show() }
        }
    }

    fun run() {
        error = null
        for (f in tool.fields) {
            if (!f.required) continue
            val ok = if (f.type == FieldType.IMAGE) files.containsKey(f.key) else !values[f.key].isNullOrBlank() || f.type == FieldType.BOOL || f.type == FieldType.CHOICE
            if (!ok) { error = ctx.getString(R.string.tools_complete_field_error, f.label); return }
        }
        if (RateLimiter.remainingMs(ctx, tool.source, accountEmails) > 0) return
        RateLimiter.mark(ctx, tool.source, accountEmails)
        loading = true; blocks = emptyList()
        scope.launch {
            try {
                blocks = tool.run(ToolEnv(ctx), ToolInput(values.toMap(), files.toMap())).blocks
            } catch (e: ToolException) {
                error = e.message
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally { loading = false }
        }
    }

    val waitSec = (cooldown + 999) / 1000
    val canRun = !loading && cooldown <= 0L
    val runLabel = when {
        loading -> stringResource(R.string.processing)
        cooldown > 0 -> stringResource(R.string.tools_wait_seconds, waitSec)
        else -> stringResource(R.string.tools_run)
    }
    val runHint = if (isDev) "" else stringResource(R.string.tools_cooldown_notice, tool.source.cooldownMs / 1000, tool.source.label.lowercase())

    // Fraksi tinggi panel hasil: tool tanpa isian panelnya memenuhi layar,
    // tool berisian panel hasil tetap besar di bawah form. Bukan kartu kecil
    // di atas kehampaan.
    val resultFraction = if (tool.fields.isEmpty()) 0.96f else 0.60f
    VxScreen {
        VxHeader(tool.title, tool.desc, onBack = { navController.popBackStack() }, trailing = {
            val accent = groupAccent(tool.group)
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = if (vxDark()) 0.15f else 0.13f))
                    .border(1.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                ToolGroupGlyph(
                    tool.group,
                    if (vxDark()) accent else lerp(accent, Color.Black, 0.38f),
                    Modifier.size(21.dp)
                )
            }
        })
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(tool.fields, key = { it.key }) { f ->
                VxCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        f.label + if (!f.required) stringResource(R.string.tools_optional_suffix) else "",
                        color = vxFg().copy(alpha = 0.82f), fontFamily = SoftSansFont,
                        fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.2.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    when (f.type) {
                        FieldType.IMAGE -> {
                            val pMode = values["mode"] ?: "Download"
                            if (tool.id != "pinterest" || pMode == "Lens") {
                                ToolImagePickZone(files[f.key]) { picking = f.key; picker.launch("image/*") }
                            }
                        }
                        FieldType.CHOICE -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            f.options.forEach { o -> VxChip(o, values[f.key] == o) { values[f.key] = o } }
                        }
                        FieldType.BOOL -> Row { VxChip(if (values[f.key] == "true") stringResource(R.string.dark_theme_on) else stringResource(R.string.dark_theme_off), values[f.key] == "true") { values[f.key] = (values[f.key] != "true").toString() } }
                        else -> {
                            val pMode = values["mode"] ?: "Download"
                            val hidePinField = tool.id == "pinterest" && ((f.key == "limit" && pMode == "Download") || (f.key == "q" && pMode == "Lens"))
                            if (!hidePinField) {
                                val dynHint = if (tool.id == "pinterest" && f.key == "q") {
                                    when (pMode) {
                                        "Search" -> "Kata kunci (contoh: elaina wallpaper aesthetic)"
                                        "Stalk" -> "Username Pinterest (tanpa @)"
                                        else -> "Tempel link Pin (https://pin.it/...)"
                                    }
                                } else f.hint
                                VxField(values[f.key].orEmpty(), dynHint, f.type == FieldType.MULTILINE, f.type == FieldType.NUMBER) { values[f.key] = it }
                            }
                        }
                    }
                }
                }
            }
            error?.let { e ->
                item {
                    ToolErrorCard(
                        e,
                        Modifier.fillParentMaxHeight(if (blocks.isEmpty()) resultFraction else 0.32f)
                    )
                }
            }
            if (loading || (blocks.isEmpty() && error == null)) {
                item {
                    ToolResultPlaceholder(
                        loading,
                        if (tool.id == "editimg") {
                            "Mengedit foto… biasanya 30 detik–3 menit. Jangan tutup halaman ini."
                        } else {
                            stringResource(R.string.processing)
                        },
                        tool.group,
                        Modifier.fillParentMaxHeight(resultFraction)
                    )
                }
            }
            val allowSave = tool.group in setOf(ToolGroup.DOWNLOADER, ToolGroup.AI, ToolGroup.MAKER, ToolGroup.MEME)
            if (blocks.size in 1..4 && blocks.none { it is Block.Img }) {
                // Hasil sedikit (kuis, kutipan, 1-4 blok): panel kaca mengisi
                // ruang layar, isi di atasnya. Hasil banyak tetap daftar biasa.
                item {
                    VxCard(Modifier.fillMaxWidth().fillParentMaxHeight(resultFraction)) {
                        Column(
                            Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            blocks.forEach { BlockView(it, allowSave) }
                        }
                    }
                }
            } else if (blocks.isNotEmpty()) {
                items(blocks.size) { i -> BlockView(blocks[i], allowSave) }
            }
        }
        ToolActionBar(enabled = canRun, label = runLabel, hint = runHint) { run() }
    }
}

@Composable
private fun VxField(value: String, hint: String, multiline: Boolean, number: Boolean, onChange: (String) -> Unit) {
    val fg = vxFg()
    val isDark = vxDark()
    val isSoft = LocalSoftTheme.current
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    var isFocused by remember { mutableStateOf(false) }
    val focusBorder by animateColorAsState(
        targetValue = if (isFocused) cyanAccent.copy(alpha = 0.80f) else toolsHairline(),
        animationSpec = tween(180),
        label = "vxFieldFocusBorder"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(toolsTileBg().copy(alpha = 0.65f))
            .border(1.dp, focusBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (value.isEmpty()) Text(hint, color = fg.copy(alpha = 0.48f), fontFamily = SoftSansFont, fontSize = 14.5.sp, maxLines = if (multiline) 3 else 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value, onValueChange = onChange,
            textStyle = TextStyle(color = fg, fontFamily = SoftSansFont, fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(if (isSoft) fg else cyanAccent),
            singleLine = !multiline,
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .then(if (multiline) Modifier.heightIn(min = 88.dp) else Modifier),
        )
    }
}


/**
 * Gambar hasil tool (mis. AI Edit Foto): tampil utuh dengan rasio asli dari
 * ukuran intrinsik gambar (Fit + aspectRatio, tanpa crop), plus tombol
 * Download / Simpan ke Galeri / Bagikan bila grup tool mengizinkan simpan.
 */
@Composable
internal fun ToolResultImage(b: Block.Img, allowSave: Boolean) {
    val fg = vxFg()
    val sub = vxSub()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ratio by remember(b.url) { mutableStateOf<Float?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = b.url,
                contentDescription = b.caption,
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    val size = state.painter.intrinsicSize
                    if (size.width > 0f && size.height > 0f &&
                        size.width.isFinite() && size.height.isFinite()
                    ) {
                        ratio = size.width / size.height
                    }
                },
                modifier = Modifier
                    .heightIn(max = 640.dp)
                    .then(
                        ratio?.let {
                            Modifier.aspectRatio(it.coerceIn(0.2f, 5f), matchHeightConstraintsFirst = true)
                        } ?: Modifier.fillMaxWidth().heightIn(min = 220.dp)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(fg.copy(alpha = 0.06f)),
            )
        }
        b.caption?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = sub, fontFamily = SoftSansFont, fontSize = 11.sp)
        }
        if (allowSave && !b.url.startsWith("file://")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxChip("Download", true) {
                    enqueueDownload(ctx, b.url, guessFileName("edit-foto", b.url))
                }
                VxChip(stringResource(R.string.tools_save_to_gallery), false) {
                    scope.launch { saveImageToGallery(ctx, b.url) }
                }
                VxChip("Bagikan", false) { shareImageLink(ctx, b.url) }
            }
        }
    }
}

/** Bagikan tautan gambar hasil lewat share sheet Android. */
internal fun shareImageLink(ctx: Context, url: String) {
    runCatching {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, url)
        }
        ctx.startActivity(android.content.Intent.createChooser(send, "Bagikan hasil"))
    }.onFailure {
        Toast.makeText(ctx, "Tidak bisa membuka menu bagikan.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun BlockView(b: Block, allowSave: Boolean = false) {
    val fg = vxFg()
    val sub = vxSub()
    val uri = LocalUriHandler.current
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    when (b) {
        is Block.Heading -> Text(b.text, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.2).sp, modifier = Modifier.padding(top = 4.dp))
        is Block.Para -> Text(b.text, color = fg.copy(alpha = 0.94f), fontFamily = SoftSansFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp)
        is Block.Mono -> VxCard(Modifier.fillMaxWidth()) { Text(b.text, color = fg, fontFamily = SoftMonoFont, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(14.dp)) }
        is Block.Img -> ToolResultImage(b, allowSave)
        is Block.Link -> if (allowSave && b.label.startsWith("Unduh") && !b.url.startsWith("file://")) {
            DownloadButton(b.label, b.url, guessFileName(b.label, b.url))
        } else VxCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.label, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.weight(1f).clickable { runCatching { uri.openUri(b.url) } })
                Text(stringResource(R.string.copy), color = sub, fontFamily = SoftSansFont, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp).clickable {
                    clip.setText(AnnotatedString(b.url)); Toast.makeText(ctx, ctx.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                })
            }
        }
        is Block.Card -> VxCard(Modifier.fillMaxWidth(), onClick = b.link?.let { l -> { runCatching { uri.openUri(l) }; Unit } }) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (b.image != null) AsyncImage(model = b.image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(78.dp).clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = 0.06f)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(b.title, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 3)
                    b.lines.forEach { Text(it, color = sub, fontFamily = SoftSansFont, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 3) }
                    if (allowSave && b.image != null) {
                        Spacer(Modifier.height(4.dp))
                        VxChip(stringResource(R.string.tools_save_to_gallery), false) {
                            scope.launch { saveImageToGallery(ctx, b.image) }
                        }
                    }
                }
            }
        }
        is Block.VideoPlayer -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            InlineVideoPlayer(b.url)
            if (b.label.isNotBlank()) Text(b.label, color = sub, fontFamily = SoftSansFont, fontSize = 11.sp)
        }
        is Block.MediaPost -> MediaPostCard(b, fg, sub)
        is Block.QuoteCard -> QuoteCardView(b, fg, sub)
        is Block.Family100 -> Family100Card(b, fg, sub)
        is Block.Download -> DownloadButton(b.label, b.url, b.fileName)
        is Block.QuizReveal -> QuizRevealCard(b, fg, sub)
        is Block.QuizMultipleChoice -> QuizMcqCard(b, fg, sub)
        is Block.QuranAudio -> QuranAudioCard(b, fg, sub)
    }
}

// ---------------------------------------------------------------------------------------------
// Pemutar video inline: langsung tampil di layar tool (tanpa tombol "lihat video"), tap = play/pause
// ---------------------------------------------------------------------------------------------

private fun fmtClock(ms: Int): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(t / 60, t % 60)
}

@Composable
internal fun InlineVideoPlayer(url: String, modifier: Modifier = Modifier) {
    val fg = vxFg()
    var ratio by remember(url) { mutableStateOf(9f / 16f) }
    var playing by remember(url) { mutableStateOf(false) }
    var posMs by remember(url) { mutableIntStateOf(0) }
    var durMs by remember(url) { mutableIntStateOf(0) }
    var muted by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    var ready by remember(url) { mutableStateOf(false) }
    var view by remember(url) { mutableStateOf<android.widget.VideoView?>(null) }
    var player by remember(url) { mutableStateOf<android.media.MediaPlayer?>(null) }
    var seeking by remember(url) { mutableStateOf(false) }

    LaunchedEffect(playing, view) {
        while (playing) {
            if (!seeking) posMs = view?.currentPosition ?: 0
            delay(250)
        }
    }
    androidx.compose.runtime.DisposableEffect(url) {
        onDispose { runCatching { view?.stopPlayback() } }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .heightIn(max = 520.dp)
                    .aspectRatio(ratio.coerceIn(0.4f, 2.2f), matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black),
            ) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { context ->
                        android.widget.VideoView(context).apply {
                            view = this
                            val referer = runCatching { "https://${java.net.URI(url).host}/" }.getOrDefault("https://www.google.com/")
                            setVideoURI(android.net.Uri.parse(url), mapOf("User-Agent" to ToolsConfig.UA, "Referer" to referer))
                            setOnPreparedListener { mp ->
                                player = mp
                                mp.isLooping = true
                                durMs = mp.duration
                                if (mp.videoWidth > 0 && mp.videoHeight > 0) ratio = mp.videoWidth.toFloat() / mp.videoHeight
                                ready = true
                                seekTo(1) // tampilkan frame pertama sebagai poster
                            }
                            setOnErrorListener { _, _, _ -> failed = true; true }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                // Lapisan sentuh: tap = putar/jeda
                Box(
                    Modifier.fillMaxSize().clickable {
                        val v = view ?: return@clickable
                        if (failed) return@clickable
                        if (playing) { v.pause(); playing = false } else { v.start(); playing = true }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        failed -> Text(stringResource(R.string.tools_video_cannot_play), color = Color.White, fontFamily = SoftSansFont, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                        !ready -> Text(stringResource(R.string.tools_loading_video), color = Color.White.copy(alpha = 0.8f), fontFamily = SoftSansFont, fontSize = 12.sp)
                        !playing -> Box(Modifier.size(62.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                            Text("▶", color = Color.Black, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
        if (ready && !failed) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${fmtClock(posMs)} / ${fmtClock(durMs)}", color = fg, fontFamily = SoftSansFont, fontSize = 11.sp)
                Slider(
                    value = posMs.toFloat().coerceIn(0f, durMs.coerceAtLeast(1).toFloat()),
                    onValueChange = { seeking = true; posMs = it.toInt() },
                    onValueChangeFinished = { view?.seekTo(posMs); seeking = false },
                    valueRange = 0f..durMs.coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = fg.copy(alpha = 0.2f)),
                    modifier = Modifier.weight(1f).height(28.dp).padding(horizontal = 8.dp),
                )
                Text(if (muted) "🔇" else "🔊", fontSize = 16.sp, modifier = Modifier.clickable {
                    muted = !muted
                    player?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f)
                })
            }
        }
    }
}

internal fun guessFileName(label: String, url: String): String {
    val path = runCatching { java.net.URI(url).path.orEmpty() }.getOrDefault("")
    val urlExt = path.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 && it.all { c -> c.isLetterOrDigit() } }
    val l = label.lowercase()
    val ext = when {
        l.contains("audio") || l.contains("mp3") -> "mp3"
        l.contains("apk") -> "apk"
        l.contains("video") || l.contains("hd") || l.contains("sd") -> urlExt?.takeIf { it in setOf("mp4", "webm", "mov", "mkv") } ?: "mp4"
        else -> urlExt ?: "jpg"
    }
    val base = label.replace(Regex("[^A-Za-z0-9._ -]"), "").trim().replace(' ', '_').take(48).ifEmpty { "antidop" }
    return "AntidopMusic_${base}_${System.currentTimeMillis() % 100000}.$ext"
}

internal fun enqueueDownload(ctx: Context, url: String, fileName: String) {
    runCatching {
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        val req = android.app.DownloadManager.Request(android.net.Uri.parse(url))
            .setTitle(fileName)
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .addRequestHeader("User-Agent", ToolsConfig.UA)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "AntidopMusic/$fileName")
        dm.enqueue(req)
        Toast.makeText(ctx, ctx.getString(R.string.tools_downloading_to_folder), Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(ctx, ctx.getString(R.string.tools_download_failed, it.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun DownloadButton(label: String, url: String, fileName: String) {
    val ctx = LocalContext.current
    val isDark = vxDark()
    val isSoft = LocalSoftTheme.current
    val cyanAccent = if (isDark) AntidopObsidianGlass.CyanNeon else AntidopObsidianGlass.CyanNeonDeep
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSoft) toolsCardBg() else cyanAccent.copy(alpha = if (isDark) 0.20f else 0.14f))
            .border(1.dp, cyanAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable { enqueueDownload(ctx, url, fileName) }
            .padding(vertical = 13.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "⬇  $label",
            color = if (isSoft) vxFg() else if (isDark) Color(0xFFE0F2FE) else AntidopObsidianGlass.CyanNeonDeep,
            fontFamily = SoftSansFont,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            maxLines = 2
        )
    }
}

@Composable
private fun MediaPostCard(b: Block.MediaPost, fg: Color, sub: Color) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    VxCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val u = b.mediaUrl
            if (u != null) {
                if (b.isVideo) InlineVideoPlayer(u)
                else AsyncImage(
                    model = u, contentDescription = b.title, contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = 0.06f)),
                )
            }
            if (b.title.isNotBlank()) Text(b.title, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 22.sp)
            val meta = buildList {
                b.author?.let { add("@" + it.removePrefix("@")) }
                b.likes?.let { add("👍 $it") }
                b.comments?.let { add("💬 $it") }
            }.joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, color = sub, fontFamily = SoftSansFont, fontSize = 13.sp)
            if (u != null) {
                VxChip(if (b.isVideo) stringResource(R.string.tools_save_video) else stringResource(R.string.tools_save_to_gallery), false) {
                    if (b.isVideo) enqueueDownload(ctx, u, guessFileName("video", u)) else scope.launch { saveImageToGallery(ctx, u) }
                }
            }
        }
    }
}

@Composable
private fun QuoteCardView(b: Block.QuoteCard, fg: Color, sub: Color) {
    VxCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (b.image != null) AsyncImage(
                model = b.image, contentDescription = b.character, contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 96.dp, height = 128.dp).clip(RoundedCornerShape(16.dp)).background(fg.copy(alpha = 0.06f)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("“${b.quote.trim()}”", color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp)
                val src = listOf(b.anime, b.episode).filter { it.isNotBlank() }.joinToString(" ")
                Text(listOf(b.character, src).filter { it.isNotBlank() }.joinToString(" · "), color = sub, fontFamily = SoftSansFont, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun Family100Card(b: Block.Family100, fg: Color, sub: Color) {
    val dark = vxDark()
    val green = if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val red = if (dark) Color(0xFFF87171) else Color(0xFFB91C1C)
    val correct = b.answers.first()
    val options = remember(b) { b.answers.take(4).shuffled() }
    var picked by remember(b) { mutableStateOf<String?>(null) }
    VxCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("FAMILY 100", color = sub, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text(b.question, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp, lineHeight = 23.sp)
            Text("Mana jawaban survei dengan suara terbanyak (#1)?", color = sub, fontFamily = SoftSansFont, fontSize = 12.5.sp)
            options.forEachIndexed { i, opt ->
                val isRight = opt == correct
                val isPicked = picked == opt
                val bg = when {
                    picked == null -> fg.copy(alpha = 0.06f)
                    isRight -> Color(0xFF22C55E).copy(alpha = 0.25f)
                    isPicked -> Color(0xFFEF4444).copy(alpha = 0.25f)
                    else -> fg.copy(alpha = 0.04f)
                }
                val tc = when {
                    picked != null && isRight -> green
                    picked != null && isPicked -> red
                    else -> fg
                }
                val mark = when { picked != null && isRight -> "  ✓"; picked != null && isPicked -> "  ✗"; else -> "" }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
                        .clickable(enabled = picked == null) { picked = opt }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text("${'A' + i}. ${opt.replaceFirstChar { it.uppercase() }}$mark", color = tc, fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
            if (picked != null) {
                Text(if (picked == correct) "Benar! Itu jawaban #1." else "Belum tepat. Jawaban #1 adalah ${correct.replaceFirstChar { it.uppercase() }}.", color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text("Semua jawaban survei:", color = sub, fontFamily = SoftSansFont, fontSize = 11.5.sp)
                b.answers.forEachIndexed { idx, a ->
                    Text("${idx + 1}. ${a.replaceFirstChar { it.uppercase() }}", color = green, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text("Tekan Jalankan untuk soal baru.", color = sub, fontFamily = SoftSansFont, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun QuizRevealCard(b: Block.QuizReveal, fg: androidx.compose.ui.graphics.Color, sub: androidx.compose.ui.graphics.Color) {
    val green = if (vxDark()) Color(0xFF4ADE80) else Color(0xFF15803D)
    var revealed by remember(b.question) { mutableStateOf(false) }
    VxCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(b.category.uppercase(), color = sub, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text(b.question, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp, lineHeight = 23.sp)
            if (!revealed) {
                VxChip(stringResource(R.string.tools_reveal_answer), true) { revealed = true }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val answerPrefix = stringResource(R.string.tools_answer_prefix)
                    b.answers.forEachIndexed { idx, ans ->
                        val prefix = if (b.answers.size > 1) "${idx + 1}. " else answerPrefix
                        Text(prefix + ans, color = green, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 20.sp)
                    }
                    b.note?.let { Text(it, color = sub, fontFamily = SoftSansFont, fontSize = 12.5.sp) }
                }
            }
        }
    }
}

@Composable
private fun QuizMcqCard(b: Block.QuizMultipleChoice, fg: androidx.compose.ui.graphics.Color, sub: androidx.compose.ui.graphics.Color) {
    val dark = vxDark()
    val green = if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val red = if (dark) Color(0xFFF87171) else Color(0xFFB91C1C)
    var index by remember(b) { mutableIntStateOf(0) }
    var picked by remember(b, index) { mutableStateOf<String?>(null) }
    var score by remember(b) { mutableIntStateOf(0) }
    val item = b.items.getOrNull(index) ?: return

    VxCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${b.subject} • ${index + 1}/${b.items.size}", color = sub, fontFamily = SoftSansFont, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.tools_score_label, score), color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Text(item.question, color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, lineHeight = 22.sp)
            item.options.forEach { (key, label) ->
                val isPicked = picked == key
                val isRight = key == item.correctKey
                val bgColor = when {
                    picked == null -> fg.copy(alpha = 0.06f)
                    isRight -> androidx.compose.ui.graphics.Color(0xFF22C55E).copy(alpha = 0.25f)
                    isPicked -> androidx.compose.ui.graphics.Color(0xFFEF4444).copy(alpha = 0.25f)
                    else -> fg.copy(alpha = 0.04f)
                }
                val textColor = when {
                    picked != null && isRight -> green
                    picked != null && isPicked -> red
                    else -> fg
                }
                val suffix = when {
                    picked != null && isRight -> "  ✓ Benar"
                    picked != null && isPicked -> "  ✗ Salah"
                    else -> ""
                }
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .clickable(enabled = picked == null) {
                            picked = key
                            if (key == item.correctKey) score++
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text("${key.uppercase()}. $label$suffix", color = textColor, fontFamily = SoftSansFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
            if (picked != null) {
                if (index < b.items.lastIndex) {
                    VxChip(stringResource(R.string.tools_next_question), true) { index++ }
                } else {
                    Text(stringResource(R.string.tools_quiz_finished, score, b.items.size), color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun QuranAudioCard(b: Block.QuranAudio, fg: androidx.compose.ui.graphics.Color, sub: androidx.compose.ui.graphics.Color) {
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var selectedQari by remember(b) { mutableIntStateOf(4.coerceAtMost((b.fullAudios.size - 1).coerceAtLeast(0))) }
    val player = remember { android.media.MediaPlayer() }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { runCatching { player.stop(); player.release() } }
    }

    fun toggleAudio(url: String) {
        if (url.isBlank()) return
        if (playingUrl == url) {
            runCatching { player.stop(); player.reset() }
            playingUrl = null
        } else {
            runCatching {
                player.reset()
                player.setDataSource(url)
                player.setOnPreparedListener { it.start() }
                player.setOnCompletionListener { playingUrl = null }
                player.prepareAsync()
                playingUrl = url
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        VxCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${b.latinName} (${b.surahName})", color = fg, fontFamily = SoftSansFont, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(b.info, color = sub, fontFamily = SoftSansFont, fontSize = 12.5.sp)
                if (b.fullAudios.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        b.fullAudios.forEachIndexed { idx, (qName, _) ->
                            VxChip(qName, selectedQari == idx) { selectedQari = idx }
                        }
                    }
                    val curFull = b.fullAudios.getOrNull(selectedQari)?.second.orEmpty()
                    VxChip(if (playingUrl == curFull) stringResource(R.string.tools_stop_full_audio) else stringResource(R.string.tools_play_full_audio), true) {
                        toggleAudio(curFull)
                    }
                }
            }
        }
        b.ayatList.forEach { ay ->
            VxCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.tools_verse_number, ay.num), color = sub, fontFamily = SoftSansFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (ay.audioUrl.isNotBlank()) {
                            VxChip(if (playingUrl == ay.audioUrl) stringResource(R.string.tools_stop) else stringResource(R.string.tools_play_short), playingUrl == ay.audioUrl) {
                                toggleAudio(ay.audioUrl)
                            }
                        }
                    }
                    Text(ay.arab, color = fg, fontSize = 21.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    Text(ay.latin, color = sub, fontFamily = SoftSansFont, fontSize = 12.5.sp)
                    Text(ay.indo, color = fg, fontFamily = SoftSansFont, fontSize = 13.5.sp)
                }
            }
        }
    }
}

internal suspend fun saveImageToGallery(ctx: Context, url: String) {
    withContext(Dispatchers.Main) {
        Toast.makeText(ctx, ctx.getString(R.string.tools_saving_image), Toast.LENGTH_SHORT).show()
    }
    val ok = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = if (url.startsWith("file://")) {
                File(url.removePrefix("file://")).readBytes()
            } else {
                val conn = URL(url).openConnection()
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.getInputStream().use { it.readBytes() }
            }
            // Ekstensi/mime mengikuti isi file sebenarnya (PNG/WebP/JPEG),
            // bukan selalu .jpg, supaya Galeri membacanya dengan benar.
            val (ext, mime) = when {
                bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() ->
                    "png" to "image/png"
                bytes.size >= 12 && bytes.decodeToString(0, 4) == "RIFF" &&
                    bytes.decodeToString(8, 12) == "WEBP" -> "webp" to "image/webp"
                else -> "jpg" to "image/jpeg"
            }
            val name = "AntidopMusic_${System.currentTimeMillis()}.$ext"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Antidop")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = ctx.contentResolver
            val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(itemUri)?.use { it.write(bytes) } ?: return@runCatching false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }
    withContext(Dispatchers.Main) {
        Toast.makeText(
            ctx,
            if (ok) ctx.getString(R.string.tools_saved_to_gallery) else ctx.getString(R.string.tools_save_image_failed),
            Toast.LENGTH_SHORT
        ).show()
    }
}
