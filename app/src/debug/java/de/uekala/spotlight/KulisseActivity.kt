package de.uekala.spotlight

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.webkit.WebView

/**
 * Nur in der Testversion: zeigt eine Seite im Vollbild als Ersatz für die TV-App, damit die
 * Bildschirmfotos fürs README das Fenster über einem Fernsehbild zeigen.
 *   adb shell am start -n de.uekala.bildfenster.test/de.uekala.spotlight.KulisseActivity -d http://…
 */
class KulisseActivity : Activity() {
    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ziel = Logik.adresse(intent.dataString) ?: "about:blank"
        web = WebView(this).also {
            it.loadUrl(ziel)
            setContentView(it)
        }
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.hide(WindowInsets.Type.systemBars())
    }

    override fun onDestroy() {
        web?.destroy()
        super.onDestroy()
    }
}
