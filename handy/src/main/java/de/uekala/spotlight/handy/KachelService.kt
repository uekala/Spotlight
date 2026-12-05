package de.uekala.spotlight.handy

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import java.util.concurrent.Executors

/**
 * Schnellkachel „Bild im Bild“ in den Schnelleinstellungen des Handys: zeigt, ob das Fenster als
 * Bild im Bild zu sehen ist, und schaltet es per Tipp ein oder aus – ohne die App zu öffnen.
 */
class KachelService : TileService() {

    private val arbeit = Executors.newSingleThreadExecutor()
    @Volatile private var stand: Stand? = null

    override fun onStartListening() {
        super.onStartListening()
        aktualisieren()
    }

    override fun onClick() {
        super.onClick()
        val prefs = HandyPrefs(this)
        if (!prefs.eingerichtet) {
            zeigen(Tile.STATE_UNAVAILABLE, "Erst in der App einrichten")
            return
        }
        val ziel = HandyLogik.kachelZiel(stand)
        // Gleich umschalten, damit es sich flott anfühlt; die Antwort des Sticks korrigiert es notfalls.
        zeigen(if (ziel == HandyLogik.AUS) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE, "…")
        arbeit.execute {
            val v = Verbindung(prefs)
            val a = v.senden(HandyLogik.befehl("mode", ziel), applicationContext)
            if (!a.ok) {
                zeigen(Tile.STATE_UNAVAILABLE, if (a.code == 0) "nicht erreichbar" else "Fehler")
                return@execute
            }
            holen(v)
        }
    }

    private fun aktualisieren() {
        val prefs = HandyPrefs(this)
        if (!prefs.eingerichtet) {
            zeigen(Tile.STATE_UNAVAILABLE, "Erst in der App einrichten")
            return
        }
        arbeit.execute { holen(Verbindung(prefs)) }
    }

    private fun holen(v: Verbindung) {
        val a = v.senden("/status", applicationContext)
        val s = if (a.ok) HandyLogik.stand(a.text) else null
        stand = s
        when {
            s == null -> zeigen(Tile.STATE_UNAVAILABLE, "nicht erreichbar")
            HandyLogik.kachelAn(s) -> zeigen(Tile.STATE_ACTIVE, s.quelle.ifEmpty { "an" })
            else -> zeigen(Tile.STATE_INACTIVE, if (s.modus == HandyLogik.VOLLBILD) "Vollbild" else "aus")
        }
    }

    private fun zeigen(zustand: Int, unterzeile: String) {
        val t = qsTile ?: return
        t.state = zustand
        if (android.os.Build.VERSION.SDK_INT >= 29) t.subtitle = unterzeile
        t.updateTile()
    }

    override fun onDestroy() {
        arbeit.shutdownNow()
        super.onDestroy()
    }
}
