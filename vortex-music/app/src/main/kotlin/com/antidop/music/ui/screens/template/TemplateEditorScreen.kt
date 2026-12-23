/*
 * Antidop Musik (C) 2026 - Layar editor Template dalam aplikasi.
 *
 * Render/export template tidak punya endpoint server-side (job hanya schema
 * slot/teks, watermark hanya cek status); prosesnya berjalan di halaman
 * editor situsnya (WebCodecs/WASM di halaman web). Halaman itu disematkan di
 * WebView layar ini — header aplikasi sendiri, tanpa address bar, tidak
 * keluar ke browser eksternal. Cookie berbagi CookieManager proses yang
 * sama dengan sesi tersembunyi TemplateWebSession, dan UA dibiarkan bawaan
 * WebView agar identik dengan sesi tersebut.
 *
 * Slot foto/video: WebChromeClient.onShowFileChooser -> ActivityResult.
 * Hasil Export: DownloadListener untuk http(s) (DownloadManager) dan
 * jembatan JS untuk blob:/data: (klik <a download> dicegat, isi blob
 * di-fetch di halaman lalu dikirim per potongan base64 ke Kotlin dan
 * disimpan ke Galeri/Downloads lewat MediaStore).
 */
package com.antidop.music.ui.screens.template

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.TemplateViralScraper
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

private const val TEMPLATE_HOST = "templateviral.web.id"
private const val DOWNLOAD_BRIDGE = "AntidopEditorDownload"
private const val MAX_EXPORT_BYTES = 600L * 1024 * 1024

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
private class FileChooserHolder { var callback: ValueCallback<Array<Uri>>? = null }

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
    var webGeneration by remember { mutableIntStateOf(0) }
    val holder = remember { WebViewHolder() }
    val fileChooser = remember { FileChooserHolder() }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    val downloadBridge = remember {
        TemplateDownloadBridge(
            context.applicationContext,
            onBusy = { busy -> savingState.value = busy },
            onMessage = { msg ->
                Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
            },
        )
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
        fileChooser.callback = null
        cb?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        )
    }

    BackHandler {
        val wv = holder.webView
        if (wv != null && wv.canGoBack()) wv.goBack() else navController.popBackStack()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> holder.webView?.onPause()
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
                TplLabel("Template — Editor", color = Tpl.Red)
                Text(
                    titleState.value.ifBlank { "Template" },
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
                                    fileChooser.callback?.onReceiveValue(null)
                                    fileChooser.callback = callback
                                    val intent = runCatching { params?.createIntent() }.getOrNull()
                                    if (intent == null) {
                                        fileChooser.callback = null
                                        callback?.onReceiveValue(null)
                                        return false
                                    }
                                    return try {
                                        fileLauncher.launch(intent)
                                        true
                                    } catch (e: Exception) {
                                        fileChooser.callback = null
                                        callback?.onReceiveValue(null)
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
        }
    }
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
