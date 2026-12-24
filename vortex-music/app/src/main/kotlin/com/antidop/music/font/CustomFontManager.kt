package com.antidop.music.font

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.datastore.preferences.core.edit
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.antidop.music.constants.DisplayFontIdKey
import com.antidop.music.constants.ExporterFontIdKey
import com.antidop.music.constants.LyricsFont
import com.antidop.music.constants.LyricsFontIdKey
import com.antidop.music.constants.LyricsFontKey
import com.antidop.music.constants.SelectedFontKey
import com.antidop.music.constants.UiFontIdKey
import com.antidop.music.constants.UiFontOutfitMigrationDoneKey
import com.antidop.music.constants.UiFontOutfitMigrationV2DoneKey
import com.antidop.music.ui.theme.Manrope
import com.antidop.music.ui.theme.Outfit
import com.antidop.music.ui.theme.SpaceGrotesk
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import timber.log.Timber
import java.io.File
import java.util.Locale
import java.util.UUID

data class ResolvedRoleFont(
    val selectedId: String = BuiltInFontOption.DEFAULT.prefValue,
    val displayName: String = "Bawaan Sistem",
    val fontFamily: FontFamily = FontFamily.Default,
    val regularTypeface: Typeface = Typeface.DEFAULT,
    val mediumTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
    val boldTypeface: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
    val italicTypeface: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC),
)

data class ResolvedFontsState(
    val ui: ResolvedRoleFont = ResolvedRoleFont(),
    val display: ResolvedRoleFont = ResolvedRoleFont(),
    val lyrics: ResolvedRoleFont = ResolvedRoleFont(),
    val exporter: ResolvedRoleFont = ResolvedRoleFont(),
    val isReady: Boolean = false,
) {
    fun forRole(role: FontRole): ResolvedRoleFont = when (role) {
        FontRole.APP_UI -> ui
        FontRole.DISPLAY -> display
        FontRole.LYRICS -> lyrics
        FontRole.EXPORTER -> exporter
    }
}

sealed interface ImportFontResult {
    data class Success(val metadata: DownloadedFontMetadata) : ImportFontResult
    data class Error(val message: String) : ImportFontResult
}

data class LastFontDownloadRequest(
    val fontId: String,
    val family: String,
    val category: String,
    val license: String,
    val sourceUrl: String?,
    val author: String?,
    val isVariable: Boolean,
    val variants: List<SelectedTtfVariant>,
)

object CustomFontManager {
    private const val TAG = "CustomFontManager"
    const val METADATA_FILENAME = "metadata.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initialized = false

    private val _downloadedFontsFlow = MutableStateFlow<List<DownloadedFontMetadata>>(emptyList())
    val downloadedFontsFlow: StateFlow<List<DownloadedFontMetadata>> = _downloadedFontsFlow.asStateFlow()

    private val _resolvedFontsFlow = MutableStateFlow(ResolvedFontsState())
    val resolvedFontsFlow: StateFlow<ResolvedFontsState> = _resolvedFontsFlow.asStateFlow()

    private val _downloadStateFlow = MutableStateFlow<FontDownloadState>(FontDownloadState.Idle)
    val downloadStateFlow: StateFlow<FontDownloadState> = _downloadStateFlow.asStateFlow()

    private val _warningEventsFlow = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val warningEventsFlow: SharedFlow<String> = _warningEventsFlow.asSharedFlow()

    @Volatile
    private var lastDownloadRequest: LastFontDownloadRequest? = null

    private var workerObserverJob: Job? = null

    private val fontCacheLock = Any()
    private val cachedFontFamilies = HashMap<String, FontFamily>()
    private val cachedTypefaceSets = HashMap<String, TypefaceSet>()

    private data class TypefaceSet(
        val regular: Typeface,
        val medium: Typeface,
        val bold: Typeface,
        val italic: Typeface,
    )

    fun fontsRootDir(context: Context): File =
        File(context.filesDir, "fonts").apply { mkdirs() }

    fun fontDirectory(context: Context, fontId: String): File =
        File(fontsRootDir(context), FontsourceParser.sanitizeFontId(fontId))

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        val appContext = context.applicationContext
        scope.launch {
            migrateLegacyOutfitUiFont(appContext)
            reloadInstalledFonts(appContext)
            combine(
                appContext.dataStore.data,
                _downloadedFontsFlow,
            ) { prefs, installed ->
                val rawUiId = prefs[UiFontIdKey]?.takeIf { it.isNotBlank() }
                    ?: prefs[SelectedFontKey]?.takeIf { it.isNotBlank() }
                    ?: BuiltInFontOption.DEFAULT.prefValue
                // Sebelum migrasi v2 tercatat selesai, "OUTFIT"/alias
                // warisan era perubahan font tidak dipakai di role mana
                // pun (UI/display/lirik/exporter) — semua font kembali
                // seperti semula. Sesudah flag v2 true, pilihan font
                // manual pengguna dihormati apa adanya.
                val outfitLegacy = setOf("OUTFIT", "POPPINS", "ROBOTO", "INTER")
                val uiId = if (
                    prefs[UiFontOutfitMigrationV2DoneKey] != true &&
                    rawUiId.uppercase() in outfitLegacy
                ) {
                    BuiltInFontOption.DEFAULT.prefValue
                } else {
                    rawUiId
                }

                val rawDisplayId = prefs[DisplayFontIdKey]?.takeIf { it.isNotBlank() }
                    ?: uiId
                val displayId = if (
                    prefs[UiFontOutfitMigrationV2DoneKey] != true &&
                    rawDisplayId.uppercase() in outfitLegacy
                ) {
                    BuiltInFontOption.DEFAULT.prefValue
                } else {
                    rawDisplayId
                }

                val rawLyricsId = prefs[LyricsFontIdKey]?.takeIf { it.isNotBlank() }
                    ?: when (prefs[LyricsFontKey]) {
                        LyricsFont.OUTFIT.name -> BuiltInFontOption.OUTFIT.prefValue
                        LyricsFont.MANROPE.name -> BuiltInFontOption.MANROPE.prefValue
                        LyricsFont.SPACE_GROTESK.name -> BuiltInFontOption.SPACE_GROTESK.prefValue
                        else -> BuiltInFontOption.DEFAULT.prefValue
                    }

                val lyricsId = if (
                    prefs[UiFontOutfitMigrationV2DoneKey] != true &&
                    rawLyricsId.uppercase() in outfitLegacy
                ) {
                    BuiltInFontOption.DEFAULT.prefValue
                } else {
                    rawLyricsId
                }

                val rawExporterId = prefs[ExporterFontIdKey]?.takeIf { it.isNotBlank() }
                    ?: BuiltInFontOption.DEFAULT.prefValue
                val exporterId = if (
                    prefs[UiFontOutfitMigrationV2DoneKey] != true &&
                    rawExporterId.uppercase() in outfitLegacy
                ) {
                    BuiltInFontOption.DEFAULT.prefValue
                } else {
                    rawExporterId
                }

                RoleIdsSnapshot(uiId, displayId, lyricsId, exporterId, installed)
            }.collect { snap ->
                // Resolusi font tidak boleh menjatuhkan proses: kegagalan
                // apa pun jatuh ke font bawaan sistem.
                val state = runCatching {
                    ResolvedFontsState(
                        ui = resolveRole(appContext, FontRole.APP_UI, snap.uiId, snap.installed),
                        display = resolveRole(appContext, FontRole.DISPLAY, snap.displayId, snap.installed),
                        lyrics = resolveRole(appContext, FontRole.LYRICS, snap.lyricsId, snap.installed),
                        exporter = resolveRole(appContext, FontRole.EXPORTER, snap.exporterId, snap.installed),
                        isReady = true,
                    )
                }.getOrElse { ResolvedFontsState(isReady = true) }
                _resolvedFontsFlow.value = state
            }
        }
    }

    private data class RoleIdsSnapshot(
        val uiId: String,
        val displayId: String,
        val lyricsId: String,
        val exporterId: String,
        val installed: List<DownloadedFontMetadata>,
    )

    /**
     * Migrasi sekali jalan: preferensi font UI "OUTFIT" yang tersimpan
     * dari era build #61 (saat Outfit sempat jadi font global) direset ke
     * DEFAULT pada UiFontIdKey dan SelectedFontKey. Flag persisten
     * UiFontOutfitMigrationDoneKey ditulis dalam edit yang sama, jadi
     * pilihan Outfit manual sesudah migrasi tidak ikut ter-reset.
     * Role lain (display/lirik/exporter) tidak disentuh.
     */
    private suspend fun migrateLegacyOutfitUiFont(context: Context) {
        // Migrasi v2 sekali jalan: SEMUA role font yang tersimpan
        // OUTFIT/alias warisan era perubahan font direset ke bawaan
        // sistem, persis seperti sebelum font diubah. Sesudah flag v2
        // true, pilihan font manual pengguna dihormati apa adanya.
        runCatching {
            context.dataStore.edit { prefs ->
                if (prefs[UiFontOutfitMigrationV2DoneKey] != true) {
                    val legacy = setOf("OUTFIT", "POPPINS", "ROBOTO", "INTER")
                    fun reset(key: androidx.datastore.preferences.core.Preferences.Key<String>) {
                        if (prefs[key]?.uppercase() in legacy) {
                            prefs[key] = BuiltInFontOption.DEFAULT.prefValue
                        }
                    }
                    reset(UiFontIdKey)
                    reset(SelectedFontKey)
                    reset(DisplayFontIdKey)
                    reset(LyricsFontIdKey)
                    reset(ExporterFontIdKey)
                    if (prefs[LyricsFontKey] == LyricsFont.OUTFIT.name) {
                        prefs[LyricsFontKey] = LyricsFont.SYSTEM_DEFAULT.name
                    }
                    prefs[UiFontOutfitMigrationDoneKey] = true
                    prefs[UiFontOutfitMigrationV2DoneKey] = true
                }
            }
        }
    }

    suspend fun reloadInstalledFonts(context: Context): List<DownloadedFontMetadata> = withContext(Dispatchers.IO) {
        val root = fontsRootDir(context)
        val dirs = root.listFiles { f -> f.isDirectory } ?: emptyArray()
        val list = dirs.mapNotNull { dir ->
            val metaFile = File(dir, METADATA_FILENAME)
            if (!metaFile.exists()) return@mapNotNull null
            val parsed = runCatching {
                FontsourceParser.json.decodeFromString<DownloadedFontMetadata>(
                    metaFile.readText(Charsets.UTF_8),
                )
            }.getOrNull() ?: return@mapNotNull null

            val validVariants = parsed.variants.filter { variant ->
                val file = File(dir, variant.fileName)
                file.exists() && file.length() >= FontFileValidator.MIN_FONT_SIZE_BYTES
            }
            if (validVariants.isEmpty()) return@mapNotNull null
            parsed.copy(
                variants = validVariants,
                totalSizeBytes = validVariants.sumOf { File(dir, it.fileName).length() },
            )
        }.sortedByDescending { it.installedAtMs }

        synchronized(fontCacheLock) {
            cachedFontFamilies.clear()
            cachedTypefaceSets.clear()
        }
        _downloadedFontsFlow.value = list
        list
    }

    private suspend fun resolveRole(
        context: Context,
        role: FontRole,
        selectedId: String,
        installed: List<DownloadedFontMetadata>,
    ): ResolvedRoleFont {
        val builtIn = BuiltInFontOption.fromPrefValue(selectedId)
        if (builtIn != null) {
            return resolveBuiltInRole(builtIn)
        }

        val safeId = FontsourceParser.sanitizeFontId(selectedId)
        val meta = installed.firstOrNull { FontsourceParser.sanitizeFontId(it.id) == safeId }
        if (meta != null) {
            val fontFamily = getOrBuildFontFamily(context, meta)
            val typefaceSet = getOrBuildTypefaceSet(context, meta)
            if (fontFamily != null && typefaceSet != null) {
                return ResolvedRoleFont(
                    selectedId = meta.id,
                    displayName = meta.family,
                    fontFamily = fontFamily,
                    regularTypeface = typefaceSet.regular,
                    mediumTypeface = typefaceSet.medium,
                    boldTypeface = typefaceSet.bold,
                    italicTypeface = typefaceSet.italic,
                )
            }
        }

        // File missing or corrupted -> revert role safely to default and notify user
        Timber.tag(TAG).w("Assigned custom font '$selectedId' missing for $role; reverting to default")
        clearMissingRolePreference(context, role)
        _warningEventsFlow.tryEmit(
            AppLocaleManager.localized(
                "Font file for ${role.labelEn} is missing; reverted to default.",
                "File font untuk ${role.labelId} tidak ditemukan, dikembalikan ke bawaan.",
            )
        )
        return resolveBuiltInRole(BuiltInFontOption.DEFAULT)
    }

    private fun resolveBuiltInRole(option: BuiltInFontOption): ResolvedRoleFont {
        val label = AppLocaleManager.localized(option.displayNameEn, option.displayNameId)
        return when (option) {
            BuiltInFontOption.DEFAULT -> ResolvedRoleFont(
                selectedId = option.prefValue,
                displayName = label,
                fontFamily = FontFamily.Default,
                regularTypeface = Typeface.DEFAULT,
                mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
                boldTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
                italicTypeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC),
            )
            BuiltInFontOption.OUTFIT -> ResolvedRoleFont(
                selectedId = option.prefValue,
                displayName = label,
                fontFamily = Outfit,
                regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL),
                mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
                boldTypeface = Typeface.create("sans-serif-black", Typeface.BOLD),
                italicTypeface = Typeface.create("sans-serif", Typeface.ITALIC),
            )
            BuiltInFontOption.MANROPE -> ResolvedRoleFont(
                selectedId = option.prefValue,
                displayName = label,
                fontFamily = Manrope,
                regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL),
                mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
                boldTypeface = Typeface.create("sans-serif", Typeface.BOLD),
                italicTypeface = Typeface.create("sans-serif", Typeface.ITALIC),
            )
            BuiltInFontOption.SPACE_GROTESK -> ResolvedRoleFont(
                selectedId = option.prefValue,
                displayName = label,
                fontFamily = SpaceGrotesk,
                regularTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL),
                mediumTypeface = Typeface.create("sans-serif-medium", Typeface.BOLD),
                boldTypeface = Typeface.create("sans-serif-black", Typeface.BOLD),
                italicTypeface = Typeface.create("sans-serif-medium", Typeface.ITALIC),
            )
        }
    }

    private suspend fun clearMissingRolePreference(context: Context, role: FontRole) {
        runCatching {
            context.dataStore.edit { prefs ->
                when (role) {
                    FontRole.APP_UI -> {
                        prefs[UiFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                        prefs[SelectedFontKey] = BuiltInFontOption.DEFAULT.prefValue
                    }
                    FontRole.DISPLAY -> prefs[DisplayFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                    FontRole.LYRICS -> {
                        prefs[LyricsFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                        prefs[LyricsFontKey] = LyricsFont.SYSTEM_DEFAULT.name
                    }
                    FontRole.EXPORTER -> prefs[ExporterFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                }
            }
        }
    }

    private fun getOrBuildFontFamily(
        context: Context,
        meta: DownloadedFontMetadata,
    ): FontFamily? {
        synchronized(fontCacheLock) {
            cachedFontFamilies[meta.id]?.let { return it }
        }
        val dir = fontDirectory(context, meta.id)
        val seenSlots = HashSet<Pair<FontWeight, FontStyle>>()
        val composeFonts = buildList {
            meta.variants.forEach { variant ->
                val file = File(dir, variant.fileName)
                if (file.exists() && FontFileValidator.verifyFontFile(file)) {
                    val weight = FontWeight(variant.weight.coerceIn(100, 1000))
                    val style = if (variant.style.equals("italic", ignoreCase = true)) {
                        FontStyle.Italic
                    } else {
                        FontStyle.Normal
                    }
                    if (seenSlots.add(weight to style)) {
                        runCatching {
                            add(Font(file = file, weight = weight, style = style))
                        }
                    }
                }
            }
        }
        if (composeFonts.isEmpty()) return null
        val family = FontFamily(composeFonts)
        synchronized(fontCacheLock) {
            cachedFontFamilies[meta.id] = family
        }
        return family
    }

    private fun getOrBuildTypefaceSet(
        context: Context,
        meta: DownloadedFontMetadata,
    ): TypefaceSet? {
        synchronized(fontCacheLock) {
            cachedTypefaceSets[meta.id]?.let { return it }
        }
        val dir = fontDirectory(context, meta.id)
        fun pickTypeface(targetWeight: Int, style: String, fallbackWeightStyle: Int): Typeface? {
            val matchingStyle = meta.variants.filter { it.style.equals(style, ignoreCase = true) }
                .ifEmpty { meta.variants }
            val chosen = matchingStyle.minByOrNull { kotlin.math.abs(it.weight - targetWeight) }
                ?: return null
            val file = File(dir, chosen.fileName)
            if (!file.exists()) return null
            val loaded = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
            return if (chosen.weight != targetWeight && fallbackWeightStyle != Typeface.NORMAL) {
                Typeface.create(loaded, fallbackWeightStyle)
            } else {
                loaded
            }
        }

        val regular = pickTypeface(400, "normal", Typeface.NORMAL) ?: return null
        val medium = pickTypeface(500, "normal", Typeface.NORMAL) ?: regular
        val bold = pickTypeface(700, "normal", Typeface.BOLD) ?: Typeface.create(regular, Typeface.BOLD)
        val italic = pickTypeface(400, "italic", Typeface.ITALIC) ?: Typeface.create(regular, Typeface.ITALIC)

        val set = TypefaceSet(regular = regular, medium = medium, bold = bold, italic = italic)
        synchronized(fontCacheLock) {
            cachedTypefaceSets[meta.id] = set
        }
        return set
    }

    fun resolveExporterTypeface(weight: Int = 400, italic: Boolean = false): Typeface {
        val role = _resolvedFontsFlow.value.exporter
        return when {
            italic -> role.italicTypeface
            weight >= 700 -> role.boldTypeface
            weight >= 500 -> role.mediumTypeface
            else -> role.regularTypeface
        }
    }

    fun resolveLyricsTypeface(weight: Int = 700): Typeface {
        val role = _resolvedFontsFlow.value.lyrics
        return when {
            weight >= 700 -> role.boldTypeface
            weight >= 500 -> role.mediumTypeface
            else -> role.regularTypeface
        }
    }

    suspend fun applyFontToRole(
        context: Context,
        role: FontRole,
        fontId: String,
    ) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            when (role) {
                FontRole.APP_UI -> {
                    prefs[UiFontIdKey] = fontId
                    prefs[SelectedFontKey] = if (BuiltInFontOption.isBuiltIn(fontId)) fontId else "CUSTOM"
                }
                FontRole.DISPLAY -> {
                    prefs[DisplayFontIdKey] = fontId
                }
                FontRole.LYRICS -> {
                    prefs[LyricsFontIdKey] = fontId
                    prefs[LyricsFontKey] = when (BuiltInFontOption.fromPrefValue(fontId)) {
                        BuiltInFontOption.OUTFIT -> LyricsFont.OUTFIT.name
                        BuiltInFontOption.MANROPE -> LyricsFont.MANROPE.name
                        BuiltInFontOption.SPACE_GROTESK -> LyricsFont.SPACE_GROTESK.name
                        else -> LyricsFont.SYSTEM_DEFAULT.name
                    }
                }
                FontRole.EXPORTER -> {
                    prefs[ExporterFontIdKey] = fontId
                }
            }
        }
    }

    suspend fun applyFontToAllRoles(context: Context, fontId: String) = withContext(Dispatchers.IO) {
        val lyricsPref = when (BuiltInFontOption.fromPrefValue(fontId)) {
            BuiltInFontOption.OUTFIT -> LyricsFont.OUTFIT.name
            BuiltInFontOption.MANROPE -> LyricsFont.MANROPE.name
            BuiltInFontOption.SPACE_GROTESK -> LyricsFont.SPACE_GROTESK.name
            else -> LyricsFont.SYSTEM_DEFAULT.name
        }
        val selectedFontValue = if (BuiltInFontOption.isBuiltIn(fontId)) fontId else "CUSTOM"
        context.dataStore.edit { prefs ->
            prefs[UiFontIdKey] = fontId
            prefs[SelectedFontKey] = selectedFontValue
            prefs[DisplayFontIdKey] = fontId
            prefs[LyricsFontIdKey] = fontId
            prefs[LyricsFontKey] = lyricsPref
            prefs[ExporterFontIdKey] = fontId
        }
    }

    fun enqueueDownload(
        context: Context,
        detail: FontsourceDetailResponse,
        variants: List<SelectedTtfVariant>,
    ) {
        if (variants.isEmpty()) return
        val appContext = context.applicationContext
        val safeId = FontsourceParser.sanitizeFontId(detail.id)
        lastDownloadRequest = LastFontDownloadRequest(
            fontId = safeId,
            family = detail.family,
            category = detail.category.ifBlank { "sans-serif" },
            license = detail.license,
            sourceUrl = detail.source,
            author = detail.resolvedAuthorText(),
            isVariable = detail.variable,
            variants = variants,
        )

        val specs = variants.map {
            DownloadVariantSpec(
                weight = it.weight,
                style = it.style,
                subset = it.subset,
                ttfUrl = it.ttfUrl,
                targetFileName = it.targetFileName,
                isArchive = it.isArchive,
                archiveReferer = it.archiveReferer,
            )
        }
        val input = Data.Builder()
            .putString(FontDownloadWorker.KEY_FONT_ID, safeId)
            .putString(FontDownloadWorker.KEY_FAMILY, detail.family)
            .putString(FontDownloadWorker.KEY_CATEGORY, detail.category.ifBlank { "sans-serif" })
            .putString(FontDownloadWorker.KEY_LICENSE, detail.license)
            .putString(FontDownloadWorker.KEY_SOURCE_URL, detail.source.orEmpty())
            .putString(FontDownloadWorker.KEY_AUTHOR, detail.resolvedAuthorText().orEmpty())
            .putBoolean(FontDownloadWorker.KEY_IS_VARIABLE, detail.variable)
            .putString(FontDownloadWorker.KEY_VARIANTS_JSON, FontsourceParser.json.encodeToString(specs))
            .build()

        val request = OneTimeWorkRequestBuilder<FontDownloadWorker>()
            .setInputData(input)
            .addTag(FontDownloadWorker.UNIQUE_WORK_NAME)
            .build()

        val workManager = WorkManager.getInstance(appContext)
        workManager.enqueueUniqueWork(
            FontDownloadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
        observeWorkRequest(appContext, request.id, safeId, detail.family)
    }

    fun retryLastDownload(context: Context) {
        val last = lastDownloadRequest ?: return
        val dummyDetail = FontsourceDetailResponse(
            id = last.fontId,
            family = last.family,
            category = last.category,
            license = last.license,
            source = last.sourceUrl,
            author = last.author,
            variable = last.isVariable,
        )
        enqueueDownload(context, dummyDetail, last.variants)
    }

    fun cancelActiveDownload(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(FontDownloadWorker.UNIQUE_WORK_NAME)
        _downloadStateFlow.value = FontDownloadState.Idle
    }

    fun clearDownloadStatus() {
        _downloadStateFlow.value = FontDownloadState.Idle
    }

    private fun observeWorkRequest(
        context: Context,
        workId: UUID,
        fontId: String,
        family: String,
    ) {
        workerObserverJob?.cancel()
        workerObserverJob = scope.launch {
            val wm = WorkManager.getInstance(context)
            wm.getWorkInfoByIdFlow(workId).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                        val p = info.progress
                        _downloadStateFlow.value = FontDownloadState.Running(
                            fontId = fontId,
                            family = family,
                            progress = p.getFloat(FontDownloadWorker.KEY_PROGRESS, 0f),
                            downloadedFiles = p.getInt(FontDownloadWorker.KEY_DOWNLOADED_FILES, 0),
                            totalFiles = p.getInt(FontDownloadWorker.KEY_TOTAL_FILES, 1),
                            downloadedBytes = p.getLong(FontDownloadWorker.KEY_DOWNLOADED_BYTES, 0L),
                            totalBytes = p.getLong(FontDownloadWorker.KEY_TOTAL_BYTES, 0L),
                        )
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        reloadInstalledFonts(context)
                        _downloadStateFlow.value = FontDownloadState.Succeeded(fontId = fontId, family = family)
                    }
                    WorkInfo.State.FAILED -> {
                        val kindName = info.outputData.getString(FontDownloadWorker.KEY_ERROR_KIND)
                        val kind = runCatching {
                            FontDownloadErrorKind.valueOf(kindName.orEmpty())
                        }.getOrDefault(FontDownloadErrorKind.IO_ERROR)
                        val msg = info.outputData.getString(FontDownloadWorker.KEY_ERROR_MESSAGE)
                            ?: AppLocaleManager.localized("Download failed.", "Unduhan gagal.")
                        _downloadStateFlow.value = FontDownloadState.Failed(
                            fontId = fontId,
                            family = family,
                            kind = kind,
                            message = msg,
                        )
                    }
                    WorkInfo.State.CANCELLED -> {
                        _downloadStateFlow.value = FontDownloadState.Idle
                    }
                }
            }
        }
    }

    suspend fun deleteDownloadedFont(context: Context, fontId: String) = withContext(Dispatchers.IO) {
        val safeId = FontsourceParser.sanitizeFontId(fontId)
        val dir = fontDirectory(context, safeId)
        runCatching { dir.deleteRecursively() }

        context.dataStore.edit { prefs ->
            if (prefs[UiFontIdKey].equals(safeId, ignoreCase = true)) {
                prefs[UiFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                prefs[SelectedFontKey] = BuiltInFontOption.DEFAULT.prefValue
            }
            if (prefs[DisplayFontIdKey].equals(safeId, ignoreCase = true)) {
                prefs[DisplayFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
            }
            if (prefs[LyricsFontIdKey].equals(safeId, ignoreCase = true)) {
                prefs[LyricsFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                prefs[LyricsFontKey] = LyricsFont.SYSTEM_DEFAULT.name
            }
            if (prefs[ExporterFontIdKey].equals(safeId, ignoreCase = true)) {
                prefs[ExporterFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
            }
        }
        reloadInstalledFonts(context)
    }

    suspend fun deleteAllDownloadedFonts(context: Context) = withContext(Dispatchers.IO) {
        val root = fontsRootDir(context)
        root.listFiles()?.forEach { runCatching { it.deleteRecursively() } }

        context.dataStore.edit { prefs ->
            if (!BuiltInFontOption.isBuiltIn(prefs[UiFontIdKey])) {
                prefs[UiFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                prefs[SelectedFontKey] = BuiltInFontOption.DEFAULT.prefValue
            }
            if (!BuiltInFontOption.isBuiltIn(prefs[DisplayFontIdKey])) {
                prefs[DisplayFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
            }
            if (!BuiltInFontOption.isBuiltIn(prefs[LyricsFontIdKey])) {
                prefs[LyricsFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
                prefs[LyricsFontKey] = LyricsFont.SYSTEM_DEFAULT.name
            }
            if (!BuiltInFontOption.isBuiltIn(prefs[ExporterFontIdKey])) {
                prefs[ExporterFontIdKey] = BuiltInFontOption.DEFAULT.prefValue
            }
        }
        reloadInstalledFonts(context)
    }

    suspend fun importLocalFont(
        context: Context,
        uri: Uri,
    ): ImportFontResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var originalName = "custom_font.ttf"
        var reportedSize = -1L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) cursor.getString(nameIdx)?.let { originalName = it }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                    }
                }
        }

        if (reportedSize > FontFileValidator.MAX_FONT_SIZE_BYTES) {
            return@withContext ImportFontResult.Error(
                AppLocaleManager.localized(
                    "Font file is larger than the 20 MB limit.",
                    "Ukuran file font melebihi batas maksimal 20 MB.",
                )
            )
        }

        val ext = originalName.substringAfterLast('.', "ttf").lowercase(Locale.US)
        if (ext !in setOf("ttf", "otf", "ttc")) {
            return@withContext ImportFontResult.Error(
                AppLocaleManager.localized(
                    "Unsupported file type. Select a .ttf, .otf, or .ttc font file.",
                    "Format file tidak didukung. Pilih file font .ttf, .otf, atau .ttc.",
                )
            )
        }

        val tempFile = File(context.cacheDir, "import_font_${System.nanoTime()}.$ext")
        try {
            resolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        copied += read
                        if (copied > FontFileValidator.MAX_FONT_SIZE_BYTES) {
                            return@withContext ImportFontResult.Error(
                                AppLocaleManager.localized(
                                    "Font file exceeds 20 MB limit.",
                                    "Ukuran file font melebihi batas 20 MB.",
                                )
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@withContext ImportFontResult.Error(
                AppLocaleManager.localized(
                    "Could not open the selected file.",
                    "Tidak dapat membuka file yang dipilih.",
                )
            )

            if (!FontFileValidator.verifyFontFile(tempFile)) {
                return@withContext ImportFontResult.Error(
                    AppLocaleManager.localized(
                        "The file is corrupted or not a valid TTF/OTF font.",
                        "File rusak atau bukan font TTF/OTF yang valid.",
                    )
                )
            }

            val rawNameFromTable = FontNameTableParser.extractFamilyName(tempFile)
            val fallbackName = originalName.substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Custom Font" }
            val familyName = rawNameFromTable?.takeIf { it.isNotBlank() } ?: fallbackName
            val shortHash = (System.currentTimeMillis() and 0xFFFFF).toString(16)
            val importedId = FontsourceParser.sanitizeFontId("imported-$familyName-$shortHash")

            val targetDir = fontDirectory(context, importedId).apply { mkdirs() }
            val fileName = FontsourceParser.buildVariantFileName("latin", 400, "normal", ext)
            val destFile = File(targetDir, fileName)
            tempFile.copyTo(destFile, overwrite = true)

            val metadata = DownloadedFontMetadata(
                id = importedId,
                family = familyName,
                category = "imported",
                license = AppLocaleManager.localized(
                    "User-imported font (user holds license responsibility)",
                    "Impor lokal pengguna (tanggung jawab lisensi di pengguna)",
                ),
                sourceUrl = null,
                author = originalName,
                subsets = listOf("latin"),
                weights = listOf(400),
                styles = listOf("normal"),
                isVariable = false,
                isImported = true,
                installedAtMs = System.currentTimeMillis(),
                totalSizeBytes = destFile.length(),
                variants = listOf(
                    DownloadedFontVariantRecord(
                        weight = 400,
                        style = "normal",
                        subset = "latin",
                        fileName = fileName,
                        sizeBytes = destFile.length(),
                        isVariable = false,
                    )
                ),
            )
            File(targetDir, METADATA_FILENAME).writeText(
                FontsourceParser.json.encodeToString(metadata),
                Charsets.UTF_8,
            )

            reloadInstalledFonts(context)
            ImportFontResult.Success(metadata)
        } catch (t: Throwable) {
            Timber.tag(TAG).e(t, "Failed importing custom font")
            ImportFontResult.Error(
                AppLocaleManager.localized(
                    "Failed to import font: ${t.localizedMessage ?: "unknown"}",
                    "Gagal mengimpor font: ${t.localizedMessage ?: "error"}",
                )
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun exportBackupPayload(context: Context): FontBackupPayload = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val uiId = prefs[UiFontIdKey]?.takeIf { it.isNotBlank() }
            ?: prefs[SelectedFontKey]?.takeIf { it.isNotBlank() }
            ?: BuiltInFontOption.DEFAULT.prefValue
        val displayId = prefs[DisplayFontIdKey]?.takeIf { it.isNotBlank() } ?: uiId
        val lyricsId = prefs[LyricsFontIdKey]?.takeIf { it.isNotBlank() }
            ?: when (prefs[LyricsFontKey]) {
                LyricsFont.OUTFIT.name -> BuiltInFontOption.OUTFIT.prefValue
                LyricsFont.MANROPE.name -> BuiltInFontOption.MANROPE.prefValue
                LyricsFont.SPACE_GROTESK.name -> BuiltInFontOption.SPACE_GROTESK.prefValue
                else -> BuiltInFontOption.DEFAULT.prefValue
            }
        val exporterId = prefs[ExporterFontIdKey]?.takeIf { it.isNotBlank() }
            ?: BuiltInFontOption.DEFAULT.prefValue

        val installed = _downloadedFontsFlow.value.ifEmpty { reloadInstalledFonts(context) }
        val activeCustomIds = setOf(uiId, displayId, lyricsId, exporterId)
            .filter { !BuiltInFontOption.isBuiltIn(it) }
            .toSet()

        val refs = installed
            .filter { it.id in activeCustomIds }
            .map { meta ->
                FontBackupReference(
                    id = meta.id,
                    family = meta.family,
                    weights = meta.weights.ifEmpty { listOf(400) },
                    includeItalic = meta.styles.any { it.equals("italic", ignoreCase = true) },
                    subsets = meta.subsets.ifEmpty { listOf("latin") },
                    isImported = meta.isImported,
                    totalSizeBytes = meta.totalSizeBytes,
                )
            }

        FontBackupPayload(
            uiFontId = uiId,
            displayFontId = displayId,
            lyricsFontId = lyricsId,
            exporterFontId = exporterId,
            fontScale = prefs[com.antidop.music.constants.FontScaleKey] ?: 1f,
            fontBoldness = prefs[com.antidop.music.constants.FontBoldnessKey] ?: 0f,
            lyricsLineSpacing = prefs[com.antidop.music.constants.LyricsLineSpacingKey] ?: 1.3f,
            referencedFonts = refs,
        )
    }

    /**
     * Re-downloads fonts referenced in a restored backup automatically when they are not yet installed locally
     * and were sourced from Fontsource (non-imported).
     */
    suspend fun restoreMissingFontsFromRefs(
        context: Context,
        refs: List<FontBackupReference>,
    ): Int = withContext(Dispatchers.IO) {
        val installedIds = reloadInstalledFonts(context).map { it.id }.toSet()
        val missing = refs.filter { !it.isImported && it.id.isNotBlank() && it.id !in installedIds }
        var restoredCount = 0
        for (ref in missing) {
            val detail = FontRepository.getFontDetail(context, ref.id).getOrNull() ?: continue
            val variants = FontsourceParser.selectTtfVariants(
                detail = detail,
                requestedWeights = ref.weights.ifEmpty { listOf(400, 500, 700) },
                includeItalic = ref.includeItalic,
                requestedSubsets = ref.subsets.ifEmpty { listOf("latin") },
            )
            if (variants.isNotEmpty()) {
                enqueueDownload(context, detail, variants)
                restoredCount++
            }
        }
        restoredCount
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
