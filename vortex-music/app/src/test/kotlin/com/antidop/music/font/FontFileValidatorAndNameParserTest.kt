package com.antidop.music.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class FontFileValidatorAndNameParserTest {

    @Test
    fun isValidFontHeaderAndSize_acceptsSfntHeadersWithinBounds() {
        val validSize = 48_000L
        assertTrue(FontFileValidator.isValidFontHeaderAndSize(byteArrayOf(0x00, 0x01, 0x00, 0x00), validSize))
        assertTrue(FontFileValidator.isValidFontHeaderAndSize("OTTO".toByteArray(Charsets.US_ASCII), validSize))
        assertTrue(FontFileValidator.isValidFontHeaderAndSize("true".toByteArray(Charsets.US_ASCII), validSize))
        assertTrue(FontFileValidator.isValidFontHeaderAndSize("ttcf".toByteArray(Charsets.US_ASCII), validSize))
    }

    @Test
    fun isValidFontHeaderAndSize_rejectsHtmlJsonWoffAndOutOfRangeSizes() {
        val validSize = 48_000L
        assertFalse(FontFileValidator.isValidFontHeaderAndSize("<htm".toByteArray(Charsets.US_ASCII), validSize))
        assertFalse(FontFileValidator.isValidFontHeaderAndSize("{err".toByteArray(Charsets.US_ASCII), validSize))
        assertFalse(FontFileValidator.isValidFontHeaderAndSize("[123".toByteArray(Charsets.US_ASCII), validSize))
        assertFalse(FontFileValidator.isValidFontHeaderAndSize("wOFF".toByteArray(Charsets.US_ASCII), validSize))
        assertFalse(FontFileValidator.isValidFontHeaderAndSize("wOF2".toByteArray(Charsets.US_ASCII), validSize))

        // Too small (< 1 KB) and too large (> 20 MB)
        assertFalse(FontFileValidator.isValidFontHeaderAndSize(byteArrayOf(0x00, 0x01, 0x00, 0x00), 512L))
        assertFalse(
            FontFileValidator.isValidFontHeaderAndSize(
                byteArrayOf(0x00, 0x01, 0x00, 0x00),
                FontFileValidator.MAX_FONT_SIZE_BYTES + 1L,
            ),
        )
    }

    @Test
    fun extractFamilyName_readsTypographicOrLegacyFamilyFromSfntNameTable() {
        val withTypographic = buildSyntheticSfntWithNames(
            listOf(
                1 to "Legacy Family",
                16 to "Antidop Display Pro",
            ),
        )
        assertEquals("Antidop Display Pro", FontNameTableParser.extractFamilyName(withTypographic))

        val legacyOnly = buildSyntheticSfntWithNames(
            listOf(
                1 to "Antidop Grotesque",
            ),
        )
        assertEquals("Antidop Grotesque", FontNameTableParser.extractFamilyName(legacyOnly))
    }

    @Test
    fun extractFamilyName_returnsNullForTruncatedOrNonFontData() {
        assertNull(FontNameTableParser.extractFamilyName(ByteArray(0)))
        assertNull(FontNameTableParser.extractFamilyName("<html>not a font</html>".toByteArray()))
        assertNull(FontNameTableParser.extractFamilyName(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x02)))
    }

    private fun buildSyntheticSfntWithNames(entries: List<Pair<Int, String>>): ByteArray {
        val stringBlob = ByteArrayOutputStream()
        val encoded = entries.map { (nameId, value) ->
            val bytes = value.toByteArray(StandardCharsets.UTF_16BE)
            val offset = stringBlob.size()
            stringBlob.write(bytes)
            Triple(nameId, offset, bytes.size)
        }
        val stringBytes = stringBlob.toByteArray()

        // 12-byte offset table + 1 table record (16 bytes) => 'name' starts at offset 28
        val nameTableStart = 12 + 16
        val nameHeaderSize = 6 + encoded.size * 12
        val nameTableLength = nameHeaderSize + stringBytes.size

        val out = ByteArrayOutputStream()
        // SFNT header: 0x00010000, numTables=1, searchRange/entrySelector/rangeShift=0
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x00))
        writeU16(out, 1)
        writeU16(out, 16)
        writeU16(out, 0)
        writeU16(out, 0)

        // Table directory entry for 'name'
        out.write("name".toByteArray(Charsets.US_ASCII))
        writeU32(out, 0L) // checksum
        writeU32(out, nameTableStart.toLong())
        writeU32(out, nameTableLength.toLong())

        // 'name' table header: format=0, count, stringOffset
        writeU16(out, 0)
        writeU16(out, encoded.size)
        writeU16(out, nameHeaderSize)

        // Name records (Platform 3 = Windows, Encoding 1 = Unicode BMP, Language 0x0409)
        for ((nameId, offset, length) in encoded) {
            writeU16(out, 3)
            writeU16(out, 1)
            writeU16(out, 0x0409)
            writeU16(out, nameId)
            writeU16(out, length)
            writeU16(out, offset)
        }

        out.write(stringBytes)
        return out.toByteArray()
    }

    private fun writeU16(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Long) {
        out.write(((value ushr 24) and 0xFF).toInt())
        out.write(((value ushr 16) and 0xFF).toInt())
        out.write(((value ushr 8) and 0xFF).toInt())
        out.write((value and 0xFF).toInt())
    }
}
