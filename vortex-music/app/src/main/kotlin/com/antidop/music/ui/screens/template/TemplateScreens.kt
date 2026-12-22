/*
 * Antidop Musik (C) 2026 - Mode Template
 * Galeri template viral + editor (WebView) dengan unggah foto/video dan simpan hasil ke galeri.
 */
package com.antidop.music.ui.screens.template

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.antidop.music.LocalPlayerAwareWindowInsets
import com.antidop.music.template.TemplateItem
import com.antidop.music.template.TemplateViralScraper
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

private val Lime = Color(0xFFC8F542)

// ───────────────────────── Galeri ─────────────────────────

internal fun fmtDuration(sec: Double?): String? {
    val t = sec?.toInt() ?: return null
    if (t <= 0) return null
    return "%d:%02d".format(t / 60, t % 60)
}

@Composable
fun TemplateHomeScreen(navController: NavController) {
    var items by remember { mutableStateOf<List<TemplateItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<TemplateItem>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var appFilter by remember { mutableStateOf("Semua") }

    LaunchedEffect(reload) {
        loading = true
        items = runCatching { TemplateViralScraper.load(force = reload > 0) }.getOrDefault(emptyList())
        loading = false
    }
    // Pencarian lewat API (ditunda 450 ms agar tidak membebani server)
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { searchResults = null; searching = false; return@LaunchedEffect }
        searching = true
        kotlinx.coroutines.delay(450)
        searchResults = runCatching { TemplateViralScraper.search(query = q) }.getOrDefault(emptyList())
        searching = false
    }

    val base = searchResults ?: items
    val apps = remember(base) { listOf("Semua") + base.map { it.appLabel }.distinct().sorted() }
    val shown = remember(base, appFilter) { base.filter { appFilter == "Semua" || it.appLabel == appFilter } }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val openDetail: (String) -> Unit = { id ->
        navController.navigate("template_detail/" + URLEncoder.encode(id, "UTF-8"))
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = bottomPad + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Template Viral", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Pakai Antidop Template dengan fotomu sendiri.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f)
                )
            }
        }
        // Video Tipografi Antidop (template canvas bawaan: cukup ganti foto)
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A0D18), Color(0xFF12090C))))
                    .border(1.dp, Color(0xFFFF3075).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                    .clickable { navController.navigate("template_typo") }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFF3075)),
                    contentAlignment = Alignment.Center
                ) { Text("Aa", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Video Tipografi Antidop", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Ganti foto, atur posisi wajah, ekspor MP4 beraudio. Gerak, huruf, dan transisi sudah jadi.",
                        color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1B2412), Color(0xFF0E1408))))
                    .border(1.dp, Lime.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .clickable { navController.navigate("template_editor") }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Lime),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF16200A), modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Buat template dari link", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Tempel link CapCut, Alight Motion, TikTok atau YouTube, lalu ganti dengan fotomu.",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth().height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                Spacer(Modifier.width(10.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Lime),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Cari judul, ID, atau lagu…", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f), fontSize = 15.sp)
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp).clickable { query = "" })
                }
            }
        }
        if (apps.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(apps) { c ->
                        val sel = c == appFilter
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) Lime else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                                .clickable { appFilter = c }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(c, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = if (sel) Color(0xFF16200A) else MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            }
        }

        when {
            loading || searching -> items(6) { ShimmerCard() }
            shown.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (base.isEmpty() && query.isBlank()) "Galeri belum bisa dimuat" else "Tidak ada template yang cocok",
                        fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (base.isEmpty() && query.isBlank()) "Periksa koneksi, atau buka situs template langsung di editor."
                        else "Coba kata kunci atau aplikasi lain.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Coba lagi", Icons.Rounded.Refresh, true) { reload++ }
                        PillButton("Buka editor", Icons.Rounded.OpenInBrowser, false) { navController.navigate("template_editor") }
                    }
                }
            }
            else -> items(shown, key = { it.id }) { t ->
                Box(
                    Modifier
                        .fillMaxWidth().aspectRatio(0.62f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                        .clickable { openDetail(t.id) }
                ) {
                    AsyncImage(
                        model = t.coverUrl, contentDescription = t.title,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0.50f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))
                        )
                    )
                    Row(
                        Modifier.align(Alignment.TopStart).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text(t.appLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        if (t.tier.isNotBlank() && !t.tier.equals("free", true)) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFC53D)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(t.tier.uppercase(), color = Color(0xFF2A1D00), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                        Text(
                            t.title.ifBlank { "Template #${t.id}" },
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        val meta = listOfNotNull(t.slots?.takeIf { it > 0 }?.let { "$it foto" }, fmtDuration(t.durationS)).joinToString(" • ")
                        if (meta.isNotEmpty()) Text(meta, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PillButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (filled) Lime else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (filled) Color(0xFF16200A) else MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (filled) Color(0xFF16200A) else MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun ShimmerCard() {
    val a by rememberInfiniteTransition(label = "sh").animateFloat(
        0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "sha"
    )
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.62f).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f * a))
    )
}

// ───────────────────────── Editor (WebView) ─────────────────────────

class TemplateWebBridge(private val context: Context) {
    private var tmp: File? = null
    private var fileName = "template.mp4"
    private var mime = "video/mp4"
    private val main = Handler(Looper.getMainLooper())

    private fun toast(msg: String) = main.post { Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }

    @JavascriptInterface fun begin(name: String?, type: String?) {
        fileName = (name?.takeIf { it.isNotBlank() } ?: "template-${System.currentTimeMillis()}.mp4").replace(Regex("[\\\\/:*?\"<>|]"), "_")
        mime = type?.takeIf { it.isNotBlank() } ?: "video/mp4"
        tmp = File(context.cacheDir, "tpl_${System.currentTimeMillis()}.part").also { it.delete() }
    }

    @JavascriptInterface fun chunk(b64: String?) {
        val f = tmp ?: return
        if (b64.isNullOrEmpty()) return
        runCatching { f.appendBytes(Base64.decode(b64, Base64.DEFAULT)) }
    }

    @JavascriptInterface fun end() {
        val f = tmp ?: return
        tmp = null
        Thread {
            val ok = runCatching { saveToGallery(f) }.getOrDefault(false)
            f.delete()
            toast(if (ok) "Tersimpan di galeri (Movies/Antidop Template)" else "Gagal menyimpan file")
        }.start()
    }

    @JavascriptInterface fun fail(msg: String?) { toast("Gagal mengambil file: ${msg.orEmpty()}") }

    private fun saveToGallery(src: File): Boolean {
        val isVideo = mime.startsWith("video")
        val isImage = mime.startsWith("image")
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = when {
                isVideo -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                isImage -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val dir = when {
                isVideo -> Environment.DIRECTORY_MOVIES + "/Antidop Template"
                isImage -> Environment.DIRECTORY_PICTURES + "/Antidop Template"
                else -> Environment.DIRECTORY_DOWNLOADS + "/Antidop Template"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } } ?: return false
            values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return true
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Antidop Template").apply { mkdirs() }
        src.copyTo(File(dir, fileName), overwrite = true)
        return true
    }
}

private fun blobDownloadScript(url: String, name: String): String {
    val safeUrl = url.replace("\\", "\\\\").replace("'", "\\'")
    val safeName = name.replace("\\", "\\\\").replace("'", "\\'")
    return """
        (function(){
          fetch('$safeUrl').then(function(r){return r.blob();}).then(function(b){
            var rd = new FileReader();
            rd.onloadend = function(){
              var d = rd.result; var base = d.substring(d.indexOf(',')+1);
              AntidopBridge.begin('$safeName', b.type || 'video/mp4');
              var CH = 262144;
              for (var i=0;i<base.length;i+=CH){ AntidopBridge.chunk(base.substring(i,i+CH)); }
              AntidopBridge.end();
            };
            rd.onerror = function(){ AntidopBridge.fail('baca blob'); };
            rd.readAsDataURL(b);
          }).catch(function(e){ AntidopBridge.fail(String(e)); });
        })();
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TemplateWebScreen(navController: NavController, startUrl: String, isTab: Boolean = false) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("Template") }
    var chooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        chooserCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        chooserCallback = null
    }
    val bottomPad = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = canGoBack || !isTab) {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else navController.popBackStack()
    }
    DisposableEffect(Unit) { onDispose { webView?.destroy() } }

    Column(Modifier.fillMaxSize().background(Color(0xFF0A0A0B)).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isTab) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.popBackStack() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White)
                }
            } else Spacer(Modifier.width(8.dp))
            Text(pageTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { webView?.reload() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Refresh, "Muat ulang", tint = Color.White)
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable {
                    val u = webView?.url ?: startUrl
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.OpenInBrowser, "Buka di browser", tint = Color.White) }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Lime, trackColor = Color.Transparent)
        } else Spacer(Modifier.height(2.dp))

        AndroidView(
            modifier = Modifier.fillMaxSize().padding(bottom = bottomPad),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#0A0A0B"))
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        allowFileAccess = false
                        allowContentAccess = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        setSupportZoom(false)
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    addJavascriptInterface(TemplateWebBridge(ctx.applicationContext), "AntidopBridge")

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val u = request.url
                            val host = u.host.orEmpty()
                            val internal = u.scheme == "blob" || u.scheme == "data" || host.endsWith("templateviral.web.id")
                            if (internal) return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            return true
                        }
                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                        override fun onReceivedTitle(view: WebView, title: String?) {
                            if (!title.isNullOrBlank()) pageTitle = title.substringBefore(" | ").take(40)
                        }
                        override fun onShowFileChooser(
                            webView: WebView, filePathCallback: ValueCallback<Array<Uri>>, params: FileChooserParams
                        ): Boolean {
                            chooserCallback?.onReceiveValue(null)
                            chooserCallback = filePathCallback
                            val types = params.acceptTypes?.flatMap { it.split(",") }?.map { it.trim() }
                                ?.filter { it.isNotEmpty() }?.toTypedArray()
                            val mimeTypes = if (types.isNullOrEmpty()) arrayOf("image/*", "video/*") else types
                            return runCatching { chooser.launch(mimeTypes); true }.getOrElse {
                                chooserCallback?.onReceiveValue(null); chooserCallback = null; false
                            }
                        }
                    }
                    setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        val name = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType)
                        if (url.startsWith("blob:")) {
                            evaluateJavascript(blobDownloadScript(url, name), null)
                            Toast.makeText(ctx, "Menyimpan video…", Toast.LENGTH_SHORT).show()
                        } else if (url.startsWith("http")) {
                            runCatching {
                                val req = DownloadManager.Request(Uri.parse(url))
                                    .setMimeType(mimeType)
                                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url).orEmpty())
                                    .addRequestHeader("User-Agent", userAgent)
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                                (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                                Toast.makeText(ctx, "Mengunduh $name", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    loadUrl(startUrl)
                    webView = this
                }
            }
        )
    }
}

fun decodeTemplateUrl(raw: String?): String =
    runCatching { URLDecoder.decode(raw.orEmpty(), "UTF-8") }.getOrDefault(TemplateViralScraper.BASE_URL)
        .ifBlank { TemplateViralScraper.BASE_URL }
