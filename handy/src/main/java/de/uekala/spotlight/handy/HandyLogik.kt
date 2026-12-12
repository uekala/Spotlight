package de.uekala.spotlight.handy

import java.net.URLDecoder
import java.net.URLEncoder

/** Was die App auf dem Stick über /status meldet – nur das, was die Fernbedienung braucht. */
data class Stand(
    val sichtbar: Boolean = false,
    val modus: String = "aus",
    val quelle: String = "",
    val url: String = "",
    val ecke: String = "",
    val breite: Int = 0,
    val hoehe: Int = 0,
    val quellen: List<String> = emptyList(),
    val ambilight: Boolean = false,
    val ambiLaeuft: Boolean = false,
    val ambiNurFenster: Boolean = false,
    val wiederholen: Boolean = false,
    val ambiStil: String = "normal",
    val ambiHelligkeit: Int = 100,
    val favoriten: List<String> = emptyList(),
    val version: String = "",
    /** Neuere Version auf GitHub, die der Stick gefunden hat (ab 1.13.0), sonst null. */
    val updateNeu: String? = null,
    /** Was der Updater des Sticks gerade tut, z. B. „Spotlight ist aktuell“. */
    val updateZustand: String = "",
    /** Neuerungen der gefundenen Version, eine pro Zeile (ab 1.14.0). */
    val updateNeuerungen: String = "",
    /** Was Ambilight auswertet: auto, fenster oder hintergrund (ab 1.11.0). */
    val ambiQuelle: String = "auto",
    /** Was nach dem Einschalten erscheint: aus, bild im bild, vollbild oder zuletzt (ab 1.12.0); leer = unbekannt. */
    val startModus: String = "",
    /** Restminuten des Schlaf-Timers, 0 = keiner (ab 1.16.0). */
    val schlafIn: Int = 0,
    /** Warum die Seite im Fenster gerade nicht lädt, sonst leer (ab 1.16.0). */
    val ladefehler: String = "",
    /** Funktionsschalter des Sticks, z. B. ambilight → false; leer bei älteren Sticks. */
    val funktionen: Map<String, Boolean> = emptyMap(),
    /** Von selbst dezent, solange eine Film-App vorne läuft. */
    val dezentAuto: Boolean = false,
    /** Kino: Ambilight von selbst an, solange eine Film-App vorne läuft (ab 1.24.0). */
    val ambiAuto: Boolean = false,
    /** Seitengröße der Seite im Fenster in %, 0 = an Fenster angepasst, -1 = unbekannt. */
    val zoom: Int = -1,
    /** Lautstärke des Sticks in %, -1 = unbekannt (ab 1.26.0). */
    val lautstaerke: Int = -1,
) {
    /** Ob der Stick die Funktion anbietet; ältere Sticks ohne Schalter bieten alles an. */
    fun an(name: String): Boolean = funktionen[name] != false
}

/**
 * Alles ohne Android, damit es sich mit einfachen Tests prüfen lässt:
 * Adressen des Sticks, Links aus geteiltem Text, Befehle und die Antwort von /status.
 */
object HandyLogik {

    /** Port der Steuerung auf dem Stick, wenn nichts anderes angegeben ist. */
    const val PORT = 8765

    // Muss zu den Befehlen und Werten der App auf dem Stick passen (Logik.MODI, GROESSEN, ECKEN, AmbiLogik).
    const val BILD_IM_BILD = "bild im bild"
    const val VOLLBILD = "vollbild"
    const val AUS = "aus"
    /** Klein, durchsichtig, abgedunkelt (ab 1.16.0). */
    const val DEZENT = "dezent"
    val GROESSEN = listOf("klein" to 30, "mittel" to 40, "groß" to 50, "sehr groß" to 65)
    val ECKEN = listOf("oben links", "oben rechts", "unten links", "unten rechts")
    val STILE = listOf("ruhig", "normal", "dynamisch")
    /** Was Ambilight auswertet: Wert für /ambilight_source und Aufschrift. */
    val AMBI_QUELLEN = listOf("auto" to "Automatisch", "fenster" to "Fenster", "hintergrund" to "Hintergrund")
    /** Beim Einschalten zeigen: Wert für /start_mode und Aufschrift. */
    val START_MODI = listOf(AUS to "Nichts", BILD_IM_BILD to "Bild im Bild", DEZENT to "Dezent", VOLLBILD to "Vollbild", "zuletzt" to "Wie zuletzt")
    /** Schlaf-Timer: Wert für /sleep und Aufschrift. */
    val SCHLAF = listOf("30" to "30 Min", "60" to "60 Min", "90" to "90 Min", "aus" to "Aus")
    /** Video im Fenster: Wert für /video und Aufschrift. */
    val VIDEO = listOf("previous" to "⏮", "pause" to "⏸", "play" to "▶", "next" to "⏭")
    /** Spulen (ab 1.26.0): Wert für /video und Aufschrift. */
    val SPULEN = listOf("rewind" to "⏪ 10 s", "forward" to "10 s ⏩")
    /** Lautstärke des Sticks (ab 1.26.0): Wert für /volume und Aufschrift. */
    val LAUTSTAERKE = listOf("leiser" to "🔉 leiser", "stumm" to "🔇", "lauter" to "🔊 lauter")
    /** Seitengröße: Wert für /zoom und Aufschrift. */
    val ZOOMS = listOf("kleiner" to "− kleiner", "normal" to "100 %", "größer" to "+ größer", "anpassen" to "An Fenster anpassen")

    /** Text für den Zustand oben: welcher Modus gerade zu sehen ist. */
    fun modusText(modus: String): String = when (modus) {
        VOLLBILD -> "Vollbild"
        BILD_IM_BILD -> "Bild im Bild"
        DEZENT -> "Dezent"
        else -> "Fenster aus"
    }

    /**
     * Befehl aus einer App-Verknüpfung (lange aufs App-Symbol drücken): „mode:vollbild“ oder
     * „favorite:Kino“ → Befehl und Wert. Nur Befehle, die eine Verknüpfung auslösen darf.
     */
    fun verknuepfung(text: String?): Pair<String, String>? {
        val cmd = text?.substringBefore(':')?.trim() ?: return null
        val wert = text.substringAfter(':', "").trim()
        if (cmd !in setOf("mode", "favorite", "ambilight") || wert.isEmpty()) return null
        return cmd to wert
    }

    private val HOST = Regex("^[a-z0-9.-]+$|^\\[[0-9a-f:.]+]$")

    /**
     * Macht aus einer Eingabe wie „192.168.178.50“, „192.168.178.50:8765“ oder
     * „http://192.168.178.50:8765/einrichtung“ die Grundadresse „http://192.168.178.50:8765“.
     * Leer oder unbrauchbar: null.
     */
    /**
     * Link „spotlight://verbinden?adresse=192.168.178.50:8765&token=…“ von der Einrichtungsseite des Sticks
     * → Adresse (wie im Feld „Im WLAN“) und Token. null, wenn der Link nicht passt.
     */
    fun verbindenLink(link: String?): Pair<String, String>? {
        val text = link?.trim() ?: return null
        if (!text.startsWith("spotlight://verbinden")) return null
        val werte = text.substringAfter('?', "").split('&').filter { '=' in it }.associate {
            it.substringBefore('=') to try { URLDecoder.decode(it.substringAfter('='), "UTF-8") } catch (e: Exception) { "" }
        }
        val adresse = werte["adresse"]?.trim().orEmpty()
        if (grundadresse(adresse) == null) return null
        return adresse to werte["token"].orEmpty().trim()
    }

    fun grundadresse(eingabe: String?): String? {
        var text = eingabe?.trim()?.lowercase().orEmpty()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        if (text.startsWith("https://")) return null // der Stick spricht nur http
        text = text.removePrefix("http://").substringBefore('/').substringBefore('?')
        val ipv6 = text.startsWith("[")
        val host = if (ipv6) text.substringBefore(']') + "]" else text.substringBefore(':')
        val portText = if (ipv6) text.substringAfter("]", "").removePrefix(":") else text.substringAfter(':', "")
        val port = if (portText.isEmpty()) PORT else portText.toIntOrNull() ?: return null
        if (port !in 1..65535 || host.isEmpty() || host == "]" || !HOST.matches(host)) return null
        return "http://$host:$port"
    }

    /** Pfad für einen Befehl, z. B. „/url?value=https%3A%2F%2F…“. */
    fun befehl(cmd: String, wert: String? = null): String =
        "/" + cmd + if (wert == null) "" else "?value=" + URLEncoder.encode(wert, "UTF-8").replace("+", "%20")

    private val LINK = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val OHNE_SCHEMA = Regex("(?:www\\.|m\\.)?(?:youtube\\.com|youtu\\.be)/[^\\s<>\"]+", RegexOption.IGNORE_CASE)

    /**
     * Holt den Link aus einem geteilten Text. YouTube teilt „Titel https://youtu.be/…“,
     * manche Apps nur „youtu.be/…“. Satzzeichen am Ende gehören nicht dazu. Kein Link: null.
     */
    fun linkAusText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val link = LINK.find(text)?.value
            ?: OHNE_SCHEMA.find(text)?.value?.let { "https://$it" }
            ?: return null
        return link.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'', '»', '“', '”')
    }

    /** Größenstufe zu einer Breite in Prozent, sonst null (dann ist es eine eigene Größe). */
    fun groessenName(breite: Int): String? = GROESSEN.firstOrNull { it.second == breite }?.first

    /** Liest die Antwort von /status. Kein lesbares JSON-Objekt: null. */
    fun stand(json: String?): Stand? {
        val o = Json.lesen(json) as? Map<*, *> ?: return null
        fun text(k: String) = o[k] as? String ?: ""
        fun ja(k: String) = o[k] == true
        fun zahl(k: String, sonst: Int) = (o[k] as? Number)?.toInt() ?: sonst
        fun liste(k: String) = (o[k] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        if (o["mode"] == null && o["visible"] == null) return null
        return Stand(
            sichtbar = ja("visible"),
            modus = text("mode").ifEmpty { if (ja("visible")) BILD_IM_BILD else AUS },
            quelle = text("source"),
            url = text("url"),
            ecke = text("corner"),
            breite = zahl("width", 0),
            hoehe = zahl("height", 0),
            quellen = liste("sources"),
            ambilight = ja("ambilight"),
            ambiLaeuft = ja("ambilight_running"),
            ambiNurFenster = ja("ambilight_window_only"),
            wiederholen = ja("repeat"),
            ambiStil = text("ambilight_style").ifEmpty { "normal" },
            ambiHelligkeit = zahl("ambilight_brightness", 100),
            favoriten = liste("favorites"),
            version = text("version"),
            updateNeu = (o["update_available"] as? String)?.ifBlank { null },
            updateZustand = text("update_state"),
            updateNeuerungen = text("update_notes"),
            ambiQuelle = text("ambilight_source").ifEmpty { if (ja("ambilight_window_only")) "fenster" else "auto" },
            startModus = text("start_mode"),
            schlafIn = zahl("sleep_in", 0),
            ladefehler = text("load_error"),
            funktionen = (o["features"] as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) -> if (k is String && v is Boolean) k to v else null }?.toMap().orEmpty(),
            dezentAuto = ja("subtle_auto"),
            ambiAuto = ja("ambilight_auto"),
            zoom = zahl("zoom", -1),
            lautstaerke = zahl("volume", -1),
        )
    }

    /** Fehlertext aus einer Antwort wie {"ok":false,"fehler":"quelle unbekannt"}, sonst null. */
    fun fehler(json: String?): String? = ((Json.lesen(json) as? Map<*, *>)?.get("fehler") as? String)?.ifBlank { null }

    /** Ob eine Antwort von /status von Spotlight kommt (für die Suche im WLAN). */
    fun istSpotlight(json: String?): Boolean {
        val o = Json.lesen(json) as? Map<*, *> ?: return false
        return "version" in o && ("mode" in o || "visible" in o)
    }

    /** Alle anderen Adressen im selben /24-Netz wie [ip] („192.168.178.12“ → .1 bis .254 ohne .12). */
    fun nachbarn(ip: String): List<String> {
        val teile = ip.split('.')
        if (teile.size != 4 || teile.any { it.toIntOrNull() !in 0..255 }) return emptyList()
        val netz = teile.take(3).joinToString(".")
        return (1..254).map { "$netz.$it" }.filter { it != ip }
    }

    /**
     * Wie gut eine eigene IPv4-Adresse als Heimnetz taugt: 0 = 192.168.x, 1 = 172.16–31.x, 2 = 10.x,
     * 3 = sonstige. Tailscale/CGNAT (100.64.0.0/10), Loopback und Link-Local: null (kein Heimnetz).
     */
    fun heimnetzRang(ip: String): Int? {
        val t = ip.split('.').map { it.toIntOrNull() ?: return null }
        if (t.size != 4 || t.any { it !in 0..255 }) return null
        return when {
            t[0] == 127 || (t[0] == 169 && t[1] == 254) || t[0] == 0 -> null
            t[0] == 100 && t[1] in 64..127 -> null
            t[0] == 192 && t[1] == 168 -> 0
            t[0] == 172 && t[1] in 16..31 -> 1
            t[0] == 10 -> 2
            else -> 3
        }
    }

    /** Die ersten drei Teile einer IPv4-Adresse („192.168.178“), sonst null. */
    fun netz24(ip: String?): String? {
        val t = ip?.trim()?.split('.') ?: return null
        if (t.size != 4 || t.any { it.toIntOrNull() !in 0..255 }) return null
        return t.take(3).joinToString(".")
    }

    /** Host einer Grundadresse („http://192.168.178.50:8765“ → „192.168.178.50“). */
    fun host(basis: String?): String? = basis?.removePrefix("http://")?.substringBeforeLast(':')

    /** Repository mit den Releases (APKs für Stick und Handy). */
    const val REPO = "uekala/spotlight"

    /** Versionsnummer aus „v1.13.2“, „mobile-v1.30.0“, „1.13.2“ oder „1.13.2-test“; sonst null. */
    fun version(text: String?): String? =
        text?.trim()?.removePrefix("mobile-")?.removePrefix("v")?.substringBefore('-')?.takeIf { Regex("""\d+(\.\d+){0,3}""").matches(it) }

    /** Ob [angeboten] neuer ist als [installiert], Zahl für Zahl („1.10.0“ > „1.9.2“). */
    fun neuer(installiert: String?, angeboten: String?): Boolean {
        val b = version(angeboten)?.split('.')?.map { it.toInt() } ?: return false
        val a = version(installiert)?.split('.')?.map { it.toInt() } ?: return true
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return y > x
        }
        return false
    }

    /** Neueste bekannte Version: die vom Stick gefundene oder die, die auf dem Stick läuft. */
    fun neuesteVersion(s: Stand): String? {
        val laeuft = version(s.version)
        val gefunden = version(s.updateNeu)
        return if (neuer(laeuft, gefunden)) gefunden else laeuft
    }

    /** Neuere Version der Handy-App, wenn es eine gibt (gleiche Nummern wie die Stick-App), sonst null. */
    fun handyUpdate(eigene: String?, s: Stand): String? =
        neuesteVersion(s)?.takeIf { eigene != null && neuer(eigene, it) }

    /** Pfad, unter dem der Stick die Handy-App bereithält (ab 1.14.0). */
    fun handyApkPfad(version: String): String = befehl("handy_apk", version)

    /** Schnellkachel „Bild im Bild“: an, wenn das Fenster als Bild im Bild zu sehen ist. */
    fun kachelAn(s: Stand): Boolean = s.modus == BILD_IM_BILD || s.modus == DEZENT

    /** Was ein Tipp auf die Schnellkachel schickt: aus Bild im Bild wird aus, sonst Bild im Bild. */
    fun kachelZiel(s: Stand?): String = if (s != null && kachelAn(s)) AUS else BILD_IM_BILD

    /** Erste Version, deren Release den Tag `mobile-vX.Y.Z` trägt (gemeinsames Release-Schema). */
    const val MOBILE_TAG_AB = "1.30.0"

    /** Release-Tag einer Version: bis 1.29.x `v…`, ab [MOBILE_TAG_AB] `mobile-v…`. */
    fun releaseTag(version: String): String =
        if (neuer(version, MOBILE_TAG_AB)) "v$version" else "mobile-v$version"

    /** Download-Adresse der Handy-App einer Version im GitHub-Release. */
    fun handyApk(version: String): String =
        "https://github.com/$REPO/releases/download/${releaseTag(version)}/spotlight-handy-$version.apk"

    /** Reihenfolge zum Ausprobieren: zuerst die zuletzt erreichte Adresse, dann die übrigen; leere fallen weg. */
    fun reihenfolge(adressen: List<String?>, zuletzt: String?): List<String> {
        val gueltig = adressen.mapNotNull { grundadresse(it) }.distinct()
        val z = grundadresse(zuletzt)
        return if (z != null && z in gueltig) listOf(z) + (gueltig - z) else gueltig
    }
}

/** Kleiner JSON-Leser (Objekte, Listen, Texte, Zahlen, true/false/null) für die Antworten des Sticks. */
internal object Json {
    fun lesen(text: String?): Any? {
        if (text == null) return null
        return try {
            val l = Leser(text)
            val wert = l.wert()
            l.leer()
            if (l.i != text.length) null else wert
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private class Leser(val s: String) {
        var i = 0

        fun leer() { while (i < s.length && s[i].isWhitespace()) i++ }

        private fun erwarte(c: Char) {
            leer()
            require(i < s.length && s[i] == c)
            i++
        }

        fun wert(): Any? {
            leer()
            require(i < s.length)
            return when (s[i]) {
                '{' -> objekt()
                '[' -> liste()
                '"' -> text()
                't' -> wort("true", true)
                'f' -> wort("false", false)
                'n' -> wort("null", null)
                else -> zahl()
            }
        }

        private fun wort(w: String, wert: Any?): Any? {
            require(s.startsWith(w, i))
            i += w.length
            return wert
        }

        private fun objekt(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            erwarte('{')
            leer()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                leer()
                require(i < s.length && s[i] == '"')
                val k = text()
                erwarte(':')
                m[k] = wert()
                leer()
                require(i < s.length)
                if (s[i] == ',') { i++; continue }
                require(s[i] == '}')
                i++
                return m
            }
        }

        private fun liste(): List<Any?> {
            val l = ArrayList<Any?>()
            erwarte('[')
            leer()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                l += wert()
                leer()
                require(i < s.length)
                if (s[i] == ',') { i++; continue }
                require(s[i] == ']')
                i++
                return l
            }
        }

        private fun text(): String {
            require(s[i] == '"')
            i++
            val b = StringBuilder()
            while (true) {
                require(i < s.length)
                val c = s[i++]
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> {
                        require(i < s.length)
                        when (val e = s[i++]) {
                            'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r')
                            'b' -> b.append('\b'); 'f' -> b.append('\u000C')
                            'u' -> {
                                require(i + 4 <= s.length)
                                b.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: throw IllegalArgumentException())
                                i += 4
                            }
                            else -> b.append(e)
                        }
                    }
                    else -> b.append(c)
                }
            }
        }

        private fun zahl(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(start, i)
            return t.toLongOrNull() ?: t.toDoubleOrNull() ?: throw IllegalArgumentException()
        }
    }
}
