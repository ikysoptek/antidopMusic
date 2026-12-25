/*
 * Antidop Musik (C) 2026 - Layar editor Template dalam aplikasi.
 *
 * Render/export template tidak punya endpoint server-side (job hanya schema
 * slot/teks); prosesnya berjalan di halaman
 * editor situsnya (WebCodecs/WASM di halaman web). Halaman itu disematkan di
 * WebView layar ini — header aplikasi sendiri, tanpa address bar, tidak
 * keluar ke browser eksternal. Cookie berbagi CookieManager proses yang
 * sama dengan sesi tersembunyi TemplateWebSession, dan UA dibiarkan bawaan
 * WebView agar identik dengan sesi tersebut.
 *
 * Slot foto/video: WebChromeClient.onShowFileChooser -> ActivityResult.
 * Hasil picker TIDAK diteruskan mentah ke WebView (proxy URI Photo Picker
 * last_modified-nya tidak konsisten -> Chromium menolak ERR_UPLOAD_FILE_CHANGED).
 * Foto JPEG/PNG/WebP tanpa rotasi EXIF disalin apa adanya pada resolusi
 * asli (tanpa downscale/kompresi ulang); konversi hanya untuk rotasi EXIF,
 * format yang tidak dibaca Chromium (HEIC dsb.), atau accept halaman yang
 * memaksa format lain — itu pun sisi terpanjang maks 4096px kualitas JPEG
 * 100. Konversi yang gagal beralih diam-diam ke berkas asli; pesan error
 * hanya muncul bila semua jalur benar-benar gagal terverifikasi. Video
 * disalin apa adanya, diserahkan URI FileProvider terverifikasi lewat
 * callback chooser.
 * Foto TIDAK lagi lewat callback/unggahan dulu: struktur editor terverifikasi
 * dari bundle player.js situs (satu input #file dengan onchange closure per
 * slot, tile .tile[data-slot-key] ber-ondrop asli, state di
 * window.__templateviralPlayer). Foto dikirim base64 chunked ke hook halaman
 * yang memasang berlapis — DataTransfer ke #file, drop ke tile terakhir
 * diklik, paste — dan tiap strategi diverifikasi slot benar-benar berubah
 * (state.files/tile filled/src blob baru) sebelum lanjut; unggahan publik
 * (Catbox dkk, SlotPhotoUploader) hanya strategi terakhir karena fetch
 * lintas origin dari halaman ber-COEP gampang ditolak. Tahap-tahap itu
 * hanya dicatat senyap ke logcat, tidak ditampilkan di UI.
 * Kualitas export: hook halaman menaikkan lantai devicePixelRatio ke 3
 * (hanya menaikkan, tidak pernah menurunkan), memilih opsi
 * resolusi/kualitas tertinggi pada kontrol export halaman bila ada,
 * menaikkan bitrate VideoEncoder/MediaRecorder halaman ke lantai kualitas
 * tinggi, dan memaksa kualitas 1 pada toBlob/toDataURL/convertToBlob.
 * Hasil Export: DownloadListener untuk http(s) (DownloadManager) dan
 * jembatan JS untuk blob:/data: (klik <a download> dicegat, isi blob
 * di-fetch di halaman lalu dikirim per potongan base64 ke Kotlin dan
 * disimpan byte-per-byte ke Galeri/Downloads lewat MediaStore, tanpa
 * kompresi ulang).
 */
package com.antidop.music.ui.screens.template

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.SlotPhotoUploader
import com.antidop.music.template.TemplateBrowserIdentity
import com.antidop.music.template.TemplateViralScraper
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val TEMPLATE_HOST = "templateviral.web.id"
private const val DOWNLOAD_BRIDGE = "AntidopEditorDownload"
private const val MAX_EXPORT_BYTES = 600L * 1024 * 1024
private const val SLOT_COPY_DIR = "template-editor-slots"

private const val LOG_TAG = "AntidopTemplate"

/**
 * Batas jalur KONVERSI foto slot saja (rotasi EXIF / HEIC / accept memaksa
 * format lain): sisi terpanjang maks 4096px, kualitas JPEG 100. Foto
 * JPEG/PNG/WebP tanpa rotasi tidak lewat sini sama sekali — berkas aslinya
 * disalin byte-per-byte pada resolusi asli, tanpa batas ini. 4096 jauh di
 * atas kanvas template 1080/1440 sehingga crop/zoom slot tetap tajam,
 * sementara decode bitmap hasil konversi masih aman dari OOM.
 */
private const val SLOT_IMAGE_MAX_SIDE = 4096
private const val SLOT_JPEG_QUALITY = 100

/** Penjaga memori decode jalur konversi: bitmap sumber maks ~16,7 MP. */
private const val SLOT_DECODE_MAX_PIXELS = 16_777_216L

/** ID template dari URL halaman /t/<id>, null bila bukan URL template. */
internal fun templateIdFromUrl(url: String): String? =
    Regex("""/t/(\d+)""").find(url)?.groupValues?.get(1)

/**
 * Route editor dalam aplikasi. Judul asli ikut dibawa (parameter antidop_title,
 * dibuang sebelum URL dimuat WebView) supaya header langsung benar tanpa
 * menunggu fetch detail lagi.
 */
internal fun templateEditorRoute(pageUrl: String, title: String): String {
    val full = if (title.isBlank()) pageUrl else {
        pageUrl + (if (pageUrl.contains('?')) "&" else "?") +
            "antidop_title=" + URLEncoder.encode(title, "UTF-8")
    }
    return "template_web/" + URLEncoder.encode(full, "UTF-8")
}

private class WebViewHolder { var webView: WebView? = null }

/** Keadaan overlay unggahan foto slot ke Catbox/cadangan. */
private class UploadUi(
    val serviceLabel: String,
    val percent: Int,
    val index: Int,
    val total: Int,
)

/**
 * Foto yang sedang dipasang ke slot + tahapnya: 0 = base64 lokal berlapis
 * di halaman (DataTransfer/drop/paste, terverifikasi), 1 = strategi
 * terakhir URL unggahan publik. Kegagalan tahap 0 yang terverifikasi
 * (bukan sekadar error) baru memicu unggahan.
 */
private class InjectFallbackHolder {
    var pending: List<PreparedSlotMedia>? = null
    var stage: Int = 0
}
private class FileChooserHolder {
    var callback: ValueCallback<Array<Uri>>? = null

    /** Accept ternormalisasi dari input file halaman (untuk format hasil konversi). */
    var acceptTypes: List<String> = emptyList()

    /** Salinan cache media slot sesi ini; jangan dihapus selama editor hidup
     *  (halaman bisa membaca ulang berkasnya saat export). */
    val copiedFiles = mutableListOf<File>()
}

@Composable
internal fun TemplateEditorScreen(navController: NavController, startUrl: String) {
    val context = LocalContext.current
    val templateId = remember(startUrl) { templateIdFromUrl(startUrl) }
    val loadUrl = remember(startUrl) {
        templateId?.let { "${TemplateViralScraper.BASE}/t/$it" }
            ?: TemplateViralScraper.BASE_URL
    }
    val passedTitle = remember(startUrl) {
        runCatching { Uri.parse(startUrl).getQueryParameter("antidop_title") }
            .getOrNull()?.trim().orEmpty()
    }
    // State yang disentuh callback WebView/bridge disimpan sebagai holder
    // eksplisit agar lambda factory (sekali jalan) selalu melihat nilai kini.
    val titleState = remember(startUrl) { mutableStateOf(passedTitle) }
    val progressState = remember { mutableIntStateOf(0) }
    val loadedState = remember { mutableStateOf(false) }
    val errorState = remember { mutableStateOf<String?>(null) }
    val savingState = remember { mutableStateOf(false) }
    val preparingState = remember { mutableStateOf(false) }
    val uploadState = remember { mutableStateOf<UploadUi?>(null) }
    val injectFallback = remember { InjectFallbackHolder() }
    // Catatan tahap slot/export hanya ke logcat, senyap: tidak ada panel
    // diagnostik di UI dan tidak ada toast tahap. Pengguna hanya melihat
    // hasil akhir (slot terisi / export tersimpan) atau error total.
    val addDiag: (String) -> Unit = remember {
        { line -> Log.d(LOG_TAG, line) }
    }
    var webGeneration by remember { mutableIntStateOf(0) }
    val holder = remember { WebViewHolder() }
    val fileChooser = remember { FileChooserHolder() }
    val scope = rememberCoroutineScope()
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    val downloadBridge = remember {
        TemplateDownloadBridge(
            context.applicationContext,
            onBusy = { busy -> savingState.value = busy },
            onMessage = { msg ->
                Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
            },
            onSlotMessage = { msg, ok ->
                addDiag(if (ok) "hasil: $msg" else "hasil GAGAL: $msg")
                // Sukses terlihat dari slot yang terisi; toast hanya untuk
                // kegagalan total jalur ini.
                if (!ok) {
                    Toast.makeText(
                        context.applicationContext, msg, Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onDiag = addDiag,
            onInjectResult = { ok, msg ->
                if (ok) {
                    injectFallback.pending = null
                    injectFallback.stage = 0
                    addDiag("hasil: foto terpasang terverifikasi ($msg)")
                } else if (injectFallback.stage == 0 &&
                    injectFallback.pending != null
                ) {
                    // Semua strategi lokal gagal terverifikasi: strategi
                    // terakhir unggah publik lalu halaman fetch URL-nya.
                    injectFallback.stage = 1
                    val pending = injectFallback.pending!!
                    addDiag("strategi lokal gagal ($msg); coba unggah publik")
                    scope.launch {
                        val uploaded = mutableListOf<SlotPhotoUploader.Uploaded>()
                        var failure: String? = null
                        for ((index, media) in pending.withIndex()) {
                            val file = media.file
                            if (file == null) {
                                failure = "berkas foto hilang"
                                break
                            }
                            uploadState.value =
                                UploadUi("Catbox", 0, index + 1, pending.size)
                            when (val result = SlotPhotoUploader.upload(
                                file, media.mime,
                            ) { service, percent ->
                                uploadState.value =
                                    UploadUi(service, percent, index + 1, pending.size)
                            }) {
                                is SlotPhotoUploader.Result.Success -> {
                                    uploaded += result.uploaded
                                    addDiag(
                                        "upload OK ${result.uploaded.serviceLabel}",
                                    )
                                }
                                is SlotPhotoUploader.Result.Failure -> {
                                    failure = result.reason
                                    break
                                }
                            }
                        }
                        uploadState.value = null
                        if (failure == null && uploaded.isNotEmpty()) {
                            injectUploadedPhotos(holder, uploaded, pending)
                        } else {
                            injectFallback.pending = null
                            injectFallback.stage = 0
                            addDiag("upload GAGAL: $failure")
                            Toast.makeText(
                                context.applicationContext,
                                "Foto gagal dipasang ke slot. " +
                                    "Ketuk slot dan pilih lagi.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                } else {
                    injectFallback.pending = null
                    injectFallback.stage = 0
                    addDiag("hasil GAGAL semua strategi: $msg")
                    Toast.makeText(
                        context.applicationContext,
                        "Foto gagal dipasang ke slot. " +
                            "Ketuk slot dan pilih lagi.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    // Salinan slot sesi editor sebelumnya sudah tidak dirujuk halaman mana
    // pun; bersihkan agar cache tidak menumpuk (snapshot saja, bukan berkas
    // yang mungkin baru dibuat sesi ini).
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching {
                // Hanya yang lama (>6 jam, sisa crash): berkas sesi ini yang
                // baru dibuat tidak mungkin ikut terhapus balapan.
                val cutoff = System.currentTimeMillis() - 6 * 60 * 60 * 1000L
                File(context.cacheDir, SLOT_COPY_DIR).listFiles()
                    ?.filter { it.lastModified() < cutoff }
                    ?.forEach { it.delete() }
            }
        }
    }

    // Judul asli bila tidak dibawa route (mis. dari keadaan error detail).
    LaunchedEffect(templateId) {
        if (titleState.value.isBlank() && templateId != null) {
            TemplateViralScraper.init(context)
            val fetched = runCatching { TemplateViralScraper.detail(templateId) }
                .getOrNull()?.item?.title?.trim().orEmpty()
            if (fetched.isNotEmpty() && titleState.value.isBlank()) titleState.value = fetched
        }
    }

    // Penangan hasil pilihan berkas, dipakai semua launcher di bawah.
    // SELALU catat hasil picker apa pun keadaannya. Bukti video
    // pengguna: "chooser dibuka" berulang, slot tetap 0/3, dan TIDAK
    // ada log sesudah picker. Dua jalur senyap lama: callback null
    // (komposisi/activity dibuat ulang saat picker terbuka) membuang
    // hasil diam-diam, dan parseResult kosong (intent */* +
    // EXTRA_MIME_TYPES membuka DocumentsUI/galeri OEM yang hasilnya
    // cancel/EXTRA_STREAM, tidak terbaca parseResult). Sekarang:
    // accept media memakai kontrak Photo Picker sistem (Uri langsung,
    // tanpa parseResult), ekstraksi manual menutup varian OEM, dan
    // hasil yatim tanpa callback tetap dipasang via injeksi lokal.
    fun handlePicked(pickedUris: List<Uri>, sourceLabel: String) {
        val cb = fileChooser.callback
        val orphanPicked = pickedUris
        addDiag(
            "hasil picker: $sourceLabel " +
                "berkas=${orphanPicked.size} " +
                "callback=${if (cb != null) "ada" else "NULL"}",
        )
        if (cb == null) {
            if (orphanPicked.isNotEmpty()) {
                addDiag("callback hilang; foto tetap dipasang via injeksi lokal")
                preparingState.value = true
                val accepts = fileChooser.acceptTypes
                scope.launch {
                    val prepared = withContext(Dispatchers.IO) {
                        orphanPicked.mapNotNull { uri ->
                            runCatching {
                                preparePickedMedia(
                                    context.applicationContext, uri,
                                    fileChooser, accepts,
                                )
                            }.getOrNull()
                        }
                    }
                    preparingState.value = false
                    prepared.forEach { media ->
                        addDiag(
                            "siap (yatim): ${media.file?.name ?: media.uri.lastPathSegment} " +
                                "${media.file?.length() ?: -1} B ${media.mime} " +
                                "image=${media.isImage} video=${media.isVideo}",
                        )
                    }
                    val photos = prepared.filter { it.isImage && it.file != null }
                    if (photos.isNotEmpty()) {
                        holder.webView?.onResume()
                        injectFallback.pending = photos
                        injectFallback.stage = 0
                        sendBase64Install(holder, photos, addDiag)
                    } else {
                        addDiag("hasil yatim bukan foto; tidak bisa dipasang tanpa callback")
                        Toast.makeText(
                            context,
                            "Berkas pilihan tidak bisa dipasang, ketuk slot dan pilih lagi",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        } else {
            val picked = pickedUris
            if (picked.isEmpty()) {
                addDiag("picker batal/tanpa berkas ($sourceLabel)")
                // Batal / tidak ada pilihan: selesaikan callback dengan null
                // agar input file halaman tidak menggantung.
                fileChooser.callback = null
                cb.onReceiveValue(null)
            } else {
                // Siapkan di IO (salin/konversi foto / salin video bisa
                // besar; jangan blokir main thread). Foto dipasang LOKAL
                // dari base64 berlapis terverifikasi di halaman
                // (SLOT_HOOK_JS: DataTransfer ke #file -> drop tile ->
                // paste, tiap langkah dibuktikan slot berubah); unggahan
                // publik hanya strategi terakhir bila semua itu gagal
                // terverifikasi. Video tetap callback URI lokal. Kegagalan
                // satu jalur persiapan beralih diam-diam ke jalur berikut
                // (berkas asli); tidak ada toast peringatan di tengah jalan
                // — error hanya bila verifikasi akhir membuktikan slot
                // tidak berubah.
                preparingState.value = true
                addDiag("file dipilih: ${picked.size} berkas")
                val accepts = fileChooser.acceptTypes
                scope.launch {
                    val prepared: List<PreparedSlotMedia> = try {
                        withContext(Dispatchers.IO) {
                            picked.map { uri ->
                                try {
                                    preparePickedMedia(
                                        context.applicationContext, uri, fileChooser, accepts,
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: OutOfMemoryError) {
                                    addDiag("persiapan OOM; URI asli dicoba")
                                    PreparedSlotMedia(uri, null, "", false, false)
                                } catch (e: Exception) {
                                    addDiag(
                                        "persiapan gagal (${e.javaClass.simpleName}); " +
                                            "URI asli dicoba",
                                    )
                                    PreparedSlotMedia(uri, null, "", false, false)
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        preparingState.value = false
                        uploadState.value = null
                        throw e
                    } catch (e: Exception) {
                        picked.map { PreparedSlotMedia(it, null, "", false, false) }
                    }
                    preparingState.value = false
                    prepared.forEach { media ->
                        addDiag(
                            "siap: ${media.file?.name ?: media.uri.lastPathSegment} " +
                                "${media.file?.length() ?: -1} B ${media.mime} " +
                                "image=${media.isImage} video=${media.isVideo}",
                        )
                    }

                    // Hanya serahkan bila callback ini masih yang aktif
                    // (belum dibatalkan permintaan baru / layar ditutup).
                    if (fileChooser.callback === cb) {
                        fileChooser.callback = null
                        // Pastikan halaman tidak dalam keadaan ter-pause
                        // saat menerima hasil chooser / suntikan.
                        holder.webView?.onResume()
                        val allPhotos = prepared.isNotEmpty() &&
                            prepared.all { it.isImage && it.file != null }
                        if (allPhotos) {
                            // Tutup chooser dulu (null), baru pasang dari
                            // base64 sesudah peristiwa cancel-nya lewat,
                            // supaya berkas suntikan tidak ikut terhapus.
                            cb.onReceiveValue(null)
                            injectFallback.pending = prepared
                            injectFallback.stage = 0
                            sendBase64Install(holder, prepared, addDiag)
                        } else {
                            addDiag("jalur callback URI lokal (video/campuran)")
                            val sentAt = System.currentTimeMillis()
                            cb.onReceiveValue(prepared.map { it.uri }.toTypedArray())
                            // Sukses tidak diklaim di sini: hook JS
                            // membuktikan slot berubah, lalu lapor lewat
                            // jembatan; pemeriksa ini hanya jaring pengaman
                            // bila change tidak pernah sampai halaman.
                            scheduleSlotResponseCheck(
                                holder, sentAt, context.applicationContext, addDiag,
                            )
                        }
                    } else {
                        addDiag("callback chooser sudah tidak aktif; hasil dibuang")
                    }
                }
            }
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Ekstraksi manual: parseResult + data.data + clipData +
        // EXTRA_STREAM (varian return galeri/file-manager OEM).
        val uris = linkedSetOf<Uri>()
        WebChromeClient.FileChooserParams
            .parseResult(result.resultCode, result.data)
            ?.forEach { uris += it }
        result.data?.data?.let { uris += it }
        result.data?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris += it }
            }
        }
        @Suppress("DEPRECATION")
        when (val stream = result.data?.extras?.get(Intent.EXTRA_STREAM)) {
            is Uri -> uris += stream
            is ArrayList<*> -> stream.forEach { if (it is Uri) uris += it }
            else -> Unit
        }
        handlePicked(uris.toList(), "code=${result.resultCode}")
    }
    // Photo Picker sistem untuk accept media: Uri hasil langsung,
    // tidak ada resultCode/parseResult/EXTRA_STREAM yang bisa salah.
    val pickSingleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handlePicked(listOfNotNull(uri), "photoPicker")
    }
    val pickMultipleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        handlePicked(uris, "photoPickerMulti")
    }

    BackHandler {
        val wv = holder.webView
        if (wv != null && wv.canGoBack()) wv.goBack() else navController.popBackStack()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // Picker terbuka membuat activity pause; WebView jangan ikut
                // di-pause selama callback chooser menunggu, agar hasil
                // pilihan tidak disampaikan ke halaman yang tertidur.
                Lifecycle.Event.ON_PAUSE ->
                    if (fileChooser.callback == null) holder.webView?.onPause()
                Lifecycle.Event.ON_RESUME -> {
                    holder.webView?.onResume()
                    if (fileChooser.callback != null) {
                        addDiag("resume: callback chooser masih menunggu hasil picker")
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            fileChooser.callback?.onReceiveValue(null)
            fileChooser.callback = null
            downloadBridge.cancel()
            holder.webView?.apply {
                stopLoading()
                webChromeClient = null
                setDownloadListener(null)
                removeJavascriptInterface(DOWNLOAD_BRIDGE)
                destroy()
            }
            holder.webView = null
            synchronized(fileChooser.copiedFiles) {
                fileChooser.copiedFiles.forEach { runCatching { it.delete() } }
                fileChooser.copiedFiles.clear()
            }
        }
    }

    fun retry() {
        errorState.value = null
        loadedState.value = false
        progressState.intValue = 0
        val wv = holder.webView
        if (wv != null) wv.reload() else webGeneration++
    }

    Column(Modifier.fillMaxSize().background(Tpl.Bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                    .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                    .clickable { navController.popBackStack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack, "Kembali",
                    tint = Tpl.Paper, modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                TplLabel("Antidop Template — Editor", color = Tpl.Red)
                Text(
                    titleState.value.ifBlank { "Antidop Template" },
                    color = Tpl.Paper, fontSize = 17.sp, fontWeight = FontWeight.Black,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(4.dp))
                    .background(Tpl.Panel).border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                    .clickable { retry() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Refresh, "Muat ulang editor",
                    tint = Tpl.Paper, modifier = Modifier.size(19.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Tpl.Red))
        val progress = progressState.intValue
        if (progress in 1..99 && errorState.value == null) {
            LinearProgressIndicator(
                progress = { progress / 100f }, color = Tpl.Lime, trackColor = Tpl.Panel,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
        }

        Box(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = bottomPad)
        ) {
            key(webGeneration) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(0xFF0A0A0C.toInt())
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                loadsImagesAutomatically = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = false
                                displayZoomControls = false
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                allowFileAccess = false
                                // Isi slot dari pemilih berkas (content://).
                                allowContentAccess = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                            }
                            // Identitas Chrome reguler + allowlist
                            // cross-origin-isolated (preview CapCut butuh
                            // SharedArrayBuffer; tanpa ini halaman menolak
                            // dengan "needs your phone's regular browser /
                            // Open in Chrome"). Sama persis dengan sesi
                            // tersembunyi Finder. Lihat TemplateBrowserIdentity.
                            TemplateBrowserIdentity.apply(this)
                            runCatching {
                                val cookies = CookieManager.getInstance()
                                cookies.setAcceptCookie(true)
                                cookies.setAcceptThirdPartyCookies(this, true)
                            }
                            addJavascriptInterface(downloadBridge, DOWNLOAD_BRIDGE)
                            webViewClient = object : WebViewClient() {
                                // KRITIS thread: shouldInterceptRequest
                                // berjalan di thread IO, BUKAN main thread.
                                // Menyentuh view di sini (mis.
                                // settings/UA dari view) melempar
                                // "A WebView method was called on thread
                                // ..." dan crash (build #97). UA + flag COI
                                // sudah ditangkap TemplateBrowserIdentity
                                // .apply(this) di main thread saat WebView
                                // dibuat di atas; intercept hanya membaca
                                // variabel volatile itu + request. Seluruh
                                // badan runCatching: gagal -> null (muat
                                // normal tanpa header DIP), tidak crash.
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? =
                                    runCatching {
                                        TemplateBrowserIdentity
                                            .interceptDocument(request)
                                    }.getOrNull()

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val url = request.url ?: return true
                                    val scheme = url.scheme?.lowercase().orEmpty()
                                    if (scheme == "blob" || scheme == "data") {
                                        // Export yang menavigasi ke blob:/data:
                                        // simpan lewat jembatan, jangan navigasi.
                                        saveBlobInPage(view, url.toString(), "", context)
                                        return true
                                    }
                                    if (!request.isForMainFrame) return false
                                    val host = url.host.orEmpty()
                                    if ((scheme == "https" || scheme == "http") &&
                                        (host == TEMPLATE_HOST || host.endsWith(".$TEMPLATE_HOST"))
                                    ) {
                                        return false
                                    }
                                    Toast.makeText(
                                        context,
                                        "Tautan luar tidak dibuka dari editor",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return true
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    if (isTemplateHost(url)) errorState.value = null
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (!isTemplateHost(url)) return
                                    loadedState.value = true
                                    progressState.intValue = 100
                                    view.evaluateJavascript(EXPORT_QUALITY_JS, null)
                                    view.evaluateJavascript(DOWNLOAD_HOOK_JS, null)
                                    view.evaluateJavascript(SLOT_HOOK_JS, null)
                                    runCatching { CookieManager.getInstance().flush() }
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    errorState.value =
                                        "Editor tidak bisa dimuat. Periksa koneksi internetmu lalu coba lagi."
                                }

                                override fun onReceivedHttpError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    errorResponse: WebResourceResponse,
                                ) {
                                    if (!request.isForMainFrame) return
                                    if (errorResponse.statusCode >= 400) {
                                        errorState.value =
                                            "Server template menolak membuka editor. Coba lagi sebentar lagi."
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail,
                                ): Boolean {
                                    if (holder.webView === view) holder.webView = null
                                    errorState.value =
                                        "Editor berhenti karena kehabisan memori. Buka lagi untuk melanjutkan."
                                    runCatching { view.destroy() }
                                    return true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progressState.intValue = newProgress
                                }

                                override fun onReceivedTitle(view: WebView, title: String?) {
                                    if (titleState.value.isNotBlank()) return
                                    val clean = cleanSiteTitle(title)
                                    if (clean.isNotEmpty()) titleState.value = clean
                                }

                                override fun onShowFileChooser(
                                    view: WebView,
                                    callback: ValueCallback<Array<Uri>>?,
                                    params: FileChooserParams?,
                                ): Boolean {
                                    if (callback == null) return false
                                    // Callback lama yang belum selesai dibatalkan
                                    // dulu; holder di-remember sehingga callback
                                    // stabil melewati recomposition & picker.
                                    fileChooser.callback?.onReceiveValue(null)
                                    fileChooser.callback = callback
                                    fileChooser.acceptTypes = normalizeAcceptTypes(params)
                                    addDiag(
                                        "chooser native dibuka: accept=" +
                                            fileChooser.acceptTypes.joinToString(",")
                                                .ifBlank { "(kosong)" } +
                                            " mode=" + (params?.mode ?: -1),
                                    )
                                    return try {
                                        val accepts = fileChooser.acceptTypes
                                        val mediaOnly = accepts.isNotEmpty() &&
                                            accepts.all {
                                                it == "*/*" || it.startsWith("image/") ||
                                                    it.startsWith("video/")
                                            }
                                        if (mediaOnly) {
                                            val hasImage = accepts.any {
                                                it == "*/*" || it.startsWith("image/")
                                            }
                                            val hasVideo = accepts.any {
                                                it == "*/*" || it.startsWith("video/")
                                            }
                                            val request = PickVisualMediaRequest(
                                                when {
                                                    hasImage && hasVideo ->
                                                        ActivityResultContracts
                                                            .PickVisualMedia.ImageAndVideo
                                                    hasVideo ->
                                                        ActivityResultContracts
                                                            .PickVisualMedia.VideoOnly
                                                    else ->
                                                        ActivityResultContracts
                                                            .PickVisualMedia.ImageOnly
                                                }
                                            )
                                            if (params?.mode ==
                                                WebChromeClient.FileChooserParams
                                                    .MODE_OPEN_MULTIPLE
                                            ) {
                                                pickMultipleLauncher.launch(request)
                                            } else {
                                                pickSingleLauncher.launch(request)
                                            }
                                            addDiag("photo picker sistem dibuka")
                                        } else {
                                            fileLauncher.launch(
                                                buildFileChooserIntent(params)
                                            )
                                        }
                                        true
                                    } catch (e: Exception) {
                                        addDiag("chooser gagal dibuka: ${e.message}")
                                        if (fileChooser.callback === callback) {
                                            fileChooser.callback = null
                                        }
                                        callback.onReceiveValue(null)
                                        Toast.makeText(
                                            context,
                                            "Tidak ada aplikasi untuk memilih foto/video",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        true
                                    }
                                }

                                override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                                    // Kamera/mikrofon tidak dipakai editor ini;
                                    // slot diisi lewat pemilih berkas.
                                    request.deny()
                                }
                            }
                            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                handleEditorDownload(
                                    context = context,
                                    webView = holder.webView,
                                    url = url,
                                    userAgent = userAgent,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimeType,
                                )
                            }
                            holder.webView = this
                            loadUrl(loadUrl)
                        }
                    },
                )
            }

            val error = errorState.value
            when {
                error != null -> Column(
                    Modifier.fillMaxSize().background(Tpl.Bg).padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = Tpl.Red, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Editor tidak bisa dibuka", color = Tpl.Paper,
                        fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(error, color = Tpl.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    Spacer(Modifier.height(16.dp))
                    TplButton("Coba lagi", modifier = Modifier.fillMaxWidth()) { retry() }
                    Spacer(Modifier.height(8.dp))
                    TplButton("Kembali", filled = false, modifier = Modifier.fillMaxWidth()) {
                        navController.popBackStack()
                    }
                }
                !loadedState.value -> Column(
                    Modifier.fillMaxSize().background(Tpl.Bg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = Tpl.Red)
                    Spacer(Modifier.height(12.dp))
                    TplLabel("Membuka editor…")
                }
            }

            if (savingState.value) {
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(16.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Tpl.Panel)
                        .border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = Tpl.Lime, modifier = Modifier.size(16.dp), strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Menyimpan hasil export…", color = Tpl.Paper,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }

            val upload = uploadState.value
            if (preparingState.value || upload != null) {
                // Umpan balik visual + blokir sentuhan selama media pilihan
                // disiapkan, diunggah, dan dipasang; preview slot diperbarui
                // halaman editor begitu berkasnya sampai ke input slot.
                Box(
                    Modifier.fillMaxSize().background(Tpl.Bg.copy(alpha = 0.55f))
                        .clickable { },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.clip(RoundedCornerShape(4.dp)).background(Tpl.Panel)
                            .border(1.dp, Tpl.Line, RoundedCornerShape(4.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = Tpl.Lime, modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (upload != null) {
                                    val count = if (upload.total > 1) {
                                        " (${upload.index}/${upload.total})"
                                    } else {
                                        ""
                                    }
                                    "Mengunggah foto ke ${upload.serviceLabel}… " +
                                        "${upload.percent}%$count"
                                } else {
                                    "Menyiapkan foto/video untuk slot…"
                                },
                                color = Tpl.Paper,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        if (upload != null) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (upload?.percent ?: 0) / 100f },
                                color = Tpl.Lime, trackColor = Tpl.Bg,
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "URL hasil unggahan bersifat publik.",
                                color = Tpl.Muted, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Accept input file halaman dinormalisasi ke daftar mime: accept bisa berupa
 * mime (pola "image/" diikuti bintang), gabungan koma, atau ekstensi
 * (".jpg") yang diterjemahkan ke mime-nya.
 */
private fun normalizeAcceptTypes(
    params: WebChromeClient.FileChooserParams?,
): List<String> = params?.acceptTypes.orEmpty()
    .flatMap { it.split(',') }
    .map { it.trim().lowercase(Locale.US) }
    .filter { it.isNotEmpty() }
    .map { accept ->
        if (accept.startsWith(".")) {
            MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(accept.removePrefix(".")) ?: accept
        } else {
            accept
        }
    }
    .distinct()

/**
 * Intent pemilih berkas dari accept/mode input file halaman. Slot media
 * memakai ACTION_GET_CONTENT (Photo Picker sistem); accept non-media memakai
 * ACTION_OPEN_DOCUMENT. Mode multiple -> EXTRA_ALLOW_MULTIPLE (hasil multi
 * dibaca parseResult dari clipData). URI proxy Photo Picker tidak masalah di
 * sini karena hasilnya tidak diteruskan mentah: preparePickedMedia membaca
 * berkasnya di proses aplikasi lalu menyerahkan berkas cache yang stabil.
 */
private fun buildFileChooserIntent(
    params: WebChromeClient.FileChooserParams?,
): Intent {
    val accepts = normalizeAcceptTypes(params)
    val mediaOnly = accepts.isNotEmpty() && accepts.all {
        it == "*/*" || it.startsWith("image/") || it.startsWith("video/")
    }
    val intent = Intent(
        if (mediaOnly) Intent.ACTION_GET_CONTENT else Intent.ACTION_OPEN_DOCUMENT
    ).addCategory(Intent.CATEGORY_OPENABLE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    when {
        accepts.size == 1 -> intent.type = accepts[0]
        accepts.size > 1 -> {
            intent.type = "*/*"
            intent.putExtra(Intent.EXTRA_MIME_TYPES, accepts.toTypedArray())
        }
        else -> intent.type = "*/*"
    }
    if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
    }
    return intent
}

/**
 * Hasil persiapan media slot: URI siap serah jalur lokal, berkas cache-nya
 * (untuk base64/unggah bila foto; null bila persiapan gagal dan URI asli
 * yang dicoba), mime berkas itu, dan jenis media. Tidak ada field
 * peringatan: kegagalan satu jalur beralih diam-diam ke jalur berikut,
 * error hanya dilaporkan bila verifikasi akhir gagal total.
 */
private class PreparedSlotMedia(
    val uri: Uri,
    val file: File?,
    val mime: String,
    val isImage: Boolean,
    val isVideo: Boolean,
)

private val SLOT_IMAGE_EXTS = setOf(
    "jpg", "jpeg", "png", "webp", "heic", "heif", "avif", "bmp", "gif", "svg",
)

/**
 * Siapkan media pilihan picker untuk diserahkan ke WebView editor dan
 * kembalikan URI FileProvider-nya (authority mengikuti manifest:
 * <applicationId>.FileProvider — context.packageName memang applicationId
 * termasuk suffix varian, dan cache-path sudah terdaftar di provider_paths).
 * WebView membaca URI ini lewat ContentResolver proses aplikasi sendiri
 * (dokumentasi WebView: ia bisa mengakses berkas yang bisa diakses aplikasi),
 * jadi grant ke package sendiri di bawah hanya penegas, bukan syarat.
 *
 * Kenapa tidak diteruskan mentah: proxy URI Photo Picker
 * (content://media/picker/...) melaporkan last_modified yang berubah-ubah,
 * sehingga Chromium menolak berkasnya saat halaman membacanya
 * (ERR_UPLOAD_FILE_CHANGED) tanpa pesan apa pun. Nama tampilan juga bisa
 * sangat panjang (salinan gagal ENAMETOOLONG) atau ekstensinya tidak cocok
 * isi sehingga mime hasil query kosong/octet-stream dan validasi tipe
 * editor gagal.
 *
 * Kualitas maksimum: foto JPEG/PNG/WebP/GIF/SVG yang formatnya diizinkan
 * accept halaman dan tanpa rotasi/cermin EXIF disalin BYTE-PER-BYTE pada
 * resolusi asli — tidak di-downscale, tidak dikompresi ulang (alfa,
 * animasi, dan gamut warna ikut utuh). Konversi hanya bila memang perlu:
 * rotasi EXIF harus diterapkan, format tidak dibaca Chromium (HEIC/HEIF/
 * AVIF/BMP), atau accept halaman memaksa JPEG/PNG lain; jalur itu pun
 * sisi terpanjang maks [SLOT_IMAGE_MAX_SIDE] kualitas JPEG
 * [SLOT_JPEG_QUALITY] (PNG lossless bila alfa/accept PNG saja). Konversi
 * yang gagal beralih DIAM-DIAM ke salinan berkas asli — tidak ada toast
 * peringatan, karena berkas asli itu sering justru yang terpasang
 * terverifikasi; error hanya bila verifikasi akhir slot gagal total.
 * Video selalu disalin apa adanya. Nama berkas hasil selalu sederhana
 * ("slot-<waktu>.jpg" dsb.) dengan ekstensi yang cocok mime-nya, lalu
 * URI-nya diverifikasi bisa di-query dan dibaca ulang lewat resolver
 * sebelum diserahkan. Berkas dicatat di holder dan baru dihapus saat
 * editor ditutup, karena halaman dapat membaca ulang berkasnya saat export.
 */
private fun preparePickedMedia(
    context: Context,
    uri: Uri,
    holder: FileChooserHolder,
    accepts: List<String>,
): PreparedSlotMedia {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)?.lowercase(Locale.US)
        ?.substringBefore(';')?.trim().orEmpty()
    var displayName = ""
    runCatching {
        resolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
            }
        }
    }
    val displayExt = displayName.substringAfterLast('.', "")
        .lowercase(Locale.US)
        .takeIf { it.matches(Regex("[a-z0-9]{1,5}")) }.orEmpty()
    val isImage = mime.startsWith("image/") ||
        ((mime.isEmpty() || mime == "application/octet-stream") &&
            displayExt in SLOT_IMAGE_EXTS)
    val dir = File(context.cacheDir, SLOT_COPY_DIR).apply { mkdirs() }

    // Mime efektif: normalisasi alias jpg, dan tebak dari ekstensi bila
    // resolver tidak memberi mime gambar yang jelas.
    val mimeFromExt = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(displayExt).orEmpty()
    val effectiveMime = when {
        mime == "image/jpg" -> "image/jpeg"
        mime.startsWith("image/") || mime.startsWith("video/") -> mime
        mimeFromExt.isNotEmpty() -> mimeFromExt
        else -> mime
    }
    // Format yang dibaca Chromium apa adanya di editor.
    val chromiumNative = effectiveMime in setOf(
        "image/jpeg", "image/png", "image/webp", "image/gif", "image/svg+xml",
    )
    val formatAllowed = accepts.isEmpty() || accepts.any {
        it == "*/*" || it == "image/*" || it == effectiveMime ||
            (effectiveMime == "image/jpeg" && it == "image/jpg")
    }
    // Rotasi/cermin EXIF harus diterapkan lewat konversi; tanpa itu berkas
    // asli adalah kualitas tertinggi dan tidak perlu disentuh sama sekali.
    var needsOrientation = false
    if (isImage && effectiveMime in setOf("image/jpeg", "image/png", "image/webp")) {
        needsOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.rotationDegrees != 0 || exif.isFlipped
            } ?: false
        }.getOrDefault(false)
    }
    val copyOriginal = isImage && chromiumNative && formatAllowed &&
        !needsOrientation
    if (isImage && !copyOriginal) {
        val jpegAllowed = accepts.isEmpty() || accepts.any {
            it == "*/*" || it == "image/*" || it == "image/jpeg" || it == "image/jpg"
        }
        val pngAllowed = accepts.isEmpty() || accepts.any {
            it == "*/*" || it == "image/*" || it == "image/png"
        }
        if (jpegAllowed || pngAllowed) {
            try {
                val converted = convertImageToSlotFile(
                    context, uri, dir, holder, forcePng = !jpegAllowed,
                )
                return PreparedSlotMedia(
                    uri = slotProviderUri(context, converted, "image"),
                    file = converted,
                    mime = if (converted.name.endsWith(".png")) {
                        "image/png"
                    } else {
                        "image/jpeg"
                    },
                    isImage = true,
                    isVideo = false,
                )
            } catch (e: OutOfMemoryError) {
                // Diam: berkas asli dicoba di bawah; hanya kegagalan
                // verifikasi akhir yang boleh jadi pesan error.
                Log.d(LOG_TAG, "konversi slot OOM; berkas asli dicoba")
            } catch (e: Exception) {
                Log.d(
                    LOG_TAG,
                    "konversi slot gagal (${e.javaClass.simpleName}); " +
                        "berkas asli dicoba",
                )
            }
        }
    }

    // Foto asli resolusi penuh / video / GIF / SVG / format khusus accept /
    // jalan terakhir sesudah konversi gagal: salin byte-per-byte dengan
    // nama ternormalisasi yang ekstensinya berasal dari mime efektif
    // (bukan nama tampilan yang bisa panjang, berkarakter aneh, atau
    // ekstensinya menipu isi).
    val extFromMime = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(effectiveMime).orEmpty()
    val copyExt = extFromMime.ifEmpty { displayExt }.ifEmpty {
        when {
            isImage -> "jpg"
            effectiveMime.startsWith("video/") -> "mp4"
            else -> "bin"
        }
    }
    val dest = File(dir, slotFileName(copyExt))
    synchronized(holder.copiedFiles) { holder.copiedFiles.add(dest) }
    val input = resolver.openInputStream(uri)
        ?: error("Media pilihan tidak bisa dibaca")
    input.use { stream ->
        FileOutputStream(dest).use { output -> stream.copyTo(output) }
    }
    if (dest.length() <= 0L) {
        dest.delete()
        error("Media pilihan kosong")
    }
    val family = when {
        isImage -> "image"
        effectiveMime.startsWith("video/") -> "video"
        else -> null
    }
    val destMime = effectiveMime
        .takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(copyExt)
            .orEmpty().ifBlank { "application/octet-stream" }
    return PreparedSlotMedia(
        uri = slotProviderUri(context, dest, family),
        file = dest,
        mime = destMime,
        isImage = isImage,
        isVideo = effectiveMime.startsWith("video/"),
    )
}

/** Nama berkas slot sederhana dan unik; tanpa sisa nama tampilan picker. */
private fun slotFileName(ext: String): String =
    "slot-${System.currentTimeMillis()}-${System.nanoTime() % 100000}.$ext"

/**
 * URI FileProvider untuk berkas slot + verifikasi baca ulang lewat resolver
 * (mime keluarga yang diharapkan, nama/ukuran dari query, dan byte pertama
 * benar-benar terbaca). Gagal verifikasi = lempar, supaya pemanggil beralih
 * ke jalur berikut alih-alih menyerahkan URI mati.
 */
private fun slotProviderUri(context: Context, file: File, family: String?): Uri {
    val providerUri = FileProvider.getUriForFile(
        context, context.packageName + ".FileProvider", file,
    )
    runCatching {
        context.grantUriPermission(
            context.packageName, providerUri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
    }
    val resolver = context.contentResolver
    if (family != null) {
        val type = resolver.getType(providerUri).orEmpty()
        check(type.startsWith("$family/")) {
            "Mime berkas slot tidak terbaca sebagai $family"
        }
    }
    resolver.query(
        providerUri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null, null, null,
    )?.use { cursor ->
        check(cursor.moveToFirst()) { "Berkas slot tidak bisa di-query" }
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        check(sizeIdx < 0 || cursor.getLong(sizeIdx) > 0L) { "Berkas slot kosong" }
    } ?: error("Berkas slot tidak bisa di-query")
    val readable = resolver.openInputStream(providerUri)?.use { it.read() >= 0 }
        ?: false
    check(readable) { "Berkas slot tidak bisa dibaca ulang" }
    return providerUri
}

/**
 * Konversi foto pilihan ke JPEG sRGB (PNG bila [forcePng] atau ada alfa),
 * sisi terpanjang maks [SLOT_IMAGE_MAX_SIDE], orientasi EXIF diterapkan.
 * Decode memakai inSampleSize dari bounds supaya foto puluhan MP tidak
 * pernah ter-decode utuh, lalu satu pass Matrix (rotasi/cermin EXIF +
 * skala) menggambar ke bitmap hasil — tanpa salinan rotasi ukuran penuh.
 * Melempar bila format tidak dikenali decoder platform (mis. HEIC di HP
 * tanpa decoder HEIF); pemanggil yang memutuskan jalan terakhirnya.
 */
private fun convertImageToSlotFile(
    context: Context,
    uri: Uri,
    dir: File,
    holder: FileChooserHolder,
    forcePng: Boolean,
): File {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    } ?: error("Foto pilihan tidak bisa dibaca")
    check(bounds.outWidth > 0 && bounds.outHeight > 0) {
        "Format foto tidak dikenali"
    }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SLOT_IMAGE_MAX_SIDE) {
        sample *= 2
    }
    // Penjaga memori: bitmap sumber hasil decode maks ~16,7 MP (ARGB
    // ~67 MB) supaya foto puluhan MP yang wajib dikonversi (HEIC/rotasi)
    // tidak OOM; sisi hasil tetap ribuan piksel, jauh di atas kanvas
    // template. Foto tanpa kebutuhan konversi tidak kena batas ini sama
    // sekali karena disalin apa adanya.
    while ((bounds.outWidth / sample).toLong() *
        (bounds.outHeight / sample) > SLOT_DECODE_MAX_PIXELS &&
        max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024
    ) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Minta hasil decode langsung di sRGB (foto wide-gamut P3 dari
            // kamera HP tidak lagi tampak pudar/bergeser di editor web).
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
    }
    val src = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, options)
    } ?: error("Foto pilihan tidak bisa didecode")
    try {
        var rotation = 0
        var flipped = false
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                rotation = exif.rotationDegrees
                flipped = exif.isFlipped
            }
        }
        val swap = rotation == 90 || rotation == 270
        val rotatedW = if (swap) src.height else src.width
        val rotatedH = if (swap) src.width else src.height
        val scale = minOf(
            1f, SLOT_IMAGE_MAX_SIDE.toFloat() / max(rotatedW, rotatedH),
        )
        val outW = max(1, (rotatedW * scale).roundToInt())
        val outH = max(1, (rotatedH * scale).roundToInt())
        val usePng = forcePng || src.hasAlpha()
        val out = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Bitmap.createBitmap(
                outW, outH, Bitmap.Config.ARGB_8888, true,
                ColorSpace.get(ColorSpace.Named.SRGB),
            )
        } else {
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        }
        try {
            val canvas = Canvas(out)
            if (!usePng) canvas.drawColor(android.graphics.Color.WHITE)
            // Urutan: geser ke pusat -> rotasi EXIF -> skala (+cermin bila
            // EXIF flipped) -> geser ke pusat hasil. Kombinasi ini benar
            // untuk kedelapan nilai orientasi EXIF.
            val matrix = Matrix().apply {
                postTranslate(-src.width / 2f, -src.height / 2f)
                if (rotation != 0) postRotate(rotation.toFloat())
                postScale(if (flipped) -scale else scale, scale)
                postTranslate(outW / 2f, outH / 2f)
            }
            canvas.drawBitmap(
                src, matrix,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
            val dest = File(dir, slotFileName(if (usePng) "png" else "jpg"))
            synchronized(holder.copiedFiles) { holder.copiedFiles.add(dest) }
            FileOutputStream(dest).use { output ->
                val written = out.compress(
                    if (usePng) Bitmap.CompressFormat.PNG
                    else Bitmap.CompressFormat.JPEG,
                    if (usePng) 100 else SLOT_JPEG_QUALITY,
                    output,
                )
                check(written) { "Gagal menulis foto hasil konversi" }
            }
            if (dest.length() <= 0L) {
                dest.delete()
                error("Foto hasil konversi kosong")
            }
            return dest
        } finally {
            out.recycle()
        }
    } finally {
        src.recycle()
    }
}

/**
 * Pasang foto slot (berkas asli resolusi penuh atau hasil konversi) dari
 * base64 lokal, chunked 192 KB karakter per evaluateJavascript supaya
 * string raksasa tidak ditelan WebView diam-diam. Berkas dibaca dan
 * di-encode per blok 144 KB (kelipatan 3 byte, jadi potongan base64 bisa
 * disambung apa adanya di halaman) — foto asli belasan MB tidak pernah
 * dimuat utuh sebagai byte array + string base64 sekaligus. Hook di
 * halaman yang menjalankan strategi berlapis + verifikasi slot berubah,
 * lalu melapor lewat slotInjectStatus. Dijeda sebentar sesudah callback
 * chooser ditutup null agar peristiwa cancel Chromium tidak menghapus
 * berkas suntikan.
 */
private fun sendBase64Install(
    holder: WebViewHolder,
    prepared: List<PreparedSlotMedia>,
    addDiag: (String) -> Unit,
) {
    val webView = holder.webView
    if (webView == null) {
        addDiag("pasang base64 batal: WebView tidak ada")
        return
    }
    val id = "s" + System.currentTimeMillis()
    Thread {
        val scripts = mutableListOf<String>()
        val meta = JSONArray()
        var totalBytes = 0L
        prepared.forEachIndexed { index, media ->
            val file = media.file
            if (file == null || file.length() <= 0L) {
                meta.put(JSONObject().put("name", "slot.jpg").put("type", "image/jpeg"))
                return@forEachIndexed
            }
            meta.put(
                JSONObject().put("name", file.name)
                    .put("type", media.mime.ifBlank { "image/jpeg" }),
            )
            val encoded = runCatching {
                val buffer = ByteArray(144 * 1024)
                file.inputStream().buffered().use { input ->
                    while (true) {
                        var filled = 0
                        while (filled < buffer.size) {
                            val read = input.read(
                                buffer, filled, buffer.size - filled,
                            )
                            if (read < 0) break
                            filled += read
                        }
                        if (filled == 0) break
                        totalBytes += filled
                        val part = android.util.Base64.encodeToString(
                            buffer, 0, filled, android.util.Base64.NO_WRAP,
                        )
                        scripts += "window.__antidopSlotChunk && " +
                            "window.__antidopSlotChunk(" + JSONObject.quote(id) +
                            "," + index + "," + JSONObject.quote(part) + ")"
                        if (filled < buffer.size) break
                    }
                }
            }.isSuccess
            if (!encoded) {
                addDiag("baca berkas slot untuk base64 gagal: ${file.name}")
            }
        }
        Handler(Looper.getMainLooper()).postDelayed({
            if (holder.webView !== webView) {
                addDiag("kirim base64 batal: WebView sudah berganti")
                return@postDelayed
            }
            addDiag(
                "kirim base64 lokal: ${prepared.size} foto, $totalBytes B, " +
                    "${scripts.size} chunk",
            )
            runCatching {
                webView.evaluateJavascript(SLOT_HOOK_JS, null)
                webView.evaluateJavascript(
                    "window.__antidopSlotBegin && window.__antidopSlotBegin(" +
                        JSONObject.quote(id) + ")",
                    null,
                )
                scripts.forEach { webView.evaluateJavascript(it, null) }
                webView.evaluateJavascript(
                    "window.__antidopSlotInstallBase64 ? " +
                        "window.__antidopSlotInstallBase64(" +
                        JSONObject.quote(id) + "," + meta + ") : " +
                        "window.$DOWNLOAD_BRIDGE.slotInjectStatus(" +
                        "'error','hook slot tidak terpasang di halaman')",
                ) { value ->
                    addDiag("install base64 dipanggil, hasil JS: $value")
                }
            }.onFailure { addDiag("kirim base64 gagal: ${it.message}") }
        }, 350)
    }.start()
}

/**
 * Strategi terakhir: foto sudah terunggah publik, halaman mengambil URL-nya
 * sendiri (fetch -> blob -> File) lalu strategi berlapis yang sama +
 * verifikasi. Fetch lintas origin bisa ditolak CORS/COEP halaman; hook
 * melaporkannya ke log senyap dan hasil akhirnya ke pemanggil.
 */
private fun injectUploadedPhotos(
    holder: WebViewHolder,
    uploaded: List<SlotPhotoUploader.Uploaded>,
    prepared: List<PreparedSlotMedia>,
) {
    val webView = holder.webView ?: return
    val list = JSONArray()
    uploaded.forEachIndexed { index, item ->
        val media = prepared.getOrNull(index)
        list.put(
            JSONObject()
                .put("url", item.url)
                .put("name", media?.file?.name ?: "slot.jpg")
                .put("type", media?.mime ?: "image/jpeg"),
        )
    }
    val script = "window.__antidopSlotInstallUrls ? " +
        "window.__antidopSlotInstallUrls($list) : " +
        "window.$DOWNLOAD_BRIDGE.slotInjectStatus(" +
        "'error','hook slot tidak terpasang di halaman')"
    Handler(Looper.getMainLooper()).postDelayed({
        if (holder.webView !== webView) return@postDelayed
        runCatching {
            webView.evaluateJavascript(SLOT_HOOK_JS, null)
            webView.evaluateJavascript(script, null)
        }
    }, 350)
}

/**
 * Jaring pengaman jalur lokal (video): hook JS sudah memverifikasi slot
 * berubah sesudah change asli dan melapor sendiri; pemeriksa ini hanya
 * mencatat ke log senyap bila sesudah 8 detik tidak ada kabar
 * apa pun dari halaman (change tidak pernah sampai).
 */
private fun scheduleSlotResponseCheck(
    holder: WebViewHolder,
    sentAt: Long,
    appContext: Context,
    addDiag: (String) -> Unit,
) {
    val webView = holder.webView ?: return
    Handler(Looper.getMainLooper()).postDelayed({
        if (holder.webView !== webView) return@postDelayed
        addDiag(
            "cek jalur lokal: ${System.currentTimeMillis() - sentAt} ms " +
                "sejak berkas diserahkan (hasil verifikasi di baris hook)",
        )
    }, 8000)
}

private fun isTemplateHost(url: String?): Boolean {
    val host = url?.let { runCatching { Uri.parse(it).host }.getOrNull() }.orEmpty()
    return host == TEMPLATE_HOST || host.endsWith(".$TEMPLATE_HOST")
}

/** Judul tab situs -> judul template (buang akhiran nama situs bila ada). */
private fun cleanSiteTitle(raw: String?): String {
    var t = raw?.trim().orEmpty()
    if (t.isEmpty() || t.equals(TEMPLATE_HOST, ignoreCase = true)) return ""
    t = t.replace(Regex("""(?i)\s*[|\-–—·]\s*template\s*viral.*$"""), "").trim()
    return if (t.equals("templateviral", ignoreCase = true)) "" else t
}

/**
 * Panggil penyimpan blob di halaman (dipasang DOWNLOAD_HOOK_JS). Bila hook
 * belum terpasang, beri tahu pengguna dengan jujur alih-alih diam.
 */
private fun saveBlobInPage(webView: WebView, url: String, name: String, context: Context) {
    val script = "window.__antidopSaveBlob ? " +
        "window.__antidopSaveBlob(${JSONObject.quote(url)},${JSONObject.quote(name)}), 'ok' : 'missing'"
    webView.evaluateJavascript(script) { result ->
        if (result == "\"missing\"" || result == "null") {
            Toast.makeText(
                context,
                "Hasil export belum bisa disimpan. Muat ulang editor lalu export lagi.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}

private fun handleEditorDownload(
    context: Context,
    webView: WebView?,
    url: String?,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?,
) {
    val target = url?.trim().orEmpty()
    if (target.isEmpty()) return
    when {
        target.startsWith("blob:") || target.startsWith("data:") -> {
            val name = runCatching {
                URLUtil.guessFileName(target, contentDisposition, mimeType)
            }.getOrDefault("")
            if (webView != null) {
                saveBlobInPage(webView, target, name, context)
            } else {
                Toast.makeText(context, "Hasil export belum bisa disimpan.", Toast.LENGTH_LONG).show()
            }
        }
        target.startsWith("https://") || target.startsWith("http://") -> {
            val name = sanitizeExportName(
                runCatching { URLUtil.guessFileName(target, contentDisposition, mimeType) }
                    .getOrDefault(""),
                mimeType.orEmpty(),
            )
            runCatching {
                val req = DownloadManager.Request(Uri.parse(target))
                CookieManager.getInstance().getCookie(target)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { req.addRequestHeader("Cookie", it) }
                if (!userAgent.isNullOrBlank()) req.addRequestHeader("User-Agent", userAgent)
                req.addRequestHeader("Referer", "${TemplateViralScraper.BASE}/")
                if (!mimeType.isNullOrBlank()) req.setMimeType(mimeType)
                req.setTitle(name)
                    .setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    .setDestinationInExternalPublicDir(
                        if (isVideoExport(name, mimeType.orEmpty())) {
                            Environment.DIRECTORY_MOVIES
                        } else {
                            Environment.DIRECTORY_DOWNLOADS
                        },
                        "Antidop Template/$name",
                    )
                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager)
                    .enqueue(req)
            }.onFailure {
                Toast.makeText(
                    context, "Unduhan hasil export gagal dimulai.", Toast.LENGTH_LONG,
                ).show()
            }
        }
        else -> Toast.makeText(
            context, "Jenis unduhan ini tidak didukung di editor.", Toast.LENGTH_LONG,
        ).show()
    }
}

private fun isVideoExport(name: String, mime: String): Boolean =
    mime.startsWith("video/") ||
        name.lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") || it.endsWith(".mov") }

private fun isImageExport(name: String, mime: String): Boolean =
    mime.startsWith("image/") ||
        name.lowercase().let {
            it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
                it.endsWith(".webp") || it.endsWith(".gif")
        }

/** Nama berkas aman + ekstensi dari mime bila situs tidak memberi nama. */
private fun sanitizeExportName(raw: String, mime: String): String {
    var name = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        .replace(Regex("""[\\/:*?"<>|]"""), "_")
    val ext = when {
        mime.contains("webm") -> "webm"
        mime.contains("quicktime") -> "mov"
        mime.startsWith("video/") -> "mp4"
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.startsWith("image/") -> "jpg"
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        else -> "mp4"
    }
    if (name.isBlank() || name == "." || name.startsWith("downloadfile")) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        name = "antidop-template-$stamp.$ext"
    } else if (!name.contains('.')) {
        name = "$name.$ext"
    }
    return name
}

/**
 * Penerima hasil Export blob:/data: dari halaman editor.
 * Potongan base64 ditulis ke berkas sementara, lalu dipindah ke
 * Galeri (Movies/Pictures/Antidop Template) atau Downloads via MediaStore.
 * Metode @JavascriptInterface berjalan di thread bridge; callback UI
 * diteruskan ke main thread.
 */
private class TemplateDownloadBridge(
    private val appContext: Context,
    private val onBusy: (Boolean) -> Unit,
    private val onMessage: (String) -> Unit,
    private val onSlotMessage: (String, Boolean) -> Unit,
    private val onDiag: (String) -> Unit,
    private val onInjectResult: (Boolean, String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var out: OutputStream? = null
    private var tempFile: File? = null
    private var fileName: String = ""
    private var mime: String = ""
    private var written: Long = 0

    @JavascriptInterface
    fun begin(name: String, mimeType: String, size: Double) {
        synchronized(lock) {
            discardLocked()
            mime = mimeType.ifBlank { "video/mp4" }
            fileName = sanitizeExportName(name, mime)
            written = 0
            val tmp = File(
                appContext.cacheDir,
                "template-export-${System.currentTimeMillis()}.part",
            )
            tempFile = tmp
            out = runCatching { FileOutputStream(tmp) }.getOrNull()
        }
        postBusy(true)
    }

    @JavascriptInterface
    fun chunk(base64: String) {
        var failed = false
        synchronized(lock) {
            val stream = out
            if (stream == null) {
                failed = true
            } else {
                try {
                    val data = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                    stream.write(data)
                    written += data.size
                    if (written > MAX_EXPORT_BYTES) failed = true
                } catch (e: Exception) {
                    failed = true
                }
            }
            if (failed) discardLocked()
        }
        if (failed) fail("Hasil export gagal disimpan. Coba export lagi.")
    }

    @JavascriptInterface
    fun done() {
        val savedTo: String?
        synchronized(lock) {
            runCatching { out?.flush() }
            runCatching { out?.close() }
            out = null
            val tmp = tempFile
            savedTo = if (tmp != null && written > 0) {
                saveToGallery(appContext, tmp, fileName, mime)
            } else {
                null
            }
            runCatching { tmp?.delete() }
            tempFile = null
            written = 0
        }
        postBusy(false)
        postMessage(
            if (savedTo != null) "Hasil export tersimpan di $savedTo"
            else "Hasil export gagal disimpan. Coba export lagi."
        )
    }

    /** Baris log tahap slot dari hook halaman; senyap, tidak tampil di UI. */
    @JavascriptInterface
    fun slotDiag(line: String) {
        mainHandler.post { onDiag(line.take(220)) }
    }

    /**
     * Laporan hook slot jalur lokal: "ok" hanya sesudah bukti slot berubah
     * (state.files/tile), bukan sekadar berkas ter-decode.
     */
    @JavascriptInterface
    fun slotStatus(status: String, message: String) {
        val ok = status == "ok"
        mainHandler.post { onSlotMessage(message, ok) }
    }

    /**
     * Hasil pemasangan foto berlapis: "ok" berarti terverifikasi slot
     * berubah (pesan = buktinya); "error" pada tahap base64 memicu
     * strategi terakhir unggahan publik di Kotlin.
     */
    @JavascriptInterface
    fun slotInjectStatus(status: String, message: String) {
        val ok = status == "ok"
        mainHandler.post { onInjectResult(ok, message) }
    }

    @JavascriptInterface
    fun error(message: String) {
        synchronized(lock) { discardLocked() }
        fail("Export gagal disimpan. Coba export lagi.")
    }

    fun cancel() {
        synchronized(lock) { discardLocked() }
    }

    private fun discardLocked() {
        runCatching { out?.close() }
        out = null
        runCatching { tempFile?.delete() }
        tempFile = null
        written = 0
    }

    private fun fail(message: String) {
        postBusy(false)
        postMessage(message)
    }

    private fun postBusy(busy: Boolean) = mainHandler.post { onBusy(busy) }
    private fun postMessage(message: String) = mainHandler.post { onMessage(message) }
}

/** Simpan berkas hasil export; kembalikan label lokasi untuk toast, null bila gagal. */
private fun saveToGallery(context: Context, file: File, name: String, mime: String): String? {
    val video = isVideoExport(name, mime)
    val image = !video && isImageExport(name, mime)
    val folder = when {
        video -> "Movies/Antidop Template"
        image -> "Pictures/Antidop Template"
        else -> "Download/Antidop Template"
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val collection = when {
            video -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            image -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            if (mime.isNotBlank()) put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching { context.contentResolver.insert(collection, values) }
            .getOrNull() ?: return null
        val copied = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: error("no output stream")
        }.isSuccess
        if (!copied) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            return null
        }
        runCatching {
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(uri, done, null, null)
        }
        return folder
    }
    // Android 9 ke bawah: folder publik + pindai media agar muncul di Galeri.
    val publicDir = when {
        video -> Environment.DIRECTORY_MOVIES
        image -> Environment.DIRECTORY_PICTURES
        else -> Environment.DIRECTORY_DOWNLOADS
    }
    val dir = File(Environment.getExternalStoragePublicDirectory(publicDir), "Antidop Template")
    if (!dir.exists() && !dir.mkdirs()) return null
    var dest = File(dir, name)
    var suffix = 1
    while (dest.exists()) {
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        dest = File(dir, if (ext.isEmpty()) "$base-$suffix" else "$base-$suffix.$ext")
        suffix++
    }
    val copied = runCatching {
        file.inputStream().use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
    }.isSuccess
    if (!copied) return null
    MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
    return folder
}

/**
 * Hook kualitas export maksimum di halaman editor. Render template
 * berjalan di halaman (canvas/WebCodecs), jadi resolusi dan bitrate
 * ditentukan halaman, bukan Kotlin; yang bisa dilakukan dari sini adalah
 * menaikkan setiap lantai kualitas yang halaman tawarkan, tanpa pernah
 * menurunkan pilihan yang sudah lebih tinggi:
 * - devicePixelRatio dinaikkan ke lantai 3 (hanya bila bawaan perangkat
 *   lebih rendah), lalu resize dikirim supaya player mengukur ulang
 *   kanvas pratinjau; bila kanvas export diturunkan dari ukuran pratinjau,
 *   resolusi render ikut naik ke lebar CSS x 3. Bila template punya
 *   resolusi native tetap dari schema-nya, itu batas atasnya dan tidak
 *   diubah dari sini (memaksa dimensi encoder di luar frame yang diberi
 *   player akan membuat export gagal).
 * - Kontrol export halaman (select/range/number/radio berlabel
 *   resolusi/kualitas/bitrate, atau select yang semua opsinya resolusi)
 *   diset ke opsi tertinggi setiap dialog muncul dan sebelum klik apa pun
 *   diteruskan ke halaman (capture), jadi klik Export membaca nilai maks.
 * - State player numerik quality/bitrate (bila ada) dinaikkan ke maks.
 * - VideoEncoder.configure: bitrate dinaikkan ke lantai
 *   lebar x tinggi x fps x 0,25 bit/piksel/frame, min 8 Mbps maks
 *   32 Mbps (mis. 1080x1080@30 -> 8,7 Mbps; 1080x1920@30 -> 15,6 Mbps).
 * - MediaRecorder: videoBitsPerSecond lantai 16 Mbps.
 * - toBlob/toDataURL/convertToBlob JPEG/WebP: kualitas dipaksa 1.
 * Semua pembungkusan gagal-aman: error apa pun jatuh kembali ke perilaku
 * asli halaman, export tidak pernah diblokir hook ini.
 */
private val EXPORT_QUALITY_JS = """
(function(){
  if (window.__antidopQualityHook) return;
  window.__antidopQualityHook = true;
  // --- lantai devicePixelRatio 3 (hanya menaikkan) ---
  try {
    var nativeDpr = window.devicePixelRatio || 1;
    if (nativeDpr < 3) {
      Object.defineProperty(window, 'devicePixelRatio', {
        configurable: true,
        get: function(){ return 3; }
      });
      setTimeout(function(){
        try { window.dispatchEvent(new Event('resize')); } catch(e){}
      }, 50);
    }
  } catch(e){}
  // --- kontrol resolusi/kualitas/bitrate halaman -> tertinggi ---
  var KEY = /resol|quality|kualitas|bitrate/i;
  function labelOf(el){
    return (el.id || '') + ' ' + (el.name || '') + ' ' +
      (el.getAttribute && el.getAttribute('aria-label') || '') + ' ' +
      (typeof el.className === 'string' ? el.className : '');
  }
  function scoreOf(text){
    var t = String(text || '').toLowerCase();
    var num = 0;
    var nums = t.match(/\d+(?:\.\d+)?/g);
    if (nums) {
      for (var i = 0; i < nums.length; i++) {
        num = Math.max(num, parseFloat(nums[i]));
      }
    }
    if (/\b8k\b|uhd/.test(t)) num = Math.max(num, 4320);
    else if (/\b4k\b/.test(t)) num = Math.max(num, 2160);
    else if (/\b2k\b|qhd/.test(t)) num = Math.max(num, 1440);
    else if (/fhd/.test(t)) num = Math.max(num, 1080);
    var word = 0;
    if (/ultra|maks|max|tertinggi|highest/.test(t)) word = 5000;
    else if (/high|tinggi/.test(t)) word = 4000;
    else if (/medium|sedang|standar|standard|normal/.test(t)) word = 2000;
    else if (/low|rendah|hemat/.test(t)) word = 1000;
    return num > 0 ? num + word / 100000 : word;
  }
  function fire(el){
    try { el.dispatchEvent(new Event('input', { bubbles: true })); } catch(e){}
    try { el.dispatchEvent(new Event('change', { bubbles: true })); } catch(e){}
  }
  function boostSelect(el){
    var opts = Array.prototype.slice.call(el.options || []);
    if (opts.length < 2) return;
    var resolutionLike = opts.every(function(o){
      return /^\s*(\d{3,4}\s*(p|x|×)|\d{3,4}\s*[x×]\s*\d{3,4}|8k|4k|2k|uhd|qhd|fhd|hd)\b/i
        .test((o.text || '') + ' ' + (o.value || ''));
    });
    if (!KEY.test(labelOf(el)) && !resolutionLike) return;
    var best = null;
    var bestScore = -1;
    opts.forEach(function(o){
      if (o.disabled) return;
      var s = Math.max(scoreOf(o.text), scoreOf(o.value));
      if (s > bestScore) { bestScore = s; best = o; }
    });
    if (best && bestScore > 0 && el.value !== best.value) {
      el.value = best.value;
      fire(el);
    }
  }
  function boostRange(el){
    if (!KEY.test(labelOf(el))) return;
    var max = parseFloat(el.max);
    if (!isFinite(max)) return;
    if (parseFloat(el.value) < max) {
      el.value = el.max;
      fire(el);
    }
  }
  function boostRadios(){
    var groups = {};
    Array.prototype.forEach.call(
      document.querySelectorAll('input[type="radio"]'), function(el){
        if (!el.name || !KEY.test(el.name + ' ' + (el.id || ''))) return;
        (groups[el.name] = groups[el.name] || []).push(el);
      });
    Object.keys(groups).forEach(function(name){
      var best = null;
      var bestScore = -1;
      groups[name].forEach(function(el){
        if (el.disabled) return;
        var label = el.closest && el.closest('label');
        var s = Math.max(
          scoreOf(el.value),
          scoreOf(label ? label.textContent : ''));
        if (s > bestScore) { bestScore = s; best = el; }
      });
      if (best && bestScore > 0 && !best.checked) best.click();
    });
  }
  function boostState(){
    try {
      var st = window.__templateviralPlayer;
      if (!st || typeof st !== 'object') return;
      ['quality', 'exportQuality'].forEach(function(k){
        var v = st[k];
        if (typeof v === 'number' && v > 0 && v <= 1) st[k] = 1;
        else if (typeof v === 'number' && v > 1 && v < 100) st[k] = 100;
      });
      ['bitrate', 'exportBitrate', 'videoBitrate'].forEach(function(k){
        var v = st[k];
        if (typeof v === 'number' && v >= 100000 && v < 16000000) {
          st[k] = 16000000;
        }
      });
    } catch(e){}
  }
  function boostControls(){
    try {
      Array.prototype.forEach.call(
        document.querySelectorAll('select'), boostSelect);
      Array.prototype.forEach.call(
        document.querySelectorAll(
          'input[type="range"], input[type="number"]'), boostRange);
      boostRadios();
      boostState();
    } catch(e){}
  }
  boostControls();
  // Dialog export yang baru muncul langsung diset maks; klik apa pun
  // (termasuk Export) menaikkan lagi di fase capture sebelum handler
  // halaman membaca kontrolnya.
  try {
    var pending = false;
    new MutationObserver(function(){
      if (pending) return;
      pending = true;
      setTimeout(function(){ pending = false; boostControls(); }, 250);
    }).observe(document.documentElement,
      { childList: true, subtree: true });
  } catch(e){}
  document.addEventListener('click', function(){ boostControls(); }, true);
  // --- lantai bitrate VideoEncoder (WebCodecs) ---
  try {
    if (window.VideoEncoder && VideoEncoder.prototype.configure) {
      var origConfigure = VideoEncoder.prototype.configure;
      VideoEncoder.prototype.configure = function(config){
        try {
          if (config && config.width && config.height) {
            var fps = config.framerate || 30;
            var target = Math.round(
              config.width * config.height * fps * 0.25);
            target = Math.min(Math.max(target, 8000000), 32000000);
            if (!config.bitrate || config.bitrate < target) {
              var copy = {};
              for (var k in config) copy[k] = config[k];
              copy.bitrate = target;
              config = copy;
            }
          }
        } catch(e){}
        return origConfigure.call(this, config);
      };
    }
  } catch(e){}
  // --- lantai bitrate MediaRecorder ---
  try {
    if (window.MediaRecorder) {
      var OrigRecorder = window.MediaRecorder;
      var WrappedRecorder = function(stream, options){
        try {
          var opts = {};
          if (options) {
            for (var k in options) opts[k] = options[k];
          }
          var current = opts.videoBitsPerSecond || opts.bitsPerSecond || 0;
          if (current < 16000000) opts.videoBitsPerSecond = 16000000;
          options = opts;
        } catch(e){}
        return new OrigRecorder(stream, options);
      };
      WrappedRecorder.prototype = OrigRecorder.prototype;
      WrappedRecorder.isTypeSupported = function(type){
        return OrigRecorder.isTypeSupported(type);
      };
      window.MediaRecorder = WrappedRecorder;
    }
  } catch(e){}
  // --- kualitas gambar kanvas maksimum ---
  try {
    var origToBlob = HTMLCanvasElement.prototype.toBlob;
    HTMLCanvasElement.prototype.toBlob = function(cb, type, quality){
      if (type && /jpeg|jpg|webp/.test(type) &&
          (quality === undefined || quality < 1)) {
        quality = 1;
      }
      return origToBlob.call(this, cb, type, quality);
    };
    var origToDataURL = HTMLCanvasElement.prototype.toDataURL;
    HTMLCanvasElement.prototype.toDataURL = function(type, quality){
      if (type && /jpeg|jpg|webp/.test(type) &&
          (quality === undefined || quality < 1)) {
        quality = 1;
      }
      return origToDataURL.call(this, type, quality);
    };
  } catch(e){}
  try {
    if (window.OffscreenCanvas &&
        OffscreenCanvas.prototype.convertToBlob) {
      var origConvert = OffscreenCanvas.prototype.convertToBlob;
      OffscreenCanvas.prototype.convertToBlob = function(options){
        try {
          var opts = {};
          if (options) {
            for (var k in options) opts[k] = options[k];
          }
          if (!opts.type || /jpeg|jpg|webp/.test(opts.type)) {
            opts.quality = 1;
          }
          options = opts;
        } catch(e){}
        return origConvert.call(this, options);
      };
    }
  } catch(e){}
})();
""".trimIndent()

/**
 * Hook unduhan di halaman editor: WebView tidak selalu memanggil
 * DownloadListener untuk blob:, jadi klik tautan blob:/data: dicegat,
 * isinya di-fetch di konteks halaman, lalu dikirim per potongan base64
 * (kelipatan 3 byte agar btoa per potongan tetap valid) ke jembatan Kotlin.
 */
private val DOWNLOAD_HOOK_JS = """
(function(){
  if (window.__antidopDlHook) return;
  window.__antidopDlHook = true;
  window.__antidopSaveBlob = function(url, name){
    fetch(url).then(function(r){ return r.blob(); }).then(function(b){
      var mime = b.type || 'video/mp4';
      $DOWNLOAD_BRIDGE.begin(name || '', mime, b.size);
      return b.arrayBuffer().then(function(buf){
        var bytes = new Uint8Array(buf);
        var CH = 196608;
        for (var i = 0; i < bytes.length; i += CH){
          var sub = bytes.subarray(i, Math.min(i + CH, bytes.length));
          var bin = '';
          for (var j = 0; j < sub.length; j += 32768){
            bin += String.fromCharCode.apply(null, sub.subarray(j, Math.min(j + 32768, sub.length)));
          }
          $DOWNLOAD_BRIDGE.chunk(btoa(bin));
        }
        $DOWNLOAD_BRIDGE.done();
      });
    }).catch(function(e){
      try { $DOWNLOAD_BRIDGE.error(String((e && e.message) || e)); } catch(_){}
    });
  };
  document.addEventListener('click', function(e){
    var a = (e.target && e.target.closest) ? e.target.closest('a') : null;
    if (!a) return;
    var href = a.href || '';
    if (href.indexOf('blob:') === 0 || href.indexOf('data:') === 0){
      e.preventDefault();
      e.stopPropagation();
      window.__antidopSaveBlob(href, a.getAttribute('download') || '');
    }
  }, true);
})();
""".trimIndent()

/**
 * Hook slot di halaman editor (struktur editor terverifikasi dari bundle
 * player.js situs, 2026-12-24):
 * - SATU input file tersembunyi #file (accept image/video, multiple).
 *   pick(key) di player memasang input.onchange = closure per slot lalu
 *   input.click(); onchange membaca input.files -> setSlot(key, file).
 * - Tile slot: #slots > .tile[data-slot-key], .pic di dalamnya; terisi =
 *   class "filled", .pic img src blob: baru, .pic title = nama berkas.
 *   Tile punya ondrop asli: drop File -> setSlot(key) langsung.
 * - State editor diekspos player di window.__templateviralPlayer
 *   (files: Map key -> {file,name,url,info}); dipakai HANYA untuk membaca
 *   verifikasi, tidak pernah dimutasi dari sini.
 * - Tidak ada handler paste, tidak ada FileReader/createObjectURL untuk
 *   slot masuk; foto masuk murni lewat onchange #file atau drop tile.
 *
 * Akar kegagalan jalur lama: (1) unggah Catbox dulu lalu fetch URL publik
 * dari halaman — halaman ber-COEP require-corp dan fetch lintas origin ke
 * host unggahan gampang ditolak CORS/COEP; (2) bila halaman termuat ulang
 * saat picker terbuka (Android membunuh renderer; player sendiri punya
 * keptPhotos untuk itu), closure onchange per slot HILANG sehingga
 * dispatch change ke #file tidak didengar siapa pun; (3) verifikasi lama
 * hanya membuktikan berkas bisa didecode hook sendiri, bukan slot berubah
 * — toast sukses palsu. Hook ini karena itu: foto dikirim base64 lokal
 * (chunked), dipasang berlapis (DataTransfer ke #file -> drop ke tile ->
 * paste), dan tiap strategi DIVERIFIKASI terhadap snapshot sebelum:
 * state.files memuat nama berkas / tile filled dengan src blob baru /
 * title tile = nama berkas. Lanjut strategi berikutnya hanya bila bukti
 * itu tidak muncul. Setiap tahap dicatat senyap ke logcat native
 * lewat slotDiag. Ganti src img tile sengaja TIDAK dipakai: itu kosmetik,
 * export membaca state.files, jadi akan jadi sukses palsu.
 */
private val SLOT_HOOK_JS = """
(function(){
  if (window.__antidopSlotHook) return;
  window.__antidopSlotHook = true;
  var bridge = window.$DOWNLOAD_BRIDGE;
  function diag(msg){ try { bridge.slotDiag(String(msg)); } catch(e){} }
  function reportInstall(status, msg){
    try { bridge.slotInjectStatus(status, msg); } catch(e){}
  }
  function reportSlot(status, msg){
    try { bridge.slotStatus(status, msg); } catch(e){}
  }
  function playerState(){
    try { return window.__templateviralPlayer || null; } catch(e){ return null; }
  }
  function tiles(){
    return Array.prototype.slice.call(
      document.querySelectorAll('#slots .tile[data-slot-key]'));
  }
  function snap(){
    var out = { tiles: {}, files: {}, filled: 0, total: 0 };
    tiles().forEach(function(el){
      var key = el.getAttribute('data-slot-key');
      var pic = el.querySelector('.pic');
      var media = pic ? pic.querySelector('img,video') : null;
      var filled = el.classList.contains('filled');
      out.tiles[key] = {
        filled: filled,
        src: media ? (media.getAttribute('src') || '') : '',
        title: pic ? (pic.title || '') : ''
      };
      out.total++;
      if (filled) out.filled++;
    });
    var st = playerState();
    if (st && st.files && typeof st.files.forEach === 'function') {
      st.files.forEach(function(v, k){
        out.files[k] = (v && (v.name || (v.file && v.file.name))) || '';
      });
    }
    return out;
  }
  // Bukti nyata slot berubah untuk salah satu nama berkas kita.
  function proof(before, names){
    var now = snap();
    var i, key;
    for (i = 0; i < names.length; i++) {
      for (key in now.files) {
        if (now.files[key] === names[i] && before.files[key] !== names[i]) {
          return 'state.files[' + key + '] = ' + names[i];
        }
      }
    }
    for (i = 0; i < names.length; i++) {
      for (key in now.tiles) {
        var t = now.tiles[key];
        var b = before.tiles[key] || { filled: false, src: '', title: '' };
        if (t.filled && t.title === names[i] && b.title !== names[i]) {
          return 'tile ' + key + ' filled, title=' + t.title;
        }
        if (t.filled && t.src.indexOf('blob:') === 0 && t.src !== b.src &&
            (!b.filled || b.title !== t.title)) {
          return 'tile ' + key + ' filled, src blob baru';
        }
      }
    }
    if (now.filled > before.filled) {
      return 'tile terisi ' + before.filled + ' -> ' + now.filled +
        ' dari ' + now.total;
    }
    return null;
  }
  function waitProof(before, names, timeoutMs){
    return new Promise(function(resolve){
      var started = Date.now();
      (function poll(){
        var p = null;
        try { p = proof(before, names); } catch(e){}
        if (p) { resolve(p); return; }
        if (Date.now() - started >= timeoutMs) { resolve(null); return; }
        setTimeout(poll, 200);
      })();
    });
  }
  function waitTiles(timeoutMs){
    return new Promise(function(resolve){
      var started = Date.now();
      (function poll(){
        var n = tiles().length;
        if (n > 0) { resolve(n); return; }
        if (Date.now() - started >= timeoutMs) { resolve(0); return; }
        setTimeout(poll, 250);
      })();
    });
  }
  // --- pencatatan klik: tile terakhir + input yang membuka chooser ---
  window.__antidopLastTile = null;
  window.__antidopInputClickAt = 0;
  window.__antidopPreSnap = null;
  document.addEventListener('click', function(e){
    try {
      var t = e.target;
      if (!t || !t.closest) return;
      var tile = t.closest('#slots .tile[data-slot-key]');
      if (tile) {
        window.__antidopLastTile = {
          key: tile.getAttribute('data-slot-key'), at: Date.now()
        };
      }
      if (t.tagName === 'INPUT' && t.type === 'file') {
        window.__antidopActiveInput = t;
        window.__antidopInputClickAt = Date.now();
        window.__antidopPreSnap = snap();
        diag('chooser dibuka: input #' + (t.id || '?') +
          ', onchange=' + (typeof t.onchange) +
          ', tile=' + (window.__antidopLastTile ?
            window.__antidopLastTile.key : '-') +
          ', slot terisi ' + window.__antidopPreSnap.filled + '/' +
          window.__antidopPreSnap.total);
      }
    } catch(err){}
  }, true);
  // Jalur lokal (video / callback URI): change asli dari Chromium.
  // Sukses hanya diklaim sesudah bukti slot berubah, bukan decode saja.
  document.addEventListener('change', function(e){
    try {
      var t = e.target;
      if (!t || t.tagName !== 'INPUT' || t.type !== 'file') return;
      if (window.__antidopSynthetic) return;
      var files = t.files ? Array.prototype.slice.call(t.files) : [];
      if (!files.length) return;
      var names = files.map(function(f){ return f.name; });
      diag('change asli diterima editor: ' + names.join(', ') +
        ' (' + files[0].size + ' B, ' + (files[0].type || '?') + ')');
      var before = window.__antidopPreSnap || snap();
      waitProof(before, names, 6000).then(function(p){
        if (p) {
          diag('terverifikasi: ' + p);
          reportSlot('ok', 'Media terpasang di slot');
        } else {
          diag('change sampai tapi slot tidak berubah dalam 6 dtk');
          reportSlot('error',
            'Editor menerima berkas tapi slot tidak berubah. ' +
            'Ketuk slot dan pilih lagi.');
        }
      });
    } catch(err){}
  }, true);
  // --- strategi pemasangan ---
  function dataTransferFor(files){
    var dt = new DataTransfer();
    files.forEach(function(f){ dt.items.add(f); });
    return dt;
  }
  function stratInput(files){
    var input = document.getElementById('file') ||
      window.__antidopActiveInput || null;
    if (!input) { diag('A input: #file tidak ditemukan'); return 0; }
    var hasHandler = typeof input.onchange === 'function';
    diag('A input: #' + (input.id || '?') + ' ditemukan, onchange=' +
      (hasHandler ? 'ada (closure slot hidup)' : 'TIDAK ADA (halaman ' +
      'mungkin termuat ulang saat picker terbuka)'));
    try {
      var dt = dataTransferFor(files);
      input.files = dt.files;
      diag('A input: files terisi ' +
        (input.files ? input.files.length : 0) + ' berkas');
      window.__antidopSynthetic = true;
      try {
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
      } finally { window.__antidopSynthetic = false; }
      diag('A input: event input+change terkirim');
    } catch(e) {
      diag('A input gagal: ' + String((e && e.message) || e));
      return 0;
    }
    return hasHandler ? 5000 : 1500;
  }
  function targetTile(){
    var all = tiles();
    if (!all.length) return null;
    var last = window.__antidopLastTile;
    var fresh = last &&
      Math.abs(last.at - (window.__antidopInputClickAt || 0)) < 3000;
    if (fresh) {
      for (var i = 0; i < all.length; i++) {
        if (all[i].getAttribute('data-slot-key') === last.key) {
          return { el: all[i], key: last.key, why: 'tile terakhir diklik' };
        }
      }
    }
    for (var j = 0; j < all.length; j++) {
      if (!all[j].classList.contains('filled')) {
        return { el: all[j],
          key: all[j].getAttribute('data-slot-key'),
          why: 'slot kosong pertama' };
      }
    }
    return { el: all[0], key: all[0].getAttribute('data-slot-key'),
      why: 'tile pertama' };
  }
  function stratDrop(files){
    var target = targetTile();
    if (!target) { diag('B drop: tile slot tidak ditemukan'); return 0; }
    diag('B drop: ke tile ' + target.key + ' (' + target.why +
      '), ondrop=' + (typeof target.el.ondrop));
    try {
      var dt = dataTransferFor(files);
      ['dragenter', 'dragover', 'drop'].forEach(function(type){
        var ev;
        try {
          ev = new DragEvent(type,
            { bubbles: true, cancelable: true, dataTransfer: dt });
        } catch(e) {
          ev = new Event(type, { bubbles: true, cancelable: true });
          Object.defineProperty(ev, 'dataTransfer', { value: dt });
        }
        if (!ev.dataTransfer) {
          try {
            Object.defineProperty(ev, 'dataTransfer', { value: dt });
          } catch(e){}
        }
        target.el.dispatchEvent(ev);
      });
      diag('B drop: event drop terkirim (' + files.length + ' berkas)');
    } catch(e) {
      diag('B drop gagal: ' + String((e && e.message) || e));
      return 0;
    }
    return 5000;
  }
  function stratPaste(files){
    var target = targetTile();
    diag('C paste: dispatch ke ' +
      (target ? 'tile ' + target.key : 'document') +
      ' (editor tidak dikenal punya handler paste)');
    try {
      var dt = dataTransferFor(files);
      var ev;
      try {
        ev = new ClipboardEvent('paste',
          { bubbles: true, cancelable: true, clipboardData: dt });
      } catch(e) {
        ev = new Event('paste', { bubbles: true, cancelable: true });
        Object.defineProperty(ev, 'clipboardData', { value: dt });
      }
      (target ? target.el : document).dispatchEvent(ev);
    } catch(e) {
      diag('C paste gagal: ' + String((e && e.message) || e));
      return 0;
    }
    return 1200;
  }
  function install(files, sourceLabel){
    var names = files.map(function(f){ return f.name; });
    diag('pasang dari ' + sourceLabel + ': ' + names.join(', ') +
      ' (' + files[0].size + ' B)');
    return waitTiles(8000).then(function(n){
      diag('tile slot di halaman: ' + n +
        (n === 0 ? ' (editor belum selesai memuat template)' : ''));
      var before = snap();
      diag('snapshot awal: terisi ' + before.filled + '/' + before.total);
      var steps = [
        ['A DataTransfer ke #file', stratInput],
        ['B drop ke tile', stratDrop],
        ['C paste', stratPaste]
      ];
      var chain = Promise.resolve(null);
      steps.forEach(function(step){
        chain = chain.then(function(found){
          if (found) return found;
          var waitMs = 0;
          try { waitMs = step[1](files) || 0; } catch(e){
            diag(step[0] + ' error: ' + String((e && e.message) || e));
          }
          if (!waitMs) return null;
          return waitProof(before, names, waitMs).then(function(p){
            diag(step[0] + ': ' +
              (p ? 'TERVERIFIKASI ' + p : 'tidak ada perubahan slot'));
            return p;
          });
        });
      });
      return chain.then(function(found){
        if (found) {
          reportInstall('ok', found);
        } else {
          var now = snap();
          reportInstall('error',
            'semua strategi gagal; slot terisi ' + now.filled + '/' +
            now.total);
        }
      });
    }).catch(function(e){
      reportInstall('error', String((e && e.message) || e));
    });
  }
  // --- terima base64 chunked dari native ---
  var chunks = {};
  window.__antidopSlotBegin = function(id){ chunks[id] = {}; };
  window.__antidopSlotChunk = function(id, idx, part){
    if (!chunks[id]) chunks[id] = {};
    if (!chunks[id][idx]) chunks[id][idx] = [];
    chunks[id][idx].push(part);
  };
  window.__antidopSlotInstallBase64 = function(id, meta){
    try {
      var store = chunks[id] || {};
      delete chunks[id];
      var files = meta.map(function(m, idx){
        var b64 = (store[idx] || []).join('');
        var bin = atob(b64);
        var bytes = new Uint8Array(bin.length);
        for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
        return new File([bytes], m.name || 'slot.jpg', {
          type: m.type || 'image/jpeg', lastModified: Date.now()
        });
      });
      if (!files.length || !files[0].size) {
        reportInstall('error', 'base64 kosong dari native');
        return;
      }
      install(files, 'base64 lokal');
    } catch(e) {
      reportInstall('error', 'base64: ' + String((e && e.message) || e));
    }
  };
  // --- strategi terakhir: URL unggahan publik -> fetch -> File ---
  window.__antidopSlotInstallUrls = function(list){
    diag('E url: fetch ' + list.length + ' URL unggahan dari halaman');
    Promise.all(list.map(function(it){
      return fetch(it.url).then(function(r){
        diag('E url: HTTP ' + r.status);
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.blob();
      }).then(function(b){
        return new File([b], it.name || 'slot.jpg', {
          type: it.type || b.type || 'image/jpeg',
          lastModified: Date.now()
        });
      });
    })).then(function(files){
      install(files, 'URL unggahan');
    }).catch(function(e){
      diag('E url: fetch gagal (' + String((e && e.message) || e) +
        ') — kemungkinan CORS/COEP halaman menolak host unggahan');
      reportInstall('error', 'fetch URL gagal: ' +
        String((e && e.message) || e));
    });
  };
  diag('hook slot terpasang; #file=' +
    (document.getElementById('file') ? 'ada' : 'belum ada') +
    ', tile=' + tiles().length);
})();
""".trimIndent()
