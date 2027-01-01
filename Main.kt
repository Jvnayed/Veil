package app.veil
import android.app.*
import android.content.*
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.*
import android.text.TextUtils
import android.view.inputmethod.*
import android.webkit.*
import android.widget.*
import org.json.*
import java.io.*
import java.security.SecureRandom

private var wiped = false
private const val HOME = "about:blank"
private val BLOCK = listOf("doubleclick.net", "googlesyndication.com", "google-analytics.com", "googletagmanager.com",
    "connect.facebook.net", "adnxs.com", "scorecardresearch.com", "hotjar.com", "criteo.com", "taboola.com", "outbrain.com")

class Main : Activity() {
    private lateinit var web: WebView
    private lateinit var bar: EditText
    private lateinit var holder: FrameLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(null)
        // Runs before any WebView exists, so leftovers from a killed process are removed too.
        if (!wiped) {
            File(applicationInfo.dataDir, "app_webview").deleteRecursively()
            cacheDir.deleteRecursively()
            wiped = true
        }
        bar = EditText(this).apply {
            hint = "Search or enter address"; isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI or android.text.InputType.TYPE_CLASS_TEXT
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, _, _ -> go(text.toString()); true }
        }
        holder = FrameLayout(this)
        val nav = LinearLayout(this)
        fun button(label: String, name: String, act: () -> Unit) = nav.addView(Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = label; contentDescription = name; textSize = 20f; minWidth = 0; setOnClickListener { act() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        button("‹", "Back") { if (web.canGoBack()) web.goBack() }
        button("›", "Forward") { if (web.canGoForward()) web.goForward() }
        button("↻", "Reload") { if (web.url == HOME) home() else web.reload() }
        button("⌂", "Home") { home() }
        button("↓", "Downloads") { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        button("🔑", "Passwords") { unlock { passwordMenu() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true
            addView(bar); addView(holder, LinearLayout.LayoutParams(-1, 0, 1f)); addView(nav)
        })
        newTab()
        handle(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }
    private fun handle(i: Intent) {
        i.data?.takeIf { it.scheme == "http" || it.scheme == "https" }?.let { web.loadUrl(it.toString()) }
        if (i.getBooleanExtra("focus", false)) bar.postDelayed({
            bar.requestFocus(); getSystemService(InputMethodManager::class.java).showSoftInput(bar, 0)
        }, 250)
    }

    private fun go(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        val url = when {
            t.startsWith("https://") -> t
            t.startsWith("http://") -> "https://" + t.removePrefix("http://")
            "." in t && " " !in t -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + Uri.encode(t)
        }
        web.loadUrl(url); web.requestFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(bar.windowToken, 0)
    }

    private fun newTab() {
        val w = WebView(this)
        w.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; saveFormData = false
            allowFileAccess = false; allowContentAccess = false; builtInZoomControls = true; displayZoomControls = false
        }
        w.importantForAutofill = WebView.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false)
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                val h = r.url.host ?: return null
                return if (BLOCK.any { h == it || h.endsWith(".$it") }) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
            }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.scheme !in listOf("https", "http")
            override fun doUpdateVisitedHistory(v: WebView, url: String, reload: Boolean) { if (v == web) bar.setText(if (url == HOME) "" else url) }
        }
        w.setDownloadListener { url, ua, disposition, mime, _ ->
            if (!url.startsWith("http")) { toast("This download type isn't supported yet"); return@setDownloadListener }
            val name = URLUtil.guessFileName(url, disposition, mime)
            val req = DownloadManager.Request(Uri.parse(url)).addRequestHeader("User-Agent", ua)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
            getSystemService(DownloadManager::class.java).enqueue(req)
            toast("Downloading $name")
        }
        show(w); home()
    }

    private fun show(w: WebView) {
        web = w; holder.removeAllViews(); holder.addView(w)
        bar.setText(if (w.url == null || w.url == HOME) "" else w.url)
    }

    private fun home() {
        val css = "body{font:18px sans-serif;text-align:center;padding:25vh 24px;background:#F5F8F7;color:#17312B}small{opacity:.65}@media(prefers-color-scheme:dark){body{background:#17211F;color:#DDEBE6}}"
        web.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><style>$css</style><h1>Veil</h1><small>Private browsing. No history.</small>", "text/html", "utf-8", null)
        bar.setText("")
    }

    private fun menu(title: String, items: List<String>, pick: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setItems(items.toTypedArray()) { _, i -> pick(i) }.show()
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun unlock(then: () -> Unit) {
        BiometricPrompt.Builder(this).setTitle("Unlock passwords")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                    try { then() } catch (e: Exception) { toast("Couldn't open the vault") }
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) { toast(msg.toString()) }
            })
    }

    private fun passwordMenu() {
        val vault = Vault(this)
        val all = vault.load()
        val page = Uri.parse(web.url ?: HOME)
        val host = if (page.scheme == "https") page.host else null
        val rows = (0 until all.length()).map { all.getJSONObject(it) }
        menu("Passwords", listOf("Fill this page", "Save login typed on this page", "Generate strong password") + rows.map { "${it.getString("h")}  ${it.getString("u")}" }) { i ->
            when (i) {
                0 -> {
                    val m = rows.filter { it.getString("h") == host }
                    menu(if (m.isEmpty()) "Nothing saved for this site" else "Choose account", m.map { it.getString("u") }) { n ->
                        if (Uri.parse(web.url).host == host) fill(m[n].getString("u"), m[n].getString("p"))
                    }
                }
                1 -> if (host != null) web.evaluateJavascript("(()=>{let p=document.querySelector('input[type=password]');if(!p)return null;let u=[...(p.form||document).querySelectorAll('input[type=text],input[type=email],input:not([type])')][0];return [u?u.value:'',p.value]})()") { res ->
                    if (res == "null" || JSONArray(res).getString(1).isEmpty()) toast("Type a password on the page first")
                    else unlock {
                        val a = JSONArray(res)
                        val now = vault.load()
                        for (n in now.length() - 1 downTo 0) now.getJSONObject(n).let { if (it.getString("h") == host && it.getString("u") == a.getString(0)) now.remove(n) }
                        vault.save(now.put(JSONObject().put("h", host).put("u", a.getString(0)).put("p", a.getString(1))))
                        toast("Password saved")
                    }
                }
                2 -> {
                    val chars = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789!@#%*-_"
                    val r = SecureRandom()
                    fill(null, (1..20).map { chars[r.nextInt(chars.length)] }.joinToString(""))
                    toast("Filled. Submit the form, or save it from the key menu first")
                }
                else -> menu(rows[i - 3].getString("u"), listOf("Copy password", "Delete")) { n ->
                    if (n == 0) {
                        val clip = ClipData.newPlainText("password", rows[i - 3].getString("p"))
                        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                    } else unlock { all.remove(i - 3); vault.save(all) }
                }
            }
        }
    }

    private fun fill(user: String?, pass: String) {
        val u = user?.let { JSONObject.quote(it) } ?: "null"
        web.evaluateJavascript("(()=>{const set=(e,v)=>{Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))};const p=[...document.querySelectorAll('input[type=password]')];p.forEach(e=>set(e,${JSONObject.quote(pass)}));if($u!==null&&p[0]){const n=(p[0].form||document).querySelector('input[type=text],input[type=email],input:not([type])');if(n)set(n,$u)}})()", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else finishAndRemoveTask() }

    override fun onDestroy() {
        if (isFinishing) {
            CookieManager.getInstance().apply { removeAllCookies(null); flush() }
            WebStorage.getInstance().deleteAllData()
            GeolocationPermissions.getInstance().clearAll()
            web.clearCache(true); web.clearHistory(); web.destroy()
            wiped = false
        }
        super.onDestroy()
    }
}
