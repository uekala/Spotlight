package de.uekala.spotlight

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest

/** Was der Server von der App braucht. Alle Aufrufe kommen aus dem Server-Thread. */
interface Steuerung {
    /** Aktuelles Token, leer = keines. */
    fun token(): String

    /**
     * Führt einen Befehl aus. Gibt null zurück, wenn alles geklappt hat, sonst den Grund als kurzen
     * Text – oder [ControlServer.LAEUFT_NOCH], wenn der Befehl angenommen ist, aber noch arbeitet.
     * [sekunden]: Fenster danach von selbst ausblenden (null = bleibt, -1 = ungültige Angabe).
     */
    fun befehl(cmd: String, wert: String?, sekunden: Int?): String?

    fun status(): String

    /** Werte für die Fehlersuche als JSON: Gerät, Speicher, Zähler. */
    fun diagnose(): String

    /** Stand für die Einrichtungsseite; null, wenn die App gerade nicht antwortet. */
    fun einstellungen(): Einstellungen?

    /** Übernimmt die Felder der Einrichtungsseite. Gibt null zurück oder den Grund, warum nicht. */
    fun speichern(felder: Map<String, String>): String?

    /** Übernimmt den Abschnitt „Ambilight“ der Einrichtungsseite. Gibt null zurück oder den Grund, warum nicht. */
    fun ambilightSpeichern(felder: Map<String, String>): String?

    /**
     * Die Handy-App aus dem neuesten Release, damit das Handy sie ohne GitHub-Anmeldung laden kann.
     * Gibt die fertige Datei zurück, oder null und den Grund: [ControlServer.LAEUFT_NOCH], solange der
     * Stick sie noch von GitHub holt. [version]: so neu muss sie mindestens sein (null = egal).
     */
    fun handyApk(version: String?): Pair<File?, String?>
}

/**
 * Kleiner HTTP-Server zur Steuerung aus Home Assistant (rest_command) und für die Einrichtung im Browser.
 * GET /show  /hide  /toggle  /reload  /next  /status  /diagnose
 * GET /source?value=Jellyfin   /url?value=http://...   /corner?value=unten%20links
 * GET /size?value=groß (oder 40x45)   /opacity?value=85
 * GET /ambilight?value=on|off|toggle: Deckenlicht passend zum Bild färben (über Home Assistant)
 * show, toggle, source, next und url nehmen &seconds=30: danach blendet sich das Fenster aus.
 * Ist in der App ein Token gesetzt: &token=... oder Kopfzeile „Authorization: Bearer ...“.
 * GET /notify?value=Text&seconds=10: Hinweis oben im Bild, auch wenn das Fenster aus ist.
 * GET /mode?value=dezent oder /subtle?value=on|off|toggle: klein, durchsichtig, abgedunkelt.
 * GET /subtle_auto?value=on|off: von selbst dezent, solange eine Film-App vorne läuft.
 * GET /peek?seconds=10: dezentes Fenster kurz normal zeigen (ist es aus: so lange einblenden).
 * GET /handy_apk?value=1.14.0: Handy-App zum Herunterladen (202, solange der Stick sie noch holt).
 * GET /feature?value=ambilight:on|off: Funktion ein- oder ausschalten (siehe Funktionen.ALLE), /status meldet sie unter „features“.
 * GET /key?value=hoch|runter|links|rechts|ok|zurück|löschen: Taste fürs Fenster (Steuerkreuz der Handy-App).
 * GET /type?value=Text: Text ins Eingabefeld tippen, das im Fenster gerade den Fokus hat.
 * GET /volume?value=lauter|leiser|stumm: Lautstärke des Sticks, /status meldet „volume“ in %.
 * GET /video?value=forward|rewind: 10 Sekunden vor- oder zurückspulen.
 * GET/POST /einrichtung: Seite zum Bedienen und Einrichten vom Handy oder PC.
 */
class ControlServer(
    private val port: Int,
    private val app: Steuerung,
    private val beiFehler: (String) -> Unit = {},
) : Thread("spotlight-http") {

    @Volatile private var socket: ServerSocket? = null

    private class Antwort(val code: Int, val typ: String, val text: String, val ziel: String? = null, val datei: File? = null)

    override fun run() {
        try {
            ServerSocket().use { s ->
                s.reuseAddress = true
                s.bind(InetSocketAddress(port))
                socket = s
                while (!s.isClosed) {
                    val client = try { s.accept() } catch (e: IOException) { break }
                    try { bearbeite(client) } catch (e: Exception) { Log.w(TAG, "Anfrage fehlgeschlagen", e) }
                }
            }
        } catch (e: IOException) {
            beiFehler(e.message ?: "unbekannt")
            Log.e(TAG, "Server auf Port $port nicht startbar", e)
        }
    }

    private fun bearbeite(client: Socket) {
        client.use { c ->
            c.soTimeout = 3000
            val ein = c.getInputStream().buffered()
            val kopf = kopfLesen(ein) ?: return
            val zeilen = kopf.split("\r\n")
            val methode = zeilen[0].substringBefore(' ').uppercase()
            val anfrage = Logik.anfrage(zeilen[0])
            val kopfzeilen = mutableMapOf<String, String>()
            var kopfToken: String? = null
            for (zeile in zeilen.drop(1)) {
                Logik.bearer(zeile)?.let { kopfToken = it }
                val i = zeile.indexOf(':')
                if (i > 0) kopfzeilen[zeile.substring(0, i).trim().lowercase()] = zeile.substring(i + 1).trim()
            }
            val laenge = kopfzeilen["content-length"]?.toIntOrNull() ?: 0
            val antwort = when {
                anfrage == null -> json(400, """{"ok":false,"fehler":"anfrage nicht lesbar"}""")
                laenge > MAX_INHALT -> json(400, """{"ok":false,"fehler":"anfrage zu groß"}""")
                anfrage.befehl == Einrichtung.PFAD -> {
                    val inhalt = if (methode == "POST" && laenge > 0) String(genauLesen(ein, laenge), Charsets.UTF_8) else ""
                    einrichtung(methode, anfrage, kopfzeilen, inhalt)
                }
                // Im Browser aufgerufen: zur Einrichtungsseite. Programme bekommen weiter den Zustand.
                anfrage.befehl == "" && "text/html" in (kopfzeilen["accept"] ?: "") ->
                    Antwort(303, TEXT, "", Einrichtung.adresse(""))
                else -> steuerung(anfrage, kopfToken)
            }
            senden(c, antwort)
        }
    }

    private fun steuerung(anfrage: Anfrage, kopfToken: String?): Antwort {
        val token = app.token()
        val erlaubt = token.isEmpty() || gleich(anfrage.parameter["token"], token) || gleich(kopfToken, token)
        val cmd = anfrage.befehl
        return when {
            !erlaubt -> json(403, """{"ok":false,"fehler":"token"}""")
            cmd in BEFEHLE -> ergebnis(app.befehl(cmd, anfrage.wert, Logik.sekunden(anfrage.parameter["seconds"])))
            cmd == "" || cmd == "status" -> json(200, app.status())
            cmd == "diagnose" -> json(200, app.diagnose())
            cmd == "handy_apk" -> {
                val (datei, grund) = app.handyApk(anfrage.wert?.trim()?.ifEmpty { null })
                if (datei != null) {
                    Antwort(200, "application/vnd.android.package-archive", "", datei = datei)
                } else {
                    ergebnis(grund ?: "keine handy-app")
                }
            }
            else -> json(404, """{"ok":false,"fehler":"unbekannt"}""")
        }
    }

    private fun ergebnis(grund: String?): Antwort = when (grund) {
        null -> json(200, """{"ok":true}""")
        LAEUFT_NOCH -> json(202, """{"ok":true,"hinweis":"läuft noch"}""")
        else -> json(400, """{"ok":false,"fehler":${Logik.json(grund)}}""")
    }

    /** Seite zum Bedienen und Einrichten im Browser. */
    private fun einrichtung(methode: String, anfrage: Anfrage, kopf: Map<String, String>, inhalt: String): Antwort {
        if (!Logik.lokalerHost(kopf["host"])) {
            return seite(403, Einrichtung.hinweis("Diese Seite geht nur über die IP-Adresse des Sticks, z. B. http://192.168.178.50:$port/"))
        }
        val token = app.token()
        if (methode == "POST") {
            val felder = Logik.formular(inhalt) ?: return seite(400, Einrichtung.hinweis("Die Eingabe war nicht lesbar."))
            // Ein Formular von einer fremden Webseite darf hier nichts ändern.
            if (!Logik.eigenerUrsprung(kopf["origin"], kopf["host"])) {
                return seite(403, Einrichtung.hinweis("Die Eingabe kam nicht von dieser Seite und wurde verworfen."))
            }
            if (token.isNotEmpty() && !gleich(felder["token"], token)) return seite(403, Einrichtung.anmeldung(falsch = true))
            val aktion = felder["aktion"].orEmpty()
            val grund = when {
                aktion == "speichern" -> app.speichern(felder)
                aktion == "ambilight_speichern" -> app.ambilightSpeichern(felder)
                aktion in BEFEHLE -> app.befehl(aktion, felder["wert"], null)
                else -> "unbekannte aktion"
            }
            val fehler = if (grund == null || grund == LAEUFT_NOCH) null else "Das hat nicht geklappt: $grund"
            val meldung = when {
                fehler != null -> null
                aktion == "speichern" || aktion == "ambilight_speichern" -> "Gespeichert."
                aktion == "ambilight" && grund == LAEUFT_NOCH -> "Ambilight startet. Fragt der Fernseher nach der Aufnahme, dort bestätigen."
                aktion == "update" && grund == LAEUFT_NOCH -> "Läuft. Lade die Seite in ein paar Sekunden neu, dann steht hier das Ergebnis."
                else -> null
            }
            // Nach dem Absenden zurück zur Seite (mit dem jetzt gültigen Token), damit „Neu laden“ nichts doppelt schickt.
            return Antwort(303, TEXT, "", Einrichtung.adresse(app.token(), meldung, fehler))
        }
        val angegeben = anfrage.parameter["token"]
        if (token.isNotEmpty() && !gleich(angegeben, token)) {
            return seite(if (angegeben == null) 200 else 403, Einrichtung.anmeldung(falsch = angegeben != null))
        }
        val stand = app.einstellungen()
            ?: return seite(503, Einrichtung.hinweis("Die App antwortet gerade nicht. Bitte gleich noch einmal versuchen."))
        return seite(200, Einrichtung.seite(stand, anfrage.parameter["m"], anfrage.parameter["f"], kopf["host"]?.trim()))
    }

    private fun json(code: Int, text: String) = Antwort(code, "application/json; charset=utf-8", text)
    private fun seite(code: Int, text: String) = Antwort(code, "text/html; charset=utf-8", text)

    private fun senden(c: Socket, a: Antwort) {
        val bytes = a.text.toByteArray()
        val laenge = a.datei?.length() ?: bytes.size.toLong()
        val text = when (a.code) {
            200 -> "OK"; 202 -> "Accepted"; 303 -> "See Other"; 400 -> "Bad Request"
            403 -> "Forbidden"; 503 -> "Service Unavailable"; else -> "Not Found"
        }
        val kopf = StringBuilder("HTTP/1.1 ${a.code} $text\r\nContent-Type: ${a.typ}\r\n")
        if (a.ziel != null) kopf.append("Location: ${a.ziel}\r\n")
        // Die Seite enthält das Token: nicht zwischenspeichern, nicht in fremde Seiten einbetten.
        kopf.append("Cache-Control: no-store\r\nX-Frame-Options: DENY\r\nX-Content-Type-Options: nosniff\r\n")
        if (a.datei != null) kopf.append("Content-Disposition: attachment; filename=\"${a.datei.name}\"\r\n")
        kopf.append("Content-Length: $laenge\r\nConnection: close\r\n\r\n")
        c.getOutputStream().apply {
            write(kopf.toString().toByteArray())
            if (a.datei != null) a.datei.inputStream().use { it.copyTo(this) } else write(bytes)
            flush()
        }
    }

    /** Liest die Kopfzeilen bis zur Leerzeile; null, wenn die Verbindung vorher endet oder der Kopf zu groß ist. */
    private fun kopfLesen(ein: InputStream): String? {
        val puffer = ByteArrayOutputStream()
        var ende = 0 // wie viele Zeichen von \r\n\r\n schon da sind
        while (puffer.size() < MAX_KOPF) {
            val b = ein.read()
            if (b < 0) return null
            puffer.write(b)
            ende = when {
                b == '\r'.code && (ende == 0 || ende == 2) -> ende + 1
                b == '\n'.code && (ende == 1 || ende == 3) -> ende + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (ende == 4) return String(puffer.toByteArray(), 0, puffer.size() - 4, Charsets.ISO_8859_1)
        }
        return null
    }

    private fun genauLesen(ein: InputStream, laenge: Int): ByteArray {
        val daten = ByteArray(laenge)
        var gelesen = 0
        while (gelesen < laenge) {
            val n = ein.read(daten, gelesen, laenge - gelesen)
            if (n < 0) break
            gelesen += n
        }
        return daten.copyOf(gelesen)
    }

    /** Vergleich ohne Abkürzung beim ersten falschen Zeichen. */
    private fun gleich(a: String?, b: String): Boolean =
        a != null && MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun beenden() {
        try { socket?.close() } catch (_: IOException) {}
    }

    companion object {
        private const val TAG = "Spotlight"
        private const val TEXT = "text/plain; charset=utf-8"
        private const val MAX_KOPF = 16 * 1024
        private const val MAX_INHALT = 64 * 1024
        const val LAEUFT_NOCH = "läuft noch"
        val BEFEHLE = setOf("show", "hide", "toggle", "reload", "next", "source", "url", "corner", "size", "opacity", "mode", "ambilight", "ambilight_window", "ambilight_source", "ambilight_style", "ambilight_brightness", "start_mode", "update", "click", "notify", "sleep",
            "subtle", "subtle_auto", "peek", "ambilight_auto",
            "favorite", "favorite_save", "favorite_delete", "repeat", "video", "zoom", "source_save", "feature", "key", "type", "volume")
    }
}
