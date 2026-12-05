package de.uekala.spotlight.handy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Ziel der App-Verknüpfungen (lange aufs App-Symbol drücken): schickt einen Befehl wie
 * „Vollbild“ oder einen Favoriten an den Stick, meldet sich kurz und ist gleich wieder weg.
 */
class VerknuepfungActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val befehl = HandyLogik.verknuepfung(intent?.getStringExtra(BEFEHL))
        val prefs = HandyPrefs(this)
        when {
            befehl == null -> Unit
            !prefs.eingerichtet -> startActivity(Intent(this, MainActivity::class.java))
            else -> {
                val app = applicationContext
                val (cmd, wert) = befehl
                Thread {
                    val a = Verbindung(prefs).senden(HandyLogik.befehl(cmd, wert), app)
                    val meldung = a.problem() ?: "Spotlight: erledigt."
                    android.os.Handler(app.mainLooper).post { Toast.makeText(app, meldung, Toast.LENGTH_SHORT).show() }
                }.start()
            }
        }
        finish()
    }

    companion object {
        const val BEFEHL = "befehl"
    }
}
