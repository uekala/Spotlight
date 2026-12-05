package de.uekala.spotlight

import java.net.URLEncoder
import java.security.SecureRandom

/**
 * Logik des Einrichtungs-Assistenten, ohne Android – so lässt sie sich testen.
 * Der Assistent erscheint nur bei neuen Installationen; wer Spotlight schon nutzt, sieht ihn nie
 * von selbst (in den Einstellungen lässt er sich trotzdem starten).
 */
object Assistent {
    /** Gespeichert, sobald der Assistent durch ist oder nicht gebraucht wird. */
    const val FERTIG = "assistent_fertig"

    /** Schlüssel, die Spotlight beim ersten Start selbst schreibt – sie zeigen keine Einrichtung an. */
    private val VON_SELBST = setOf(Funktionen.UMGESTELLT, "dezent_auto", "update_auto")

    /**
     * Ob der Assistent noch kommen soll. [vorhanden]: alles, was gespeichert ist, bevor die
     * Funktionsschalter umgestellt werden. Ist schon irgendetwas eingestellt, ist Spotlight eingerichtet.
     */
    fun noetig(vorhanden: Map<String, *>): Boolean {
        if (vorhanden.containsKey(FERTIG)) return false
        return vorhanden.keys.all { it in VON_SELBST || it.startsWith("f_") }
    }

    /** Vorlagen für die erste Quelle. [adresseFehlt]: Die Adresse muss man noch anpassen. */
    data class Vorlage(val name: String, val url: String, val adresseFehlt: Boolean)

    val VORLAGEN = listOf(
        Vorlage("YouTube", "https://m.youtube.com", false),
        Vorlage("Home Assistant", "http://homeassistant.local:8123", false),
        Vorlage("Jellyfin", "http://192.168.178.10:8096", true),
        Vorlage("Eigene Seite", "https://", true),
    )

    fun zeile(v: Vorlage) = "${v.name} = ${v.url}"

    /** Schaltet eine Vorlage in der Quellenliste an oder aus (eine Quelle pro Zeile). */
    fun umschalten(quellen: String, v: Vorlage): String {
        val zeilen = quellen.lines().filter { it.isNotBlank() }
        val ohne = zeilen.filterNot { it.substringBefore('=').trim().equals(v.name, ignoreCase = true) }
        val neu = if (ohne.size < zeilen.size) ohne else zeilen + zeile(v)
        return neu.joinToString("\n")
    }

    fun gewaehlt(quellen: String, v: Vorlage): Boolean =
        quellen.lines().any { it.substringBefore('=').trim().equals(v.name, ignoreCase = true) }

    /** Ob eine Zeile noch eine Beispieladresse enthält, die man ersetzen muss. */
    fun beispielOffen(quellen: String): Boolean = quellen.lines().any { zeile ->
        val url = zeile.substringAfter('=', "").trim()
        VORLAGEN.any { it.adresseFehlt && url == it.url }
    }

    private const val ZEICHEN = "abcdefghjkmnpqrstuvwxyz23456789" // ohne l, 1, o, 0, i

    /** Zufälliges Token zum Abtippen: 4-4-4 Zeichen, gut lesbar. */
    fun zufallsToken(zufall: SecureRandom = SecureRandom()): String =
        (1..3).joinToString("-") { (1..4).map { ZEICHEN[zufall.nextInt(ZEICHEN.length)] }.joinToString("") }

    /** Link, der die Handy-App mit dem Stick unter [stick] („IP:Port“) verbindet – Adresse und Token in einem Schritt. */
    fun handyLink(stick: String, token: String): String =
        "spotlight://verbinden?adresse=" + URLEncoder.encode(stick, "UTF-8") +
            if (token.isEmpty()) "" else "&token=" + URLEncoder.encode(token, "UTF-8")
}
