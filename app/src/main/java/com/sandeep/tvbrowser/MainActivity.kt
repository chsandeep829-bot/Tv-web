package com.sandeep.tvbrowser

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import fi.iki.elonen.NanoHTTPD
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

class MainActivity : Activity() {
    companion object {
        private const val VOICE_REQUEST = 41
        private const val AUDIO_PERMISSION = 42
    }

    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var address: EditText
    private lateinit var web: WebView
    private val prefs by lazy { getSharedPreferences("browser", MODE_PRIVATE) }
    private var remoteServer: RemoteServer? = null
    private var remoteToken: String = ""

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun label(text: String, size: Float, color: Int): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER_VERTICAL
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        buildUi()
        try {
            createWebView()
            showHome()
        } catch (error: Exception) {
            android.util.Log.e("SandeepTVBrowser", "Browser startup failed", error)
            showStartupError(error)
        } catch (error: LinkageError) {
            android.util.Log.e("SandeepTVBrowser", "Browser component unavailable", error)
            showStartupError(error)
        }
    }

    private fun showStartupError(error: Throwable) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(20), dp(28), dp(20))
            setBackgroundColor(0xFF202124.toInt())
            addView(label("Sandeep TV Browser could not start its web engine.", 22f, Color.WHITE))
            addView(label(
                "This TV may not have a working Android System WebView provider. Update or enable Android System WebView (or Chrome) in TV system apps, then restart this app.",
                16f, 0xFFBDC1C6.toInt()
            ))
            addView(label("Technical detail: ${error.javaClass.simpleName}: ${error.message ?: "No details"}", 12f, 0xFF9AA0A6.toInt()))
            val retry = Button(this@MainActivity).apply {
                text = "RETRY"
                setOnClickListener {
                    try {
                        createWebView()
                        showHome()
                    } catch (failure: Exception) {
                        android.util.Log.e("SandeepTVBrowser", "Retry failed", failure)
                        showStartupError(failure)
                    } catch (failure: LinkageError) {
                        android.util.Log.e("SandeepTVBrowser", "Retry failed", failure)
                        showStartupError(failure)
                    }
                }
            }
            addView(retry)
        }
        content.removeAllViews()
        content.addView(panel, LinearLayout.LayoutParams(-1, -1))
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setBackgroundColor(0xFF202124.toInt())
        }
        setContentView(root)
        root.addView(label("Sandeep TV Browser  •  Kotlin", 20f, Color.WHITE),
            LinearLayout.LayoutParams(-1, dp(38)))

        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        root.addView(bar, LinearLayout.LayoutParams(-1, dp(54)))
        address = EditText(this).apply {
            isSingleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFBDC1C6.toInt())
            hint = "Search Google or type a website name"
            textSize = 16f
            setPadding(dp(16), 0, dp(16), 0)
            background = rounded(0xFF303134.toInt(), 24)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, action, event ->
                if (action == EditorInfo.IME_ACTION_SEARCH ||
                    action == EditorInfo.IME_ACTION_GO ||
                    event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    navigate(text.toString())
                    (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                        .hideSoftInputFromWindow(windowToken, 0)
                    true
                } else false
            }
        }
        bar.addView(address, LinearLayout.LayoutParams(0, dp(44), 1f))
        addButton(bar, "SEARCH", { navigate(address.text.toString()) }, 78)
        addButton(bar, "🎙", { voiceSearch() }, 54)
        addButton(bar, "★", { saveBookmark() }, 54)

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        root.addView(actions, LinearLayout.LayoutParams(-1, dp(44)))
        addButton(actions, "BACK", { if (web.canGoBack()) web.goBack() else showHome() }, 76)
        addButton(actions, "FORWARD", { if (web.canGoForward()) web.goForward() }, 90)
        addButton(actions, "RELOAD", { web.reload() }, 80)
        addButton(actions, "HOME", { showHome() }, 68)
        addButton(actions, "BOOKMARKS", { showBookmarks() }, 104)
        addButton(actions, "PHONE TYPE", { showPhoneRemote() }, 108)
        addButton(actions, "OPEN CHROME", { openChrome() }, 112)
        addButton(actions, "PRIVATE DNS", { showDnsOptions() }, 108)

        content = LinearLayout(this).apply { background = rounded(0xFF303134.toInt(), 14) }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun addButton(row: LinearLayout, text: String, action: () -> Unit, width: Int) {
        val button = Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            background = rounded(0xFF3C4043.toInt(), 10)
            setOnClickListener { action() }
            setOnFocusChangeListener { view, focused ->
                view.background = rounded(
                    if (focused) 0xFF174EA6.toInt() else 0xFF3C4043.toInt(), 10
                )
            }
        }
        val params = LinearLayout.LayoutParams(dp(width), dp(38))
        params.setMargins(dp(4), 0, dp(4), 0)
        row.addView(button, params)
    }

    private fun voiceSearch() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), AUDIO_PERMISSION)
        } else startVoiceRecognition()
    }

    private fun startVoiceRecognition() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your search")
            }
            startActivityForResult(intent, VOICE_REQUEST)
        } catch (_: Exception) {
            toast("Voice search is not available on this TV")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AUDIO_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startVoiceRecognition()
            } else toast("Microphone permission is needed for voice search")
        }
    }

    @Deprecated("Uses the platform speech-recognition activity for broad TV compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VOICE_REQUEST && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                address.setText(spoken)
                navigate(spoken)
            }
        }
    }

    private fun showPhoneRemote() {
        try {
            if (remoteServer?.isAlive != true) {
                remoteToken = UUID.randomUUID().toString().replace("-", "")
                remoteServer = RemoteServer().also {
                    it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                }
            }
            val ip = localIp()
            if (ip.isNullOrBlank()) {
                toast("Connect the TV to Wi-Fi first")
                return
            }
            val link = "http://$ip:8765/?t=$remoteToken"
            val matrix = MultiFormatWriter().encode(
                link, BarcodeFormat.QR_CODE, dp(260), dp(260)
            )
            val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            val qr = ImageView(this).apply {
                setImageBitmap(bitmap)
                adjustViewBounds = true
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(8), dp(16), dp(8))
                addView(label("Scan with your phone camera", 18f, Color.WHITE))
                addView(qr, LinearLayout.LayoutParams(dp(290), dp(290)))
                addView(label(
                    "Connect your phone and TV to the same Wi-Fi. Open the link, type, then tap Send to TV.",
                    14f, Color.WHITE
                ))
            }
            AlertDialog.Builder(this)
                .setTitle("Type on TV from your phone")
                .setView(panel)
                .setPositiveButton("Done", null)
                .show()
        } catch (error: Exception) {
            toast("Could not create phone connection: ${error.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun localIp(): String? {
        return try {
            val wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            val address = wifi.connectionInfo.ipAddress
            if (address == 0) null else
                "${address and 0xff}.${address shr 8 and 0xff}.${address shr 16 and 0xff}.${address shr 24 and 0xff}"
        } catch (_: Exception) { null }
    }

    private inner class RemoteServer : NanoHTTPD(8765) {
        override fun serve(session: IHTTPSession): Response {
            val token = session.parms["t"] ?: session.parms["token"]
            if (session.method == Method.GET) {
                if (token != remoteToken) {
                    return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Invalid pairing code")
                }
                val page = """
                    <!doctype html><meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>TV Remote Keyboard</title>
                    <style>
                    body{font:18px Arial;background:#202124;color:white;padding:22px}
                    input{box-sizing:border-box;width:100%;font-size:20px;padding:15px;border-radius:10px;border:0}
                    button{font-size:18px;padding:14px;margin-top:12px;border:0;border-radius:10px;background:#8ab4f8;width:100%}
                    </style>
                    <h2>Sandeep TV Browser</h2><p>Type on your phone to send text to your TV.</p>
                    <form id="f"><input id="q" autofocus placeholder="Type search or website" autocomplete="off">
                    <button>Send to TV</button><button type="button" onclick="send(true)">Search Google on TV</button></form>
                    <p id="s"></p>
                    <script>
                    const t=new URLSearchParams(location.search).get('t');
                    async function send(search=false){
                      const v=document.getElementById('q').value;if(!v.trim())return;
                      const r=await fetch('/type?t='+encodeURIComponent(t),{method:'POST',
                        headers:{'Content-Type':'application/x-www-form-urlencoded'},
                        body:'text='+encodeURIComponent(v)+'&search='+search});
                      document.getElementById('s').textContent=r.ok?'Sent to TV':'Connection failed';
                    }
                    document.getElementById('f').onsubmit=e=>{e.preventDefault();send(false)};
                    </script>
                """.trimIndent()
                return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page)
            }
            if (session.method == Method.POST && session.uri == "/type") {
                if (token != remoteToken) {
                    return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Invalid pairing code")
                }
                return try {
                    val files = HashMap<String, String>()
                    session.parseBody(files)
                    val body = files["postData"].orEmpty()
                    val values = body.split("&").associate { part ->
                        val pair = part.split("=", limit = 2)
                        URLDecoder.decode(pair[0], "UTF-8") to
                            URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
                    }
                    val typed = values["text"].orEmpty().take(2000)
                    val search = values["search"] == "true"
                    runOnUiThread {
                        address.setText(typed)
                        address.setSelection(address.length())
                        if (search) navigate(typed) else address.requestFocus()
                    }
                    newFixedLengthResponse("OK")
                } catch (_: Exception) {
                    newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Could not receive text")
                }
            }
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
    }

    private fun createWebView() {
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme
                return scheme != "http" && scheme != "https"
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (!url.isNullOrBlank() && !url.startsWith("file:")) address.setText(url)
            }
        }
        web.webChromeClient = WebChromeClient()
        web.setDownloadListener { url, userAgent, _, _, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setTitle("Browser download")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, "download-${System.currentTimeMillis()}"
                    )
                    if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                }
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                toast("Download started")
            } catch (_: Exception) { toast("Download failed") }
        }
        showView(web)
    }

    private fun showView(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        content.removeAllViews()
        content.addView(view, LinearLayout.LayoutParams(-1, -1))
    }

    private fun showHome() {
        val html = """
            <!doctype html><html><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
            body{background:#202124;color:#eee;font:20px Arial;padding:5vw}
            h1{color:#8ab4f8}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:18px}
            a{background:#303134;color:white;padding:28px;border-radius:18px;text-decoration:none}
            a:focus{outline:3px solid #8ab4f8}
            </style>
            <h1>Sandeep TV Browser</h1><p>Search with your TV remote or phone.</p>
            <div class="grid">
            <a href="https://www.google.com">Google Search</a>
            <a href="https://www.youtube.com/tv">YouTube</a>
            <a href="https://www.wikipedia.org">Wikipedia</a>
            <a href="https://www.gmail.com">Gmail</a>
            <a href="https://www.google.com/maps">Maps</a>
            </div></html>
        """.trimIndent()
        web.loadDataWithBaseURL("https://sandeep.tv/", html, "text/html", "UTF-8", null)
        showView(web)
        address.setText("")
    }

    private fun navigate(query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        val target = when {
            value.matches(Regex("(?i)^https?://.*")) -> value
            value.matches(Regex("(?i)^[a-z0-9.-]+\\.[a-z]{2,}(:[0-9]+)?(/.*)?$")) -> "https://$value"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8")
        }
        web.loadUrl(target)
        showView(web)
    }

    private fun saveBookmark() {
        val url = web.url
        if (url.isNullOrBlank() || url.startsWith("file:")) {
            toast("Open a website first")
            return
        }
        val old = prefs.getString("bookmarks", "").orEmpty()
        if (!old.contains("$url\n")) prefs.edit().putString("bookmarks", old + url + "\n").apply()
        toast("Bookmark saved")
    }

    private fun showBookmarks() {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            addView(label("BOOKMARKS", 22f, 0xFF8AB4F8.toInt()))
        }
        prefs.getString("bookmarks", "").orEmpty().split("\n").filter { it.isNotBlank() }.forEach { url ->
            val item = Button(this).apply {
                text = url
                isAllCaps = false
                setOnClickListener { navigate(url) }
            }
            list.addView(item)
        }
        showView(ScrollView(this).apply { addView(list) })
    }

    private fun openChrome() {
        val target = web.url?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: "https://www.google.com"
        val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            setPackage("com.android.chrome")
        }
        try {
            startActivity(chromeIntent)
        } catch (_: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Google Chrome is not installed")
                .setMessage("Install Google Chrome on this Android TV to open the real Chrome browser. Sandeep TV Browser will continue to work with its built-in browser meanwhile.")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun showDnsOptions() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            addView(label("AdGuard Private DNS: dns.adguard-dns.com", 20f, Color.WHITE))
        }
        val open = Button(this).apply {
            text = "Open Android Private DNS settings"
            setOnClickListener {
                try {
                    startActivity(Intent("android.settings.PRIVATE_DNS_SETTINGS"))
                } catch (_: Exception) {
                    try { startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                    catch (_: Exception) { toast("Open network settings on your TV") }
                }
            }
        }
        val copy = Button(this).apply {
            text = "Copy DNS hostname"
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DNS", "dns.adguard-dns.com"))
                toast("Copied")
            }
        }
        panel.addView(open)
        panel.addView(copy)
        showView(panel)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (::web.isInitialized && web.canGoBack()) web.goBack() else showHome()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        remoteServer?.stop()
        if (::web.isInitialized) {
            web.stopLoading()
            web.destroy()
        }
        super.onDestroy()
    }
}