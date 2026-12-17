package com.antidop.music.font

import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Minimal pure-Kotlin OpenType/TrueType `'name'` table reader to extract a human-readable
 * font family name from user-imported `.ttf`, `.otf`, or `.ttc` files.
 */
object FontNameTableParser {

    fun extractFamilyName(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() < 32L) return null
        val maxRead = file.length().coerceAtMost(2L * 1024L * 1024L).toInt()
        val bytes = runCatching {
            file.inputStream().use { input ->
                val buffer = ByteArray(maxRead)
                var offset = 0
                while (offset < maxRead) {
                    val read = input.read(buffer, offset, maxRead - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset == buffer.size) buffer else buffer.copyOf(offset)
            }
        }.getOrNull() ?: return null
        return extractFamilyName(bytes)
    }

    fun extractFamilyName(bytes: ByteArray): String? {
        if (bytes.size < 16) return null
        val sfntOffset = resolveFirstFontOffset(bytes) ?: return null
        if (sfntOffset + 12 > bytes.size) return null

        val numTables = readUInt16(bytes, sfntOffset + 4)
        if (numTables <= 0 || numTables > 128) return null

        val tableDirStart = sfntOffset + 12
        var nameTableOffset = -1
        var nameTableLength = 0

        for (i in 0 until numTables) {
            val recordOffset = tableDirStart + i * 16
            if (recordOffset + 16 > bytes.size) break
            if (bytes[recordOffset] == 'n'.code.toByte() &&
                bytes[recordOffset + 1] == 'a'.code.toByte() &&
                bytes[recordOffset + 2] == 'm'.code.toByte() &&
                bytes[recordOffset + 3] == 'e'.code.toByte()
            ) {
                nameTableOffset = readUInt32(bytes, recordOffset + 8).toInt()
                nameTableLength = readUInt32(bytes, recordOffset + 12).toInt()
                break
            }
        }

        if (nameTableOffset < 0 || nameTableLength < 6 || nameTableOffset + 6 > bytes.size) {
            return null
        }

        val count = readUInt16(bytes, nameTableOffset + 2)
        val stringOffset = readUInt16(bytes, nameTableOffset + 4)
        val storageStart = nameTableOffset + stringOffset
        if (storageStart > bytes.size || count <= 0 || count > 512) return null

        var preferredTypographic: String? = null
        var preferredFamily: String? = null
        var macFamily: String? = null

        for (i in 0 until count) {
            val recOffset = nameTableOffset + 6 + i * 12
            if (recOffset + 12 > bytes.size) break
            val platformId = readUInt16(bytes, recOffset)
            val encodingId = readUInt16(bytes, recOffset + 2)
            val nameId = readUInt16(bytes, recOffset + 6)
            val length = readUInt16(bytes, recOffset + 8)
            val offset = readUInt16(bytes, recOffset + 10)

            if (nameId != 1 && nameId != 16) continue
            if (length <= 0 || storageStart + offset + length > bytes.size) continue

            val decoded = decodeNameRecord(bytes, storageStart + offset, length, platformId, encodingId)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: continue

            when (platformId) {
                3, 0 -> { // Windows or Unicode (UTF-16BE)
                    if (nameId == 16) preferredTypographic = decoded
                    else if (nameId == 1 && preferredFamily == null) preferredFamily = decoded
                }
                1 -> { // Macintosh Roman
                    if (nameId == 16 && preferredTypographic == null) preferredTypographic = decoded
                    else if (nameId == 1 && macFamily == null) macFamily = decoded
                }
            }
        }

        return preferredTypographic ?: preferredFamily ?: macFamily
    }

    private fun resolveFirstFontOffset(bytes: ByteArray): Int? {
        if (bytes.size < 16) return null
        return if (bytes[0] == 't'.code.toByte() &&
            bytes[1] == 't'.code.toByte() &&
            bytes[2] == 'c'.code.toByte() &&
            bytes[3] == 'f'.code.toByte()
        ) {
            val numFonts = readUInt32(bytes, 8)
            if (numFonts <= 0L) null else readUInt32(bytes, 12).toInt()
        } else {
            0
        }
    }

    private fun decodeNameRecord(
        bytes: ByteArray,
        start: Int,
        length: Int,
        platformId: Int,
        @Suppress("UNUSED_PARAMETER") encodingId: Int,
    ): String? {
        val raw = try {
            when (platformId) {
                0, 3 -> String(bytes, start, length, StandardCharsets.UTF_16BE)
                else -> String(bytes, start, length, StandardCharsets.ISO_8859_1)
            }
        } catch (_: Exception) {
            return null
        }
        return raw.replace("\u0000", "").trim()
    }

    private fun readUInt16(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readUInt32(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }
}
