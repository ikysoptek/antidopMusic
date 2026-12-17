package com.antidop.music.font

import android.content.Context
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.antidop.music.BuildConfig
import com.antidop.music.utils.AppLocaleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class CatalogLoadResult(
    val items: List<FontsourceListItem>,
    val fromCache: Boolean,
    val updatedAtMs: Long,
    val isStaleFallback: Boolean = false,
    val googleFontsActive: Boolean = true,
    val errorKind: FontDownloadErrorKind? = null,
    val errorMessage: String? = null,
    val hasMorePages: Boolean = false,
)

data class PreviewLoadResult(
    val file: File? = null,
    val typeface: Typeface? = null,
    val errorKind: FontDownloadErrorKind? = null,
    val errorMessage: String? = null,
)

data class EstimatedDownloadSize(
    val totalBytes: Long,
    val isExact: Boolean,
)

data class ExtractedArchiveFont(
    val weight: Int,
    val style: String,
    val fileName: String,
    val sizeBytes: Long,
)

object FontRepository {
    private const val TAG = "FontRepository"
    private const val GOOGLE_METADATA_URL = "https://fonts.google.com/metadata/fonts"
    private const val FONTSHARE_CATALOG_URL = "https://api.fontshare.com/v2/fonts?offset=0&limit=100"
    private const val DAFONT_TOP_URL = "https://www.dafont.com/top.php?page=%d"
    private const val DAFONT_NEW_URL = "https://www.dafont.com/new.php?page=%d"
    private const val DAFONT_THEME_URL = "https://www.dafont.com/theme.php?cat=%s&page=%d"
    private const val DAFONT_SEARCH_URL = "https://www.dafont.com/search.php?q=%s&page=%d"
    private const val FONTSOURCE_DETAIL_URL = "https://api.fontsource.org/v1/fonts/%s"
    private const val GOOGLE_FONTS_LIST_URL =
        "https://www.googleapis.com/webfonts/v1/webfonts?sort=popularity&key=%s"
    private const val GOOGLE_CSS2_ANDROID_TTF_UA = "Apache-HttpClient/UNAVAILABLE (java 1.4)"
    private const val DAFONT_REFERER = "https://www.dafont.com/"

    private const val CATALOG_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
    private const val DAFONT_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val DETAIL_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val MAX_PREVIEW_CACHE_BYTES = 15L * 1024L * 1024L
    private const val MAX_PREVIEW_FILES = 30
    const val CELLULAR_WARNING_THRESHOLD_BYTES = 5L * 1024L * 1024L // 5 MB

    val userAgentString: String =
        "AntidopMusic/${BuildConfig.VERSION_NAME} (Android; +https://antidop-app.my.id)"

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    builder.header("User-Agent", userAgentString)
                }
                if (original.header("Accept") == null) {
                    builder.header("Accept", "application/json, text/html, */*")
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    private fun cacheDir(context: Context): File =
        File(context.filesDir, "font_cache").apply { mkdirs() }

    private fun googleCatalogCacheFile(context: Context): File =
        File(cacheDir(context), "google_metadata_catalog_v2.json")

    private fun fontshareCatalogCacheFile(context: Context): File =
        File(cacheDir(context), "fontshare_catalog_v1.json")

    private fun daFontFeedCacheFile(context: Context, feedId: String, page: Int): File {
        val dir = File(cacheDir(context), "dafont").apply { mkdirs() }
        val safeFeed = FontsourceParser.sanitizeFontId(feedId)
        return File(dir, "${safeFeed}_p${page}.html")
    }

    private fun googlePopularityFile(context: Context): File =
        File(cacheDir(context), "google_popularity_v1.txt")

    private fun detailCacheFile(context: Context, fontId: String): File {
        val dir = File(cacheDir(context), "details").apply { mkdirs() }
        return File(dir, "${FontsourceParser.sanitizeFontId(fontId)}.json")
    }

    private fun previewCacheDir(context: Context): File =
        File(context.cacheDir, "font_previews").apply { mkdirs() }

    fun isGoogleFontsBackupActive(): Boolean = true

    fun isMeteredConnection(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return cm.isActiveNetworkMetered
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    suspend fun getCatalog(
        context: Context,
        forceRefresh: Boolean = false,
        provider: FontSourceProvider = FontSourceProvider.GOOGLE_FONTS,
        daFontFeed: DaFontBrowseFeed = DaFontBrowseFeed.TOP,
        daFontQuery: String = "",
        daFontPage: Int = 1,
    ): CatalogLoadResult = withContext(Dispatchers.IO) {
        when (provider) {
            FontSourceProvider.GOOGLE_FONTS -> loadGoogleCatalog(context, forceRefresh)
            FontSourceProvider.FONTSHARE -> loadFontshareCatalog(context, forceRefresh)
            FontSourceProvider.DAFONT -> loadDaFontCatalog(
                context = context,
                feed = daFontFeed,
                query = daFontQuery,
                page = daFontPage,
                forceRefresh = forceRefresh,
            )
        }
    }

    private fun loadGoogleCatalog(
        context: Context,
        forceRefresh: Boolean,
    ): CatalogLoadResult {
        val cacheFile = googleCatalogCacheFile(context)
        val now = System.currentTimeMillis()
        val hasCache = cacheFile.exists() && cacheFile.length() > 16L
        val cacheAgeMs = if (hasCache) (now - cacheFile.lastModified()).coerceAtLeast(0L) else Long.MAX_VALUE

        if (!forceRefresh && hasCache && cacheAgeMs < CATALOG_TTL_MS) {
            val cachedItems = MultiSourceFontParsers.parseGoogleMetadataCatalog(
                runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
            )
            if (cachedItems.isNotEmpty()) {
                return CatalogLoadResult(
                    items = cachedItems,
                    fromCache = true,
                    updatedAtMs = cacheFile.lastModified(),
                    googleFontsActive = true,
                )
            }
        }

        return try {
            val request = Request.Builder().url(GOOGLE_METADATA_URL).get().build()
            val body = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, response.message)
                }
                response.body.string()
            }
            val parsed = MultiSourceFontParsers.parseGoogleMetadataCatalog(body)
            if (parsed.isEmpty()) {
                throw IOException("Daftar Google Fonts kosong dari server")
            }
            cacheFile.writeText(body, Charsets.UTF_8)

            CatalogLoadResult(
                items = parsed,
                fromCache = false,
                updatedAtMs = System.currentTimeMillis(),
                googleFontsActive = true,
            )
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Failed fetching Google Fonts catalog")
            val (kind, msg) = classifyError(t)
            if (hasCache) {
                val cachedItems = MultiSourceFontParsers.parseGoogleMetadataCatalog(
                    runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
                )
                if (cachedItems.isNotEmpty()) {
                    return CatalogLoadResult(
                        items = cachedItems,
                        fromCache = true,
                        updatedAtMs = cacheFile.lastModified(),
                        isStaleFallback = true,
                        googleFontsActive = true,
                        errorKind = kind,
                        errorMessage = msg,
                    )
                }
            }
            CatalogLoadResult(
                items = emptyList(),
                fromCache = false,
                updatedAtMs = 0L,
                googleFontsActive = true,
                errorKind = kind,
                errorMessage = msg,
            )
        }
    }

    private fun loadFontshareCatalog(
        context: Context,
        forceRefresh: Boolean,
    ): CatalogLoadResult {
        val cacheFile = fontshareCatalogCacheFile(context)
        val now = System.currentTimeMillis()
        val hasCache = cacheFile.exists() && cacheFile.length() > 16L
        val cacheAgeMs = if (hasCache) (now - cacheFile.lastModified()).coerceAtLeast(0L) else Long.MAX_VALUE

        if (!forceRefresh && hasCache && cacheAgeMs < CATALOG_TTL_MS) {
            val cachedItems = MultiSourceFontParsers.parseFontshareCatalog(
                runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
            )
            if (cachedItems.isNotEmpty()) {
                return CatalogLoadResult(
                    items = cachedItems,
                    fromCache = true,
                    updatedAtMs = cacheFile.lastModified(),
                    googleFontsActive = true,
                )
            }
        }

        return try {
            val request = Request.Builder().url(FONTSHARE_CATALOG_URL).get().build()
            val body = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, response.message)
                }
                response.body.string()
            }
            val parsed = MultiSourceFontParsers.parseFontshareCatalog(body)
            if (parsed.isEmpty()) {
                throw IOException("Daftar Fontshare kosong dari server")
            }
            cacheFile.writeText(body, Charsets.UTF_8)

            CatalogLoadResult(
                items = parsed,
                fromCache = false,
                updatedAtMs = System.currentTimeMillis(),
                googleFontsActive = true,
            )
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Failed fetching Fontshare catalog")
            val (kind, msg) = classifyError(t)
            if (hasCache) {
                val cachedItems = MultiSourceFontParsers.parseFontshareCatalog(
                    runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
                )
                if (cachedItems.isNotEmpty()) {
                    return CatalogLoadResult(
                        items = cachedItems,
                        fromCache = true,
                        updatedAtMs = cacheFile.lastModified(),
                        isStaleFallback = true,
                        googleFontsActive = true,
                        errorKind = kind,
                        errorMessage = msg,
                    )
                }
            }
            CatalogLoadResult(
                items = emptyList(),
                fromCache = false,
                updatedAtMs = 0L,
                googleFontsActive = true,
                errorKind = kind,
                errorMessage = msg,
            )
        }
    }

    private fun loadDaFontCatalog(
        context: Context,
        feed: DaFontBrowseFeed,
        query: String,
        page: Int,
        forceRefresh: Boolean,
    ): CatalogLoadResult {
        val safePage = page.coerceAtLeast(1)
        val trimmedQuery = query.trim()
        val isSearch = trimmedQuery.isNotEmpty()
        val cacheKey = if (isSearch) {
            "search_${FontsourceParser.sanitizeFontId(trimmedQuery)}"
        } else {
            feed.id
        }
        val cacheFile = daFontFeedCacheFile(context, cacheKey, safePage)
        val now = System.currentTimeMillis()
        val hasCache = cacheFile.exists() && cacheFile.length() > 64L
        val cacheAgeMs = if (hasCache) (now - cacheFile.lastModified()).coerceAtLeast(0L) else Long.MAX_VALUE

        if (!forceRefresh && hasCache && cacheAgeMs < DAFONT_TTL_MS) {
            val cachedItems = MultiSourceFontParsers.parseDaFontHtml(
                html = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault(""),
                feedCategoryFallback = feed.mappedCategory,
            )
            if (cachedItems.isNotEmpty()) {
                return CatalogLoadResult(
                    items = cachedItems,
                    fromCache = true,
                    updatedAtMs = cacheFile.lastModified(),
                    googleFontsActive = true,
                    hasMorePages = cachedItems.size >= 15,
                )
            }
        }

        val url = when {
            isSearch -> String.format(
                Locale.US,
                DAFONT_SEARCH_URL,
                URLEncoder.encode(trimmedQuery, "UTF-8"),
                safePage,
            )
            feed == DaFontBrowseFeed.TOP -> String.format(Locale.US, DAFONT_TOP_URL, safePage)
            feed == DaFontBrowseFeed.NEW -> String.format(Locale.US, DAFONT_NEW_URL, safePage)
            feed.catCode != null -> String.format(Locale.US, DAFONT_THEME_URL, feed.catCode, safePage)
            else -> String.format(Locale.US, DAFONT_TOP_URL, safePage)
        }

        return try {
            val req = Request.Builder()
                .url(url)
                .header("Referer", DAFONT_REFERER)
                .get()
                .build()
            val html = httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, response.message)
                }
                response.body.string()
            }
            val parsed = MultiSourceFontParsers.parseDaFontHtml(
                html = html,
                feedCategoryFallback = if (isSearch) null else feed.mappedCategory,
            )
            if (parsed.isNotEmpty()) {
                cacheFile.writeText(html, Charsets.UTF_8)
            }
            CatalogLoadResult(
                items = parsed,
                fromCache = false,
                updatedAtMs = System.currentTimeMillis(),
                googleFontsActive = true,
                hasMorePages = parsed.size >= 15,
            )
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Failed fetching DaFont feed ($cacheKey p$safePage)")
            val (kind, msg) = classifyError(t)
            if (hasCache) {
                val cachedItems = MultiSourceFontParsers.parseDaFontHtml(
                    html = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault(""),
                    feedCategoryFallback = if (isSearch) null else feed.mappedCategory,
                )
                if (cachedItems.isNotEmpty()) {
                    return CatalogLoadResult(
                        items = cachedItems,
                        fromCache = true,
                        updatedAtMs = cacheFile.lastModified(),
                        isStaleFallback = true,
                        googleFontsActive = true,
                        errorKind = kind,
                        errorMessage = msg,
                        hasMorePages = false,
                    )
                }
            }
            CatalogLoadResult(
                items = emptyList(),
                fromCache = false,
                updatedAtMs = 0L,
                googleFontsActive = true,
                errorKind = kind,
                errorMessage = msg,
                hasMorePages = false,
            )
        }
    }

    suspend fun getFontDetail(
        context: Context,
        listItem: FontsourceListItem,
        forceRefresh: Boolean = false,
    ): Result<FontsourceDetailResponse> = withContext(Dispatchers.IO) {
        val provider = FontSourceProvider.fromId(listItem.providerId)
        val safeId = FontsourceParser.sanitizeFontId(listItem.id)

        if (provider == FontSourceProvider.DAFONT || provider == FontSourceProvider.FONTSHARE) {
            val archiveUrl = listItem.downloadArchiveUrl
            if (archiveUrl.isNullOrBlank()) {
                return@withContext Result.failure(
                    FontException(
                        FontDownloadErrorKind.CLIENT_ERROR,
                        AppLocaleManager.localized(
                            "Download link is unavailable for ${listItem.family}.",
                            "Tautan unduhan tidak tersedia untuk ${listItem.family}.",
                        ),
                    )
                )
            }
            val sizeHint = MultiSourceFontParsers.parseHumanSizeBytes(listItem.archiveSizeLabel)
            val detail = FontsourceDetailResponse(
                id = safeId,
                family = listItem.family,
                subsets = listItem.subsets.ifEmpty { listOf("latin") },
                weights = listItem.weights.ifEmpty { listOf(400) },
                styles = listItem.styles.ifEmpty { listOf("normal") },
                defSubset = listItem.defSubset.ifBlank { "latin" },
                variable = listItem.variable,
                lastModified = listItem.lastModified,
                category = listItem.category.ifBlank { "display" },
                license = listItem.license.ifBlank { "Check author license" },
                type = listItem.type,
                source = listItem.sourcePageUrl,
                authors = listItem.designers,
                providerId = provider.id,
                downloadArchiveUrl = archiveUrl,
                archiveReferer = if (provider == FontSourceProvider.DAFONT) DAFONT_REFERER else null,
                previewImageUrl = listItem.previewImageUrl,
                archiveSizeLabel = listItem.archiveSizeLabel,
                archiveSizeBytesHint = sizeHint,
            )
            return@withContext Result.success(detail)
        }

        // Google Fonts: check cached detail with variants first
        val cacheFile = detailCacheFile(context, safeId)
        val now = System.currentTimeMillis()
        if (!forceRefresh && cacheFile.exists() && (now - cacheFile.lastModified()) < DETAIL_TTL_MS) {
            val cached = FontsourceParser.parseDetail(
                runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
            )
            if (cached != null && cached.variants.isNotEmpty()) {
                return@withContext Result.success(cached)
            }
        }

        try {
            val detail = resolveGoogleFontsDetail(listItem)
            runCatching {
                cacheFile.writeText(
                    FontsourceParser.json.encodeToString(FontsourceDetailResponse.serializer(), detail),
                    Charsets.UTF_8,
                )
            }
            Result.success(detail)
        } catch (t: Throwable) {
            if (cacheFile.exists()) {
                val cached = FontsourceParser.parseDetail(
                    runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
                )
                if (cached != null && cached.variants.isNotEmpty()) {
                    return@withContext Result.success(cached)
                }
            }
            val (kind, friendlyMsg) = classifyError(t)
            Result.failure(FontException(kind, friendlyMsg, t))
        }
    }

    private fun resolveGoogleFontsDetail(item: FontsourceListItem): FontsourceDetailResponse {
        val primaryCssUrl = MultiSourceFontParsers.buildGoogleCss2Url(item.family, item.rawVariantKeys)
        val fallbackCssUrl = "https://fonts.googleapis.com/css2?family=${URLEncoder.encode(item.family.trim(), "UTF-8")}"

        val cssText = fetchGoogleCss2Text(primaryCssUrl) ?: fetchGoogleCss2Text(fallbackCssUrl)
            ?: throw IOException("Gagal mengambil tautan TTF Google Fonts untuk ${item.family}")

        val variants = MultiSourceFontParsers.parseGoogleCss2Variants(
            css = cssText,
            subsets = item.subsets.ifEmpty { listOf("latin") },
        )
        if (variants.isEmpty()) {
            throw HttpStatusException(404, "Tidak ada file TTF untuk ${item.family}")
        }

        val parsedWeights = variants.keys.mapNotNull { it.toIntOrNull() }.distinct().sorted()
        val parsedStyles = variants.values.flatMap { it.keys }.distinct()
        return FontsourceDetailResponse(
            id = FontsourceParser.sanitizeFontId(item.id),
            family = item.family,
            subsets = item.subsets.ifEmpty { listOf("latin") },
            weights = parsedWeights.ifEmpty { item.weights.ifEmpty { listOf(400) } },
            styles = parsedStyles.ifEmpty { item.styles.ifEmpty { listOf("normal") } },
            defSubset = item.defSubset.ifBlank { "latin" },
            variable = item.variable,
            lastModified = item.lastModified,
            category = item.category.ifBlank { "sans-serif" },
            license = item.license.ifBlank { "Open Source (Google Fonts)" },
            type = "google",
            source = item.sourcePageUrl,
            authors = item.designers,
            variants = variants,
            providerId = FontSourceProvider.GOOGLE_FONTS.id,
        )
    }

    private fun fetchGoogleCss2Text(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", GOOGLE_CSS2_ANDROID_TTF_UA)
            .get()
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            when {
                resp.isSuccessful -> resp.body.string()
                resp.code == 400 || resp.code == 404 -> null
                else -> throw HttpStatusException(resp.code, resp.message)
            }
        }
    }

    suspend fun getFontDetail(
        context: Context,
        fontId: String,
        forceRefresh: Boolean = false,
    ): Result<FontsourceDetailResponse> = withContext(Dispatchers.IO) {
        val safeId = FontsourceParser.sanitizeFontId(fontId)
        val cacheFile = detailCacheFile(context, safeId)
        val now = System.currentTimeMillis()
        if (!forceRefresh && cacheFile.exists() && (now - cacheFile.lastModified()) < DETAIL_TTL_MS) {
            val cached = FontsourceParser.parseDetail(
                runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
            )
            if (cached != null) return@withContext Result.success(cached)
        }

        // Check Google Fonts metadata & Fontshare catalog caches first (handles both "gf-poppins" and legacy "poppins")
        val normalizedSlug = safeId.removePrefix("gf-").removePrefix("fs-")
        val googleItems = MultiSourceFontParsers.parseGoogleMetadataCatalog(
            runCatching { googleCatalogCacheFile(context).readText(Charsets.UTF_8) }.getOrDefault("")
        )
        val matchedGoogle = googleItems.firstOrNull {
            it.id.equals(safeId, ignoreCase = true) ||
                it.id.removePrefix("gf-").equals(normalizedSlug, ignoreCase = true)
        }
        if (matchedGoogle != null) {
            return@withContext getFontDetail(context, matchedGoogle, forceRefresh)
        }

        val fontshareItems = MultiSourceFontParsers.parseFontshareCatalog(
            runCatching { fontshareCatalogCacheFile(context).readText(Charsets.UTF_8) }.getOrDefault("")
        )
        val matchedFontshare = fontshareItems.firstOrNull {
            it.id.equals(safeId, ignoreCase = true) ||
                it.id.removePrefix("fs-").equals(normalizedSlug, ignoreCase = true)
        }
        if (matchedFontshare != null) {
            return@withContext getFontDetail(context, matchedFontshare, forceRefresh)
        }

        try {
            // Try Google CSS2 directly with derived family name for legacy backup font IDs
            val derivedFamily = normalizedSlug.split('-', '_').filter { it.isNotBlank() }
                .joinToString(" ") { part -> part.replaceFirstChar { c -> c.titlecase(Locale.US) } }
            if (derivedFamily.isNotBlank()) {
                val googleTry = runCatching {
                    resolveGoogleFontsDetail(
                        FontsourceListItem(id = safeId, family = derivedFamily, providerId = FontSourceProvider.GOOGLE_FONTS.id)
                    )
                }.getOrNull()
                if (googleTry != null) {
                    runCatching {
                        cacheFile.writeText(
                            FontsourceParser.json.encodeToString(FontsourceDetailResponse.serializer(), googleTry),
                            Charsets.UTF_8,
                        )
                    }
                    return@withContext Result.success(googleTry)
                }
            }

            // Legacy fallback to Fontsource API
            val req = Request.Builder()
                .url(String.format(Locale.US, FONTSOURCE_DETAIL_URL, normalizedSlug))
                .get()
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, resp.message)
                }
                resp.body.string()
            }
            val parsed = FontsourceParser.parseDetail(body)
                ?: throw IOException("Respons detail font tidak valid")
            cacheFile.writeText(body, Charsets.UTF_8)
            Result.success(parsed)
        } catch (t: Throwable) {
            if (cacheFile.exists()) {
                val cached = FontsourceParser.parseDetail(
                    runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrDefault("")
                )
                if (cached != null) return@withContext Result.success(cached)
            }
            val (kind, friendlyMsg) = classifyError(t)
            Result.failure(FontException(kind, friendlyMsg, t))
        }
    }

    suspend fun loadPreviewTypeface(
        context: Context,
        detail: FontsourceDetailResponse,
    ): PreviewLoadResult = withContext(Dispatchers.IO) {
        val previewVariant = FontsourceParser.selectPreviewTtfVariant(detail)
            ?: return@withContext PreviewLoadResult(
                errorKind = FontDownloadErrorKind.CORRUPT_FILE,
                errorMessage = AppLocaleManager.localized(
                    "No TTF preview variant is available for this font",
                    "Varian pratinjau TTF tidak tersedia untuk font ini",
                ),
            )

        val dir = previewCacheDir(context)
        val safeId = FontsourceParser.sanitizeFontId(detail.id)
        val cacheBaseName = if (previewVariant.isArchive) "$safeId-archive-preview.ttf" else "$safeId-${previewVariant.targetFileName}"
        val cacheFile = File(dir, cacheBaseName)
        val altOtfCacheFile = File(dir, cacheBaseName.replace(".ttf", ".otf"))

        listOf(cacheFile, altOtfCacheFile).firstOrNull { it.exists() && FontFileValidator.verifyFontFile(it) }?.let { hit ->
            hit.setLastModified(System.currentTimeMillis())
            val tf = runCatching { Typeface.createFromFile(hit) }.getOrNull()
            if (tf != null) {
                return@withContext PreviewLoadResult(file = hit, typeface = tf)
            }
        }

        // Skip auto-downloading huge ZIP archives (> 5 MB) solely for preview; preview banner or manual download still works
        if (previewVariant.isArchive &&
            (detail.archiveSizeBytesHint ?: 0L) > CELLULAR_WARNING_THRESHOLD_BYTES
        ) {
            return@withContext PreviewLoadResult()
        }

        if (cacheFile.exists()) runCatching { cacheFile.delete() }
        if (altOtfCacheFile.exists()) runCatching { altOtfCacheFile.delete() }

        val tempFile = File(dir, "${cacheFile.name}.tmp")
        val extractTempDir = File(dir, "${safeId}_extract_tmp")
        try {
            val reqBuilder = Request.Builder().url(previewVariant.ttfUrl).get()
            previewVariant.archiveReferer?.takeIf { it.isNotBlank() }?.let { ref ->
                reqBuilder.header("Referer", ref)
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw HttpStatusException(resp.code, resp.message)
                }
                resp.body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        var totalRead = 0L
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n == -1) break
                            totalRead += n
                            if (totalRead > FontFileValidator.MAX_FONT_SIZE_BYTES) {
                                throw FontException(
                                    FontDownloadErrorKind.CLIENT_ERROR,
                                    AppLocaleManager.localized(
                                        "Archive exceeds 20 MB limit.",
                                        "Arsip melebihi batas 20 MB.",
                                    ),
                                )
                            }
                            output.write(buf, 0, n)
                        }
                    }
                }
            }

            val finalTargetFile: File = if (previewVariant.isArchive) {
                extractTempDir.deleteRecursively()
                extractTempDir.mkdirs()
                val extracted = extractFontsFromArchiveFile(tempFile, extractTempDir)
                runCatching { tempFile.delete() }
                val preferred = extracted
                    .sortedWith(
                        compareBy<ExtractedArchiveFont> { kotlin.math.abs(it.weight - 400) }
                            .thenBy { if (it.style == "normal") 0 else 1 }
                            .thenBy { if (it.fileName.endsWith(".ttf")) 0 else 1 }
                    )
                    .firstOrNull()
                    ?: return@withContext PreviewLoadResult(
                        errorKind = FontDownloadErrorKind.CORRUPT_FILE,
                        errorMessage = AppLocaleManager.localized(
                            "No valid TTF/OTF file was found inside this archive.",
                            "Tidak ada file TTF/OTF valid di dalam arsip font ini.",
                        ),
                    )
                val sourceExtracted = File(extractTempDir, preferred.fileName)
                val destFile = if (preferred.fileName.endsWith(".otf", ignoreCase = true)) altOtfCacheFile else cacheFile
                sourceExtracted.copyTo(destFile, overwrite = true)
                extractTempDir.deleteRecursively()
                destFile
            } else {
                if (!FontFileValidator.verifyFontFile(tempFile)) {
                    runCatching { tempFile.delete() }
                    return@withContext PreviewLoadResult(
                        errorKind = FontDownloadErrorKind.CORRUPT_FILE,
                        errorMessage = AppLocaleManager.localized(
                            "Preview font file was invalid or corrupted",
                            "File pratinjau font rusak atau bukan TTF/OTF valid",
                        ),
                    )
                }
                if (cacheFile.exists()) cacheFile.delete()
                if (!tempFile.renameTo(cacheFile)) {
                    tempFile.copyTo(cacheFile, overwrite = true)
                    tempFile.delete()
                }
                cacheFile
            }

            finalTargetFile.setLastModified(System.currentTimeMillis())
            trimPreviewCacheLru(dir)

            val tf = Typeface.createFromFile(finalTargetFile)
            PreviewLoadResult(file = finalTargetFile, typeface = tf)
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { extractTempDir.deleteRecursively() }
            val (kind, msg) = classifyError(t)
            PreviewLoadResult(errorKind = kind, errorMessage = msg)
        }
    }

    fun extractFontsFromArchiveFile(
        archiveFile: File,
        targetDir: File,
    ): List<ExtractedArchiveFont> {
        if (!archiveFile.exists() || !targetDir.exists() && !targetDir.mkdirs()) return emptyList()
        val targetCanonical = targetDir.canonicalPath
        val candidates = ArrayList<Triple<File, String, Pair<Int, String>>>()
        var totalExtractedBytes = 0L

        ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            var idx = 0
            while (entry != null) {
                if (!entry.isDirectory) {
                    val rawName = entry.name.replace('\\', '/')
                    if (!rawName.contains("__MACOSX/") && !rawName.contains("..")) {
                        val leafName = rawName.substringAfterLast('/')
                        val ext = leafName.substringAfterLast('.', "").lowercase(Locale.US)
                        if (ext == "ttf" || ext == "otf") {
                            idx++
                            val tempOut = File(targetDir, "_extract_${idx}.$ext")
                            if (tempOut.canonicalPath.startsWith(targetCanonical)) {
                                tempOut.outputStream().use { out ->
                                    val buffer = ByteArray(16 * 1024)
                                    while (true) {
                                        val read = zis.read(buffer)
                                        if (read == -1) break
                                        totalExtractedBytes += read
                                        if (totalExtractedBytes > FontFileValidator.MAX_FONT_SIZE_BYTES) {
                                            runCatching { tempOut.delete() }
                                            throw FontException(
                                                FontDownloadErrorKind.CLIENT_ERROR,
                                                AppLocaleManager.localized(
                                                    "Extracted fonts exceed 20 MB limit.",
                                                    "Ukuran ekstrak font melebihi batas 20 MB.",
                                                ),
                                            )
                                        }
                                        out.write(buffer, 0, read)
                                    }
                                }
                                if (FontFileValidator.verifyFontFile(tempOut)) {
                                    val weightAndStyle = MultiSourceFontParsers.inferWeightAndStyleFromFileName(leafName)
                                    candidates += Triple(tempOut, leafName, weightAndStyle)
                                } else {
                                    runCatching { tempOut.delete() }
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (candidates.isEmpty()) return emptyList()

        // Prefer .ttf over .otf and canonical stems; emit unique (weight, style) filenames safely
        val sortedCandidates = candidates.sortedWith(
            compareBy<Triple<File, String, Pair<Int, String>>> { if (it.second.lowercase(Locale.US).endsWith(".ttf")) 0 else 1 }
                .thenBy { it.third.first }
                .thenBy { if (it.third.second == "normal") 0 else 1 }
                .thenBy { it.second.length }
        )

        val usedSlots = HashSet<Pair<Int, String>>()
        val kept = ArrayList<ExtractedArchiveFont>(sortedCandidates.size)
        for ((tmpFile, origLeaf, weightAndStyle) in sortedCandidates) {
            val (weight, style) = weightAndStyle
            val ext = origLeaf.substringAfterLast('.', "ttf").lowercase(Locale.US)
            if (!usedSlots.add(weight to style)) {
                runCatching { tmpFile.delete() }
                continue
            }
            val destName = FontsourceParser.buildVariantFileName("latin", weight, style, ext)
            val destFile = File(targetDir, destName)
            if (destFile.exists()) runCatching { destFile.delete() }
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            kept += ExtractedArchiveFont(
                weight = weight,
                style = style,
                fileName = destName,
                sizeBytes = destFile.length(),
            )
        }
        return kept
    }

    private fun trimPreviewCacheLru(dir: File) {
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }
            ?.sortedBy { it.lastModified() }
            ?.toMutableList()
            ?: return

        var totalBytes = files.sumOf { it.length() }
        while ((files.size > MAX_PREVIEW_FILES || totalBytes > MAX_PREVIEW_CACHE_BYTES) && files.isNotEmpty()) {
            val oldest = files.removeAt(0)
            totalBytes -= oldest.length()
            runCatching { oldest.delete() }
        }
    }

    suspend fun estimateVariantsSize(
        variants: List<SelectedTtfVariant>,
    ): EstimatedDownloadSize = withContext(Dispatchers.IO) {
        if (variants.isEmpty()) return@withContext EstimatedDownloadSize(0L, isExact = true)
        if (variants.size == 1 && variants[0].isArchive && variants[0].estimatedBytes != null) {
            return@withContext EstimatedDownloadSize(variants[0].estimatedBytes!!, isExact = false)
        }
        val headClient = httpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()

        var allKnown = true
        val sizes = coroutineScope {
            variants.take(12).map { variant ->
                async {
                    runCatching {
                        val reqBuilder = Request.Builder().url(variant.ttfUrl).head()
                        variant.archiveReferer?.takeIf { it.isNotBlank() }?.let { ref ->
                            reqBuilder.header("Referer", ref)
                        }
                        headClient.newCall(reqBuilder.build()).execute().use { resp ->
                            resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                        }
                    }.getOrNull() ?: variant.estimatedBytes
                }
            }.awaitAll()
        }

        var sum = 0L
        for (idx in variants.indices) {
            val known = sizes.getOrNull(idx)
            if (known != null) {
                sum += known
            } else {
                allKnown = false
                sum += 120_000L
            }
        }
        EstimatedDownloadSize(totalBytes = sum, isExact = allKnown)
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
    ): List<FontsourceListItem> = FontsourceParser.filterAndSortCatalog(
        items = items,
        query = query,
        category = category,
        subset = subset,
        variableOnly = variableOnly,
        downloadedOnly = downloadedOnly,
        downloadedIds = downloadedIds,
        sortOrder = sortOrder,
    )

    fun classifyError(t: Throwable?, explicitHttpCode: Int? = null): Pair<FontDownloadErrorKind, String> {
        if (t is FontException) return t.kind to t.message
        val code = explicitHttpCode ?: (t as? HttpStatusException)?.code
        if (code != null) {
            return when {
                code == 429 -> FontDownloadErrorKind.RATE_LIMITED to AppLocaleManager.localized(
                    "Rate limit reached (HTTP 429). Please wait a moment and retry.",
                    "Terlalu banyak permintaan (HTTP 429). Tunggu sebentar lalu coba lagi.",
                )
                code in 400..499 -> FontDownloadErrorKind.CLIENT_ERROR to AppLocaleManager.localized(
                    "Font file could not be accessed (HTTP $code).",
                    "File font tidak ditemukan atau ditolak server (HTTP $code).",
                )
                code >= 500 -> FontDownloadErrorKind.SERVER_ERROR to AppLocaleManager.localized(
                    "Font server is temporarily unavailable (HTTP $code).",
                    "Server font sedang bermasalah (HTTP $code). Coba lagi nanti.",
                )
                else -> FontDownloadErrorKind.IO_ERROR to "HTTP $code"
            }
        }

        return when (t) {
            is UnknownHostException -> FontDownloadErrorKind.OFFLINE to AppLocaleManager.localized(
                "No internet connection. Please check your network and retry.",
                "Tidak ada koneksi internet. Periksa jaringan lalu coba lagi.",
            )
            is SocketTimeoutException -> FontDownloadErrorKind.TIMEOUT to AppLocaleManager.localized(
                "Connection timed out while contacting the font server.",
                "Waktu koneksi habis saat menghubungi server font.",
            )
            is IOException -> FontDownloadErrorKind.IO_ERROR to AppLocaleManager.localized(
                "Network or storage error: ${t.localizedMessage ?: "unknown"}",
                "Gangguan jaringan/penyimpanan: ${t.localizedMessage ?: "tidak diketahui"}",
            )
            else -> FontDownloadErrorKind.IO_ERROR to (
                t?.localizedMessage ?: AppLocaleManager.localized(
                    "Failed to load font.",
                    "Gagal memuat font.",
                )
                )
        }
    }
}

class HttpStatusException(val code: Int, message: String?) : IOException("HTTP $code: $message")

class FontException(
    val kind: FontDownloadErrorKind,
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause)
