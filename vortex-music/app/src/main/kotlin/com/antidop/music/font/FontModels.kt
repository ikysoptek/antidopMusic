package com.antidop.music.font

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.net.URLEncoder
import java.util.Locale

enum class FontSourceProvider(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val subtitleId: String,
    val subtitleEn: String,
) {
    GOOGLE_FONTS(
        id = "google",
        labelId = "Google Fonts",
        labelEn = "Google Fonts",
        subtitleId = "1900+ font TTF langsung & resmi dari Google",
        subtitleEn = "1900+ official Google direct TTF fonts",
    ),
    DAFONT(
        id = "dafont",
        labelId = "DaFont",
        labelEn = "DaFont",
        subtitleId = "Font unik, tulisan tangan, retro & display (ZIP -> TTF/OTF)",
        subtitleEn = "Display, handwritten, retro & script fonts (ZIP -> TTF/OTF)",
    ),
    FONTSHARE(
        id = "fontshare",
        labelId = "Fontshare",
        labelEn = "Fontshare",
        subtitleId = "100+ font foundry gratis berkualitas tinggi",
        subtitleEn = "100+ curated free foundry fonts",
    ),
    ;

    companion object {
        fun fromId(id: String?): FontSourceProvider = when (id?.lowercase(Locale.US)) {
            DAFONT.id -> DAFONT
            FONTSHARE.id -> FONTSHARE
            else -> GOOGLE_FONTS
        }
    }
}

enum class DaFontBrowseFeed(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val catCode: String?,
    val mappedCategory: String?,
) {
    TOP("top", "Populer", "Popular", null, null),
    NEW("new", "Terbaru", "Newest", null, null),
    HANDWRITTEN("cat_603", "Tulisan Tangan", "Handwritten", "603", "handwriting"),
    CALLIGRAPHY("cat_601", "Kaligrafi", "Calligraphy", "601", "handwriting"),
    BRUSH("cat_604", "Brush", "Brush", "604", "handwriting"),
    SANS("cat_501", "Sans Serif", "Sans Serif", "501", "sans-serif"),
    SERIF("cat_502", "Serif", "Serif", "502", "serif"),
    MONOSPACE("cat_503", "Monospace", "Monospace", "503", "monospace"),
    RETRO("cat_115", "Retro", "Retro", "115", "display"),
    CARTOON("cat_101", "Kartun", "Cartoon", "101", "display"),
    HORROR("cat_110", "Horor", "Horror", "110", "display"),
    SCIFI("cat_303", "Sci-Fi", "Sci-Fi", "303", "display"),
    GOTHIC("cat_401", "Gothic", "Gothic", "401", "display"),
}

@Serializable
data class FontsourceListItem(
    val id: String = "",
    val family: String = "",
    val subsets: List<String> = emptyList(),
    val weights: List<Int> = emptyList(),
    val styles: List<String> = emptyList(),
    val defSubset: String = "latin",
    val variable: Boolean = false,
    val lastModified: String = "",
    val category: String = "",
    val license: String = "",
    val type: String = "",
    val popularityRank: Int = Int.MAX_VALUE,
    val providerId: String = FontSourceProvider.GOOGLE_FONTS.id,
    val sourcePageUrl: String? = null,
    val downloadArchiveUrl: String? = null,
    val previewImageUrl: String? = null,
    val archiveSizeLabel: String? = null,
    val designers: List<String> = emptyList(),
    val rawVariantKeys: List<String> = emptyList(),
)

@Serializable
data class FontsourceUrlBundle(
    val woff2: String? = null,
    val woff: String? = null,
    val ttf: String? = null,
)

@Serializable
data class FontsourceVariantEntry(
    val url: FontsourceUrlBundle? = null,
)

@Serializable
data class FontsourceDetailResponse(
    val id: String = "",
    val family: String = "",
    val subsets: List<String> = emptyList(),
    val weights: List<Int> = emptyList(),
    val styles: List<String> = emptyList(),
    val defSubset: String = "latin",
    val variable: Boolean = false,
    val lastModified: String = "",
    val category: String = "",
    val license: String = "",
    val type: String = "",
    val version: String? = null,
    val npmVersion: String? = null,
    val source: String? = null,
    val author: String? = null,
    val authors: List<String> = emptyList(),
    val variants: Map<String, Map<String, Map<String, FontsourceVariantEntry>>> = emptyMap(),
    val providerId: String = FontSourceProvider.GOOGLE_FONTS.id,
    val downloadArchiveUrl: String? = null,
    val archiveReferer: String? = null,
    val previewImageUrl: String? = null,
    val archiveSizeLabel: String? = null,
    val archiveSizeBytesHint: Long? = null,
) {
    fun resolvedAuthorText(): String? {
        val cleaned = buildList {
            author?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            authors.map { it.trim() }.filter { it.isNotEmpty() }.forEach(::add)
        }.distinct()
        return if (cleaned.isEmpty()) null else cleaned.joinToString(", ")
    }
}

@Serializable
data class GoogleFontsListResponse(
    val items: List<GoogleFontItem> = emptyList(),
)

@Serializable
data class GoogleFontItem(
    val family: String = "",
    val category: String = "",
    val subsets: List<String> = emptyList(),
    val variants: List<String> = emptyList(),
    val files: Map<String, String> = emptyMap(),
    val lastModified: String = "",
)

data class SelectedTtfVariant(
    val weight: Int,
    val style: String,
    val subset: String,
    val ttfUrl: String,
    val targetFileName: String,
    val isArchive: Boolean = false,
    val archiveReferer: String? = null,
    val estimatedBytes: Long? = null,
)

enum class FontRole(
    val labelId: String,
    val labelEn: String,
) {
    APP_UI("Font UI Aplikasi", "App UI Font"),
    DISPLAY("Font Judul / Display", "Display / Heading Font"),
    LYRICS("Font Lirik", "Lyrics Font"),
    EXPORTER("Font Poster & Video Lirik", "Poster & Lyric Video Font"),
}

enum class BuiltInFontOption(
    val prefValue: String,
    val displayNameId: String,
    val displayNameEn: String,
) {
    DEFAULT("DEFAULT", "Outfit (Font Profil, Bawaan)", "Outfit (Profile Font, Default)"),
    OUTFIT("OUTFIT", "Outfit (Bawaan)", "Outfit (Built-in)"),
    MANROPE("MANROPE", "Manrope (Bawaan)", "Manrope (Built-in)"),
    SPACE_GROTESK("SPACE_GROTESK", "Space Grotesk (Bawaan)", "Space Grotesk (Built-in)"),
    ;

    companion object {
        fun fromPrefValue(value: String?): BuiltInFontOption? = when (value?.uppercase(Locale.US)) {
            null, "", "DEFAULT", "SYSTEM_DEFAULT" -> DEFAULT
            "OUTFIT", "POPPINS", "ROBOTO", "INTER" -> OUTFIT
            "MANROPE" -> MANROPE
            "SPACE_GROTESK" -> SPACE_GROTESK
            else -> null
        }

        fun isBuiltIn(value: String?): Boolean = fromPrefValue(value) != null
    }
}

@Serializable
data class DownloadedFontVariantRecord(
    val weight: Int = 400,
    val style: String = "normal",
    val subset: String = "latin",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val isVariable: Boolean = false,
)

@Serializable
data class DownloadedFontMetadata(
    val id: String = "",
    val family: String = "",
    val category: String = "sans-serif",
    val license: String = "",
    val sourceUrl: String? = null,
    val author: String? = null,
    val subsets: List<String> = listOf("latin"),
    val weights: List<Int> = listOf(400),
    val styles: List<String> = listOf("normal"),
    val isVariable: Boolean = false,
    val isImported: Boolean = false,
    val installedAtMs: Long = 0L,
    val totalSizeBytes: Long = 0L,
    val variants: List<DownloadedFontVariantRecord> = emptyList(),
)

@Serializable
data class FontBackupReference(
    val id: String = "",
    val family: String = "",
    val weights: List<Int> = listOf(400, 500, 700),
    val includeItalic: Boolean = false,
    val subsets: List<String> = listOf("latin"),
    val isImported: Boolean = false,
    val totalSizeBytes: Long = 0L,
)

@Serializable
data class FontBackupPayload(
    val uiFontId: String = BuiltInFontOption.DEFAULT.prefValue,
    val displayFontId: String = BuiltInFontOption.DEFAULT.prefValue,
    val lyricsFontId: String = BuiltInFontOption.DEFAULT.prefValue,
    val exporterFontId: String = BuiltInFontOption.DEFAULT.prefValue,
    val fontScale: Float = 1f,
    val fontBoldness: Float = 0f,
    val lyricsLineSpacing: Float = 1.3f,
    val referencedFonts: List<FontBackupReference> = emptyList(),
)

enum class FontSortOrder(
    val labelId: String,
    val labelEn: String,
) {
    ALPHABETICAL("A - Z", "A - Z"),
    NEWEST("Terbaru", "Newest"),
    POPULAR("Populer", "Popular"),
}

enum class FontDownloadErrorKind {
    OFFLINE,
    TIMEOUT,
    RATE_LIMITED,
    CLIENT_ERROR,
    SERVER_ERROR,
    CORRUPT_FILE,
    IO_ERROR,
    CANCELLED,
}

sealed interface FontDownloadState {
    data object Idle : FontDownloadState
    data class Running(
        val fontId: String,
        val family: String,
        val progress: Float,
        val downloadedFiles: Int,
        val totalFiles: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : FontDownloadState

    data class Succeeded(
        val fontId: String,
        val family: String,
    ) : FontDownloadState

    data class Failed(
        val fontId: String,
        val family: String,
        val kind: FontDownloadErrorKind,
        val message: String,
    ) : FontDownloadState
}

object FontsourceParser {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    fun parseList(rawJson: String): List<FontsourceListItem> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<FontsourceListItem>>(rawJson)
                .filter { it.id.isNotBlank() && it.family.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun parseDetail(rawJson: String): FontsourceDetailResponse? {
        if (rawJson.isBlank()) return null
        return runCatching {
            json.decodeFromString<FontsourceDetailResponse>(rawJson)
                .takeIf { it.id.isNotBlank() && it.family.isNotBlank() }
        }.getOrNull()
    }

    fun parseGoogleFontsList(rawJson: String): List<GoogleFontItem> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<GoogleFontsListResponse>(rawJson)
                .items
                .filter { it.family.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun sanitizeFontId(rawId: String): String {
        val cleaned = rawId.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._-]"), "-")
            .trim('-', '.')
        return cleaned.ifEmpty { "custom-font" }
    }

    fun buildVariantFileName(
        subset: String,
        weight: Int,
        style: String,
        extension: String = "ttf",
    ): String {
        val safeSubset = subset.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "-")
            .ifEmpty { "latin" }
        val safeStyle = style.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]"), "")
            .ifEmpty { "normal" }
        val safeExt = extension.trim().lowercase(Locale.US)
            .removePrefix(".")
            .takeIf { it in setOf("ttf", "otf", "ttc") }
            ?: "ttf"
        return "$safeSubset-${weight.coerceIn(100, 1000)}-$safeStyle.$safeExt"
    }

    fun selectTtfVariants(
        detail: FontsourceDetailResponse,
        requestedWeights: List<Int> = listOf(400, 500, 700),
        includeItalic: Boolean = false,
        requestedSubsets: List<String> = listOf("latin"),
    ): List<SelectedTtfVariant> {
        val archiveUrl = detail.downloadArchiveUrl
        if (!archiveUrl.isNullOrBlank()) {
            return listOf(
                SelectedTtfVariant(
                    weight = 400,
                    style = "normal",
                    subset = "latin",
                    ttfUrl = archiveUrl,
                    targetFileName = "archive.zip",
                    isArchive = true,
                    archiveReferer = detail.archiveReferer,
                    estimatedBytes = detail.archiveSizeBytesHint,
                )
            )
        }
        if (detail.variants.isEmpty()) return emptyList()

        val availableWeights = detail.variants.keys.mapNotNull { it.toIntOrNull() }.sorted()
        val targetWeights = requestedWeights
            .ifEmpty { listOf(400) }
            .mapNotNull { req ->
                if (detail.variants.containsKey(req.toString())) {
                    req
                } else {
                    // Closest available weight if exact requested weight isn't present
                    availableWeights.minByOrNull { kotlin.math.abs(it - req) }
                }
            }
            .distinct()
            .ifEmpty { availableWeights.take(1) }

        val targetStyles = buildList {
            add("normal")
            if (includeItalic && detail.styles.any { it.equals("italic", ignoreCase = true) }) {
                add("italic")
            }
        }

        val targetSubsets = requestedSubsets
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(detail.defSubset.ifBlank { "latin" }) }

        val selected = LinkedHashMap<String, SelectedTtfVariant>()
        val seenUrls = HashSet<String>()

        for (weight in targetWeights) {
            val styleMap = detail.variants[weight.toString()] ?: continue
            for (style in targetStyles) {
                val subsetMap = styleMap[style]
                    ?: if (style == "normal") styleMap.values.firstOrNull() else null
                if (subsetMap == null) continue

                for (subset in targetSubsets) {
                    val directEntry = subsetMap[subset]
                    val chosenSubset: String
                    val chosenUrl: String?
                    if (isUsableTtfUrl(directEntry?.url?.ttf)) {
                        chosenSubset = subset
                        chosenUrl = directEntry?.url?.ttf
                    } else {
                        val fallbackSubset = detail.defSubset.takeIf { isUsableTtfUrl(subsetMap[it]?.url?.ttf) }
                            ?: "latin".takeIf { isUsableTtfUrl(subsetMap[it]?.url?.ttf) }
                            ?: subsetMap.entries.firstOrNull { isUsableTtfUrl(it.value.url?.ttf) }?.key
                        if (fallbackSubset == null) continue
                        chosenSubset = fallbackSubset
                        chosenUrl = subsetMap[fallbackSubset]?.url?.ttf
                    }
                    if (!chosenUrl.isNullOrBlank()) {
                        if (detail.providerId == FontSourceProvider.GOOGLE_FONTS.id && !seenUrls.add(chosenUrl)) {
                            continue
                        }
                        val ext = if (chosenUrl.substringBefore('?').lowercase(Locale.US).endsWith(".otf")) "otf" else "ttf"
                        val fileName = buildVariantFileName(chosenSubset, weight, style, ext)
                        selected.putIfAbsent(
                            fileName,
                            SelectedTtfVariant(
                                weight = weight,
                                style = style,
                                subset = chosenSubset,
                                ttfUrl = chosenUrl,
                                targetFileName = fileName,
                            ),
                        )
                    }
                }
            }
        }

        // Last resort fallback: if requested weights/subsets matched nothing, take first valid TTF variant
        if (selected.isEmpty()) {
            val fallbackWeight = detail.variants.keys.mapNotNull { it.toIntOrNull() }
                .minByOrNull { kotlin.math.abs(it - 400) }
                ?: return emptyList()
            val styleMap = detail.variants[fallbackWeight.toString()] ?: return emptyList()
            val (styleKey, subsetMap) = styleMap.entries.firstOrNull { it.key == "normal" }
                ?: styleMap.entries.firstOrNull()
                ?: return emptyList()
            val fallbackSub = detail.defSubset.takeIf { isUsableTtfUrl(subsetMap[it]?.url?.ttf) }
                ?: subsetMap.entries.firstOrNull { isUsableTtfUrl(it.value.url?.ttf) }?.key
                ?: return emptyList()
            val ttfUrl = subsetMap[fallbackSub]?.url?.ttf ?: return emptyList()
            val ext = if (ttfUrl.substringBefore('?').lowercase(Locale.US).endsWith(".otf")) "otf" else "ttf"
            val fileName = buildVariantFileName(fallbackSub, fallbackWeight, styleKey, ext)
            selected[fileName] = SelectedTtfVariant(
                weight = fallbackWeight,
                style = styleKey,
                subset = fallbackSub,
                ttfUrl = ttfUrl,
                targetFileName = fileName,
            )
        }

        return selected.values.toList()
    }

    fun selectPreviewTtfVariant(detail: FontsourceDetailResponse): SelectedTtfVariant? {
        if (!detail.downloadArchiveUrl.isNullOrBlank()) {
            return SelectedTtfVariant(
                weight = 400,
                style = "normal",
                subset = "latin",
                ttfUrl = detail.downloadArchiveUrl,
                targetFileName = "archive-preview.zip",
                isArchive = true,
                archiveReferer = detail.archiveReferer,
                estimatedBytes = detail.archiveSizeBytesHint,
            )
        }
        val preferredSubsets = listOfNotNull(
            "latin",
            detail.defSubset.takeIf { it.isNotBlank() && it != "latin" },
        )
        val picked = selectTtfVariants(
            detail = detail,
            requestedWeights = listOf(400),
            includeItalic = false,
            requestedSubsets = preferredSubsets.take(1),
        )
        return picked.firstOrNull()
    }

    fun filterAndSortCatalog(
        items: List<FontsourceListItem>,
        query: String,
        category: String?,
        subset: String?,
        variableOnly: Boolean,
        downloadedOnly: Boolean,
        downloadedIds: Set<String>,
        sortOrder: FontSortOrder,
    ): List<FontsourceListItem> {
        val normalizedQuery = query.trim().lowercase(Locale.US)
        val filtered = items.asSequence()
            .filter { item ->
                if (category != null && !item.category.equals(category, ignoreCase = true)) {
                    return@filter false
                }
                if (subset != null && item.subsets.none { it.equals(subset, ignoreCase = true) }) {
                    return@filter false
                }
                if (variableOnly && !item.variable) {
                    return@filter false
                }
                if (downloadedOnly && item.id !in downloadedIds) {
                    return@filter false
                }
                if (normalizedQuery.isNotEmpty()) {
                    fuzzyMatches(item.family, item.id, normalizedQuery)
                } else {
                    true
                }
            }
            .toList()

        return when (sortOrder) {
            FontSortOrder.ALPHABETICAL -> filtered.sortedBy { it.family.lowercase(Locale.US) }
            FontSortOrder.NEWEST -> filtered.sortedWith(
                compareByDescending<FontsourceListItem> { it.lastModified }
                    .thenBy { it.family.lowercase(Locale.US) },
            )
            FontSortOrder.POPULAR -> filtered.sortedWith(
                compareBy<FontsourceListItem> { it.popularityRank }
                    .thenBy { it.family.lowercase(Locale.US) },
            )
        }
    }

    internal fun fuzzyMatches(family: String, id: String, query: String): Boolean {
        val famLower = family.lowercase(Locale.US)
        val idLower = id.lowercase(Locale.US)
        if (famLower.contains(query) || idLower.contains(query)) return true

        val tokens = query.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size > 1 && tokens.all { famLower.contains(it) || idLower.contains(it) }) {
            return true
        }

        if (query.length in 3..12 && !query.contains(' ')) {
            var qIdx = 0
            for (ch in famLower) {
                if (ch == query[qIdx]) {
                    qIdx++
                    if (qIdx == query.length) return true
                }
            }
        }
        return false
    }

    private fun isUsableTtfUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val normalized = url.substringBefore('?').lowercase(Locale.US)
        return normalized.endsWith(".ttf") || normalized.endsWith(".otf")
    }
}

@Serializable
private data class GoogleMetadataAxis(val tag: String = "")

@Serializable
private data class GoogleMetadataFamily(
    val family: String = "",
    val category: String = "",
    val subsets: List<String> = emptyList(),
    val fonts: Map<String, JsonElement> = emptyMap(),
    val axes: List<GoogleMetadataAxis> = emptyList(),
    val designers: List<String> = emptyList(),
    val lastModified: String = "",
    val popularity: Int = Int.MAX_VALUE,
)

@Serializable
private data class GoogleMetadataResponse(
    val familyMetadataList: List<GoogleMetadataFamily> = emptyList(),
)

@Serializable
private data class FontshareDesigner(val name: String = "")

@Serializable
private data class FontshareWeightInfo(val number: Int = 400)

@Serializable
private data class FontshareStyleItem(
    val weight: FontshareWeightInfo? = null,
    val is_italic: Boolean = false,
)

@Serializable
private data class FontshareFontItem(
    val slug: String = "",
    val name: String = "",
    val category: String = "",
    val designers: List<FontshareDesigner> = emptyList(),
    val styles: List<FontshareStyleItem> = emptyList(),
    val is_top: Boolean = false,
    val is_hot: Boolean = false,
    val is_new: Boolean = false,
    val inserted_at: String = "",
    val license_type: String? = null,
)

@Serializable
private data class FontshareCatalogResponse(
    val fonts: List<FontshareFontItem> = emptyList(),
)

object MultiSourceFontParsers {
    private val json: Json = FontsourceParser.json

    private val cssFaceRegex = Regex("@font-face\\s*\\{([^}]*)\\}", RegexOption.DOT_MATCHES_ALL)
    private val cssStyleRegex = Regex("font-style\\s*:\\s*(normal|italic)", RegexOption.IGNORE_CASE)
    private val cssWeightRegex = Regex("font-weight\\s*:\\s*(\\d+)")
    private val cssUrlRegex = Regex("url\\((https?://[^)\\s\"']+\\.(?:ttf|otf)(?:\\?[^)\\s\"']*)?)\\)", RegexOption.IGNORE_CASE)

    private val daFontDlSlugRegex = Regex("href=\"(?:https?:)?//dl\\.dafont\\.com/dl/\\?f=([a-zA-Z0-9_]+)\"")
    private val daFontLinkTitleRegex = Regex("""<a\s+href="([^"]+\.font[^"]*)"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val daFontAnyPageLinkRegex = Regex("href=\"([^\"]+\\.font[^\"]*)\"", RegexOption.IGNORE_CASE)
    private val daFontAuthorRegex = Regex("""\bby\s+<a [^>]+>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val daFontRightCatRegex = Regex("""<div class="lv1right dfbg">(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val daFontSizeRegex = Regex("class=\"dl\"[^>]*title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val daFontLicenseRegex = Regex("""href="[^"]*faq\.php#copyright"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val daFontPreviewImgRegex = Regex("""url\((/img/preview/[^)]+)\)""", RegexOption.IGNORE_CASE)
    private val htmlTagRegex = Regex("<[^>]+>")
    private val leadingRankRegex = Regex("^\\d+\\.\\s*")

    fun parseGoogleMetadataCatalog(rawText: String): List<FontsourceListItem> {
        if (rawText.isBlank()) return emptyList()
        val cleaned = rawText.trimStart().let { text ->
            if (text.startsWith(")]}'")) text.substringAfter('\n', "").trimStart() else text
        }
        val response = runCatching {
            json.decodeFromString<GoogleMetadataResponse>(cleaned)
        }.getOrNull() ?: return emptyList()

        return response.familyMetadataList.mapIndexedNotNull { index, item ->
            val family = item.family.trim()
            if (family.isEmpty()) return@mapIndexedNotNull null
            if (item.category.equals("Icons", ignoreCase = true)) return@mapIndexedNotNull null

            val keys = item.fonts.keys.toList()
            val weights = keys.mapNotNull { it.removeSuffix("i").toIntOrNull() }
                .distinct()
                .sorted()
                .ifEmpty { listOf(400) }
            val styles = buildList {
                if (keys.any { !it.endsWith("i") } || keys.isEmpty()) add("normal")
                if (keys.any { it.endsWith("i") }) add("italic")
            }.distinct()
            val slug = family.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "google-font-$index" }
            val normCategory = normalizeCategory(item.category)
            val normSubsets = item.subsets
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() && !it.startsWith("menu") }
                .ifEmpty { listOf("latin") }
            val encodedFamily = URLEncoder.encode(family, "UTF-8")

            FontsourceListItem(
                id = "gf-$slug",
                family = family,
                subsets = normSubsets,
                weights = weights,
                styles = styles,
                defSubset = if ("latin" in normSubsets) "latin" else normSubsets.first(),
                variable = item.axes.any { it.tag.equals("wght", ignoreCase = true) },
                lastModified = item.lastModified,
                category = normCategory,
                license = "Open Source (Google Fonts)",
                type = "google",
                popularityRank = if (item.popularity in 1 until Int.MAX_VALUE) item.popularity else index + 1,
                providerId = FontSourceProvider.GOOGLE_FONTS.id,
                sourcePageUrl = "https://fonts.google.com/specimen/$encodedFamily",
                designers = item.designers.map { it.trim() }.filter { it.isNotEmpty() },
                rawVariantKeys = keys.sorted(),
            )
        }
    }

    fun buildGoogleCss2Url(family: String, rawVariantKeys: List<String> = emptyList()): String {
        val encodedFamily = URLEncoder.encode(family.trim(), "UTF-8")
        if (rawVariantKeys.isEmpty()) {
            return "https://fonts.googleapis.com/css2?family=$encodedFamily"
        }
        val hasItalic = rawVariantKeys.any { it.endsWith("i") }
        val normalWeights = rawVariantKeys
            .filter { !it.endsWith("i") }
            .mapNotNull { it.toIntOrNull() }
            .distinct()
            .sorted()
        val italicWeights = rawVariantKeys
            .filter { it.endsWith("i") }
            .mapNotNull { it.removeSuffix("i").toIntOrNull() }
            .distinct()
            .sorted()

        return if (!hasItalic) {
            if (normalWeights.isEmpty()) {
                "https://fonts.googleapis.com/css2?family=$encodedFamily"
            } else {
                "https://fonts.googleapis.com/css2?family=$encodedFamily:wght@${normalWeights.joinToString(";")}"
            }
        } else {
            val tuples = buildList {
                normalWeights.forEach { add("0,$it") }
                italicWeights.forEach { add("1,$it") }
            }
            if (tuples.isEmpty()) {
                "https://fonts.googleapis.com/css2?family=$encodedFamily"
            } else {
                "https://fonts.googleapis.com/css2?family=$encodedFamily:ital,wght@${tuples.joinToString(";")}"
            }
        }
    }

    fun parseGoogleCss2Variants(
        css: String,
        subsets: List<String> = listOf("latin"),
    ): Map<String, Map<String, Map<String, FontsourceVariantEntry>>> {
        if (css.isBlank()) return emptyMap()
        val targetSubsets = subsets.filter { it.isNotBlank() }.ifEmpty { listOf("latin") }
        val result = LinkedHashMap<String, MutableMap<String, MutableMap<String, FontsourceVariantEntry>>>()

        for (match in cssFaceRegex.findAll(css)) {
            val block = match.groupValues[1]
            val url = cssUrlRegex.find(block)?.groupValues?.get(1)?.trim() ?: continue
            val style = cssStyleRegex.find(block)?.groupValues?.get(1)?.lowercase(Locale.US) ?: "normal"
            val weight = cssWeightRegex.find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 400
            val wKey = weight.toString()

            val styleMap = result.getOrPut(wKey) { LinkedHashMap() }
            val subsetMap = styleMap.getOrPut(style) { LinkedHashMap() }
            val bundle = FontsourceVariantEntry(url = FontsourceUrlBundle(ttf = url))
            subsetMap["latin"] = bundle
            targetSubsets.forEach { sub -> subsetMap.putIfAbsent(sub, bundle) }
        }
        return result
    }

    fun parseFontshareCatalog(rawJson: String): List<FontsourceListItem> {
        if (rawJson.isBlank()) return emptyList()
        val resp = runCatching {
            json.decodeFromString<FontshareCatalogResponse>(rawJson)
        }.getOrNull() ?: return emptyList()

        return resp.fonts.mapIndexedNotNull { index, item ->
            val slug = item.slug.trim()
            val name = item.name.trim()
            if (slug.isEmpty() || name.isEmpty()) return@mapIndexedNotNull null

            val weights = item.styles.mapNotNull { it.weight?.number }
                .distinct()
                .sorted()
                .ifEmpty { listOf(400) }
            val styles = buildList {
                if (item.styles.any { !it.is_italic } || item.styles.isEmpty()) add("normal")
                if (item.styles.any { it.is_italic }) add("italic")
            }.distinct()
            val designers = item.designers.map { it.name.trim() }.filter { it.isNotEmpty() }
            val popBonus = when {
                item.is_top -> 0
                item.is_hot -> 100
                item.is_new -> 200
                else -> 300
            }

            FontsourceListItem(
                id = "fs-${FontsourceParser.sanitizeFontId(slug)}",
                family = name,
                subsets = listOf("latin", "latin-ext"),
                weights = weights,
                styles = styles,
                defSubset = "latin",
                variable = weights.size > 1,
                lastModified = item.inserted_at.take(10),
                category = normalizeCategory(item.category),
                license = item.license_type?.takeIf { it.isNotBlank() } ?: "ITF Free Font License",
                type = "fontshare",
                popularityRank = popBonus + index,
                providerId = FontSourceProvider.FONTSHARE.id,
                sourcePageUrl = "https://www.fontshare.com/fonts/$slug",
                downloadArchiveUrl = "https://api.fontshare.com/v2/fonts/download/$slug",
                designers = designers,
            )
        }
    }

    fun parseDaFontHtml(
        html: String,
        feedCategoryFallback: String? = null,
    ): List<FontsourceListItem> {
        if (html.isBlank()) return emptyList()
        val trimmedSection = html.substringBefore("<div class=\"pageview\"")
        val chunks = trimmedSection.split("<div class=\"lv1left dfbg\">")
        if (chunks.size <= 1) return emptyList()

        val items = ArrayList<FontsourceListItem>(chunks.size)
        val seenIds = HashSet<String>()

        for (i in 1 until chunks.size) {
            val card = chunks[i]
            val dlSlug = daFontDlSlugRegex.find(card)?.groupValues?.get(1)?.trim() ?: continue
            val fontId = "df-${FontsourceParser.sanitizeFontId(dlSlug)}"
            if (!seenIds.add(fontId)) continue

            val lv1LeftPart = card.substringBefore("<div class=\"lv1right")
                .substringBefore("</div>")
            val linkMatch = daFontLinkTitleRegex.find(lv1LeftPart)
            val rawPageHref = linkMatch?.groupValues?.get(1)
                ?: daFontAnyPageLinkRegex.find(card)?.groupValues?.get(1)
            val rawTitle = linkMatch?.groupValues?.get(2)
                ?: lv1LeftPart.substringBefore(" by ").substringBefore("<span")

            val title = cleanHtmlText(rawTitle)
                .replace(leadingRankRegex, "")
                .trim()
            if (title.isEmpty()) continue

            val author = daFontAuthorRegex.find(lv1LeftPart)?.groupValues?.get(1)
                ?.let(::cleanHtmlText)
                ?.takeIf { it.isNotBlank() }

            val rightHtml = daFontRightCatRegex.find(card)?.groupValues?.get(1).orEmpty()
            val rightText = cleanHtmlText(rightHtml)
            val categoryNorm = normalizeDaFontCategory(rightText, feedCategoryFallback)

            val sizeLabel = daFontSizeRegex.find(card)?.groupValues?.get(1)
                ?.let(::cleanHtmlText)
                ?.takeIf { it.isNotBlank() }

            val license = daFontLicenseRegex.find(card)?.groupValues?.get(1)
                ?.let(::cleanHtmlText)
                ?.takeIf { it.isNotBlank() }
                ?: "Check author license (DaFont)"

            val previewPath = daFontPreviewImgRegex.find(card)?.groupValues?.get(1)?.trim()
            val previewUrl = previewPath?.let { "https://www.dafont.com$it" }
            val pageUrl = rawPageHref?.trim()?.let { href ->
                when {
                    href.startsWith("http") -> href
                    href.startsWith("/") -> "https://www.dafont.com$href"
                    else -> "https://www.dafont.com/$href"
                }
            } ?: "https://www.dafont.com/"

            items += FontsourceListItem(
                id = fontId,
                family = title,
                subsets = listOf("latin"),
                weights = listOf(400),
                styles = listOf("normal"),
                defSubset = "latin",
                variable = false,
                lastModified = "",
                category = categoryNorm,
                license = license,
                type = if (rightText.isNotBlank()) rightText else "DaFont",
                popularityRank = items.size + 1,
                providerId = FontSourceProvider.DAFONT.id,
                sourcePageUrl = pageUrl,
                downloadArchiveUrl = "https://dl.dafont.com/dl/?f=$dlSlug",
                previewImageUrl = previewUrl,
                archiveSizeLabel = sizeLabel,
                designers = listOfNotNull(author),
            )
        }
        return items
    }

    fun parseHumanSizeBytes(label: String?): Long? {
        if (label.isNullOrBlank()) return null
        val cleaned = label.trim().uppercase(Locale.US)
        val num = Regex("""([0-9]+(?:[.,][0-9]+)?)""").find(cleaned)?.groupValues?.get(1)
            ?.replace(',', '.')
            ?.toDoubleOrNull()
            ?: return null
        return when {
            cleaned.contains("MB") -> (num * 1024.0 * 1024.0).toLong()
            cleaned.contains("KB") -> (num * 1024.0).toLong()
            cleaned.contains("B") -> num.toLong()
            else -> null
        }
    }

    fun inferWeightAndStyleFromFileName(fileName: String): Pair<Int, String> {
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
            .lowercase(Locale.US)
        val isItalic = base.contains("italic") ||
            base.contains("oblique") ||
            Regex("(?:^|[-_ ])it(?:[-_ 0-9]|$)").containsMatchIn(base) ||
            base.endsWith("ri") ||
            base.endsWith("bi") ||
            base.endsWith("li") ||
            base.endsWith("mi")

        val weight = when {
            base.contains("thin") || base.contains("hairline") || base.contains("-100") -> 100
            base.contains("extralight") || base.contains("extra-light") || base.contains("ultralight") || base.contains("-200") -> 200
            base.contains("light") || base.contains("-300") -> 300
            base.contains("semibold") || base.contains("semi-bold") || base.contains("demibold") || base.contains("-600") -> 600
            base.contains("extrabold") || base.contains("extra-bold") || base.contains("ultrabold") || base.contains("-800") -> 800
            base.contains("black") || base.contains("heavy") || base.contains("poster") || base.contains("-900") -> 900
            base.contains("medium") || base.contains("-500") -> 500
            base.contains("bold") || base.contains("-700") -> 700
            else -> 400
        }
        return weight to if (isItalic) "italic" else "normal"
    }

    private fun normalizeCategory(raw: String): String {
        val lower = raw.trim().lowercase(Locale.US)
        return when {
            lower.contains("sans") -> "sans-serif"
            lower.contains("serif") || lower.contains("slab") -> "serif"
            lower.contains("mono") || lower.contains("fixed") -> "monospace"
            lower.contains("hand") || lower.contains("script") || lower.contains("calligraph") || lower.contains("brush") -> "handwriting"
            lower.isNotEmpty() -> lower.replace(" ", "-")
            else -> "display"
        }
    }

    private fun normalizeDaFontCategory(rightText: String, fallback: String?): String {
        val lower = rightText.lowercase(Locale.US)
        return when {
            lower.contains("sans serif") -> "sans-serif"
            lower.contains("serif") -> "serif"
            lower.contains("fixed width") || lower.contains("typewriter") -> "monospace"
            lower.contains("handwritten") || lower.contains("calligraphy") || lower.contains("brush") || lower.contains("script") -> "handwriting"
            !fallback.isNullOrBlank() -> fallback
            else -> "display"
        }
    }

    private fun cleanHtmlText(raw: String): String {
        val withoutTags = raw.replace(htmlTagRegex, " ")
        return unescapeHtmlEntities(withoutTags)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun unescapeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var out = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        out = Regex("&#(\\d+);").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return out
    }
}
