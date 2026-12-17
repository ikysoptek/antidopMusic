package com.antidop.music.font

import android.graphics.Typeface
import java.io.File

object FontFileValidator {
    const val MIN_FONT_SIZE_BYTES = 1_024L
    const val MAX_FONT_SIZE_BYTES = 20L * 1024L * 1024L // 20 MB

    /**
     * Pure JVM-safe header & size validation rejecting HTML/XML error payloads, empty/oversized files,
     * and WOFF/WOFF2 wrappers that Android Skia/Compose cannot load directly as TTF/OTF.
     */
    fun isValidFontHeaderAndSize(headerBytes: ByteArray, totalSizeBytes: Long): Boolean {
        if (totalSizeBytes < MIN_FONT_SIZE_BYTES || totalSizeBytes > MAX_FONT_SIZE_BYTES) {
            return false
        }
        if (headerBytes.size < 4) return false

        // Reject HTML/JSON/text error pages immediately
        val firstChar = headerBytes[0].toInt() and 0xFF
        if (firstChar == '<'.code || firstChar == '{'.code || firstChar == '['.code) {
            return false
        }

        // Reject WOFF / WOFF2 ("wOFF" / "wOF2")
        val tag = String(headerBytes, 0, 4, Charsets.US_ASCII)
        if (tag == "wOFF" || tag == "wOF2") {
            return false
        }

        // Accept SFNT / OpenType / TrueType / Apple TrueType / TTC Collection headers
        val isTrueType = headerBytes[0] == 0x00.toByte() &&
            headerBytes[1] == 0x01.toByte() &&
            headerBytes[2] == 0x00.toByte() &&
            headerBytes[3] == 0x00.toByte()

        val isOpenType = tag == "OTTO" || tag == "true" || tag == "typ1" || tag == "ttcf"
        return isTrueType || isOpenType
    }

    /**
     * Full on-device verification: header + size check plus Skia Typeface loading check.
     */
    fun verifyFontFile(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        val header = runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(16)
                val read = input.read(buf)
                if (read < 4) return false
                buf.copyOf(read)
            }
        }.getOrNull() ?: return false

        if (!isValidFontHeaderAndSize(header, file.length())) return false

        return runCatching {
            val typeface = Typeface.createFromFile(file)
            typeface != null
        }.getOrDefault(false)
    }
}
