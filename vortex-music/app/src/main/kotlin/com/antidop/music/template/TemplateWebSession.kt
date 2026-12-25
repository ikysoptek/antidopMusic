/*
 * Antidop Musik (C) 2026
 * Sesi browser tersembunyi untuk TemplateViral — jalur UTAMA list/detail.
 *
 * Server menolak HTTP client mentah (403) walau header browser ditiru, jadi
 * permintaan JSON dijalankan dari dalam WebView yang memuat halaman situsnya
 * sendiri (https://templateviral.web.id): JS + DOM storage + cookie aktif,
 * lalu fetch same-origin /api/... lewat evaluateJavascript dan hasilnya
 * dikembalikan ke Kotlin lewat JavascriptInterface bridge. Ini jalur browser
 * normal situsnya — tidak ada bypass CAPTCHA; bila situs menampilkan
 * tantangan interaktif, fetch tetap ditolak dan pemanggil jatuh ke fallback
 * plain/HPKE dengan pesan error manusiawi.
 *
 * Satu WebView dipakai ulang seumur proses, dibuat dari Application context
 * (tidak menahan Activity), semua operasi WebView di main thread, request
 * diantrekan dengan Mutex dan dibatasi timeout. Cookie + UA sesi ini juga
 * diekspos untuk cover (Coil) dan pratinjau/unduhan (ExoPlayer/DownloadManager)
 * supaya media memakai sesi yang sama dengan yang lolos gerbang server.
 */
package com.antidop.music.template

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Kegagalan jalur WebView; pesannya selalu manusiawi (tanpa kode mentah). */
class TemplateWebException(message: String) : Exception(message)

/**
 * Identitas browser untuk semua WebView Template (editor + sesi
 * tersembunyi), supaya halaman editor memperlakukan aplikasi seperti
 * Chrome Android biasa, bukan in-app browser.
 *
 * Akar blokir preview CapCut (dibedah dari bundle web-nya,
 * app/player.js bootEngine): engine CapCut butuh SharedArrayBuffer
 * (thread WASM) dan halaman menolak jalan bila
 * `crossOriginIsolated == false` dengan pesan "This preview needs
 * your phone's regular browser... Open in Chrome". Server sudah
 * mengirim COOP same-origin + COEP require-corp, tetapi Android
 * WebView tidak mengisolasi renderer per situs sehingga flag itu
 * tetap false di WebView biasa — UA saja tidak cukup.
 *
 * Lapisan fix-nya:
 * 1. UA Chrome reguler: penanda "; wv" dan "Version/4.0" bawaan
 *    WebView dibuang (model HP + versi Chrome asli dipertahankan).
 * 2. Allowlist cross-origin-isolated APIs (androidx.webkit 1.18,
 *    Profile.setCrossOriginIsolatedAllowlist) khusus origin
 *    templateviral.web.id, bila WebView HP mendukungnya.
 * 3. Header Document-Isolation-Policy yang disyaratkan allowlist itu
 *    tidak dikirim server, jadi dokumen utama diambilkan ulang lewat
 *    shouldInterceptRequest (termasuk jalur service worker) dengan
 *    header DIP ditambahkan; header COOP/COEP/CORP server diteruskan.
 * 4. Shim document-start: hanya bila SharedArrayBuffer benar-benar
 *    bisa dibuat, flag crossOriginIsolated ditegaskan true (allowlist
 *    memberi API-nya tapi flag bisa tetap false), dan
 *    navigator.userAgentData dibersihkan dari brand "Android WebView".
 *    Bila SAB tetap tidak tersedia (WebView lama), shim tidak
 *    memalsukan apa pun dan pesan halaman tetap jujur.
 * Semua langkah runCatching + cek fitur: WebView lama tidak crash,
 * transport Finder/AM yang sudah jalan tidak diubah perilakunya.
 */
object TemplateBrowserIdentity {
    private const val ORIGIN = "https://templateviral.web.id"
    private const val HOST = "templateviral.web.id"

    // Ditangkap di MAIN thread saat apply() mengonfigurasi WebView.
    // shouldInterceptRequest (WebViewClient maupun ServiceWorkerClient)
    // berjalan di thread IO dan DILARANG menyentuh objek WebView apa pun
    // (settings/URL/JS dari view -> checkThread crash,
    // build #97); intercept hanya membaca dua variabel volatile ini
    // plus request.url/headers.
    @Volatile private var capturedUserAgent: String? = null
    @Volatile private var coiInterceptEnabled = false

    fun chromeUserAgent(defaultUa: String): String = defaultUa
        .replace("; wv", "")
        .replace("Version/4.0 ", "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun coiAllowlistSupported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.CROSS_ORIGIN_ISOLATED_ALLOWLIST)
    }.getOrDefault(false)

    /**
     * Terapkan UA Chrome + allowlist COI + shim ke satu WebView.
     * WAJIB dipanggil dari main thread (pembuatan/konfigurasi WebView);
     * di sinilah UA + flag COI ditangkap ke variabel volatile supaya
     * intercept di thread IO tidak pernah menyentuh WebView.
     */
    fun apply(webView: WebView) {
        runCatching {
            val ua = chromeUserAgent(webView.settings.userAgentString.orEmpty())
            if (ua.isNotBlank()) webView.settings.userAgentString = ua
            capturedUserAgent = webView.settings.userAgentString
        }
        val coiSupported = coiAllowlistSupported()
        coiInterceptEnabled = coiSupported
        if (coiSupported) {
            runCatching {
                ProfileStore.getInstance()
                    .getOrCreateProfile(Profile.DEFAULT_PROFILE_NAME)
                    .setCrossOriginIsolatedAllowlist(setOf(ORIGIN))
            }
            installServiceWorkerDipIntercept()
        }
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                val major = Regex("Chrome/(\\d+)")
                    .find(capturedUserAgent.orEmpty())
                    ?.groupValues?.getOrNull(1) ?: "131"
                WebViewCompat.addDocumentStartJavaScript(
                    webView, shimJs(major), setOf(ORIGIN),
                )
            }
        }
    }

    private fun shimJs(chromeMajor: String): String = """
        (function(){
          try {
            if (!window.crossOriginIsolated) {
              var ok = false;
              try {
                ok = typeof SharedArrayBuffer === 'function' &&
                  new SharedArrayBuffer(16).byteLength === 16;
              } catch (e) {}
              if (ok) {
                try {
                  Object.defineProperty(window, 'crossOriginIsolated',
                    { value: true, configurable: true });
                } catch (e) {}
              }
            }
            if (navigator.userAgentData) {
              var brands = [
                { brand: 'Chromium', version: '$chromeMajor' },
                { brand: 'Google Chrome', version: '$chromeMajor' },
                { brand: 'Not_A Brand', version: '24' }
              ];
              try {
                Object.defineProperty(navigator, 'userAgentData', {
                  configurable: true,
                  get: function() {
                    return {
                      brands: brands, mobile: true, platform: 'Android',
                      getHighEntropyValues: function() {
                        return Promise.resolve({
                          brands: brands, mobile: true, platform: 'Android',
                          platformVersion: '14', model: '',
                          uaFullVersion: '$chromeMajor.0.0.0'
                        });
                      }
                    };
                  }
                });
              } catch (e) {}
            }
          } catch (e) {}
        })();
    """.trimIndent()

    @Volatile private var swInterceptInstalled = false

    /**
     * Service worker situs bisa melayani dokumen dari cache dan
     * melewati shouldInterceptRequest WebViewClient; pasang intercept
     * yang sama di ServiceWorkerController (sekali per proses) supaya
     * header DIP tetap sampai ke dokumen utama.
     */
    private fun installServiceWorkerDipIntercept() {
        if (swInterceptInstalled) return
        swInterceptInstalled = true
        runCatching {
            ServiceWorkerController.getInstance().setServiceWorkerClient(
                object : ServiceWorkerClient() {
                    // Thread IO: jangan sentuh WebView apa pun di sini;
                    // interceptDocument hanya membaca variabel volatile
                    // yang ditangkap apply() di main thread. Kegagalan
                    // apa pun -> null (muat normal), tidak pernah crash.
                    override fun shouldInterceptRequest(
                        request: WebResourceRequest,
                    ): WebResourceResponse? =
                        runCatching { interceptDocument(request) }.getOrNull()
                }
            )
        }
    }

    /**
     * Ambil ulang dokumen utama template dengan header
     * Document-Isolation-Policy ditambahkan. Null = biar WebView
     * memuat seperti biasa (bukan dokumen utama / host lain / gagal
     * ambil), jadi jalur normal tidak pernah lebih rusak dari semula.
     */
    fun interceptDocument(
        request: WebResourceRequest,
    ): WebResourceResponse? = runCatching {
        // Seluruh badan dibungkus runCatching dan hanya membaca
        // variabel volatile hasil tangkapan main thread + request:
        // tidak ada akses WebView/settings/URL halaman dari thread IO
        // ini, dan kegagalan injeksi apa pun -> null (respons normal
        // tanpa header tambahan), tidak pernah crash.
        if (!coiInterceptEnabled) return@runCatching null
        if (!request.isForMainFrame) return@runCatching null
        if (!request.method.equals("GET", ignoreCase = true)) return@runCatching null
        val url = request.url ?: return@runCatching null
        val host = url.host.orEmpty()
        if (host != HOST && !host.endsWith(".$HOST")) return@runCatching null
        val userAgent = capturedUserAgent
        val conn = URL(url.toString()).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            request.requestHeaders?.forEach { (k, v) ->
                if (!k.equals("Host", true) && !k.equals("Accept-Encoding", true)) {
                    conn.setRequestProperty(k, v)
                }
            }
            if (!userAgent.isNullOrBlank()) conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept-Encoding", "identity")
            // CookieManager aman dipanggil dari thread mana pun.
            runCatching { CookieManager.getInstance().getCookie(url.toString()) }
                .getOrNull()?.takeIf { it.isNotBlank() }
                ?.let { conn.setRequestProperty("Cookie", it) }
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val bytes = conn.inputStream.use { it.readBytes() }
            val headers = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, v) ->
                if (k != null && v != null) headers[k] = v.joinToString(", ")
            }
            // Header yang disyaratkan allowlist COI + tegaskan COOP/COEP
            // server (sudah dikirim server; diisi bila hilang di jalan).
            headers["Document-Isolation-Policy"] = "isolate-and-require-corp"
            headers.putIfAbsent("Cross-Origin-Opener-Policy", "same-origin")
            headers.putIfAbsent("Cross-Origin-Embedder-Policy", "require-corp")
            headers.putIfAbsent("Cross-Origin-Resource-Policy", "same-origin")
            val contentType = headers.entries
                .firstOrNull { it.key.equals("Content-Type", true) }?.value
                ?: "text/html; charset=utf-8"
            val mime = contentType.substringBefore(';').trim().ifBlank { "text/html" }
            val charset = Regex("charset=([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
                .find(contentType)?.groupValues?.getOrNull(1) ?: "utf-8"
            WebResourceResponse(
                mime, charset, code, "OK", headers, ByteArrayInputStream(bytes),
            )
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrNull()
}


object TemplateWebSession {
    private const val ORIGIN = TemplateViralScraper.BASE
    private const val HOST = "templateviral.web.id"
    private const val BRIDGE = "AntidopTemplateBridge"
    private const val REQUEST_TIMEOUT_MS = 45_000L
    private const val SETTLE_MS = 1_200L

    @Volatile private var appContext: Context? = null

    /** UA asli WebView sesi ini; dipakai media agar konsisten dengan cookie. */
    @Volatile var userAgent: String? = null
        private set

    // Diakses hanya dari main thread.
    private var webView: WebView? = null
    private var pageReady = false
    private var pageLoading = false
    private var loadGeneration = 0
    private val readyWaiters = mutableListOf<CancellableContinuation<Boolean>>()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val requestMutex = Mutex()
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var warmStarted = false

    private data class Raw(val status: Int, val body: String)
    private val pending = ConcurrentHashMap<String, CancellableContinuation<Raw>>()

    /** Hasil transport biner same-origin (body base64, header penting saja). */
    data class RawResult(
        val status: Int,
        val contentType: String,
        val tvKey: String?,
        val bodyBase64: String,
    )

    private val pendingRaw = ConcurrentHashMap<String, CancellableContinuation<RawResult>>()

    private val bridge = object {
        /** Dipanggil dari thread JS bridge; id acak per request. */
        @JavascriptInterface
        fun onResult(id: String, status: Int, body: String) {
            val cont = pending.remove(id) ?: return
            if (cont.isActive) cont.resumeWith(Result.success(Raw(status, body)))
        }

        /** Hasil fetchRaw: payload JSON {status, ct, key, body(base64)}. */
        @JavascriptInterface
        fun onRawResult(id: String, payload: String) {
            val cont = pendingRaw.remove(id) ?: return
            if (!cont.isActive) return
            val parsed = runCatching {
                val o = JSONObject(payload)
                RawResult(
                    status = o.optInt("status", -1),
                    contentType = o.optString("ct"),
                    tvKey = o.optString("key").ifBlank { null },
                    bodyBase64 = o.optString("body"),
                )
            }.getOrElse { RawResult(-1, "", null, "") }
            cont.resumeWith(Result.success(parsed))
        }
    }

    /**
     * Simpan Application context dan panaskan sesi (muat halaman situs sekali)
     * supaya request pertama tidak menunggu cold start. Aman dipanggil berulang
     * dari layar mana pun; kegagalan pemanasan tidak dilempar ke UI.
     */
    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        if (!warmStarted) {
            warmStarted = true
            warmScope.launch {
                runCatching { ensureReady(forceReload = false) }
                    .onFailure { warmStarted = false }
            }
        }
    }

    /** Cookie sesi WebView untuk [url] (header Cookie utuh), null bila belum ada. */
    fun cookieHeader(url: String): String? =
        runCatching { CookieManager.getInstance().getCookie(url) }
            .getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * Header media (cover/pratinjau/unduhan) selaras sesi WebView: UA asli
     * WebView + cookie-nya + Referer/Origin. URL di luar origin template
     * dikembalikan kosong agar dimuat biasa tanpa header sesi.
     */
    fun headersFor(url: String): Map<String, String> {
        if (!url.startsWith("$ORIGIN/") && url != ORIGIN) return emptyMap()
        val headers = LinkedHashMap<String, String>()
        userAgent?.let { headers["User-Agent"] = it }
        cookieHeader(url)?.let { headers["Cookie"] = it }
        headers["Referer"] = "$ORIGIN/"
        headers["Origin"] = ORIGIN
        headers["Accept-Language"] = "id-ID,id;q=0.9,en;q=0.8"
        return headers
    }

    /**
     * GET JSON same-origin lewat fetch di dalam halaman situs.
     * Request diantrekan (satu WebView), total dibatasi [REQUEST_TIMEOUT_MS]
     * termasuk antre + muat halaman + satu kali muat-ulang bila ditolak
     * (401/403/gagal jaringan JS — mis. cookie tantangan kedaluwarsa).
     * Melempar [TemplateWebException] berpesan manusiawi bila tetap gagal.
     */
    suspend fun fetchJson(pathOrUrl: String): JSONObject {
        val path = normalizePath(pathOrUrl)
            ?: throw TemplateWebException("Alamat template tidak valid.")
        if (appContext == null) {
            throw TemplateWebException("Sesi template belum siap. Coba lagi sebentar lagi.")
        }
        val result = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            requestMutex.withLock { fetchJsonLocked(path) }
        }
        if (result != null) return result
        if (!currentCoroutineContext().isActive) throw CancellationException()
        throw TemplateWebException(
            "Server template terlalu lama merespons. Periksa koneksi internetmu lalu coba lagi."
        )
    }

    private suspend fun fetchJsonLocked(path: String): JSONObject {
        ensureReadyOrThrow(forceReload = false)
        var raw = doFetch(path)
        if (raw.status == 401 || raw.status == 403 || raw.status < 0) {
            // Sesi mungkin basi/ditantang ulang: muat ulang halaman situsnya
            // (jalur browser normal) lalu coba sekali lagi.
            ensureReadyOrThrow(forceReload = true)
            raw = doFetch(path)
        }
        return when {
            raw.status in 200..299 -> {
                val text = raw.body.trim()
                if (!text.startsWith("{")) {
                    throw TemplateWebException(
                        "Server template sedang menolak permintaan. Coba lagi sebentar lagi."
                    )
                }
                try {
                    JSONObject(text)
                } catch (e: org.json.JSONException) {
                    throw TemplateWebException(
                        "Server template mengembalikan data yang tidak bisa dibaca. Coba lagi sebentar lagi."
                    )
                }
            }
            raw.status == 404 ->
                throw TemplateWebException("Template tidak ditemukan di server.")
            raw.status == 429 -> throw TemplateWebException(
                "Terlalu banyak permintaan ke server template. Tunggu sebentar lalu coba lagi."
            )
            raw.status >= 500 -> throw TemplateWebException(
                "Server template sedang bermasalah. Coba lagi sebentar lagi."
            )
            raw.status < 0 -> throw TemplateWebException(
                "Tidak bisa menghubungi server template. Periksa koneksi internetmu lalu coba lagi."
            )
            else -> throw TemplateWebException(
                "Server template sedang menolak permintaan. Coba lagi sebentar lagi."
            )
        }
    }

    /**
     * Transport biner same-origin lewat fetch di halaman situs, untuk
     * endpoint terenkripsi HPKE (resolve-link/job/watermark) yang ditolak
     * 403 bila dikirim HTTP client mentah. Enkripsi/dekripsi tetap di
     * Kotlin; di sini hanya badan biner (base64) + header yang lewat.
     * Satu kali muat-ulang halaman bila ditolak 401/403/gagal jaringan,
     * sama seperti fetchJson. Melempar [TemplateWebException] bila sesi
     * tidak tersedia/timeout supaya pemanggil bisa fallback jalur mentah.
     */
    suspend fun fetchRaw(
        pathOrUrl: String,
        method: String,
        headers: Map<String, String>,
        bodyBase64: String?,
    ): RawResult {
        val path = normalizePath(pathOrUrl)
            ?: throw TemplateWebException("Alamat template tidak valid.")
        if (appContext == null) {
            throw TemplateWebException("Sesi template belum siap. Coba lagi sebentar lagi.")
        }
        val result = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            requestMutex.withLock {
                ensureReadyOrThrow(forceReload = false)
                var raw = doFetchRaw(path, method, headers, bodyBase64)
                if (raw.status == 401 || raw.status == 403 || raw.status < 0) {
                    ensureReadyOrThrow(forceReload = true)
                    raw = doFetchRaw(path, method, headers, bodyBase64)
                }
                raw
            }
        }
        if (result != null) return result
        if (!currentCoroutineContext().isActive) throw CancellationException()
        throw TemplateWebException(
            "Server template terlalu lama merespons. Periksa koneksi internetmu lalu coba lagi."
        )
    }

    /** Jalankan fetch biner same-origin di halaman; hasil via bridge. */
    private suspend fun doFetchRaw(
        path: String,
        method: String,
        headers: Map<String, String>,
        bodyBase64: String?,
    ): RawResult = suspendCancellableCoroutine { cont ->
        val id = UUID.randomUUID().toString()
        pendingRaw[id] = cont
        cont.invokeOnCancellation { pendingRaw.remove(id) }
        val headersJson = JSONObject().apply {
            headers.forEach { (k, v) -> put(k, v) }
        }.toString()
        val script = """
            (function(){
              var id=${JSONObject.quote(id)};
              var path=${JSONObject.quote(path)};
              var method=${JSONObject.quote(method)};
              var headers=$headersJson;
              var bodyB64=${bodyBase64?.let { JSONObject.quote(it) } ?: "null"};
              function done(status, ct, key, body) {
                $BRIDGE.onRawResult(id, JSON.stringify(
                  {status: status, ct: ct || "", key: key || "", body: body || ""}));
              }
              try {
                var opts = {method: method, credentials: "same-origin", headers: headers};
                if (bodyB64) {
                  var bin = atob(bodyB64);
                  var bytes = new Uint8Array(bin.length);
                  for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
                  opts.body = bytes;
                }
                fetch(path, opts).then(function(r) {
                  return r.arrayBuffer().then(function(buf) {
                    var u8 = new Uint8Array(buf);
                    var out = "";
                    var CH = 32768;
                    for (var i = 0; i < u8.length; i += CH) {
                      out += String.fromCharCode.apply(
                        null, u8.subarray(i, Math.min(i + CH, u8.length)));
                    }
                    done(r.status, r.headers.get("content-type") || "",
                      r.headers.get("x-tv-key") || "", btoa(out));
                  });
                }).catch(function(e) {
                  done(-1, "", "", "");
                });
              } catch(e) {
                done(-1, "", "", "");
              }
            })();
        """.trimIndent()
        mainHandler.post {
            val wv = webView
            if (wv == null || !pageReady) {
                pendingRaw.remove(id)
                if (cont.isActive) {
                    cont.resumeWith(Result.success(RawResult(-1, "", null, "")))
                }
            } else {
                wv.evaluateJavascript(script, null)
            }
        }
    }

    /** Hanya path same-origin yang boleh di-fetch dari halaman situs. */
    private fun normalizePath(pathOrUrl: String): String? {
        val v = pathOrUrl.trim()
        return when {
            v.startsWith("$ORIGIN/") -> v.removePrefix(ORIGIN)
            v.startsWith("/") && !v.startsWith("//") -> v
            else -> null
        }
    }

    private suspend fun ensureReadyOrThrow(forceReload: Boolean) {
        if (!ensureReady(forceReload)) {
            throw TemplateWebException(
                "Tidak bisa menghubungi server template. Periksa koneksi internetmu lalu coba lagi."
            )
        }
    }

    /**
     * Pastikan halaman situs termuat dan JS-nya sempat jalan (settle singkat
     * setelah onPageFinished, untuk cookie/token yang dipasang skrip halaman).
     * True bila siap di-fetch. Semua sentuhan WebView di main thread.
     */
    private suspend fun ensureReady(forceReload: Boolean): Boolean =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                mainHandler.post { readyWaiters.remove(cont) }
            }
            mainHandler.post {
                val wv = obtainWebView()
                if (wv == null) {
                    if (cont.isActive) cont.resumeWith(Result.success(false))
                    return@post
                }
                if (pageReady && !forceReload) {
                    if (cont.isActive) cont.resumeWith(Result.success(true))
                    return@post
                }
                readyWaiters += cont
                if (forceReload || !pageLoading) {
                    pageReady = false
                    pageLoading = true
                    wv.loadUrl("$ORIGIN/")
                }
            }
        }

    /** Jalankan fetch same-origin di halaman; hasil via bridge. */
    private suspend fun doFetch(path: String): Raw =
        suspendCancellableCoroutine { cont ->
            val id = UUID.randomUUID().toString()
            pending[id] = cont
            cont.invokeOnCancellation { pending.remove(id) }
            val script = """
                (function(){
                  var id=${JSONObject.quote(id)};
                  var path=${JSONObject.quote(path)};
                  try {
                    fetch(path,{method:"GET",credentials:"same-origin",
                      headers:{"Accept":"application/json"}})
                      .then(function(r){return r.text().then(function(t){
                        $BRIDGE.onResult(id,r.status,t);});})
                      .catch(function(e){
                        $BRIDGE.onResult(id,-1,String((e&&e.message)||e));});
                  } catch(e) {
                    $BRIDGE.onResult(id,-1,String((e&&e.message)||e));
                  }
                })();
            """.trimIndent()
            mainHandler.post {
                val wv = webView
                if (wv == null || !pageReady) {
                    pending.remove(id)
                    if (cont.isActive) cont.resumeWith(Result.success(Raw(-1, "page not ready")))
                } else {
                    wv.evaluateJavascript(script, null)
                }
            }
        }

    /** Buat WebView tersembunyi sekali (main thread); pakai ulang selamanya. */
    private fun obtainWebView(): WebView? {
        webView?.let { return it }
        val ctx = appContext ?: return null
        val wv = runCatching { WebView(ctx) }.getOrNull() ?: return null
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            allowFileAccess = false
            allowContentAccess = false
        }
        runCatching {
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(wv, true)
            }
        }
        // Identitas Chrome reguler + allowlist COI, sama dengan editor,
        // supaya sesi transport dan editor konsisten di mata server.
        TemplateBrowserIdentity.apply(wv)
        wv.webViewClient = client
        wv.addJavascriptInterface(bridge, BRIDGE)
        userAgent = wv.settings.userAgentString
        // Ukuran viewport wajar walau tak terpasang ke window, agar layout/JS
        // halaman berperilaku seperti browser ponsel biasa.
        val spec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val specH = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        wv.measure(spec, specH)
        wv.layout(0, 0, 1080, 1920)
        wv.onResume()
        webView = wv
        return wv
    }

    private fun flushReadyWaiters(ok: Boolean) {
        val waiters = readyWaiters.toList()
        readyWaiters.clear()
        for (w in waiters) if (w.isActive) w.resumeWith(Result.success(ok))
    }

    /** URL situs ini (termasuk subdomain, mis. redirect www) — fetch path
     *  relatif tetap same-origin ke host tempat halaman berakhir. */
    private fun isSiteUrl(url: String?): Boolean {
        val host = url?.let { runCatching { Uri.parse(it).host }.getOrNull() }.orEmpty()
        return host == HOST || host.endsWith(".$HOST")
    }

    private val client = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // Sesi dikunci ke origin situsnya; tautan keluar tidak diikuti.
            // Editor memakai WebView terpisah di layar editor, cookie-nya
            // berbagi CookieManager proses yang sama dengan sesi ini.
            val host = request.url?.host.orEmpty()
            return !(host == HOST || host.endsWith(".$HOST"))
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (isSiteUrl(url)) {
                pageReady = false
                pageLoading = true
                loadGeneration++
            }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (!isSiteUrl(url)) return
            val generation = loadGeneration
            // Beri skrip halaman waktu memasang cookie/token sebelum fetch.
            mainHandler.postDelayed({
                if (webView !== view || generation != loadGeneration) return@postDelayed
                pageLoading = false
                pageReady = true
                runCatching { CookieManager.getInstance().flush() }
                flushReadyWaiters(true)
            }, SETTLE_MS)
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            pageLoading = false
            pageReady = false
            flushReadyWaiters(false)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Proses render mati (mis. OOM): buang WebView, request berikut
            // membuat yang baru. Pending fetch digagalkan agar tak menggantung.
            if (webView === view) webView = null
            pageLoading = false
            pageReady = false
            flushReadyWaiters(false)
            val stuck = pending.values.toList()
            pending.clear()
            for (c in stuck) if (c.isActive) c.resumeWith(Result.success(Raw(-1, "render gone")))
            val stuckRaw = pendingRaw.values.toList()
            pendingRaw.clear()
            for (c in stuckRaw) {
                if (c.isActive) c.resumeWith(Result.success(RawResult(-1, "", null, "")))
            }
            runCatching { view.destroy() }
            return true
        }
    }
}
