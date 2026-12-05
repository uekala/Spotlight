package de.uekala.spotlight

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Farbe fürs Licht: Rot, Grün, Blau (0–255) und Helligkeit in Prozent (1–100). */
data class Lichtfarbe(val r: Int, val g: Int, val b: Int, val helligkeit: Int)

/** Bereich im verkleinerten Bild, der nicht mitzählt (das Fenster selbst). Rechts und unten ausschließlich. */
data class Bereich(val links: Int, val oben: Int, val rechts: Int, val unten: Int) {
    fun enthaelt(x: Int, y: Int) = x in links until rechts && y in oben until unten

    /** Ringsum [n] Punkte kleiner; null, wenn nichts übrig bliebe. */
    fun verkleinert(n: Int): Bereich? =
        Bereich(links + n, oben + n, rechts - n, unten - n).takeIf { it.links < it.rechts && it.oben < it.unten }

    /** Was beide Bereiche gemeinsam haben; null, wenn nichts. */
    fun schnitt(o: Bereich): Bereich? =
        Bereich(max(links, o.links), max(oben, o.oben), min(rechts, o.rechts), min(unten, o.unten))
            .takeIf { it.links < it.rechts && it.oben < it.unten }
}

/**
 * Wie lebhaft das Licht dem Bild folgt: wie oft ausgewertet wird, wie bald die nächste Farbe
 * frühestens geht, wie lange das Licht überblendet und ab welchem Unterschied es sich lohnt.
 */
data class AmbiStil(
    val name: String,
    val taktMs: Long,
    val abstandMs: Long,
    val uebergangS: Double,
    val farbSchwelle: Int,
    val hellSchwelle: Int,
)

/**
 * Lampen, die einer Bildzone folgen: [seite] „links“, „rechts“ oder null fürs ganze Bild.
 * [langsam]: Lampen, die schnelle Wechsel nicht mögen (etwa Zigbee-Streifen). Sie folgen dem
 * ganzen Bild im ruhigen Tempo, gleich welcher Stil gewählt ist.
 */
data class Zone(val lichter: List<String>, val seite: String? = null, val langsam: Boolean = false)

/**
 * Welcher Teil des Bildes zählt: nur [nur] (wenn gesetzt), und davon nicht [ohne].
 * Ist dieser Teil schwarz, gilt [ersatz] (etwa das Fenster, wenn der Hintergrund ein
 * kopiergeschütztes Video ist).
 */
data class Auswahl(val ohne: Bereich? = null, val nur: Bereich? = null, val ersatz: Auswahl? = null)

/**
 * Ambilight ohne Android: aus dem verkleinerten Fernsehbild eine Lichtfarbe machen und die
 * Anfragen an Home Assistant zusammensetzen. Läuft so auch in den einfachen Tests.
 */
object AmbiLogik {

    /** Name der Szene, in der Home Assistant den Lichtzustand vor dem Start festhält. */
    const val SZENE = "spotlight_vorher"

    private val ENTITAET = Regex("^light\\.[a-z0-9_]+$")

    /**
     * Lichter aus der Eingabe („light.a, light.b“ oder eins pro Zeile); null, wenn eins davon
     * keine Licht-Entität ist oder gar keins angegeben ist.
     */
    fun lichter(text: String?): List<String>? {
        val teile = text.orEmpty().split(',', ';', '\n', ' ', '\t').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (teile.isEmpty() || teile.any { !ENTITAET.matches(it) }) return null
        return teile.distinct()
    }

    /**
     * Wo das Fenster im verkleinerten Bild liegt (gleiche Rechnung wie das Fenster selbst:
     * 2 % Rand von der Bildbreite), ringsum einen Punkt größer: Beim Verkleinern färbt der Rand
     * des Fensters auf die Nachbarpunkte ab. Null, wenn danach zu wenig Bild übrig bliebe.
     */
    fun fensterBereich(ecke: String, breiteProzent: Int, hoeheProzent: Int, w: Int, h: Int): Bereich? {
        val fb = (w * breiteProzent + 99) / 100
        val fh = (h * hoeheProzent + 99) / 100
        val rand = (w * 0.02).toInt()
        val links = if (ecke.endsWith("links")) rand else w - rand - fb
        val oben = if (ecke.startsWith("oben")) rand else h - rand - fh
        // Fenster fast so groß wie das Bild: dann lieber alles auswerten als fast nichts.
        if (breiteProzent * hoeheProzent > 80 * 80) return null
        return Bereich(max(0, links - 1), max(0, oben - 1), min(w, links + fb + 1), min(h, oben + fh + 1))
    }

    /**
     * Farbe fürs Licht aus dem Bild. [pixel] enthält 0xRRGGBB-Werte, Zeile für Zeile.
     *
     * Nicht der Mittelwert – der wird bei bunten Bildern fast immer weißlich –, sondern die
     * vorherrschende kräftige Farbe: Jeder Punkt stimmt für seinen Farbton (12 Fächer zu je 30°),
     * kräftige und helle Punkte zählen viel, graue und dunkle kaum. Gewinnt das Fach, das mit
     * seinen beiden Nachbarn die meisten Stimmen hat; seine Farbe wird noch etwas kräftiger
     * gemacht, weil Lampen Farben blasser zeigen als ein Bildschirm. Hat das Bild kaum Farbe
     * (Nachrichten, Schwarzweiß), leuchtet das Licht neutral.
     *
     * Die Helligkeit folgt dem ganzen Bild. Ist das Bild (fast) ganz schwarz – meist ein
     * kopiergeschütztes Video, das Android nicht herausgibt, oder der Stick zeigt gerade nichts –
     * kommt null: Das Licht bleibt dann, wie es ist.
     */
    fun farbe(pixel: IntArray, w: Int, h: Int, ohne: Bereich?, maxHelligkeit: Int, nur: Bereich? = null): Lichtfarbe? {
        // Schwarze Balken (Kinoformat 21:9, alte Filme 4:3) gehören nicht zum Bild: Sonst wäre das
        // Licht bei Breitwandfilmen ein Viertel dunkler und dunkle Szenen gälten schneller als schwarz.
        val bild = bildOhneBalken(pixel, w, h, ohne)
        var summeY = 0.0
        var anzahl = 0
        var hellstes = 0
        var sichtbar = 0
        var ar = 0L; var ag = 0L; var ab = 0L
        val stimmen = DoubleArray(FAECHER)
        val fr = DoubleArray(FAECHER); val fg = DoubleArray(FAECHER); val fb = DoubleArray(FAECHER)
        for (y in 0 until h) for (x in 0 until w) {
            if (ohne != null && ohne.enthaelt(x, y)) continue
            if (nur != null && !nur.enthaelt(x, y)) continue
            if (!bild.enthaelt(x, y)) continue
            val p = pixel[y * w + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val hoch = max(r, max(g, b))
            val tief = min(r, min(g, b))
            hellstes = max(hellstes, hoch)
            summeY += 0.2126 * r + 0.7152 * g + 0.0722 * b
            ar += r; ag += g; ab += b
            anzahl++
            // Fast schwarze Punkte (Balken, Schatten) sagen nichts über die Farbe.
            if (hoch < 24) continue
            sichtbar++
            val saettigung = (hoch - tief).toDouble() / hoch
            if (saettigung < 0.15) continue
            val gewicht = saettigung * saettigung * hoch / 255.0
            val fach = (farbton(r, g, b, hoch, tief) / (360.0 / FAECHER)).toInt().coerceIn(0, FAECHER - 1)
            stimmen[fach] += gewicht
            fr[fach] += r * gewicht; fg[fach] += g * gewicht; fb[fach] += b * gewicht
        }
        if (anzahl == 0 || hellstes <= SCHWARZ) return null
        // Fast alles schwarz und nur ein paar helle Punkte – meist ein kopiergeschütztes Video,
        // um das herum nur Reste (Fensterrand, Untertitel, Logo) zu sehen sind: wie schwarz.
        if (sichtbar < anzahl * MIN_SICHTBAR) return null

        var bestes = -1
        var besteStimmen = 0.0
        for (i in 0 until FAECHER) {
            val s = stimmen[(i + FAECHER - 1) % FAECHER] + stimmen[i] + stimmen[(i + 1) % FAECHER]
            if (s > besteStimmen) { besteStimmen = s; bestes = i }
        }
        val farbig = bestes >= 0 && besteStimmen / anzahl >= MIN_FARBIGKEIT
        var (r, g, b) = if (farbig) {
            var sr = 0.0; var sg = 0.0; var sb = 0.0
            for (d in -1..1) {
                val i = (bestes + d + FAECHER) % FAECHER
                sr += fr[i]; sg += fg[i]; sb += fb[i]
            }
            Triple(sr / besteStimmen, sg / besteStimmen, sb / besteStimmen)
        } else {
            Triple(ar.toDouble() / anzahl, ag.toDouble() / anzahl, ab.toDouble() / anzahl)
        }
        // Kräftiger machen: Abstand jedes Kanals zum stärksten wächst, der Farbton bleibt.
        val spitze = max(r, max(g, b)).coerceAtLeast(1.0)
        val boden = min(r, min(g, b))
        val s = (spitze - boden) / spitze
        if (farbig && s > 0.0) {
            val faktor = (1 - (1 - s) * (1 - s)) / s
            r = spitze - (spitze - r) * faktor
            g = spitze - (spitze - g) * faktor
            b = spitze - (spitze - b) * faktor
        }
        val grenze = maxHelligkeit.coerceIn(1, 100)
        // Wurzel: Dunkle Szenen sollen nicht gleich ganz dunkel werden.
        val helligkeit = (grenze * sqrt(summeY / anzahl / 255.0)).roundToInt().coerceIn(1, grenze)
        // Auf volle Leuchtkraft strecken: Die Helligkeit regelt brightness_pct, nicht die Farbe.
        return Lichtfarbe(
            (r * 255 / spitze).roundToInt().coerceIn(0, 255),
            (g * 255 / spitze).roundToInt().coerceIn(0, 255),
            (b * 255 / spitze).roundToInt().coerceIn(0, 255),
            helligkeit,
        )
    }

    /**
     * Der Teil des Bildes ohne schwarze Balken oben/unten (Breitwand) und links/rechts (4:3). Ein
     * Balken ist eine Zeile oder Spalte am Rand, in der kein Punkt heller als [BALKEN] ist; Punkte in
     * [ohne] (das Spotlight-Fenster) zählen dabei nicht. Höchstens [MAX_BALKEN] je Seite, damit eine
     * dunkle Nachtszene nicht für Balken gehalten wird.
     */
    fun bildOhneBalken(pixel: IntArray, w: Int, h: Int, ohne: Bereich? = null): Bereich {
        fun dunkel(x: Int, y: Int): Boolean {
            if (ohne != null && ohne.enthaelt(x, y)) return true
            val p = pixel[y * w + x]
            return max((p shr 16) and 0xFF, max((p shr 8) and 0xFF, p and 0xFF)) <= BALKEN
        }
        fun zeileDunkel(y: Int) = (0 until w).all { dunkel(it, y) }
        fun spalteDunkel(x: Int) = (0 until h).all { dunkel(x, it) }
        val maxZeilen = (h * MAX_BALKEN).toInt()
        val maxSpalten = (w * MAX_BALKEN).toInt()
        var oben = 0
        while (oben < maxZeilen && zeileDunkel(oben)) oben++
        var unten = h
        while (h - unten < maxZeilen && zeileDunkel(unten - 1)) unten--
        var links = 0
        while (links < maxSpalten && spalteDunkel(links)) links++
        var rechts = w
        while (w - rechts < maxSpalten && spalteDunkel(rechts - 1)) rechts--
        return Bereich(links, oben, rechts, unten)
    }

    /** Farbton in Grad (0 bis unter 360). */
    private fun farbton(r: Int, g: Int, b: Int, hoch: Int, tief: Int): Double {
        val d = (hoch - tief).toDouble()
        if (d == 0.0) return 0.0
        val t = when (hoch) {
            r -> 60 * ((g - b) / d)
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        return if (t < 0) t + 360 else t
    }

    /**
     * Grobes Abbild dessen, was die App vom Fernsehbild sieht: je [block] × [block] Punkte zu einem
     * gemittelt, Zeile für Zeile (0xRRGGBB). Für die Einrichtungsseite, damit man sieht, ob das
     * Video ankommt oder schwarz bleibt.
     */
    fun vorschau(pixel: IntArray, w: Int, h: Int, block: Int): IntArray {
        val vb = (w + block - 1) / block
        val vh = (h + block - 1) / block
        val aus = IntArray(vb * vh)
        for (by in 0 until vh) for (bx in 0 until vb) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (y in by * block until min(h, (by + 1) * block)) for (x in bx * block until min(w, (bx + 1) * block)) {
                val p = pixel[y * w + x]
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
            aus[by * vb + bx] = ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        return aus
    }

    /** Ob sich das Senden lohnt: kleine Schwankungen würden die Lampen nur dauernd beschäftigen. */
    fun deutlichAnders(alt: Lichtfarbe?, neu: Lichtfarbe, stil: AmbiStil = NORMAL): Boolean {
        if (alt == null) return true
        val farbe = abs(alt.r - neu.r) + abs(alt.g - neu.g) + abs(alt.b - neu.b)
        return farbe >= stil.farbSchwelle || abs(alt.helligkeit - neu.helligkeit) >= stil.hellSchwelle
    }

    val NORMAL = AmbiStil("normal", taktMs = 200, abstandMs = 400, uebergangS = 0.3, farbSchwelle = 30, hellSchwelle = 4)

    /**
     * Ruhig: wenig Wechsel, weiche Übergänge, für Filme. Dynamisch: folgt jedem Schnitt, für Musik
     * und Sport. Auch dynamisch wartet die App auf die Antwort von Home Assistant, bevor die
     * nächste Farbe geht; schneller als die Lampen wird es also nie.
     */
    val RUHIG = AmbiStil("ruhig", taktMs = 500, abstandMs = 1500, uebergangS = 1.5, farbSchwelle = 60, hellSchwelle = 8)

    val STILE = listOf(
        RUHIG,
        NORMAL,
        AmbiStil("dynamisch", taktMs = 150, abstandMs = 250, uebergangS = 0.1, farbSchwelle = 18, hellSchwelle = 3),
    )

    /** Stil zum Namen (auch englisch: calm, normal, dynamic); sonst null. */
    fun stil(name: String?): AmbiStil? = when (name?.trim()?.lowercase()) {
        "ruhig", "calm", "slow" -> STILE[0]
        "normal" -> NORMAL
        "dynamisch", "dynamic", "fast", "schnell" -> STILE[2]
        else -> null
    }

    /** Was Ambilight auswertet: das größere Bild, nur das Fenster oder nur den Hintergrund. */
    const val QUELLE_AUTO = "auto"
    const val QUELLE_FENSTER = "fenster"
    const val QUELLE_HINTERGRUND = "hintergrund"
    val QUELLEN = listOf(QUELLE_AUTO, QUELLE_FENSTER, QUELLE_HINTERGRUND)

    /** Quelle aus einer Eingabe, auch englisch (auto, window, background); sonst null. */
    fun quelle(wert: String?): String? = when (wert?.trim()?.lowercase()) {
        "auto", "automatisch", "groesste", "größte" -> QUELLE_AUTO
        "fenster", "window", "bildfenster" -> QUELLE_FENSTER
        "hintergrund", "background", "tv" -> QUELLE_HINTERGRUND
        else -> null
    }

    /**
     * Was zählt, wenn das Fenster [fenster] zu sehen ist ([anteil]: seine Fläche am Bild, 0–1).
     * Automatisch zählt das größere der beiden Bilder; ist es schwarz (kopiergeschützt, oder die
     * YouTube-App des Fernsehers), das andere.
     */
    fun auswahl(quelle: String, fenster: Bereich?, anteil: Double): Auswahl {
        if (fenster == null) return Auswahl()
        // Nur das Video im Fenster zählt: der Rand (beim Verkleinern verwischt) nicht.
        val imFenster = Auswahl(nur = fenster.verkleinert(2) ?: fenster)
        val dahinter = Auswahl(ohne = fenster)
        return when (quelle) {
            QUELLE_FENSTER -> imFenster
            QUELLE_HINTERGRUND -> dahinter
            else -> if (anteil >= 0.5) imFenster.copy(ersatz = dahinter) else dahinter.copy(ersatz = imFenster)
        }
    }

    /** Linke oder rechte Bildhälfte; null fürs ganze Bild. */
    fun haelfte(seite: String?, w: Int, h: Int): Bereich? = when (seite) {
        "links" -> Bereich(0, 0, w / 2, h)
        "rechts" -> Bereich(w / 2, 0, w, h)
        else -> null
    }

    /**
     * Auswahl für eine Zone: die Bildhälfte, und davon nur, was [teil] ohnehin zählen lässt.
     * Null, wenn in dieser Hälfte nichts zählt (etwa nur das Fenster rechts und Zone links):
     * dann folgt die Zone dem ganzen gezählten Bild.
     */
    fun zonenAuswahl(teil: Auswahl, seite: String?, w: Int, h: Int): Auswahl {
        val ersatz = teil.ersatz?.let { zonenAuswahl(it, seite, w, h) }
        val haelfte = haelfte(seite, w, h) ?: return teil
        val nur = if (teil.nur == null) haelfte else teil.nur.schnitt(haelfte) ?: return teil.copy(ersatz = ersatz)
        return teil.copy(nur = nur, ersatz = ersatz)
    }

    /** Zonen aus den Eingaben: ganzes Bild, links, rechts; leere fallen weg. */
    fun zonen(ganz: List<String>, links: List<String>, rechts: List<String>, langsam: List<String> = emptyList()): List<Zone> =
        listOf(Zone(ganz - langsam), Zone(links - langsam, "links"), Zone(rechts - langsam, "rechts"), Zone(langsam, langsam = true))
            .filter { it.lichter.isNotEmpty() }

    /** Stil einer Zone: langsame Lampen immer ruhig, sonst der gewählte. */
    fun zonenStil(zone: Zone, gewaehlt: AmbiStil): AmbiStil = if (zone.langsam) RUHIG else gewaehlt

    /** Inhalt für light.turn_on. */
    fun lichtJson(lichter: List<String>, f: Lichtfarbe, uebergangSekunden: Double): String =
        "{\"entity_id\":${liste(lichter)},\"rgb_color\":[${f.r},${f.g},${f.b}]," +
            "\"brightness_pct\":${f.helligkeit},\"transition\":$uebergangSekunden}"

    /** Inhalt für scene.create: den jetzigen Zustand der Lichter festhalten. */
    fun szeneJson(lichter: List<String>): String =
        "{\"scene_id\":\"$SZENE\",\"snapshot_entities\":${liste(lichter)}}"

    /** Inhalt für scene.turn_on: den festgehaltenen Zustand wiederherstellen. */
    fun zurueckJson(): String = "{\"entity_id\":\"scene.$SZENE\",\"transition\":$ZURUECK_S}"

    /** Kurzer Grund für eine Antwort von Home Assistant, die nicht geklappt hat. */
    fun fehlertext(code: Int): String = when (code) {
        401, 403 -> "Home Assistant lehnt das Token ab"
        404 -> "Home Assistant kennt den Dienst nicht – Adresse prüfen"
        400 -> "Home Assistant lehnt die Anfrage ab – Licht prüfen"
        else -> "Home Assistant antwortet mit $code"
    }

    private fun liste(werte: List<String>) = werte.joinToString(",", "[", "]") { Logik.json(it) }

    /** Nach dem Film sanft ins alte Licht zurück, statt schlagartig hell (Sekunden). */
    const val ZURUECK_S = 3

    /** Kein Punkt heller als das: Zeile oder Spalte am Rand ist ein schwarzer Balken. */
    private const val BALKEN = 16

    /** Höchstens so viel des Bildes je Seite gilt als Balken (21:9 braucht 12 %, 4:3 12,5 %). */
    private const val MAX_BALKEN = 0.2

    /** Heller als das ist kein Punkt im Bild: gilt als schwarz. */
    private const val SCHWARZ = 4

    /** Weniger Anteil nicht fast schwarzer Punkte: Das Bild gilt als schwarz. */
    private const val MIN_SICHTBAR = 0.03

    /** Farbtöne in so viele Fächer teilen. */
    private const val FAECHER = 12

    /** Weniger Stimmen pro Bildpunkt: Das Bild hat kaum Farbe, das Licht leuchtet neutral. */
    private const val MIN_FARBIGKEIT = 0.01
}
