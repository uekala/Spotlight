package de.uekala.spotlight

import android.content.Context

class Prefs(context: Context) {
    // Der Dateiname stammt noch aus der Zeit, als Spotlight „Bildfenster“ hieß. Er bleibt, damit
    // bestehende Installationen ihre Einstellungen behalten; zu sehen ist er nirgends.
    private val p = context.getSharedPreferences("bildfenster", Context.MODE_PRIVATE)

    init {
        val vorher = p.all
        // Einmalig beim ersten Start mit Funktionsschaltern; bei einer bestehenden Installation bleibt alles, wie es war.
        val neu = Funktionen.umstellen(vorher)
        if (neu.isNotEmpty()) {
            val e = p.edit()
            for ((k, v) in neu) when (v) {
                is Boolean -> e.putBoolean(k, v)
                is String -> e.putString(k, v)
            }
            e.commit()
        }
        // Einmalig festhalten, ob der Assistent kommen soll: Wer schon etwas eingestellt hat, bekommt ihn nie
        // von selbst. Gemessen am Stand vor der Umstellung, denn die schreibt auch bei neuen Installationen Werte.
        if (!vorher.containsKey(Assistent.FERTIG)) p.edit().putBoolean(Assistent.FERTIG, !Assistent.noetig(vorher)).commit()
    }

    /** Ob eine der [Funktionen] eingeschaltet ist. */
    fun an(funktion: String): Boolean =
        p.getBoolean(Funktionen.schluessel(funktion), Funktionen.gibt(funktion)?.beiNeuen ?: false)

    fun setzen(funktion: String, an: Boolean) {
        p.edit().putBoolean(Funktionen.schluessel(funktion), an).commit()
    }

    /** Neue Installation, Einrichtungs-Assistent noch nicht durch. */
    var assistentNoetig: Boolean
        get() = !p.getBoolean(Assistent.FERTIG, false)
        set(v) { p.edit().putBoolean(Assistent.FERTIG, !v).commit() }

    /** Eine Quelle pro Zeile: "Name = URL" */
    var quellenText: String
        get() = p.getString("quellen", STANDARD_QUELLEN)!!
        set(v) = p.edit().putString("quellen", v).apply()

    var aktiveQuelle: Int
        get() = p.getInt("aktiv", 0)
        set(v) = p.edit().putInt("aktiv", v).apply()

    var breiteProzent: Int
        get() = p.getInt("breite", 30)
        set(v) = p.edit().putInt("breite", v.coerceIn(10, 90)).apply()

    var hoeheProzent: Int
        get() = p.getInt("hoehe", 35)
        set(v) = p.edit().putInt("hoehe", v.coerceIn(10, 90)).apply()

    var ecke: String
        get() = p.getString("ecke", ECKEN[0])!!
        set(v) = p.edit().putString("ecke", v).apply()

    var deckkraft: Int
        get() = p.getInt("deckkraft", 95)
        set(v) = p.edit().putInt("deckkraft", v.coerceIn(20, 100)).apply()

    /** Dezent von Hand gewählt (Modus „dezent“): klein, durchsichtig, abgedunkelt. */
    var dezent: Boolean
        get() = p.getBoolean("dezent", false)
        set(v) { p.edit().putBoolean("dezent", v).commit() } // sofort, siehe sichtbar

    /** Größe des dezenten Fensters in % des Bildes (Breite und Höhe gleich, wie das Bild 16:9). */
    var dezentGroesse: Int
        get() = p.getInt("dezent_groesse", 20)
        set(v) = p.edit().putInt("dezent_groesse", v.coerceIn(10, 50)).apply()

    var dezentDeckkraft: Int
        get() = p.getInt("dezent_deckkraft", 50)
        set(v) = p.edit().putInt("dezent_deckkraft", v.coerceIn(20, 100)).apply()

    /** Wie stark das dezente Fenster abgedunkelt wird, 0 = gar nicht, 90 = fast schwarz. */
    var dezentAbdunkeln: Int
        get() = p.getInt("dezent_abdunkeln", 40)
        set(v) = p.edit().putInt("dezent_abdunkeln", v.coerceIn(0, 90)).apply()

    /** Von selbst dezent, solange eine der [dezentApps] vorne läuft. */
    var dezentAuto: Boolean
        get() = p.getBoolean("dezent_auto", true)
        set(v) = p.edit().putBoolean("dezent_auto", v).apply()

    /** Kino: Ambilight von selbst an, sobald eine der [dezentApps] nach vorne kommt. */
    var ambiAuto: Boolean
        get() = p.getBoolean("ambi_auto", false)
        set(v) = p.edit().putBoolean("ambi_auto", v).apply()

    var dezentApps: String
        get() = p.getString("dezent_apps", "")!!
        set(v) = p.edit().putString("dezent_apps", v).apply()

    var port: Int
        get() = p.getInt("port", 8765)
        // Unter 1024 darf eine App keinen Port öffnen, über 65535 gibt es keinen.
        set(v) = p.edit().putInt("port", v.coerceIn(1024, 65535)).apply()

    var token: String
        get() = p.getString("token", "")!!
        set(v) = p.edit().putString("token", v).apply()

    var autostart: Boolean
        get() = p.getBoolean("autostart", true)
        // Sofort schreiben: Kommt gleich danach ein Update (adb install -r, Obtainium), entscheidet
        // dieser Wert, ob die App von selbst wieder startet.
        set(v) { p.edit().putBoolean("autostart", v).commit() }

    /** Ob das Fenster zuletzt zu sehen war – damit es nach einem Neustart des Dienstes wiederkommt. */
    var sichtbar: Boolean
        get() = p.getBoolean("sichtbar", false)
        // Sofort schreiben (commit statt apply): Beendet Android die App kurz danach, käme das
        // Fenster sonst mit veraltetem Stand wieder – etwa ohne die Zeit fürs Ausblenden.
        set(v) { p.edit().putBoolean("sichtbar", v).commit() }

    /** Fenster über das ganze Bild (Modus „Vollbild“) statt klein in der Ecke. */
    var vollbild: Boolean
        get() = p.getBoolean("vollbild", false)
        set(v) { p.edit().putBoolean("vollbild", v).commit() } // sofort, siehe sichtbar

    /** Wie Spotlight nach dem Einschalten erscheint (siehe Logik.START_MODI). Standard: unsichtbar wie bisher. */
    var startModus: String
        get() = Logik.startModus(p.getString("start_modus", null)) ?: Logik.AUS
        set(v) { p.edit().putString("start_modus", v).commit() }

    /** Lesetoken für GitHub, falls das Repo privat ist. Steht nie auf der Seite oder im Status. */
    var githubToken: String
        get() = p.getString("github_token", "")!!
        set(v) = p.edit().putString("github_token", v).apply()

    /** Neue Versionen selbst installieren, sobald das Fenster nicht zu sehen ist. */
    var updateAuto: Boolean
        get() = p.getBoolean("update_auto", true)
        set(v) = p.edit().putBoolean("update_auto", v).apply()

    /** Letzte Rückmeldung zur Installation (vom Installer, auch nach dem Neustart der App lesbar). */
    var updateMeldung: String
        get() = p.getString("update_meldung", "")!!
        set(v) { p.edit().putString("update_meldung", v).commit() }

    /** Zeitpunkt (Millisekunden seit 1970), zu dem sich das Fenster von selbst ausblendet; 0 = nie. */
    var ausblendenUm: Long
        get() = p.getLong("ausblenden_um", 0L)
        set(v) { p.edit().putLong("ausblenden_um", v).commit() } // sofort, siehe sichtbar

    /** Ambilight soll laufen. Nach einem Neustart der App ist es wieder aus (siehe OverlayService.onCreate). */
    var ambilight: Boolean
        get() = p.getBoolean("ambilight", false)
        // Sofort schreiben, aus demselben Grund wie beim Autostart.
        set(v) { p.edit().putBoolean("ambilight", v).commit() }

    /** Adresse von Home Assistant, z. B. http://192.168.178.20:8123 */
    var haAdresse: String
        get() = p.getString("ha_adresse", "")!!
        set(v) = p.edit().putString("ha_adresse", v).apply()

    /** Langlebiges Zugangstoken aus Home Assistant (Profil → Sicherheit). Wird nie angezeigt. */
    var haToken: String
        get() = p.getString("ha_token", "")!!
        set(v) = p.edit().putString("ha_token", v).apply()

    /** Licht-Entitäten, durch Komma getrennt. */
    var ambiLichter: String
        get() = p.getString("ambi_lichter", "")!!
        set(v) = p.edit().putString("ambi_lichter", v).apply()

    /** Lampen, die nur der linken bzw. rechten Bildhälfte folgen; durch Komma getrennt. */
    var ambiLinks: String
        get() = p.getString("ambi_links", "")!!
        set(v) = p.edit().putString("ambi_links", v).apply()

    var ambiRechts: String
        get() = p.getString("ambi_rechts", "")!!
        set(v) = p.edit().putString("ambi_rechts", v).apply()

    /** Lampen, die im ruhigen Tempo folgen (etwa Zigbee-Streifen, die sonst flackern). */
    var ambiLangsam: String
        get() = p.getString("ambi_langsam", "")!!
        set(v) = p.edit().putString("ambi_langsam", v).apply()

    /** Ambilight-Stil: ruhig, normal oder dynamisch (siehe AmbiLogik.STILE). */
    var ambiStil: String
        get() = p.getString("ambi_stil", "normal")!!
        set(v) = p.edit().putString("ambi_stil", v).apply()

    /** Videos im Fenster laufen in Schleife. */
    /** Seitengröße je Rechner, eine Zeile „rechner = prozent“ (siehe Logik.zooms). */
    var zoomText: String
        get() = p.getString("seitengroessen", "")!!
        set(v) = p.edit().putString("seitengroessen", v).apply()

    var wiederholen: Boolean
        get() = p.getBoolean("wiederholen", false)
        set(v) = p.edit().putBoolean("wiederholen", v).apply()

    /** Gespeicherte Favoriten, einer pro Zeile (siehe Logik.favoriten). */
    var favoritenText: String
        get() = p.getString("favoriten", "")!!
        set(v) = p.edit().putString("favoriten", v).apply()

    /** Höchste Helligkeit des Lichts in Prozent. */
    var ambiHelligkeit: Int
        get() = p.getInt("ambi_helligkeit", 80)
        set(v) = p.edit().putInt("ambi_helligkeit", v.coerceIn(5, 100)).apply()

    /**
     * Ambilight wertet nur das Fenster aus. Für Videos im Fenster selbst (YouTube, Jellyfin):
     * Die YouTube-App des Fernsehers gibt ihr Bild nicht heraus, der Browser-Baustein schon.
     */
    var ambiNurFenster: Boolean
        get() = ambiQuelle == AmbiLogik.QUELLE_FENSTER
        set(v) { ambiQuelle = if (v) AmbiLogik.QUELLE_FENSTER else AmbiLogik.QUELLE_HINTERGRUND }

    /**
     * Was Ambilight auswertet: auto (das größere Bild), fenster oder hintergrund. Wer bis 1.9 den
     * Haken „Nur das Fenster“ gesetzt hatte, behält das Fenster; sonst gilt automatisch.
     */
    var ambiQuelle: String
        get() = p.getString("ambi_quelle", null)
            ?: if (p.getBoolean("ambi_fenster", false)) AmbiLogik.QUELLE_FENSTER else AmbiLogik.QUELLE_AUTO
        set(v) = p.edit().putString("ambi_quelle", v).apply()

    /** Zähler für die Diagnose (Starts, Neustarts, Ladefehler …); übersteht das Ende der App. */
    fun zaehler(name: String): Int = p.getInt("z_$name", 0)

    fun zaehlen(name: String) = p.edit().putInt("z_$name", zaehler(name) + 1).apply()

    /** Letzter Ladefehler mit Uhrzeit, für die Diagnose. */
    var letzterFehler: String
        get() = p.getString("letzter_fehler", "")!!
        set(v) = p.edit().putString("letzter_fehler", v).apply()

    fun quellen(): List<Quelle> = Logik.quellen(quellenText)

    fun aktuelleQuelle(): Quelle? {
        val q = quellen()
        if (q.isEmpty()) return null
        return q[aktiveQuelle.coerceIn(0, q.size - 1)]
    }

    /** Wählt eine Quelle per Name (ohne Groß/Klein) oder Nummer (ab 1). */
    fun waehleQuelle(wert: String): Boolean {
        val q = quellen()
        val idx = wert.toIntOrNull()?.minus(1)
            ?: q.indexOfFirst { it.name.equals(wert, ignoreCase = true) }
        if (idx !in q.indices) return false
        aktiveQuelle = idx
        return true
    }

    fun naechsteQuelle() {
        val n = quellen().size
        if (n > 0) aktiveQuelle = (aktiveQuelle + 1) % n
    }

    companion object {
        val ECKEN = Logik.ECKEN
        /** Quellen einer neuen Installation; der Rest kommt vom Nutzer (bestehende siehe Funktionen.ALTE_QUELLEN). */
        const val STANDARD_QUELLEN = "YouTube = https://m.youtube.com"
    }
}
