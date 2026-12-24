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
 * Hasil picker TIDAK diteruskan mentah ke WebView: Photo Picker Android
 * memberi proxy URI (content://media/picker/...) yang last_modified-nya
 * tidak konsisten antar-query, sehingga Chromium menolak berkasnya
 * (ERR_UPLOAD_FILE_CHANGED) dan slot diam-diam tidak berubah. Media pilihan
 * disiapkan dulu di proses aplikasi (grant picker memang untuk package ini):
 * foto dikonversi ke JPEG sRGB sisi terpanjang maks 2048 (PNG bila ada alfa
 * atau accept halaman hanya mengizinkan PNG) dengan orientasi EXIF diterapkan
 * dan nama berkas sederhana yang ekstensinya cocok mime-nya — foto HP mentah
 * (HEIC/HEIF, puluhan MP, nama panjang/aneh, ekstensi tak cocok isi) adalah
 * yang paling sering ditolak editor web tanpa pesan. Video disalin apa adanya
 * dengan nama ternormalisasi. Yang diserahkan URI FileProvider berkas cache
 * yang stabil itu, sesudah diverifikasi bisa dibaca ulang lewat resolver.
 * Kegagalan persiapan tidak ditelan: toast menyebut sebabnya dan berkas asli
 * dicoba sebagai jalan terakhir. Hook JS diagnostik (SLOT_HOOK_JS) memastikan
 * peristiwa change benar-benar sampai ke halaman dan berkasnya bisa didecode
 * di sana; toast sukses hanya muncul sesudah bukti itu, bukan sebelumnya.
 * Foto slot kini dipasang lewat unggahan publik (SlotPhotoUploader): foto
 * hasil konversi yang sama diunggah anonim ke Catbox (cadangan tmpfiles /
 * pixeldrain) sesudah pengguna memilihnya, callback chooser ditutup dengan
 * null, lalu halaman mengambil URL publiknya sendiri (fetch -> blob ->
 * File -> DataTransfer) ke input slot yang terakhir diklik. Jalur callback
 * URI lokal tetap jadi cadangan bila semua unggahan gagal, dan untuk video
 * (batas Catbox 200 MB). Bila fetch URL di halaman gagal, berkas yang sama
 * disuntikkan langsung sebagai base64. URL hasil unggahan bersifat publik;
 * overlay unggahan menyebutkannya satu baris kecil.
 * Hasil Export: DownloadListener untuk http(s) (DownloadManager) dan
 * jembatan JS untuk blob:/data: (klik <a download> dicegat, isi blob
 * di-fetch di halaman lalu dikirim per potongan base64 ke Kotlin dan
 * disimpan ke Galeri/Downloads lewat MediaStore).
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
import com.antidop.music.template.TemplateViralScraper
import java.io.File
import java.io.FileNotFoundException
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

/** Sisi terpanjang foto slot sesudah konversi; cukup untuk export 1080p. */
private const val SLOT_IMAGE_MAX_SIDE = 2048
private const val SLOT_JPEG_QUALITY = 92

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
 * Berkas foto yang sedang disuntikkan dari URL publik; disimpan supaya bila
 * fetch di halaman gagal, berkas yang sama bisa disuntikkan langsung
 * (base64) sekali saja. Dikosongkan sesudah berhasil atau sesudah dipakai.
 */
private class InjectFallbackHolder {
    var pending: List<PreparedSlotMedia>? = null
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
                Toast.makeText(
                    context.applicationContext, msg,
                    if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                ).show()
            },
            onInjectResult = { ok, msg ->
                if (ok) {
                    injectFallback.pending = null
                } else {
                    val pending = injectFallback.pending
                    injectFallback.pending = null
                    if (pending != null) {
                        // Fetch URL publik di halaman gagal (CORS/jaringan
                        // WebView): suntikkan berkas yang sama langsung.
                        scope.launch {
                            val script = withContext(Dispatchers.IO) {
                                buildBase64InjectScript(pending)
                            }
                            val wv = holder.webView
                            if (script != null && wv != null) {
                                wv.evaluateJavascript(SLOT_HOOK_JS, null)
                                wv.evaluateJavascript(script, null)
                            } else {
                                Toast.makeText(
                                    context.applicationContext,
                                    "Foto gagal dipasang ke slot. Ketuk slot lalu pilih lagi.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    } else {
                        Toast.makeText(
                            context.applicationContext,
                            "Foto gagal dipasang ke slot (${msg.take(60)}). " +
                                "Ketuk slot lalu pilih lagi.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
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

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileChooser.callback
        if (cb != null) {
            // parseResult menangani data Uri tunggal maupun clipData multi.
            val picked = WebChromeClient.FileChooserParams
                .parseResult(result.resultCode, result.data)
                ?.toList().orEmpty()
            if (picked.isEmpty()) {
                // Batal / tidak ada pilihan: selesaikan callback dengan null
                // agar input file halaman tidak menggantung.
                fileChooser.callback = null
                cb.onReceiveValue(null)
            } else {
                // Siapkan di IO (konversi foto / salin video bisa besar;
                // jangan blokir main thread). Foto yang berhasil disiapkan
                // diunggah ke Catbox (SlotPhotoUploader) lalu disuntikkan
                // ke input slot aktif dari URL publiknya; video dan semua
                // kegagalan unggahan memakai jalur callback URI lokal lama.
                // Kegagalan persiapan TIDAK ditelan: sebabnya di-toast dan
                // URI asli dicoba sebagai jalan terakhir.
                preparingState.value = true
                val accepts = fileChooser.acceptTypes
                scope.launch {
                    val warnings = mutableListOf<String>()
                    val prepared: List<PreparedSlotMedia> = try {
                        withContext(Dispatchers.IO) {
                            picked.map { uri ->
                                try {
                                    val media = preparePickedMedia(
                                        context.applicationContext, uri, fileChooser, accepts,
                                    )
                                    media.warning?.let { warnings += it }
                                    media
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: OutOfMemoryError) {
                                    warnings += "Memori tidak cukup untuk menyiapkan media " +
                                        "pilihan; berkas asli dicoba. Kalau slot tidak berubah, " +
                                        "pakai foto JPG/PNG yang lebih kecil."
                                    PreparedSlotMedia(uri, null, null, "", false, false)
                                } catch (e: Exception) {
                                    warnings += "Gagal menyiapkan media pilihan " +
                                        "(${slotFailureReason(e)}); berkas asli dicoba. " +
                                        "Kalau slot tidak berubah, pilih berkas lain."
                                    PreparedSlotMedia(uri, null, null, "", false, false)
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        preparingState.value = false
                        uploadState.value = null
                        throw e
                    } catch (e: Exception) {
                        picked.map { PreparedSlotMedia(it, null, null, "", false, false) }
                    }

                    // Jalur unggahan hanya untuk foto yang berkas hasil
                    // persiapannya ada dan muat batas Catbox. Video selalu
                    // lokal; yang melebihi batas diberi pesan jelas.
                    val oversize = prepared.firstOrNull {
                        (it.file?.length() ?: 0L) > SlotPhotoUploader.MAX_UPLOAD_BYTES
                    }
                    val canUpload = prepared.isNotEmpty() && oversize == null &&
                        prepared.all { it.isImage && it.file != null }

                    var uploaded: List<SlotPhotoUploader.Uploaded>? = null
                    var uploadFailure: String? = null
                    if (canUpload) {
                        val results = mutableListOf<SlotPhotoUploader.Uploaded>()
                        for ((index, media) in prepared.withIndex()) {
                            uploadState.value =
                                UploadUi("Catbox", 0, index + 1, prepared.size)
                            when (val result = SlotPhotoUploader.upload(
                                media.file!!, media.mime,
                            ) { service, percent ->
                                uploadState.value =
                                    UploadUi(service, percent, index + 1, prepared.size)
                            }) {
                                is SlotPhotoUploader.Result.Success ->
                                    results += result.uploaded
                                is SlotPhotoUploader.Result.Failure -> {
                                    uploadFailure = result.reason
                                    break
                                }
                            }
                        }
                        if (uploadFailure == null) uploaded = results
                    }
                    uploadState.value = null
                    preparingState.value = false

                    // Hanya serahkan bila callback ini masih yang aktif
                    // (belum dibatalkan permintaan baru / layar ditutup).
                    if (fileChooser.callback === cb) {
                        fileChooser.callback = null
                        // Pastikan halaman tidak dalam keadaan ter-pause
                        // saat menerima hasil chooser / suntikan.
                        holder.webView?.onResume()
                        val done = uploaded
                        if (done != null) {
                            // Tutup chooser dulu (null), baru suntikkan dari
                            // URL publik sesudah peristiwa cancel-nya lewat,
                            // supaya berkas suntikan tidak ikut terhapus.
                            cb.onReceiveValue(null)
                            injectUploadedPhotos(holder, done, prepared, injectFallback)
                            warnings.firstOrNull()?.let { warning ->
                                Toast.makeText(context, warning, Toast.LENGTH_LONG).show()
                            }
                        } else {
                            val sentAt = System.currentTimeMillis()
                            cb.onReceiveValue(prepared.map { it.uri }.toTypedArray())
                            when {
                                uploadFailure != null -> Toast.makeText(
                                    context,
                                    "Upload foto gagal ($uploadFailure); " +
                                        "foto dipasang lewat jalur lokal.",
                                    Toast.LENGTH_LONG,
                                ).show()
                                oversize != null && oversize.isVideo -> Toast.makeText(
                                    context,
                                    "Video ini terlalu besar untuk Catbox " +
                                        "(maks 200 MB); dipasang lewat jalur lokal.",
                                    Toast.LENGTH_LONG,
                                ).show()
                                oversize != null -> Toast.makeText(
                                    context,
                                    "Foto ini terlalu besar untuk Catbox " +
                                        "(maks 200 MB); dipasang lewat jalur lokal.",
                                    Toast.LENGTH_LONG,
                                ).show()
                                else -> warnings.firstOrNull()?.let { warning ->
                                    Toast.makeText(context, warning, Toast.LENGTH_LONG).show()
                                }
                            }
                            // Sukses tidak diklaim di sini: hook JS di
                            // halaman yang membuktikan change sampai +
                            // berkas ter-decode, lalu toast lewat jembatan.
                            scheduleSlotResponseCheck(
                                holder, sentAt, context.applicationContext,
                            )
                        }
                    }
                }
            }
        }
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
                Lifecycle.Event.ON_RESUME -> holder.webView?.onResume()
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
                                // UA bawaan WebView: identik sesi tersembunyi.
                            }
                            runCatching {
                                val cookies = CookieManager.getInstance()
                                cookies.setAcceptCookie(true)
                                cookies.setAcceptThirdPartyCookies(this, true)
                            }
                            addJavascriptInterface(downloadBridge, DOWNLOAD_BRIDGE)
                            webViewClient = object : WebViewClient() {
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
                                    return try {
                                        fileLauncher.launch(buildFileChooserIntent(params))
                                        true
                                    } catch (e: Exception) {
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
 * (untuk diunggah ke Catbox bila foto; null bila persiapan gagal dan URI
 * asli yang dicoba), mime berkas itu, jenis media, dan peringatan jujur
 * bila ada.
 */
private class PreparedSlotMedia(
    val uri: Uri,
    val warning: String?,
    val file: File?,
    val mime: String,
    val isImage: Boolean,
    val isVideo: Boolean,
)

/** Sebab kegagalan persiapan dalam bahasa singkat untuk toast diagnostik. */
private fun slotFailureReason(e: Throwable): String = when (e) {
    is SecurityException -> "izin baca berkas ditolak"
    is FileNotFoundException -> "berkas tidak ditemukan"
    else -> "berkas tidak bisa dibaca"
}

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
 * Kenapa tidak diteruskan mentah, dua lapis:
 * 1. Proxy URI Photo Picker (content://media/picker/...) melaporkan
 *    last_modified yang berubah-ubah, sehingga Chromium menolak berkasnya
 *    saat halaman membacanya (ERR_UPLOAD_FILE_CHANGED) tanpa pesan apa pun.
 * 2. Foto HP mentah sering ditolak editor web diam-diam: HEIC/HEIF yang
 *    tidak bisa didecode Chromium, dimensi puluhan MP / berkas belasan MB
 *    melewati batas canvas/editor, nama tampilan sangat panjang (salinan
 *    gagal ENAMETOOLONG) atau ekstensinya tidak cocok isi sehingga mime
 *    hasil query kosong/octet-stream dan validasi tipe editor gagal.
 *
 * Karena itu foto (selain GIF/SVG yang memang dibaca Chromium apa adanya)
 * dikonversi ke JPEG sRGB sisi terpanjang maks [SLOT_IMAGE_MAX_SIDE] dengan
 * orientasi EXIF diterapkan — PNG bila foto punya alfa atau accept halaman
 * hanya mengizinkan PNG; bila accept hanya mengizinkan format lain (mis.
 * WebP) berkas disalin apa adanya. Video selalu disalin apa adanya.
 * Nama berkas hasil selalu sederhana ("slot-<waktu>.jpg" dsb.) dengan
 * ekstensi yang cocok mime-nya, lalu URI-nya diverifikasi bisa di-query dan
 * dibaca ulang lewat resolver sebelum diserahkan. Konversi yang gagal tidak
 * ditelan: berkas asli disalin dan [PreparedSlotMedia.warning] menyebut
 * sebabnya untuk di-toast pemanggil. Berkas dicatat di holder dan baru
 * dihapus saat editor ditutup, karena halaman dapat membaca ulang berkasnya
 * saat export.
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

    var warning: String? = null
    val keepAsIs = mime == "image/gif" || mime == "image/svg+xml" ||
        displayExt == "gif" || displayExt == "svg"
    if (isImage && !keepAsIs) {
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
                    warning = null,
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
                warning = "Foto pilihan terlalu besar untuk dikonversi " +
                    "(memori tidak cukup); berkas asli dicoba. Kalau slot " +
                    "tidak berubah, pakai foto JPG/PNG yang lebih kecil."
            } catch (e: Exception) {
                val format = mime.substringAfter('/', "").uppercase(Locale.US)
                    .ifEmpty { displayExt.uppercase(Locale.US) }
                    .ifEmpty { "pilihan" }
                warning = "Foto $format gagal dikonversi " +
                    "(${slotFailureReason(e)}); berkas asli dicoba. Kalau " +
                    "slot tidak berubah, pakai foto JPG/PNG."
            }
        }
    }

    // Video / GIF / SVG / format khusus accept / jalan terakhir sesudah
    // konversi gagal: salin apa adanya dengan nama ternormalisasi yang
    // ekstensinya berasal dari mime (bukan nama tampilan yang bisa panjang,
    // berkarakter aneh, atau ekstensinya menipu isi).
    val extFromMime = MimeTypeMap.getSingleton()
        .getExtensionFromMimeType(mime).orEmpty()
    val copyExt = extFromMime.ifEmpty { displayExt }.ifEmpty {
        when {
            isImage -> "jpg"
            mime.startsWith("video/") -> "mp4"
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
        mime.startsWith("video/") -> "video"
        else -> null
    }
    val destMime = mime.ifBlank {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(copyExt).orEmpty()
    }.ifBlank { "application/octet-stream" }
    return PreparedSlotMedia(
        uri = slotProviderUri(context, dest, family),
        warning = warning,
        file = dest,
        mime = destMime,
        isImage = isImage,
        isVideo = mime.startsWith("video/"),
    )
}

/** Nama berkas slot sederhana dan unik; tanpa sisa nama tampilan picker. */
private fun slotFileName(ext: String): String =
    "slot-${System.currentTimeMillis()}-${System.nanoTime() % 100000}.$ext"

/**
 * URI FileProvider untuk berkas slot + verifikasi baca ulang lewat resolver
 * (mime keluarga yang diharapkan, nama/ukuran dari query, dan byte pertama
 * benar-benar terbaca). Gagal verifikasi = lempar, supaya pemanggil beralih
 * ke berkas asli dengan toast diagnostik alih-alih menyerahkan URI mati.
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
 * Suntikkan foto yang sudah terunggah ke input slot aktif halaman editor:
 * JS mengambil URL publiknya (fetch -> blob -> File -> DataTransfer),
 * memasangnya ke input yang terakhir diklik pengguna, lalu dispatch
 * input/change. Berkas aslinya disimpan di [fallback] supaya kegagalan
 * fetch di halaman bisa disusul suntikan base64 langsung sekali saja.
 * Dijeda sebentar sesudah callback chooser ditutup null agar peristiwa
 * cancel dari Chromium tidak menghapus berkas suntikan.
 */
private fun injectUploadedPhotos(
    holder: WebViewHolder,
    uploaded: List<SlotPhotoUploader.Uploaded>,
    prepared: List<PreparedSlotMedia>,
    fallback: InjectFallbackHolder,
) {
    val webView = holder.webView ?: return
    fallback.pending = prepared
    val list = JSONArray()
    uploaded.forEachIndexed { index, item ->
        val media = prepared.getOrNull(index)
        list.put(
            JSONObject()
                .put("url", item.url)
                .put("name", media?.file?.name ?: "slot.jpg")
                .put("type", media?.mime ?: "image/jpeg")
        )
    }
    val script = "window.__antidopInjectUrls && window.__antidopInjectUrls($list)"
    Handler(Looper.getMainLooper()).postDelayed({
        if (holder.webView !== webView) return@postDelayed
        runCatching {
            webView.evaluateJavascript(SLOT_HOOK_JS, null)
            webView.evaluateJavascript(script, null)
        }
    }, 400)
}

/**
 * Skrip suntikan base64 langsung (cadangan bila fetch URL publik gagal di
 * halaman). Null bila berkasnya hilang atau totalnya terlalu besar untuk
 * satu evaluateJavascript yang aman.
 */
private fun buildBase64InjectScript(prepared: List<PreparedSlotMedia>): String? {
    val maxTotalBytes = 6L * 1024 * 1024
    var total = 0L
    val list = JSONArray()
    for (media in prepared) {
        val file = media.file ?: return null
        total += file.length()
        if (total > maxTotalBytes) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        list.put(
            JSONObject()
                .put("name", file.name)
                .put("type", media.mime.ifBlank { "image/jpeg" })
                .put(
                    "data",
                    android.util.Base64.encodeToString(
                        bytes, android.util.Base64.NO_WRAP,
                    ),
                )
        )
    }
    if (list.length() == 0) return null
    return "window.__antidopInjectBase64 && window.__antidopInjectBase64($list)"
}

/**
 * Sesudah callback chooser diserahkan, beri halaman waktu memprosesnya lalu
 * periksa catatan hook diagnostik: bila peristiwa change tidak pernah sampai
 * (callback ditolak Chromium / input tidak merespons), toast jujur bersyarat
 * — bukan klaim gagal mutlak, karena editor yang memakai API pemilih lain
 * bisa saja berhasil tanpa peristiwa change yang terlihat hook.
 */
private fun scheduleSlotResponseCheck(
    holder: WebViewHolder,
    sentAt: Long,
    appContext: Context,
) {
    val webView = holder.webView ?: return
    Handler(Looper.getMainLooper()).postDelayed({
        if (holder.webView !== webView) return@postDelayed
        runCatching {
            webView.evaluateJavascript(
                "(window.__antidopLastSlot && " +
                    "window.__antidopLastSlot.at >= ${sentAt - 1000}) ? 'seen' : 'none'"
            ) { result ->
                if (result == "\"none\"") {
                    Toast.makeText(
                        appContext,
                        "Berkas sudah dikirim, tapi editor belum merespons. " +
                            "Kalau slot belum berubah, ketuk slot lalu pilih lagi.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }, 3500)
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
                Toast.makeText(context, "Mengunduh hasil export…", Toast.LENGTH_SHORT).show()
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

    /**
     * Laporan hook diagnostik slot (SLOT_HOOK_JS): "ok" berarti peristiwa
     * change sampai ke halaman dan berkasnya ter-decode di sana; "error"
     * berarti editor menerima berkasnya tapi formatnya gagal dibaca.
     */
    @JavascriptInterface
    fun slotStatus(status: String, message: String) {
        val ok = status == "ok"
        mainHandler.post { onSlotMessage(message, ok) }
    }

    /**
     * Hasil suntikan foto dari URL publik (atau base64 cadangan) ke input
     * slot: "ok" berarti berkas terpasang + change terkirim (toast sukses
     * datang dari hook diagnostik yang sama); "error" memicu cadangan
     * berikutnya di Kotlin.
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
 * Hook diagnostik slot di halaman editor: dengarkan peristiwa change pada
 * input file (yang terpasang di dokumen maupun yang dibuat dinamis lalu
 * di-click programatis tanpa ditempel ke DOM), catat berkas terakhir di
 * window.__antidopLastSlot untuk pemeriksaan scheduleSlotResponseCheck, dan
 * uji decode berkasnya di konteks halaman (createImageBitmap untuk foto,
 * metadata <video> untuk video). Hasilnya dilaporkan ke Kotlin lewat
 * jembatan yang sama dengan unduhan. Bagian diagnostiknya murni pengamat:
 * tidak preventDefault, tidak mengubah berkas. Hook yang sama juga mencatat
 * input file yang terakhir diklik (slot aktif) dan menyediakan penyuntik
 * foto hasil unggahan Catbox (__antidopInjectUrls: fetch URL publik ->
 * blob -> File -> DataTransfer -> dispatch input/change; cadangan
 * __antidopInjectBase64). Semua jalurnya dibungkus try/catch supaya
 * kegagalan hook tidak pernah mengganggu editor.
 */
private val SLOT_HOOK_JS = """
(function(){
  if (window.__antidopSlotHook) return;
  window.__antidopSlotHook = true;
  var lastKey = '';
  var lastAt = 0;
  function report(status, msg){
    try { $DOWNLOAD_BRIDGE.slotStatus(status, msg); } catch(e){}
  }
  function check(file){
    var key = file.name + '|' + file.size + '|' + file.lastModified;
    var now = Date.now();
    if (key === lastKey && now - lastAt < 3000) return;
    lastKey = key;
    lastAt = now;
    var type = file.type || '';
    window.__antidopLastSlot = {
      name: file.name, type: type, size: file.size, at: now, status: 'checking'
    };
    function ok(kind){
      if (window.__antidopLastSlot) window.__antidopLastSlot.status = 'ok';
      report('ok', kind === 'video' ? 'Video diterima editor' : 'Foto diterima editor');
    }
    function bad(kind){
      if (window.__antidopLastSlot) window.__antidopLastSlot.status = 'error';
      if (kind === 'video') {
        report('error', 'Editor menerima video, tapi formatnya (' +
          (type || 'tidak dikenal') + ') gagal dibaca. Kalau slot tidak ' +
          'berubah, pakai video MP4 H.264.');
      } else {
        report('error', 'Editor menerima foto, tapi formatnya (' +
          (type || 'tidak dikenal') + ') gagal dibaca. Coba foto JPG/PNG lain.');
      }
    }
    try {
      if (type === 'image/gif' || type === 'image/svg+xml') {
        ok('image');
      } else if (type.indexOf('image/') === 0) {
        if (window.createImageBitmap) {
          createImageBitmap(file).then(function(b){
            try { b.close(); } catch(e){}
            ok('image');
          }, function(){ bad('image'); });
        } else {
          var img = new Image();
          var imgUrl = URL.createObjectURL(file);
          img.onload = function(){ URL.revokeObjectURL(imgUrl); ok('image'); };
          img.onerror = function(){ URL.revokeObjectURL(imgUrl); bad('image'); };
          img.src = imgUrl;
        }
      } else if (type.indexOf('video/') === 0) {
        var v = document.createElement('video');
        var vidUrl = URL.createObjectURL(file);
        var done = false;
        v.preload = 'metadata';
        v.muted = true;
        v.onloadedmetadata = function(){
          if (done) return;
          done = true;
          URL.revokeObjectURL(vidUrl);
          ok('video');
        };
        v.onerror = function(){
          if (done) return;
          done = true;
          URL.revokeObjectURL(vidUrl);
          bad('video');
        };
        setTimeout(function(){
          if (!done) { done = true; URL.revokeObjectURL(vidUrl); }
        }, 10000);
        v.src = vidUrl;
      } else {
        if (window.__antidopLastSlot) window.__antidopLastSlot.status = 'error';
        report('error', 'Editor menerima berkas tanpa format media yang ' +
          'dikenal (' + (type || 'kosong') + '). Coba foto JPG/PNG atau video MP4.');
      }
    } catch(e) {
      // Diagnostik gagal tidak boleh mengganggu editor.
    }
  }
  function watch(input){
    try {
      if (!input || input.__antidopWatched) return;
      input.__antidopWatched = true;
      input.addEventListener('change', function(){
        if (input.files && input.files[0]) check(input.files[0]);
      });
    } catch(e){}
  }
  document.addEventListener('change', function(e){
    var t = e.target;
    if (t && t.tagName === 'INPUT' && t.type === 'file') {
      window.__antidopActiveInput = t;
      if (t.files && t.files[0]) check(t.files[0]);
    }
  }, true);
  document.addEventListener('click', function(e){
    var t = e.target;
    if (t && t.tagName === 'INPUT' && t.type === 'file') {
      window.__antidopActiveInput = t;
      watch(t);
    }
  }, true);
  try {
    var proto = window.HTMLInputElement && HTMLInputElement.prototype;
    if (proto && proto.click && !proto.__antidopClickHook) {
      var origClick = proto.click;
      proto.__antidopClickHook = true;
      proto.click = function(){
        try {
          if (this.type === 'file') {
            window.__antidopActiveInput = this;
            watch(this);
          }
        } catch(e){}
        return origClick.apply(this, arguments);
      };
    }
  } catch(e){}
  function reportInject(status, msg){
    try { $DOWNLOAD_BRIDGE.slotInjectStatus(status, msg); } catch(e){}
  }
  function pickInput(){
    var active = window.__antidopActiveInput;
    var all = document.querySelectorAll('input[type="file"]');
    if (active && active.isConnected) return active;
    if (all.length === 1) return all[0];
    if (active) return active;
    return all[0] || null;
  }
  function assignFiles(files){
    var input = pickInput();
    if (!input || !files.length) return false;
    watch(input);
    var dt = new DataTransfer();
    files.forEach(function(f){ dt.items.add(f); });
    input.files = dt.files;
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  }
  window.__antidopInjectUrls = function(list){
    Promise.all(list.map(function(it){
      return fetch(it.url).then(function(r){
        if (!r.ok) throw new Error('HTTP ' + r.status);
        return r.blob();
      }).then(function(b){
        return new File([b], it.name || 'slot.jpg', {
          type: it.type || b.type || 'image/jpeg',
          lastModified: Date.now()
        });
      });
    })).then(function(files){
      if (assignFiles(files)) reportInject('ok', '');
      else reportInject('error', 'input slot tidak ditemukan');
    }).catch(function(e){
      reportInject('error', String((e && e.message) || e));
    });
  };
  window.__antidopInjectBase64 = function(list){
    try {
      var files = list.map(function(it){
        var bin = atob(it.data);
        var bytes = new Uint8Array(bin.length);
        for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
        return new File([bytes], it.name || 'slot.jpg', {
          type: it.type || 'image/jpeg',
          lastModified: Date.now()
        });
      });
      if (assignFiles(files)) reportInject('ok', '');
      else reportInject('error', 'input slot tidak ditemukan');
    } catch(e) {
      reportInject('error', String((e && e.message) || e));
    }
  };
})();
""".trimIndent()
