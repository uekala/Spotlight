package de.uekala.spotlight.handy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandyLogikTest {

    @Test
    fun `grundadresse nimmt ip mit und ohne port und schema`() {
        assertEquals("http://192.168.178.50:8765", HandyLogik.grundadresse("192.168.178.50"))
        assertEquals("http://192.168.178.50:8765", HandyLogik.grundadresse(" 192.168.178.50:8765 "))
        assertEquals("http://192.168.178.50:8765", HandyLogik.grundadresse("http://192.168.178.50:8765/einrichtung?token=x"))
        assertEquals("http://100.101.102.103:9000", HandyLogik.grundadresse("100.101.102.103:9000"))
        assertEquals("http://stick.local:8765", HandyLogik.grundadresse("Stick.local"))
        assertEquals("http://[fd7a::1]:8765", HandyLogik.grundadresse("[fd7a::1]"))
        for (schlecht in listOf(null, "", "  ", "192.168.178.50:abc", "192.168.178.50:70000", "a b", "https://x", "x_y", "http://")) {
            assertNull("sollte abgelehnt werden: $schlecht", HandyLogik.grundadresse(schlecht))
        }
    }

    @Test
    fun `befehl kodiert den wert`() {
        assertEquals("/reload", HandyLogik.befehl("reload"))
        assertEquals("/mode?value=bild%20im%20bild", HandyLogik.befehl("mode", "bild im bild"))
        assertEquals("/size?value=gr%C3%B6%C3%9Fer", HandyLogik.befehl("size", "größer"))
        assertEquals("/url?value=https%3A%2F%2Fyoutu.be%2Fabc%3Fsi%3Dx%2By%26t%3D1",
            HandyLogik.befehl("url", "https://youtu.be/abc?si=x+y&t=1"))
    }

    @Test
    fun `link aus geteiltem text`() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ?si=abc", HandyLogik.linkAusText("Schau mal: https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("https://www.youtube.com/watch?v=abc", HandyLogik.linkAusText("https://www.youtube.com/watch?v=abc."))
        assertEquals("https://example.org/a", HandyLogik.linkAusText("Titel\n(https://example.org/a)"))
        assertEquals("https://youtu.be/abc", HandyLogik.linkAusText("youtu.be/abc"))
        assertEquals("http://192.168.178.20:8123/lovelace", HandyLogik.linkAusText("http://192.168.178.20:8123/lovelace"))
        assertNull(HandyLogik.linkAusText("nur Text ohne Link"))
        assertNull(HandyLogik.linkAusText(null))
        assertNull(HandyLogik.linkAusText("javascript:alert(1)"))
    }

    @Test
    fun `status wird gelesen`() {
        val json = """{"visible":true,"mode":"vollbild","source":"Jellyfin","url":"https://jellyfin.example/","corner":"oben rechts",""" +
            """"width":40,"height":40,"opacity":100,"sources":["Home Assistant","Jellyfin"],"hides_in":0,"ambilight":true,""" +
            """"ambilight_running":false,"ambilight_window_only":true,"repeat":false,"ambilight_style":"dynamisch",""" +
            """"ambilight_brightness":70,"favorites":["Fußball","Kamera \"Tür\""],"version":"1.9.0"}"""
        val s = HandyLogik.stand(json)
        assertNotNull(s)
        s!!
        assertTrue(s.sichtbar)
        assertEquals("vollbild", s.modus)
        assertEquals("Jellyfin", s.quelle)
        assertEquals(40, s.breite)
        assertEquals(listOf("Home Assistant", "Jellyfin"), s.quellen)
        assertTrue(s.ambilight)
        assertFalse(s.ambiLaeuft)
        assertTrue(s.ambiNurFenster)
        assertEquals("dynamisch", s.ambiStil)
        assertEquals(70, s.ambiHelligkeit)
        assertEquals(listOf("Fußball", "Kamera \"Tür\""), s.favoriten)
        assertEquals("1.9.0", s.version)
    }

    @Test
    fun `aelterer status ohne neue felder`() {
        val s = HandyLogik.stand("""{"visible":false,"source":"HA","sources":["HA"],"version":"1.7.0"}""")!!
        assertEquals("aus", s.modus)
        assertEquals("normal", s.ambiStil)
        assertEquals(100, s.ambiHelligkeit)
        assertTrue(s.favoriten.isEmpty())
    }

    @Test
    fun `kaputtes oder fremdes json`() {
        for (t in listOf(null, "", "<html>", "{", "{\"a\":}", "[1,2]", "{\"ok\":true}", "{\"mode\":\"aus\"} x")) {
            assertNull("sollte null sein: $t", HandyLogik.stand(t))
        }
        assertEquals("quelle unbekannt", HandyLogik.fehler("""{"ok":false,"fehler":"quelle unbekannt"}"""))
        assertEquals("größe", HandyLogik.fehler("""{"fehler":"größe"}"""))
        assertNull(HandyLogik.fehler("""{"ok":true}"""))
        assertNull(HandyLogik.fehler("kein json"))
    }

    @Test
    fun `spotlight erkennen`() {
        assertTrue(HandyLogik.istSpotlight("""{"visible":true,"mode":"aus","version":"1.9.0"}"""))
        assertFalse(HandyLogik.istSpotlight("""{"version":"2024.1"}"""))
        assertFalse(HandyLogik.istSpotlight("<html></html>"))
    }

    @Test
    fun `nachbarn im netz`() {
        val n = HandyLogik.nachbarn("192.168.178.12")
        assertEquals(253, n.size)
        assertEquals("192.168.178.1", n.first())
        assertEquals("192.168.178.254", n.last())
        assertFalse("192.168.178.12" in n)
        assertTrue(HandyLogik.nachbarn("kaputt").isEmpty())
        assertTrue(HandyLogik.nachbarn("1.2.3.999").isEmpty())
    }

    @Test
    fun `reihenfolge zuerst die zuletzt erreichte`() {
        val lan = "192.168.178.50"
        val ts = "100.101.102.103"
        assertEquals(listOf("http://$lan:8765", "http://$ts:8765"), HandyLogik.reihenfolge(listOf(lan, ts), null))
        assertEquals(listOf("http://$ts:8765", "http://$lan:8765"), HandyLogik.reihenfolge(listOf(lan, ts), "http://$ts:8765"))
        assertEquals(listOf("http://$ts:8765"), HandyLogik.reihenfolge(listOf("", ts), "http://$lan:8765"))
        assertTrue(HandyLogik.reihenfolge(listOf("", null), null).isEmpty())
    }

    @Test
    fun `groessen passen zur app`() {
        assertEquals("mittel", HandyLogik.groessenName(40))
        assertNull(HandyLogik.groessenName(45))
    }

    @Test
    fun `heimnetz rang bevorzugt 192 168`() {
        assertEquals(0, HandyLogik.heimnetzRang("192.168.178.12"))
        assertEquals(1, HandyLogik.heimnetzRang("172.20.1.5"))
        assertEquals(2, HandyLogik.heimnetzRang("10.0.0.42"))
        assertNull(HandyLogik.heimnetzRang("100.101.102.103"))
        assertNull(HandyLogik.heimnetzRang("169.254.1.1"))
        assertNull(HandyLogik.heimnetzRang("kaputt"))
        assertEquals(listOf("192.168.178.12", "10.0.0.42"),
            listOf("10.0.0.42", "100.80.1.1", "192.168.178.12").filter { HandyLogik.heimnetzRang(it) != null }.sortedBy { HandyLogik.heimnetzRang(it) })
    }

    @Test
    fun `netz und host`() {
        assertEquals("192.168.178", HandyLogik.netz24("192.168.178.50"))
        assertNull(HandyLogik.netz24("stick.local"))
        assertEquals("192.168.178.50", HandyLogik.host("http://192.168.178.50:8765"))
    }

    @Test
    fun `update felder und versionen`() {
        val s = HandyLogik.stand("""{"visible":true,"mode":"aus","version":"1.13.1","update_available":"1.13.3","update_state":"Version 1.13.3 ist da"}""")!!
        assertEquals("1.13.3", s.updateNeu)
        assertEquals("Version 1.13.3 ist da", s.updateZustand)
        val ohne = HandyLogik.stand("""{"visible":true,"mode":"aus","version":"1.13.1","update_available":null,"update_state":""}""")!!
        assertNull(ohne.updateNeu)
        assertTrue(HandyLogik.neuer("1.9.2", "1.10.0"))
        assertFalse(HandyLogik.neuer("1.10.0", "1.10.0"))
        assertFalse(HandyLogik.neuer("1.13.3-test", "1.13.3"))
        assertTrue(HandyLogik.neuer("1.13.2-test", "v1.13.3"))
        assertFalse(HandyLogik.neuer("1.13.2", null))
        assertEquals("1.13.3", HandyLogik.neuesteVersion(s))
        assertEquals("1.13.1", HandyLogik.neuesteVersion(ohne))
        assertEquals("1.13.3", HandyLogik.handyUpdate("1.13.2", s))
        assertNull(HandyLogik.handyUpdate("1.13.3", s))
        assertEquals("1.13.1", HandyLogik.handyUpdate("1.10.2", ohne))
        assertEquals("https://github.com/uekala/spotlight/releases/download/v1.13.3/spotlight-handy-1.13.3.apk", HandyLogik.handyApk("1.13.3"))
        assertEquals("https://github.com/uekala/spotlight/releases/download/v1.29.4/spotlight-handy-1.29.4.apk", HandyLogik.handyApk("1.29.4"))
        assertEquals("https://github.com/uekala/spotlight/releases/download/mobile-v1.30.0/spotlight-handy-1.30.0.apk", HandyLogik.handyApk("1.30.0"))
        assertEquals("https://github.com/uekala/spotlight/releases/download/mobile-v2.0.1/spotlight-handy-2.0.1.apk", HandyLogik.handyApk("2.0.1"))
        assertEquals("1.30.0", HandyLogik.version("mobile-v1.30.0"))
        assertTrue(HandyLogik.neuer("1.29.0", "mobile-v1.30.0"))
    }

    @Test
    fun `neue felder aus status`() {
        val s = HandyLogik.stand("""{"mode":"vollbild","ambilight_source":"hintergrund","start_mode":"zuletzt","update_notes":"• A\n• B"}""")!!
        assertEquals("hintergrund", s.ambiQuelle)
        assertEquals("zuletzt", s.startModus)
        assertEquals("• A\n• B", s.updateNeuerungen)
        // Alter Stick ohne ambilight_source: aus „nur Fenster“ ableiten
        assertEquals("fenster", HandyLogik.stand("""{"mode":"aus","ambilight_window_only":true}""")!!.ambiQuelle)
        assertEquals("auto", HandyLogik.stand("""{"mode":"aus"}""")!!.ambiQuelle)
        assertEquals("", HandyLogik.stand("""{"mode":"aus"}""")!!.startModus)
    }

    @Test
    fun `funktionsschalter aus status`() {
        val s = HandyLogik.stand("""{"mode":"aus","features":{"ambilight":false,"updates":true}}""")!!
        assertFalse(s.an("ambilight"))
        assertTrue(s.an("updates"))
        // Unbekannt oder älterer Stick ohne Schalter: anbieten
        assertTrue(s.an("vpn"))
        assertTrue(HandyLogik.stand("""{"mode":"aus"}""")!!.an("ambilight"))
    }

    @Test
    fun `handy apk pfad und kachel`() {
        assertEquals("/handy_apk?value=1.14.0", HandyLogik.handyApkPfad("1.14.0"))
        val pip = Stand(modus = HandyLogik.BILD_IM_BILD)
        assertTrue(HandyLogik.kachelAn(pip))
        assertEquals(HandyLogik.AUS, HandyLogik.kachelZiel(pip))
        assertEquals(HandyLogik.BILD_IM_BILD, HandyLogik.kachelZiel(Stand(modus = HandyLogik.VOLLBILD)))
        assertEquals(HandyLogik.BILD_IM_BILD, HandyLogik.kachelZiel(null))
    }

    @Test
    fun `schlaf timer und ladefehler aus status`() {
        val s = HandyLogik.stand("""{"mode":"bild im bild","sleep_in":42,"load_error":"04.12. 18:00 nicht erreichbar"}""")!!
        assertEquals(42, s.schlafIn)
        assertEquals("04.12. 18:00 nicht erreichbar", s.ladefehler)
        val alt = HandyLogik.stand("""{"mode":"aus","load_error":null}""")!!
        assertEquals(0, alt.schlafIn)
        assertEquals("", alt.ladefehler)
    }

    @Test
    fun dezentImZustandUndNeueFelder() {
        assertEquals("Dezent", HandyLogik.modusText(HandyLogik.DEZENT))
        assertEquals("Fenster aus", HandyLogik.modusText("aus"))
        val s = HandyLogik.stand("""{"mode":"dezent","version":"1.26.0","subtle_auto":true,"ambilight_auto":true,"zoom":0,"volume":40}""")!!
        assertTrue(s.dezentAuto)
        assertTrue(s.ambiAuto)
        assertEquals(0, s.zoom)
        assertEquals(40, s.lautstaerke)
        val alt = HandyLogik.stand("""{"mode":"aus","version":"1.20.0"}""")!!
        assertEquals(-1, alt.zoom)
        assertEquals(-1, alt.lautstaerke)
    }

    @Test
    fun verknuepfungen() {
        assertEquals("mode" to "vollbild", HandyLogik.verknuepfung("mode:vollbild"))
        assertEquals("favorite" to "Kino: Film", HandyLogik.verknuepfung("favorite:Kino: Film"))
        assertNull(HandyLogik.verknuepfung("update:install"))
        assertNull(HandyLogik.verknuepfung("mode:"))
        assertNull(HandyLogik.verknuepfung(null))
    }

    @Test
    fun `verbinden-link von der einrichtungsseite`() {
        assertEquals("192.168.178.50:8765" to "abcd-efgh", HandyLogik.verbindenLink("spotlight://verbinden?adresse=192.168.178.50%3A8765&token=abcd-efgh"))
        assertEquals("10.0.0.2:8765" to "", HandyLogik.verbindenLink("spotlight://verbinden?adresse=10.0.0.2:8765"))
        assertEquals("a b&c", HandyLogik.verbindenLink("spotlight://verbinden?adresse=10.0.0.2&token=a%20b%26c")?.second)
        assertNull(HandyLogik.verbindenLink("spotlight://verbinden"))
        assertNull(HandyLogik.verbindenLink("spotlight://verbinden?adresse=https%3A%2F%2Fx"))
        assertNull(HandyLogik.verbindenLink("https://example.com/?adresse=10.0.0.2"))
        assertNull(HandyLogik.verbindenLink(null))
    }
}
