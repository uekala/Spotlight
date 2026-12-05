package de.uekala.spotlight

/**
 * Funktionen, die sich ein- und ausschalten lassen. Der Kern (Fenster, Quellen, Größe, Dezent,
 * Favoriten, Steuerung) ist immer da; alles, was ein bestimmtes Zuhause voraussetzt, ist hier.
 * Abgeschaltete Funktionen tauchen auf der Einrichtungsseite und in der Handy-App nicht auf.
 */
data class Funktion(
    /** Name für /feature, /status und die Einstellungen. */
    val name: String,
    val titel: String,
    val beschreibung: String,
    /** An für neue Installationen. Bestehende behalten beim Update alles an, wie bisher. */
    val beiNeuen: Boolean,
)

object Funktionen {
    const val AMBILIGHT = "ambilight"
    const val HOME_ASSISTANT = "home_assistant"
    const val SEITEN = "site_tweaks"
    const val VPN = "vpn"
    const val UPDATES = "updates"

    val ALLE = listOf(
        Funktion(HOME_ASSISTANT, "Home Assistant",
            "Kameras aus Home Assistant im Fenster (camera.…) und Ereignisse wie spotlight_sleep und spotlight_load_error.", false),
        Funktion(AMBILIGHT, "Ambilight",
            "Färbt Lampen aus Home Assistant passend zum Bild.", false),
        Funktion(SEITEN, "Seiten-Anpassungen",
            "Für Seiten, die Fernseher abweisen: Waipu.tv bekommt einen PC-Browser und die Begrüßung wird weggeklickt.", false),
        Funktion(VPN, "Tailscale anstoßen",
            "Startet die Tailscale-App, wenn eine Quelle über Tailscale läuft (100.x oder *.ts.net) und das VPN aus ist.", false),
        Funktion(UPDATES, "Updates von GitHub",
            "Sucht neue Versionen in den GitHub-Releases und installiert sie auf Wunsch.", true),
    )

    fun gibt(name: String?): Funktion? = ALLE.firstOrNull { it.name == name?.trim()?.lowercase() }

    fun schluessel(name: String) = "f_$name"

    /** Merkt, dass die Einstellungen schon auf Funktionsschalter umgestellt sind. */
    const val UMGESTELLT = "funktionen_v1"

    /** Was bis 1.23 als Quellen galt, solange keine gespeichert waren. */
    const val ALTE_QUELLEN =
        "Home Assistant = http://homeassistant.local:8123\n" +
            "Jellyfin = http://100.x.y.z:8096\n" +
            "YouTube = https://m.youtube.com\n" +
            "Waipu = https://play.waipu.tv\n" +
            "Unraid = http://tower.local"

    /** Was bis 1.23 für „von selbst dezent“ galt, solange nichts gespeichert war. */
    const val ALTE_DEZENT_APPS = "org.jellyfin.androidtv"

    /**
     * Werte, die beim ersten Start mit Funktionsschaltern zu schreiben sind; leer, wenn schon
     * umgestellt. [vorhanden]: alles, was bisher gespeichert ist.
     *
     * Bestehende Installation (es ist schon etwas gespeichert): alle Funktionen an, und Werte, die bisher
     * nur als Standard galten, werden fest gespeichert – so ändert sich beim Update nichts, auch wenn die
     * Standardwerte für neue Installationen jetzt andere sind.
     * Neue Installation: Funktionen laut [Funktion.beiNeuen], Updates nur suchen, nichts von selbst dezent.
     */
    fun umstellen(vorhanden: Map<String, *>): Map<String, Any> {
        if (vorhanden.containsKey(UMGESTELLT)) return emptyMap()
        // Der Merker des Assistenten allein heißt noch nicht, dass jemand etwas eingestellt hat.
        val bestehend = vorhanden.keys.any { it != Assistent.FERTIG }
        val neu = linkedMapOf<String, Any>(UMGESTELLT to true)
        for (f in ALLE) neu[schluessel(f.name)] = bestehend || f.beiNeuen
        if (bestehend) {
            if (!vorhanden.containsKey("quellen")) neu["quellen"] = ALTE_QUELLEN
            if (!vorhanden.containsKey("dezent_apps")) neu["dezent_apps"] = ALTE_DEZENT_APPS
            if (!vorhanden.containsKey("dezent_auto")) neu["dezent_auto"] = true
            if (!vorhanden.containsKey("update_auto")) neu["update_auto"] = true
        } else {
            neu["dezent_auto"] = false
            neu["update_auto"] = false
        }
        return neu
    }

    /** „ambilight:on“, „ambilight=off“, „ambilight“ (umschalten) → Name und neuer Wert; null = ungültig. */
    fun befehl(wert: String?, an: (String) -> Boolean): Pair<String, Boolean>? {
        val teile = wert?.trim()?.split(':', '=', ' ', limit = 2) ?: return null
        val f = gibt(teile[0]) ?: return null
        val neu = Logik.schalter(teile.getOrNull(1), an(f.name)) ?: return null
        return f.name to neu
    }

    /** {"ambilight":true,…} für /status. */
    fun json(an: (String) -> Boolean): String =
        ALLE.joinToString(",", "{", "}") { "\"${it.name}\":${an(it.name)}" }
}
