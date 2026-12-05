package de.uekala.spotlight.handy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Ziel für „Teilen“ aus YouTube, dem Browser und anderen Apps: schickt den Link ans Fenster
 * (wie „Im Fenster öffnen“), meldet sich kurz und ist gleich wieder weg.
 */
class TeilenActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        } else {
            null
        }
        val link = HandyLogik.linkAusText(text)
        val prefs = HandyPrefs(this)
        when {
            link == null -> melden("Darin steckt kein Link.")
            !prefs.eingerichtet -> {
                melden("Spotlight ist noch nicht eingerichtet. Bitte die App einmal öffnen.")
                startActivity(Intent(this, MainActivity::class.java))
            }
            else -> {
                val app = applicationContext
                Thread {
                    val a = Verbindung(prefs).senden(HandyLogik.befehl("url", link), app)
                    val meldung = a.problem() ?: "Läuft im Fenster."
                    android.os.Handler(app.mainLooper).post { Toast.makeText(app, meldung, Toast.LENGTH_LONG).show() }
                }.start()
                melden("Wird an Spotlight geschickt …")
            }
        }
        finish()
    }

    private fun melden(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
}
