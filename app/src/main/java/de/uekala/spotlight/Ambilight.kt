package de.uekala.spotlight

import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Liest das Fernsehbild stark verkleinert mit (64 Punkte breit), macht daraus mehrmals pro
 * Sekunde eine Farbe (je nach [AmbiStil]) und schickt sie an Home Assistant. Das Verkleinern erledigt die Grafik des
 * Sticks, die App rechnet nur mit gut 2000 Punkten.
 *
 * Bild und Senden laufen in getrennten Threads: Home Assistant antwortet bei Matter-Lampen
 * erst nach Sekunden, das Bild soll darauf nicht warten. Gesendet wird immer nur die neueste
 * Farbe; was sich in der Zwischenzeit angesammelt hat, verfällt.
 *
 * [auswahl] sagt, welcher Teil des kleinen Bildes zählt: sonst ohne das Fenster, damit das
 * Fenster selbst die Farbe nicht bestimmt.
 */
class Ambilight(
    private val projektion: MediaProjection,
    private val ha: HomeAssistant,
    private val zonen: List<Zone>,
    /** Wie der Stil bei jedem Bild neu gelesen. */
    private val maxHelligkeit: () -> Int,
    /** Wird bei jedem Bild neu gelesen: Ein anderer Stil wirkt sofort. */
    private val stil: () -> AmbiStil,
    bildB: Int,
    bildH: Int,
    private val auswahl: (w: Int, h: Int) -> Auswahl,
    private val beiEnde: (Ambilight) -> Unit,
) {
    val breite = BREITE
    val hoehe = (BREITE * bildH / bildB.coerceAtLeast(1)).coerceIn(8, BREITE)

    private val thread = HandlerThread("spotlight-ambilight").also { it.start() }
    private val handler = Handler(thread.looper)
    private var leser: ImageReader? = null
    private var anzeige: VirtualDisplay? = null
    private val sendeThread = HandlerThread("spotlight-ambilight-senden").also { it.start() }
    private val sendeHandler = Handler(sendeThread.looper)
    /** Je Zone die neueste noch nicht gesendete Farbe. */
    private val ausstehend = Array(zonen.size) { AtomicReference<Lichtfarbe?>(null) }
    /** Je Zone zuletzt zum Senden gegeben; null nach einem Fehler, damit die Farbe erneut geht. */
    private val letzte = arrayOfNulls<Lichtfarbe>(zonen.size)
    /** Nur im Sende-Thread. */
    private var festgehalten = false
    private var naechsterVersand = 0L
    /** Je Zone, wann sie frühestens wieder dran ist (langsame Lampen); nur im Sende-Thread. */
    private val zoneFrei = LongArray(zonen.size)
    private var naechsteZone = 0
    @Volatile private var beendet = false

    /** Für Einrichtungsseite und Diagnose. */
    @Volatile var zustand: String = "startet"
        private set
    @Volatile var fehler: String? = null
        private set
    @Volatile var gesendet = 0
        private set
    @Volatile var farbe: Lichtfarbe? = null
        private set
    /** Ausgewertete Bilder, davon (fast) schwarz; Zeitpunkt des letzten (elapsedRealtime). */
    @Volatile var bilder = 0
        private set
    @Volatile var schwarzeBilder = 0
        private set
    @Volatile var letztesBildUm = 0L
        private set
    /** Grobes Abbild des letzten Bildes für die Einrichtungsseite, [VORSCHAU_BLOCK] Punkte je Feld. */
    @Volatile var vorschau: IntArray? = null
        private set
    val vorschauBreite get() = (breite + VORSCHAU_BLOCK - 1) / VORSCHAU_BLOCK

    /** Wie lange Home Assistant zuletzt für eine Farbe gebraucht hat (Millisekunden). */
    @Volatile var antwortMs: Long? = null
        private set

    private val sendeSchritt = object : Runnable {
        override fun run() {
            if (beendet) return
            val nun = SystemClock.elapsedRealtime()
            val warten = naechsterVersand - nun
            if (warten > 0) { sendeHandler.postDelayed(this, warten); return }
            // Reihum: Jede Zone mit neuer Farbe kommt dran, die nächste nach dem nächsten Abstand.
            // Langsame Lampen warten zusätzlich ihren eigenen Abstand ab, die anderen nicht auf sie.
            var frueheste = Long.MAX_VALUE
            for (i in ausstehend.indices) {
                val z = (naechsteZone + i) % ausstehend.size
                if (ausstehend[z].get() == null) continue
                if (zoneFrei[z] > nun) { frueheste = minOf(frueheste, zoneFrei[z]); continue }
                val f = ausstehend[z].getAndSet(null) ?: continue
                naechsteZone = (z + 1) % ausstehend.size
                farbeSenden(z, f)
                if (ausstehend.any { it.get() != null }) sendeHandler.post(this)
                return
            }
            if (frueheste != Long.MAX_VALUE) sendeHandler.postDelayed(this, frueheste - nun)
        }
    }

    private val schritt = object : Runnable {
        override fun run() {
            if (beendet) return
            try { auswerten() } catch (e: Exception) { Log.w(TAG, "Ambilight: Bild nicht auswertbar", e) }
            handler.postDelayed(this, stil().taktMs)
        }
    }

    private val rueckruf = object : MediaProjection.Callback() {
        // Android oder der Nutzer hat die Aufnahme beendet (z. B. andere App nimmt auf).
        override fun onStop() { handler.post { if (!beendet) { zustand = "von Android beendet"; beenden(); beiEnde(this@Ambilight) } } }
    }

    fun starten() {
        // Ab Android 14 muss der Rückruf vor dem Anlegen der Anzeige stehen.
        projektion.registerCallback(rueckruf, handler)
        val l = ImageReader.newInstance(breite, hoehe, PixelFormat.RGBA_8888, 2)
        leser = l
        anzeige = projektion.createVirtualDisplay(
            "spotlight-ambilight", breite, hoehe, 160,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, l.surface, null, handler,
        )
        // Zustand der Lichter festhalten, damit „Ambilight aus“ ihn wiederherstellen kann.
        // Steht im Sende-Thread vorn, also vor der ersten Farbe.
        sendeHandler.post { festgehalten = senden("scene", "create", AmbiLogik.szeneJson(festhalten())) }
        zustand = "läuft"
        handler.post(schritt)
    }

    /** Hält die Aufnahme an und stellt das Licht wieder her wie vor dem Start. */
    fun beenden() {
        if (beendet) return
        beendet = true
        handler.post {
            handler.removeCallbacks(schritt)
            try { anzeige?.release() } catch (e: RuntimeException) { Log.w(TAG, "Ambilight: Anzeige", e) }
            try { leser?.close() } catch (e: RuntimeException) { Log.w(TAG, "Ambilight: Leser", e) }
            try { projektion.unregisterCallback(rueckruf); projektion.stop() } catch (e: RuntimeException) { Log.w(TAG, "Ambilight: Aufnahme", e) }
            anzeige = null; leser = null
            if (zustand == "läuft" || zustand == "Bild schwarz – Licht bleibt") zustand = "aus"
            thread.quitSafely()
        }
        sendeHandler.removeCallbacks(sendeSchritt)
        sendeHandler.post {
            if (festgehalten) {
                // Eine Farbe, auf deren Antwort nicht gewartet wurde, kann noch unterwegs sein;
                // käme sie nach der Szene an, bliebe das Licht bunt.
                val rest = naechsterVersand + NACHLAUF_MS - SystemClock.elapsedRealtime()
                if (rest > 0) SystemClock.sleep(rest.coerceAtMost(NACHLAUF_MS))
                senden("scene", "turn_on", AmbiLogik.zurueckJson(), ohneAntwortOk = true)
                // Langsame Lampen (Matter) führen eine Farbe manchmal erst Sekunden später aus, auch nach
                // der Szene. Deshalb kurz danach noch einmal zurückstellen.
                SystemClock.sleep(NACHZUEGLER_MS)
                senden("scene", "turn_on", AmbiLogik.zurueckJson(), ohneAntwortOk = true)
            }
            sendeThread.quitSafely()
        }
    }

    private fun auswerten() {
        val bild = leser?.acquireLatestImage() ?: return
        val pixel = IntArray(breite * hoehe)
        try {
            val ebene = bild.planes[0]
            val puffer = ebene.buffer
            val schrittweite = ebene.pixelStride
            val zeile = ebene.rowStride
            for (y in 0 until hoehe) for (x in 0 until breite) {
                val i = y * zeile + x * schrittweite
                val r = puffer.get(i).toInt() and 0xFF
                val g = puffer.get(i + 1).toInt() and 0xFF
                val b = puffer.get(i + 2).toInt() and 0xFF
                pixel[y * breite + x] = (r shl 16) or (g shl 8) or b
            }
        } finally {
            bild.close()
        }
        bilder++
        letztesBildUm = SystemClock.elapsedRealtime()
        vorschau = AmbiLogik.vorschau(pixel, breite, hoehe, VORSCHAU_BLOCK)
        val teil = auswahl(breite, hoehe)
        val gewaehlt = stil()
        val grenze = maxHelligkeit()
        var neueFarbe = false
        var irgendwas = false
        for ((i, zone) in zonen.withIndex()) {
            val z = AmbiLogik.zonenAuswahl(teil, zone.seite, breite, hoehe)
            val neu = AmbiLogik.farbe(pixel, breite, hoehe, z.ohne, grenze, z.nur)
                ?: z.ersatz?.let { AmbiLogik.farbe(pixel, breite, hoehe, it.ohne, grenze, it.nur) }
                ?: continue
            irgendwas = true
            if (!AmbiLogik.deutlichAnders(letzte[i], neu, AmbiLogik.zonenStil(zone, gewaehlt))) continue
            letzte[i] = neu
            ausstehend[i].set(neu)
            neueFarbe = true
        }
        if (!irgendwas) {
            schwarzeBilder++
            zustand = "Bild schwarz – Licht bleibt"
            return
        }
        zustand = "läuft"
        if (!neueFarbe) return
        sendeHandler.removeCallbacks(sendeSchritt)
        sendeHandler.post(sendeSchritt)
    }

    /**
     * Schickt eine Farbe, wartet aber nur kurz auf die Antwort: Home Assistant führt den Befehl
     * auch dann aus, wenn niemand mehr zuhört. Kam keine Antwort, ist die Lampe noch beschäftigt;
     * dann etwas länger Pause, damit sich bei Home Assistant nichts staut.
     */
    private fun farbeSenden(zone: Int, f: Lichtfarbe) {
        val start = SystemClock.elapsedRealtime()
        val s = stil()
        val zs = AmbiLogik.zonenStil(zonen[zone], s)
        if (zonen[zone].langsam) zoneFrei[zone] = start + zs.abstandMs
        val code = try {
            ha.dienst("light", "turn_on", AmbiLogik.lichtJson(zonen[zone].lichter, f, zs.uebergangS), ANTWORT_MS, ohneAntwortOk = true)
        } catch (e: IOException) {
            fehler = jetzt() + " Home Assistant nicht erreichbar (${e.message ?: e.javaClass.simpleName})"
            letzte[zone] = null
            naechsterVersand = SystemClock.elapsedRealtime() + FEHLER_PAUSE_MS
            return
        }
        val nun = SystemClock.elapsedRealtime()
        if (code == HomeAssistant.OHNE_ANTWORT) {
            antwortMs = null
            naechsterVersand = nun + LANGSAM_ABSTAND_MS
        } else if (code in 200..299) {
            antwortMs = nun - start
            naechsterVersand = start + s.abstandMs
        } else {
            fehler = jetzt() + " " + AmbiLogik.fehlertext(code)
            letzte[zone] = null
            naechsterVersand = nun + FEHLER_PAUSE_MS
            return
        }
        farbe = f
        gesendet++
    }

    /** Ist ein Licht eine Gruppe, merkt sich die Szene lieber die einzelnen Lampen. */
    private fun festhalten(): List<String> {
        val alle = mutableListOf<String>()
        for (licht in zonen.flatMap { it.lichter }.distinct()) {
            alle += licht
            try {
                val mitglieder = JSONObject(ha.lesen("/api/states/$licht")).optJSONObject("attributes")?.optJSONArray("entity_id")
                if (mitglieder != null) for (i in 0 until mitglieder.length()) alle += mitglieder.getString(i)
            } catch (e: Exception) {
                Log.i(TAG, "Ambilight: Mitglieder von $licht nicht lesbar", e)
            }
        }
        return alle.distinct()
    }

    private fun senden(bereich: String, dienst: String, inhalt: String, ohneAntwortOk: Boolean = false): Boolean {
        val code = try {
            ha.dienst(bereich, dienst, inhalt, 10_000, ohneAntwortOk)
        } catch (e: IOException) {
            fehler = jetzt() + " Home Assistant nicht erreichbar (${e.message ?: e.javaClass.simpleName})"
            return false
        }
        if (code in 200..299 || code == HomeAssistant.OHNE_ANTWORT) return true
        fehler = jetzt() + " " + AmbiLogik.fehlertext(code)
        return false
    }

    private fun jetzt() = SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY).format(Date())

    companion object {
        private const val TAG = "Spotlight"
        const val BREITE = 64
        const val VORSCHAU_BLOCK = 2
        /** Pause, wenn Home Assistant nicht rechtzeitig geantwortet hat. */
        private const val LANGSAM_ABSTAND_MS = 1500L
        private const val FEHLER_PAUSE_MS = 5000L
        /** So lange wartet die App auf die Antwort zu einer Farbe. */
        private const val ANTWORT_MS = 1500
        /** So lange kann eine Farbe ohne Antwort noch unterwegs sein. */
        private const val NACHLAUF_MS = 3000L
        /** Abstand zum zweiten Zurückstellen der Lichter beim Beenden. */
        private const val NACHZUEGLER_MS = 5000L
    }
}

/** Die REST-Schnittstelle von Home Assistant mit einem langlebigen Zugangstoken. */
class HomeAssistant(adresse: String, private val token: String) {
    private val basis = adresse.trimEnd('/')

    /**
     * Ruft einen Dienst auf und gibt den HTTP-Status zurück. Mit [ohneAntwortOk] gilt eine
     * Anfrage, die angekommen ist, aber nicht binnen [antwortMs] beantwortet wurde, als
     * angenommen ([OHNE_ANTWORT]): Home Assistant führt den Dienst trotzdem zu Ende.
     */
    fun dienst(bereich: String, dienst: String, inhalt: String, antwortMs: Int = 5000, ohneAntwortOk: Boolean = false): Int {
        val v = verbindung("/api/services/${kodiert(bereich)}/${kodiert(dienst)}")
        try {
            v.readTimeout = antwortMs
            v.requestMethod = "POST"
            v.doOutput = true
            v.setRequestProperty("Content-Type", "application/json")
            val daten = inhalt.toByteArray()
            v.setFixedLengthStreamingMode(daten.size)
            // Erst verbinden: Klappt das nicht, ist Home Assistant wirklich nicht erreichbar.
            v.connect()
            v.outputStream.use { it.write(daten) }
            val code = try {
                v.responseCode
            } catch (e: SocketTimeoutException) {
                if (ohneAntwortOk) return OHNE_ANTWORT
                throw e
            }
            // Antwort lesen, damit die Verbindung wiederverwendet werden kann.
            try { (if (code < 400) v.inputStream else v.errorStream)?.use { it.readBytes() } } catch (_: IOException) {}
            return code
        } finally {
            v.disconnect()
        }
    }

    /** Löst in Home Assistant ein Ereignis aus (POST /api/events/<name>), z. B. für eigene Automationen. */
    fun ereignis(name: String, inhalt: String = "{}"): Int {
        val v = verbindung("/api/events/${kodiert(name)}")
        try {
            v.requestMethod = "POST"
            v.doOutput = true
            v.setRequestProperty("Content-Type", "application/json")
            v.outputStream.use { it.write(inhalt.toByteArray()) }
            val code = v.responseCode
            try { (if (code < 400) v.inputStream else v.errorStream)?.use { it.readBytes() } } catch (_: IOException) {}
            return code
        } finally {
            v.disconnect()
        }
    }

    /** GET auf einen Pfad der Schnittstelle; wirft bei Fehlern. */
    fun lesen(pfad: String): String {
        val v = verbindung(pfad)
        try {
            if (v.responseCode !in 200..299) throw IOException("HTTP ${v.responseCode}")
            return v.inputStream.use { String(it.readBytes(), Charsets.UTF_8) }
        } finally {
            v.disconnect()
        }
    }

    private fun verbindung(pfad: String): HttpURLConnection =
        (URL(basis + pfad).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 5000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun kodiert(text: String) = URLEncoder.encode(text, "UTF-8")

    companion object {
        /** Anfrage angekommen, Antwort aber nicht abgewartet. */
        const val OHNE_ANTWORT = 0
    }
}
