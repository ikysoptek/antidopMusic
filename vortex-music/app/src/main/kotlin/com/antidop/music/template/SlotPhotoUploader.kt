/*
 * Antidop Musik (C) 2026 - Unggahan foto slot template ke uploader publik.
 *
 * Kenapa ada jalur ini: memasang foto slot lewat callback file chooser
 * WebView (URI FileProvider berkas cache) masih gagal di HP pengguna walau
 * foto sudah dikonversi JPEG dan URI-nya terverifikasi bisa dibaca ulang.
 * Jalur pengganti yang diminta pengguna: foto hasil konversi yang sama
 * diunggah anonim (tanpa akun/key) ke Catbox, lalu halaman editor mengambil
 * URL publiknya sendiri (fetch -> blob -> File -> DataTransfer ke input
 * slot aktif), sehingga berkas yang diterima editor adalah File web biasa
 * persis seperti unggahan manual di browser.
 *
 * Urutan layanan: Catbox (utama, sesuai permintaan), litterbox (saudara
 * Catbox, berkas sementara 72 jam), uguu.se, tmpfiles, pixeldrain —
 * semuanya anonim tanpa key. 0x0.st sengaja tidak dipakai: unggahannya
 * dimatikan pemiliknya (terverifikasi 2026-12-24). Catatan: halaman
 * editor ber-COEP require-corp, jadi fetch URL hasil unggahan dari
 * halaman bisa tetap ditolak CORS/COEP walau unggahan native berhasil;
 * itu sebabnya jalur ini sekarang strategi TERAKHIR sesudah pemasangan
 * base64 lokal berlapis terverifikasi gagal, bukan jalur utama.
 *
 * Privasi: fungsi ini HANYA dipanggil sesudah pengguna sendiri memilih foto
 * untuk slot, dan hanya berkas pilihan itu yang diunggah. URL hasil unggahan
 * bersifat publik (siapa pun yang punya tautannya bisa membuka foto itu);
 * UI editor menyebutkannya saat unggahan berjalan.
 */
package com.antidop.music.template

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

internal object SlotPhotoUploader {

    /** Batas ukuran Catbox untuk unggahan anonim: 200 MB. */
    const val MAX_UPLOAD_BYTES = 200L * 1024 * 1024

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val MAX_RESPONSE_CHARS = 16 * 1024

    // UA browser Android generik: sebagian uploader menolak UA bawaan
    // HttpURLConnection/OkHttp untuk unggahan anonim.
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    class Uploaded(val url: String, val serviceLabel: String)

    sealed class Result {
        class Success(val uploaded: Uploaded) : Result()

        /** [reason] singkat untuk toast, mis. "Catbox HTTP 403". */
        class Failure(val reason: String) : Result()
    }

    private class Service(
        val label: String,
        val endpoint: String,
        val fileField: String,
        val extraFields: List<Pair<String, String>>,
        val parseUrl: (String) -> String?,
    )

    private val services = listOf(
        Service(
            label = "Catbox",
            endpoint = "https://catbox.moe/user/api.php",
            fileField = "fileToUpload",
            extraFields = listOf("reqtype" to "fileupload"),
        ) { body ->
            // Balasan sukses Catbox: URL polos https://files.catbox.moe/...
            body.trim().takeIf { it.startsWith("https://files.catbox.moe/") }
        },
        Service(
            label = "litterbox",
            endpoint = "https://litterbox.catbox.moe/resources/internals/api.php",
            fileField = "fileToUpload",
            extraFields = listOf("reqtype" to "fileupload", "time" to "72h"),
        ) { body ->
            // Balasan sukses litterbox: URL polos https://litter.catbox.moe/...
            body.trim().takeIf { it.startsWith("https://litter.catbox.moe/") }
        },
        Service(
            label = "uguu",
            endpoint = "https://uguu.se/upload.php",
            fileField = "files[]",
            extraFields = emptyList(),
        ) { body ->
            // Balasan: JSON files[0].url = https://a.uguu.se/<nama>.
            val url = runCatching {
                JSONObject(body).optJSONArray("files")
                    ?.optJSONObject(0)?.optString("url").orEmpty()
            }.getOrDefault("")
            url.takeIf { it.startsWith("https://") && it.contains(".uguu.se/") }
        },
        Service(
            label = "tmpfiles",
            endpoint = "https://tmpfiles.org/api/v1/upload",
            fileField = "file",
            extraFields = emptyList(),
        ) { body ->
            // Balasan: JSON data.url = https://tmpfiles.org/<id>/<nama>;
            // berkas mentahnya di https://tmpfiles.org/dl/<id>/<nama>.
            val url = runCatching {
                JSONObject(body).optJSONObject("data")?.optString("url").orEmpty()
            }.getOrDefault("")
            url.takeIf { it.startsWith("https://tmpfiles.org/") }
                ?.replaceFirst("https://tmpfiles.org/", "https://tmpfiles.org/dl/")
        },
        Service(
            label = "pixeldrain",
            endpoint = "https://pixeldrain.com/api/file",
            fileField = "file",
            extraFields = emptyList(),
        ) { body ->
            // Balasan: JSON success + id; berkas di /api/file/<id>.
            val json = runCatching { JSONObject(body) }.getOrNull()
            val id = json?.optString("id").orEmpty()
            if (json?.optBoolean("success") == true &&
                id.matches(Regex("[A-Za-z0-9_-]+"))
            ) {
                "https://pixeldrain.com/api/file/$id"
            } else {
                null
            }
        },
    )

    /**
     * Unggah [file] (foto slot hasil konversi) ke layanan pertama yang
     * berhasil. [onProgress] dipanggil dari thread IO dengan label layanan
     * dan persen terkirim (0-100); pemanggil yang memindahkannya ke UI.
     * Tidak melempar kecuali pembatalan coroutine.
     */
    suspend fun upload(
        file: File,
        mime: String,
        onProgress: (serviceLabel: String, percent: Int) -> Unit,
    ): Result {
        if (!file.isFile || file.length() <= 0L) {
            return Result.Failure("berkas foto kosong")
        }
        if (file.length() > MAX_UPLOAD_BYTES) {
            return Result.Failure("foto melebihi batas 200 MB Catbox")
        }
        val reasons = mutableListOf<String>()
        for (service in services) {
            coroutineContext.ensureActive()
            try {
                val url = withContext(Dispatchers.IO) {
                    uploadTo(service, file, mime) { percent ->
                        onProgress(service.label, percent)
                    }
                }
                return Result.Success(Uploaded(url, service.label))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reasons += "${service.label}: ${shortReason(e)}"
            }
        }
        val summary = if (reasons.isEmpty()) {
            "tidak ada layanan unggahan yang merespons"
        } else {
            reasons.joinToString("; ")
        }
        return Result.Failure(summary)
    }

    private fun shortReason(e: Exception): String {
        val msg = e.message?.trim().orEmpty()
        return when {
            msg.isNotEmpty() -> msg.take(70)
            else -> e.javaClass.simpleName
        }
    }

    /**
     * Satu percobaan multipart/form-data manual lewat HttpURLConnection
     * (tanpa dependensi baru), streaming per potongan supaya progres nyata
     * dan berkas besar tidak dimuat utuh ke memori. Mengembalikan URL publik
     * atau melempar Exception berpesan singkat.
     */
    private fun uploadTo(
        service: Service,
        file: File,
        mime: String,
        onPercent: (Int) -> Unit,
    ): String {
        val boundary = "----AntidopSlot" + UUID.randomUUID().toString().replace("-", "")
        val safeName = file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "slot.jpg" }
        val head = StringBuilder()
        for ((name, value) in service.extraFields) {
            head.append("--").append(boundary).append("\r\n")
            head.append("Content-Disposition: form-data; name=\"")
                .append(name).append("\"\r\n\r\n")
            head.append(value).append("\r\n")
        }
        head.append("--").append(boundary).append("\r\n")
        head.append("Content-Disposition: form-data; name=\"")
            .append(service.fileField).append("\"; filename=\"")
            .append(safeName).append("\"\r\n")
        head.append("Content-Type: ").append(mime.ifBlank { "image/jpeg" })
            .append("\r\n\r\n")
        val headBytes = head.toString().toByteArray(Charsets.UTF_8)
        val tailBytes = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val total = headBytes.size + file.length() + tailBytes.size

        val connection = (URL(service.endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            useCaches = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "*/*")
            setRequestProperty(
                "Content-Type", "multipart/form-data; boundary=$boundary",
            )
            setFixedLengthStreamingMode(total)
        }
        try {
            onPercent(0)
            connection.outputStream.use { out ->
                out.write(headBytes)
                var sent = headBytes.size.toLong()
                file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        sent += read
                        onPercent(((sent * 100) / total).toInt().coerceIn(0, 99))
                    }
                }
                out.write(tailBytes)
                out.flush()
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.use { input ->
                val bytes = input.readBytes()
                String(
                    bytes, 0, minOf(bytes.size, MAX_RESPONSE_CHARS),
                    Charsets.UTF_8,
                )
            }.orEmpty()
            if (code !in 200..299) {
                val snippet = body.trim().replace(Regex("\\s+"), " ").take(60)
                error(if (snippet.isEmpty()) "HTTP $code" else "HTTP $code $snippet")
            }
            val url = service.parseUrl(body)
                ?: error(
                    "balasan tidak dikenal: " +
                        body.trim().replace(Regex("\\s+"), " ").take(60)
                )
            onPercent(100)
            return url
        } finally {
            connection.disconnect()
        }
    }
}
