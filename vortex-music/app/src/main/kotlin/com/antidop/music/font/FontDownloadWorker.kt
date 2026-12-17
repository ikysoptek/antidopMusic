package com.antidop.music.font

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream

@Serializable
data class DownloadVariantSpec(
    val weight: Int,
    val style: String,
    val subset: String,
    val ttfUrl: String,
    val targetFileName: String,
    val isArchive: Boolean = false,
    val archiveReferer: String? = null,
)

class FontDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val rawFontId = inputData.getString(KEY_FONT_ID).orEmpty()
        val fontId = FontsourceParser.sanitizeFontId(rawFontId)
        val family = inputData.getString(KEY_FAMILY).orEmpty().ifBlank { fontId }
        val category = inputData.getString(KEY_CATEGORY).orEmpty().ifBlank { "sans-serif" }
        val license = inputData.getString(KEY_LICENSE).orEmpty()
        val sourceUrl = inputData.getString(KEY_SOURCE_URL)?.takeIf { it.isNotBlank() }
        val author = inputData.getString(KEY_AUTHOR)?.takeIf { it.isNotBlank() }
        val isVariable = inputData.getBoolean(KEY_IS_VARIABLE, false)
        val variantsJson = inputData.getString(KEY_VARIANTS_JSON).orEmpty()

        val variants = runCatching {
            FontsourceParser.json.decodeFromString<List<DownloadVariantSpec>>(variantsJson)
        }.getOrDefault(emptyList())

        if (fontId.isBlank() || variants.isEmpty()) {
            return failureResult(
                fontId = fontId,
                family = family,
                kind = FontDownloadErrorKind.CLIENT_ERROR,
                message = "Konfigurasi varian font tidak valid",
            )
        }

        val fontDir = CustomFontManager.fontDirectory(applicationContext, fontId)
        fontDir.mkdirs()

        var downloadedBytesTotal = 0L
        var estimatedTotalBytes = (variants.size * 120_000L).coerceAtLeast(1L)
        val downloadedRecords = ArrayList<DownloadedFontVariantRecord>(variants.size)

        try {
            variants.forEachIndexed { index, variant ->
                if (isStopped) {
                    return failureResult(
                        fontId = fontId,
                        family = family,
                        kind = FontDownloadErrorKind.CANCELLED,
                        message = "Unduhan dibatalkan",
                    )
                }

                val targetFile = File(fontDir, variant.targetFileName)
                val partFile = File(fontDir, "${variant.targetFileName}.part")

                if (!variant.isArchive && targetFile.exists() && FontFileValidator.verifyFontFile(targetFile)) {
                    val existingLen = targetFile.length()
                    downloadedBytesTotal += existingLen
                    downloadedRecords += DownloadedFontVariantRecord(
                        weight = variant.weight,
                        style = variant.style,
                        subset = variant.subset,
                        fileName = variant.targetFileName,
                        sizeBytes = existingLen,
                        isVariable = isVariable,
                    )
                } else {
                    if (targetFile.exists()) runCatching { targetFile.delete() }

                    val existingPartBytes = if (partFile.exists()) partFile.length() else 0L
                    val reqBuilder = Request.Builder().url(variant.ttfUrl).get()
                    variant.archiveReferer?.takeIf { it.isNotBlank() }?.let { ref ->
                        reqBuilder.header("Referer", ref)
                    }
                    if (existingPartBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingPartBytes-")
                    }

                    val resp = FontRepository.httpClient.newCall(reqBuilder.build()).execute()
                    resp.use { response ->
                        if (response.code == 416 && existingPartBytes > 0L) {
                            // Server refused range (likely file changed or complete); retry fresh
                            partFile.delete()
                            throw HttpStatusException(416, "Range reset")
                        }
                        if (!response.isSuccessful) {
                            throw HttpStatusException(response.code, response.message)
                        }

                        val isResume = response.code == 206 && existingPartBytes > 0L
                        val append = isResume
                        val contentLen = response.body.contentLength().takeIf { it > 0L } ?: 120_000L
                        if (index == 0 && variants.size == 1) {
                            estimatedTotalBytes = contentLen + if (isResume) existingPartBytes else 0L
                        }

                        var fileBytes = if (isResume) existingPartBytes else 0L
                        var lastProgressEmit = 0L

                        response.body.byteStream().use { input ->
                            FileOutputStream(partFile, append).use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    if (isStopped) {
                                        return failureResult(
                                            fontId = fontId,
                                            family = family,
                                            kind = FontDownloadErrorKind.CANCELLED,
                                            message = "Unduhan dibatalkan",
                                        )
                                    }
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    fileBytes += read
                                    downloadedBytesTotal += read
                                    if (fileBytes > FontFileValidator.MAX_FONT_SIZE_BYTES) {
                                        return failureResult(
                                            fontId = fontId,
                                            family = family,
                                            kind = FontDownloadErrorKind.CLIENT_ERROR,
                                            message = "Ukuran unduhan melebihi batas maksimal 20 MB.",
                                        )
                                    }
                                    output.write(buffer, 0, read)

                                    if (downloadedBytesTotal - lastProgressEmit >= 48_000L) {
                                        lastProgressEmit = downloadedBytesTotal
                                        val fileFrac = (index + (fileBytes.toFloat() / contentLen.toFloat()).coerceIn(0f, 0.99f)) / variants.size.toFloat()
                                        setProgress(
                                            Data.Builder()
                                                .putString(KEY_FONT_ID, fontId)
                                                .putString(KEY_FAMILY, family)
                                                .putFloat(KEY_PROGRESS, fileFrac.coerceIn(0f, 0.99f))
                                                .putInt(KEY_DOWNLOADED_FILES, index)
                                                .putInt(KEY_TOTAL_FILES, variants.size)
                                                .putLong(KEY_DOWNLOADED_BYTES, downloadedBytesTotal)
                                                .putLong(KEY_TOTAL_BYTES, maxOf(estimatedTotalBytes, downloadedBytesTotal))
                                                .build()
                                        )
                                    }
                                }
                            }
                        }

                        if (variant.isArchive) {
                            val extracted = try {
                                FontRepository.extractFontsFromArchiveFile(partFile, fontDir)
                            } finally {
                                runCatching { partFile.delete() }
                            }
                            if (extracted.isEmpty()) {
                                return failureResult(
                                    fontId = fontId,
                                    family = family,
                                    kind = FontDownloadErrorKind.CORRUPT_FILE,
                                    message = "Arsip ZIP tidak berisi file TTF/OTF yang valid (${variant.targetFileName}).",
                                )
                            }
                            extracted.forEach { item ->
                                downloadedRecords += DownloadedFontVariantRecord(
                                    weight = item.weight,
                                    style = item.style,
                                    subset = variant.subset,
                                    fileName = item.fileName,
                                    sizeBytes = item.sizeBytes,
                                    isVariable = isVariable,
                                )
                            }
                        } else {
                            if (!FontFileValidator.verifyFontFile(partFile)) {
                                runCatching { partFile.delete() }
                                return failureResult(
                                    fontId = fontId,
                                    family = family,
                                    kind = FontDownloadErrorKind.CORRUPT_FILE,
                                    message = "File font yang diunduh rusak atau bukan TTF valid (${variant.targetFileName}). File telah dihapus otomatis.",
                                )
                            }

                            if (targetFile.exists()) targetFile.delete()
                            if (!partFile.renameTo(targetFile)) {
                                partFile.copyTo(targetFile, overwrite = true)
                                partFile.delete()
                            }

                            val finalSize = targetFile.length()
                            downloadedRecords += DownloadedFontVariantRecord(
                                weight = variant.weight,
                                style = variant.style,
                                subset = variant.subset,
                                fileName = variant.targetFileName,
                                sizeBytes = finalSize,
                                isVariable = isVariable,
                            )
                        }
                    }
                }

                setProgress(
                    Data.Builder()
                        .putString(KEY_FONT_ID, fontId)
                        .putString(KEY_FAMILY, family)
                        .putFloat(KEY_PROGRESS, ((index + 1).toFloat() / variants.size.toFloat()).coerceIn(0f, 1f))
                        .putInt(KEY_DOWNLOADED_FILES, index + 1)
                        .putInt(KEY_TOTAL_FILES, variants.size)
                        .putLong(KEY_DOWNLOADED_BYTES, downloadedBytesTotal)
                        .putLong(KEY_TOTAL_BYTES, maxOf(estimatedTotalBytes, downloadedBytesTotal))
                        .build()
                )
            }

            val totalActualBytes = downloadedRecords.sumOf { it.sizeBytes }
            val metadata = DownloadedFontMetadata(
                id = fontId,
                family = family,
                category = category,
                license = license,
                sourceUrl = sourceUrl,
                author = author,
                subsets = downloadedRecords.map { it.subset }.distinct(),
                weights = downloadedRecords.map { it.weight }.distinct().sorted(),
                styles = downloadedRecords.map { it.style }.distinct(),
                isVariable = isVariable,
                isImported = false,
                installedAtMs = System.currentTimeMillis(),
                totalSizeBytes = totalActualBytes,
                variants = downloadedRecords,
            )
            val metaFile = File(fontDir, CustomFontManager.METADATA_FILENAME)
            metaFile.writeText(FontsourceParser.json.encodeToString(metadata), Charsets.UTF_8)

            return Result.success(
                Data.Builder()
                    .putString(KEY_FONT_ID, fontId)
                    .putString(KEY_FAMILY, family)
                    .build()
            )
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Font download failed for $fontId")
            val (kind, friendlyMsg) = FontRepository.classifyError(t)
            return failureResult(
                fontId = fontId,
                family = family,
                kind = kind,
                message = friendlyMsg,
            )
        }
    }

    private fun failureResult(
        fontId: String,
        family: String,
        kind: FontDownloadErrorKind,
        message: String,
    ): Result {
        return Result.failure(
            Data.Builder()
                .putString(KEY_FONT_ID, fontId)
                .putString(KEY_FAMILY, family)
                .putString(KEY_ERROR_KIND, kind.name)
                .putString(KEY_ERROR_MESSAGE, message)
                .build()
        )
    }

    companion object {
        private const val TAG = "FontDownloadWorker"

        const val KEY_FONT_ID = "font_id"
        const val KEY_FAMILY = "family"
        const val KEY_CATEGORY = "category"
        const val KEY_LICENSE = "license"
        const val KEY_SOURCE_URL = "source_url"
        const val KEY_AUTHOR = "author"
        const val KEY_IS_VARIABLE = "is_variable"
        const val KEY_VARIANTS_JSON = "variants_json"

        const val KEY_PROGRESS = "progress"
        const val KEY_DOWNLOADED_FILES = "downloaded_files"
        const val KEY_TOTAL_FILES = "total_files"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_ERROR_KIND = "error_kind"
        const val KEY_ERROR_MESSAGE = "error_message"

        const val UNIQUE_WORK_NAME = "antidop_custom_font_download"
    }
}
