package de.uekala.spotlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbiLogikTest {

    private val w = 64
    private val h = 36

    private fun bild(farbe: Int) = IntArray(w * h) { farbe }

    @Test
    fun `einfarbiges bild ergibt diese farbe`() {
        val f = AmbiLogik.farbe(bild(0xFF0000), w, h, null, 100)!!
        assertEquals(Lichtfarbe(255, 0, 0, f.helligkeit), f)
        // dunkles Blau: Farbe auf volle Leuchtkraft gestreckt, Helligkeit niedriger
        val blau = AmbiLogik.farbe(bild(0x000040), w, h, null, 100)!!
        assertEquals(0, blau.r); assertEquals(0, blau.g); assertEquals(255, blau.b)
        assertTrue(blau.helligkeit < 20)
    }

    @Test
    fun `schwarze balken zaehlen nicht zur helligkeit`() {
        // Breitwandfilm: oben und unten je 4 Zeilen schwarz, dazwischen mittelgraues Rot
        val voll = bild(0x802020)
        val kino = IntArray(w * h) { if (it / w < 4 || it / w >= h - 4) 0x000000 else 0x802020 }
        assertEquals(Bereich(0, 4, w, h - 4), AmbiLogik.bildOhneBalken(kino, w, h))
        assertEquals(AmbiLogik.farbe(voll, w, h, null, 100), AmbiLogik.farbe(kino, w, h, null, 100))
        // 4:3 mit Balken links und rechts
        val alt = IntArray(w * h) { if (it % w < 8 || it % w >= w - 8) 0x000000 else 0x802020 }
        assertEquals(Bereich(8, 0, w - 8, h), AmbiLogik.bildOhneBalken(alt, w, h))
        // Ganz dunkle Nachtszene: höchstens 20 % je Seite gelten als Balken
        val nacht = IntArray(w * h) { if (it / w == h / 2) 0x303060 else 0x000000 }
        val b = AmbiLogik.bildOhneBalken(nacht, w, h)
        assertEquals((h * 0.2).toInt(), b.oben)
        assertEquals(h - (h * 0.2).toInt(), b.unten)
        // Ein helles Spotlight-Fenster in der Ecke verhindert die Balken nicht
        val fenster = AmbiLogik.fensterBereich("oben rechts", 30, 30, w, h)
        val mitFenster = IntArray(w * h) { i -> if (fenster!!.enthaelt(i % w, i / w)) 0xFFFFFF else kino[i] }
        assertEquals(4, AmbiLogik.bildOhneBalken(mitFenster, w, h, fenster).oben)
    }

    @Test
    fun `schwarzes bild laesst das licht in ruhe`() {
        assertNull(AmbiLogik.farbe(bild(0x000000), w, h, null, 100))
        assertNull(AmbiLogik.farbe(bild(0x030303), w, h, null, 100))
    }

    @Test
    fun `schwarzes video mit ein paar hellen resten gilt als schwarz`() {
        // kopiergeschütztes Video: alles schwarz, nur ein heller Rand neben dem Fenster
        val p = IntArray(w * h) { if (it % w == 41 && it / w < 16) 0xE0D0F0 else 0x000000 }
        assertNull(AmbiLogik.farbe(p, w, h, AmbiLogik.fensterBereich("oben rechts", 30, 35, w, h), 100))
        // ein dunkles, aber echtes Bild zählt weiter
        val dunkel = IntArray(w * h) { if (it % 10 == 0) 0x00A000 else 0x000000 }
        assertEquals(255, AmbiLogik.farbe(dunkel, w, h, null, 100)!!.g)
    }

    @Test
    fun `helligkeit folgt dem bild und bleibt unter der grenze`() {
        val weiss = AmbiLogik.farbe(bild(0xFFFFFF), w, h, null, 60)!!
        assertEquals(Lichtfarbe(255, 255, 255, 60), weiss)
        val grau = AmbiLogik.farbe(bild(0x202020), w, h, null, 100)!!
        assertTrue(grau.helligkeit in 20..45)
    }

    @Test
    fun `kraeftige farbe setzt sich gegen grau durch`() {
        // drei Viertel grau, ein Viertel grün
        val p = IntArray(w * h) { if (it % 4 == 0) 0x00C000 else 0x808080 }
        val f = AmbiLogik.farbe(p, w, h, null, 100)!!
        assertTrue("grün sollte überwiegen: $f", f.g == 255 && f.r < 200 && f.b < 200)
    }

    @Test
    fun `vorherrschende farbe statt weisslichem mittelwert`() {
        // dunkelgraues Bild mit roten Streifen auf 15 % der Fläche: das Licht wird rot
        val p = IntArray(w * h) { if (it % w < 10) 0xC01010 else 0x303030 }
        val f = AmbiLogik.farbe(p, w, h, null, 100)!!
        assertTrue("rot sollte gewinnen: $f", f.r == 255 && f.g < 40 && f.b < 40)
    }

    @Test
    fun `zwei farben ergeben keine mischfarbe`() {
        // links Rot, rechts etwas mehr Blau: nicht Lila, sondern Blau
        val p = IntArray(w * h) { if (it % w < 28) 0xE00000 else 0x0000E0 }
        val f = AmbiLogik.farbe(p, w, h, null, 100)!!
        assertEquals(Lichtfarbe(0, 0, 255, f.helligkeit), f)
    }

    @Test
    fun `blasse farben werden kraeftiger`() {
        // Altrosa (Sättigung 1/3) wird deutlich röter, der Farbton bleibt
        val f = AmbiLogik.farbe(bild(0xC08080), w, h, null, 100)!!
        assertEquals(255, f.r)
        assertEquals(f.g, f.b)
        assertTrue("zu blass: $f", f.g < 130)
    }

    @Test
    fun `bild fast ohne farbe gibt neutrales licht`() {
        // grau mit wenigen, leicht getönten Punkten: kein knalliges Licht
        val p = IntArray(w * h) { if (it % 200 == 0) 0x907070 else 0x909090 }
        val f = AmbiLogik.farbe(p, w, h, null, 100)!!
        assertTrue("sollte neutral sein: $f", f.r >= 250 && f.g >= 240 && f.b >= 240)
    }

    @Test
    fun `das fenster zaehlt nicht mit`() {
        // rechts oben ein magentafarbenes Fenster, sonst blau
        val bereich = AmbiLogik.fensterBereich("oben rechts", 30, 35, w, h)!!
        val p = IntArray(w * h) { i -> if (bereich.enthaelt(i % w, i / w)) 0xFF00FF else 0x0000FF }
        assertEquals(Lichtfarbe(0, 0, 255, AmbiLogik.farbe(bild(0x0000FF), w, h, null, 100)!!.helligkeit),
            AmbiLogik.farbe(p, w, h, bereich, 100))
    }

    @Test
    fun `fensterbereich liegt in der richtigen ecke`() {
        // ein Punkt Sicherheitsrand ringsum
        assertEquals(Bereich(0, 0, 22, 15), AmbiLogik.fensterBereich("oben links", 30, 35, w, h))
        assertEquals(Bereich(42, 0, 64, 15), AmbiLogik.fensterBereich("oben rechts", 30, 35, w, h))
        assertEquals(Bereich(42, 21, 64, 36), AmbiLogik.fensterBereich("unten rechts", 30, 35, w, h))
        // fast bildfüllend: lieber alles auswerten
        assertNull(AmbiLogik.fensterBereich("oben rechts", 90, 90, w, h))
    }

    @Test
    fun `vorschau mittelt bloecke`() {
        // links rot, rechts blau, 4 × 2 Punkte, Blöcke zu 2
        val p = intArrayOf(0xFF0000, 0xFF0000, 0x0000FF, 0x000000, 0xFF0000, 0xFF0000, 0x0000FF, 0x000000)
        assertEquals(listOf(0xFF0000, 0x00007F), AmbiLogik.vorschau(p, 4, 2, 2).toList())
        // Rest am Rand wird ein eigener, kleinerer Block
        assertEquals(3 * 2, AmbiLogik.vorschau(IntArray(5 * 3), 5, 3, 2).size)
    }

    @Test
    fun `einrichtungsseite zeigt was ambilight sieht`() {
        val html = Einrichtung.vorschauHtml(AmbiStand(vorschau = intArrayOf(0xFF0000, 0x0000FF), vorschauBreite = 2, bilder = "12 / 3 / 0"))
        assertTrue(html, "repeat(2,1fr)" in html && "#ff0000" in html && "#0000ff" in html && "12 / 3 / 0" in html)
        assertEquals("", Einrichtung.vorschauHtml(AmbiStand()))
    }

    @Test
    fun `auswahl fuer ambilight steht auf der seite`() {
        fun seite(quelle: String) = Einrichtung.seite(
            Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 35, 95, true, "", "1.0", ambi = AmbiStand(quelle = quelle)),
            null, null,
        )
        assertTrue("<option value=\"fenster\" selected>Nur das Fenster</option>" in seite("fenster"))
        assertTrue("<option value=\"auto\" selected>Automatisch" in seite("auto"))
    }

    @Test
    fun `automatisch zaehlt das groessere bild und faellt aufs andere zurueck`() {
        val f = Bereich(30, 2, 62, 20)
        val klein = AmbiLogik.auswahl("auto", f, 0.3 * 0.3)
        assertEquals(f, klein.ohne)
        assertEquals(f.verkleinert(2), klein.ersatz!!.nur)
        val gross = AmbiLogik.auswahl("auto", f, 0.75 * 0.75)
        assertEquals(f.verkleinert(2), gross.nur)
        assertEquals(f, gross.ersatz!!.ohne)
        assertEquals(Auswahl(nur = f.verkleinert(2)), AmbiLogik.auswahl("fenster", f, 0.1))
        assertEquals(Auswahl(ohne = f), AmbiLogik.auswahl("hintergrund", f, 0.9))
        assertEquals(Auswahl(), AmbiLogik.auswahl("auto", null, 0.0))
        assertEquals("hintergrund", AmbiLogik.quelle(" Background "))
        assertNull(AmbiLogik.quelle("irgendwas"))
    }

    @Test
    fun `schwarzer hintergrund faellt aufs fenster zurueck`() {
        // Hintergrund schwarz (kopiergeschützt), im Fenster rechts oben grün
        val w = 16; val h = 8
        val f = Bereich(10, 0, 16, 6)
        val pixel = IntArray(w * h) { i -> if (f.enthaelt(i % w, i / w)) 0x00FF00 else 0 }
        val a = AmbiLogik.auswahl("auto", f, 0.2)
        assertNull(AmbiLogik.farbe(pixel, w, h, a.ohne, 100, a.nur))
        val e = a.ersatz!!
        val farbe = AmbiLogik.farbe(pixel, w, h, e.ohne, 100, e.nur)!!
        assertTrue(farbe.g > 200 && farbe.r < 50)
        // Zonen behalten den Ersatz
        assertEquals(Bereich(10, 0, 16, 6).verkleinert(2), AmbiLogik.zonenAuswahl(a, "rechts", w, h).ersatz!!.nur)
    }

    @Test
    fun `youtube links spielen im fenster ab`() {
        val ziel = "https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1"
        assertEquals(ziel, Logik.zumAbspielen("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals(ziel, Logik.zumAbspielen("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=30s"))
        assertEquals(ziel, Logik.zumAbspielen("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ"))
        assertEquals(ziel, Logik.zumAbspielen("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals(ziel, Logik.zumAbspielen("youtube.com/live/dQw4w9WgXcQ"))
        // anderes bleibt, wie es ist
        assertEquals("https://m.youtube.com", Logik.zumAbspielen("https://m.youtube.com"))
        assertEquals("http://jellyfin.local:8096", Logik.zumAbspielen("jellyfin.local:8096"))
        assertEquals("https://notyoutube.com/watch?v=dQw4w9WgXcQ", Logik.zumAbspielen("https://notyoutube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(Logik.zumAbspielen("javascript:alert(1)"))
    }

    @Test
    fun `youtube player bekommt eine eigene seite`() {
        assertEquals("dQw4w9WgXcQ", Logik.youtubeId("https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1"))
        assertNull(Logik.youtubeId("https://m.youtube.com"))
        assertNull(Logik.youtubeId("https://www.youtube.com/watch?v=kurz"))
        val seite = Logik.youtubeSeite("dQw4w9WgXcQ")
        assertTrue(seite, "src=\"https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1&amp;playsinline=1&amp;rel=0&amp;enablejsapi=1&amp;origin=https://de.uekala.spotlight\"" in seite)
        assertTrue(seite, "referrerpolicy=\"strict-origin-when-cross-origin\"" in seite)
        assertTrue(Logik.YOUTUBE_HERKUNFT.startsWith("https://"))
    }

    @Test
    fun `nur das fenster zaehlt`() {
        // Fenster unten links grün, dahinter große blaue Fläche: mit „nur“ wird das Licht grün
        val fenster = AmbiLogik.fensterBereich("unten links", 40, 40, w, h)!!
        val p = IntArray(w * h) { i -> if (fenster.enthaelt(i % w, i / w)) 0x20C040 else 0x3050E0 }
        val sonst = AmbiLogik.farbe(p, w, h, null, 100)!!
        assertTrue("ohne Auswahl gewinnt Blau: $sonst", sonst.b == 255)
        val nur = AmbiLogik.farbe(p, w, h, null, 100, fenster.verkleinert(2))!!
        assertTrue("nur Fenster gibt Grün: $nur", nur.g == 255 && nur.b < 120)
        assertNull(Bereich(0, 0, 3, 3).verkleinert(2))
    }

    @Test
    fun `kleine schwankungen werden nicht gesendet`() {
        val a = Lichtfarbe(200, 100, 50, 40)
        assertTrue(AmbiLogik.deutlichAnders(null, a))
        assertFalse(AmbiLogik.deutlichAnders(a, Lichtfarbe(205, 105, 45, 42)))
        assertTrue(AmbiLogik.deutlichAnders(a, Lichtfarbe(150, 100, 50, 40)))
        assertTrue(AmbiLogik.deutlichAnders(a, Lichtfarbe(200, 100, 50, 50)))
    }

    @Test
    fun `lichter werden geprueft`() {
        assertEquals(listOf("light.wohnzimmer_decke"), AmbiLogik.lichter(" light.wohnzimmer_decke "))
        assertEquals(listOf("light.a", "light.b"), AmbiLogik.lichter("light.a, light.b\nlight.a"))
        assertNull(AmbiLogik.lichter(""))
        assertNull(AmbiLogik.lichter("switch.tv"))
        assertNull(AmbiLogik.lichter("light.a\", \"x\":1"))
    }

    @Test
    fun `anfragen an home assistant`() {
        assertEquals(
            """{"entity_id":["light.a","light.b"],"rgb_color":[255,10,0],"brightness_pct":42,"transition":1.0}""",
            AmbiLogik.lichtJson(listOf("light.a", "light.b"), Lichtfarbe(255, 10, 0, 42), 1.0),
        )
        assertEquals(
            """{"scene_id":"spotlight_vorher","snapshot_entities":["light.a"]}""",
            AmbiLogik.szeneJson(listOf("light.a")),
        )
        assertEquals("""{"entity_id":"scene.spotlight_vorher","transition":3}""", AmbiLogik.zurueckJson())
        assertEquals("Home Assistant lehnt das Token ab", AmbiLogik.fehlertext(401))
    }

    @Test
    fun `stil bestimmt die schwelle`() {
        val a = Lichtfarbe(200, 100, 50, 40)
        val etwas = Lichtfarbe(180, 100, 50, 40) // 20 Unterschied
        assertTrue(AmbiLogik.deutlichAnders(a, etwas, AmbiLogik.stil("dynamisch")!!))
        assertFalse(AmbiLogik.deutlichAnders(a, etwas, AmbiLogik.NORMAL))
        assertFalse(AmbiLogik.deutlichAnders(a, Lichtfarbe(160, 100, 50, 40), AmbiLogik.stil("ruhig")!!))
        assertEquals("ruhig", AmbiLogik.stil(" Calm ")!!.name)
        assertNull(AmbiLogik.stil("wild"))
        // ruhig ist langsamer als normal, dynamisch schneller
        val (ruhig, normal, dyn) = AmbiLogik.STILE
        assertTrue(ruhig.abstandMs > normal.abstandMs && normal.abstandMs > dyn.abstandMs)
        assertTrue(ruhig.uebergangS > normal.uebergangS && normal.uebergangS > dyn.uebergangS)
    }

    @Test
    fun `zonen sehen ihre bildhaelfte`() {
        // links rot, rechts blau
        val w = 16; val h = 8
        val pixel = IntArray(w * h) { i -> if (i % w < w / 2) 0xFF0000 else 0x0000FF }
        val links = AmbiLogik.zonenAuswahl(Auswahl(), "links", w, h)
        val rechts = AmbiLogik.zonenAuswahl(Auswahl(), "rechts", w, h)
        val fl = AmbiLogik.farbe(pixel, w, h, links.ohne, 100, links.nur)!!
        val fr = AmbiLogik.farbe(pixel, w, h, rechts.ohne, 100, rechts.nur)!!
        assertTrue(fl.r > 200 && fl.b < 50)
        assertTrue(fr.b > 200 && fr.r < 50)
        assertEquals(Auswahl(), AmbiLogik.zonenAuswahl(Auswahl(), null, w, h))
    }

    @Test
    fun `zone ohne gezaehltes bild folgt dem ganzen gezaehlten bild`() {
        val fensterRechts = Auswahl(nur = Bereich(10, 0, 16, 8))
        assertEquals(fensterRechts, AmbiLogik.zonenAuswahl(fensterRechts, "links", 16, 8))
        assertEquals(Bereich(10, 0, 16, 8), AmbiLogik.zonenAuswahl(fensterRechts, "rechts", 16, 8).nur)
        assertNull(Bereich(0, 0, 4, 4).schnitt(Bereich(4, 0, 8, 4)))
    }

    @Test
    fun `zonen aus den eingaben`() {
        assertEquals(listOf(Zone(listOf("light.a"))), AmbiLogik.zonen(listOf("light.a"), emptyList(), emptyList()))
        assertEquals(
            listOf(Zone(listOf("light.l"), "links"), Zone(listOf("light.r"), "rechts")),
            AmbiLogik.zonen(emptyList(), listOf("light.l"), listOf("light.r")),
        )
        assertTrue(AmbiLogik.zonen(emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `langsame lampen bekommen eine eigene ruhige zone`() {
        val z = AmbiLogik.zonen(listOf("light.wohnzimmer", "light.kueche_streifen"), emptyList(), emptyList(), listOf("light.kueche_streifen"))
        assertEquals(listOf(Zone(listOf("light.wohnzimmer")), Zone(listOf("light.kueche_streifen"), langsam = true)), z)
        assertEquals(AmbiLogik.RUHIG, AmbiLogik.zonenStil(z[1], AmbiLogik.STILE[2]))
        assertEquals(AmbiLogik.STILE[2], AmbiLogik.zonenStil(z[0], AmbiLogik.STILE[2]))
        // Nur langsame Lampen reichen auch.
        assertEquals(listOf(Zone(listOf("light.kueche_streifen"), langsam = true)), AmbiLogik.zonen(emptyList(), emptyList(), emptyList(), listOf("light.kueche_streifen")))
    }

    @Test
    fun `einrichtung zeigt stil und zonen`() {
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 30, 95, true, "", "1.9.0",
            ambi = AmbiStand(stil = "ruhig", links = "light.wohnzimmer_1", rechts = "light.wohnzimmer_6", langsam = "light.kueche_streifen"))
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("<option selected>ruhig</option>"))
        assertTrue(seite.contains("value=\"light.wohnzimmer_1\""))
        assertTrue(seite.contains("value=\"light.wohnzimmer_6\""))
        assertTrue(seite.contains("name=\"langsam\" value=\"light.kueche_streifen\""))
    }
}
