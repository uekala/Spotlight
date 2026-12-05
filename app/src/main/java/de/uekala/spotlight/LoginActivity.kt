package de.uekala.spotlight

import android.app.Activity
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Vollbild-Browser zum einmaligen Anmelden (Home Assistant, Jellyfin ...).
 * Anmeldedaten landen im gemeinsamen WebView-Speicher der App,
 * das kleine Fenster ist danach automatisch angemeldet.
 */
class LoginActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    // Fernbedienung auch an Knöpfe in Web-Komponenten (siehe Logik.NAVI_JS)
                    view.evaluateJavascript(Logik.NAVI_JS, null)
                    CookieManager.getInstance().flush()
                }
            }
            val url = intent.getStringExtra("url") ?: "about:blank"
            // Wie im Fenster: Waipu nur als PC-Browser, sonst passt die Anmeldung nicht zum Player.
            if (Prefs(context).an(Funktionen.SEITEN) && Logik.alsPc(url)) settings.userAgentString = Logik.pcKennung(WebSettings.getDefaultUserAgent(context))
            loadUrl(url)
        }
        setContentView(web)
        web.requestFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else finish()
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        if (OverlayService.laeuft) OverlayService.senden(this, "reload")
        web.destroy()
        super.onDestroy()
    }
}
