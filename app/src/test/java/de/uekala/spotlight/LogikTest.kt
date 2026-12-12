package de.uekala.spotlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogikTest {

    @Test
    fun `adresse laesst nur http und https durch`() {
        assertEquals("http://homeassistant.local:8123", Logik.adresse(" http://homeassistant.local:8123 "))
        assertEquals("HTTPS://example.org/a?b=c", Logik.adresse("HTTPS://example.org/a?b=c"))
        for (boese in listOf(
            "javascript:fetch('http://x/'+localStorage.hassTokens)", "JavaScript:alert(1)",
            "file:///data/data/de.uekala.bildfenster/shared_prefs/bildfenster.xml",
            "content://settings/secure", "data:text/html,<script>1</script>", "about:blank",
            "intent://x#Intent;end", "ftp://server/datei", "http://", "", "   ", "http://a b", null,
        )) {
            assertNull("sollte abgelehnt werden: $boese", Logik.adresse(boese))
        }
    }

    @Test
    fun `adresse ergaenzt fehlendes schema`() {
        assertEquals("http://homeassistant.local:8123", Logik.adresse("homeassistant.local:8123"))
        assertEquals("http://192.168.178.20:8096/web", Logik.adresse("192.168.178.20:8096/web"))
        assertEquals("http://tower.local", Logik.adresse("tower.local"))
    }

    @Test
    fun `quellen liest namen und adressen`() {
        val q = Logik.quellen(
            "Home Assistant = http://homeassistant.local:8123/dashboard-spotlight/0?kiosk=1\n" +
                "\n" +
                "  Jellyfin=100.64.0.5:8096  \n" +
                "https://www.youtube.com/embed/abc?autoplay=1\n" +
                "tower.local\n" +
                "Notiz ohne Adresse\n" +
                "= http://ohne-namen.example\n" +
                "Böse = javascript:alert(1)\n"
        )
        assertEquals(
            listOf(
                Quelle("Home Assistant", "http://homeassistant.local:8123/dashboard-spotlight/0?kiosk=1"),
                Quelle("Jellyfin", "http://100.64.0.5:8096"),
                Quelle("www.youtube.com", "https://www.youtube.com/embed/abc?autoplay=1"),
                Quelle("tower.local", "http://tower.local"),
            ),
            q,
        )
    }

    @Test
    fun `die mitgelieferte quellenliste ist vollstaendig lesbar`() {
        assertEquals(listOf("YouTube"), Logik.quellen(Prefs.STANDARD_QUELLEN).map { it.name })
        assertEquals(
            listOf("Home Assistant", "Jellyfin", "YouTube", "Waipu", "Unraid"),
            Logik.quellen(Funktionen.ALTE_QUELLEN).map { it.name },
        )
    }

    @Test
    fun `anfrage zerlegt pfad und werte`() {
        val a = Logik.anfrage("GET /source?value=Home%20Assistant&token=geheim HTTP/1.1")!!
        assertEquals("source", a.befehl)
        assertEquals("Home Assistant", a.wert)
        assertEquals("geheim", a.parameter["token"])

        val url = Logik.anfrage("GET /url?value=https%3A%2F%2Fwww.youtube.com%2Fembed%2Fabc%3Fautoplay%3D1&token= HTTP/1.1")!!
        assertEquals("https://www.youtube.com/embed/abc?autoplay=1", url.wert)
        assertEquals("", url.parameter["token"])

        assertEquals("unten links", Logik.anfrage("GET /corner?value=unten+links HTTP/1.1")!!.wert)
        assertEquals("sehr groß", Logik.anfrage("GET /size?value=sehr%20gro%C3%9F HTTP/1.1")!!.wert)
    }

    @Test
    fun `anfrage ohne werte und kaputte anfragen`() {
        assertEquals(Anfrage("toggle", emptyMap()), Logik.anfrage("GET /toggle HTTP/1.1"))
        assertEquals("", Logik.anfrage("GET / HTTP/1.1")!!.befehl)
        assertEquals("status", Logik.anfrage("GET /status/ HTTP/1.1")!!.befehl)
        assertNull(Logik.anfrage("GET /url?value=%zz HTTP/1.1"))
        assertNull(Logik.anfrage("GET"))
        assertNull(Logik.anfrage(""))
        assertNull(Logik.anfrage("GET http://fremd.example/ HTTP/1.1"))
    }

    @Test
    fun `bearer liest das token aus der kopfzeile`() {
        assertEquals("geheim", Logik.bearer("Authorization: Bearer geheim"))
        assertEquals("geheim", Logik.bearer("authorization:bearer   geheim "))
        assertNull(Logik.bearer("Authorization: Basic abc"))
        assertNull(Logik.bearer("Host: 192.168.178.50:8765"))
        assertNull(Logik.bearer("kaputt"))
    }

    @Test
    fun `groesse als stufe oder in prozent`() {
        assertEquals(50 to 50, Logik.groesse("groß"))
        assertEquals(50 to 50, Logik.groesse(" Gross "))
        assertEquals(65 to 65, Logik.groesse("sehr groß"))
        assertEquals(30 to 30, Logik.groesse("klein"))
        assertEquals(33 to 60, Logik.groesse("33x60"))
        assertEquals(33 to 60, Logik.groesse("33 % x 60 %"))
        for (falsch in listOf("riesig", "5x50", "50x95", "40", "40x", "axb", "", null)) {
            assertNull("sollte abgelehnt werden: $falsch", Logik.groesse(falsch))
        }
    }

    @Test
    fun `groessenstufen haben das seitenverhaeltnis des bildes`() {
        for ((name, b, h) in Logik.GROESSEN) assertEquals("$name", b, h)
    }

    @Test
    fun `groesser und kleiner gehen stufenweise`() {
        assertEquals(1, Logik.groessenSchritt("größer"))
        assertEquals(-1, Logik.groessenSchritt(" Kleiner "))
        assertNull(Logik.groessenSchritt("groß"))
        assertEquals(50 to 50, Logik.naechsteGroesse(40, 40, 1))
        assertEquals(30 to 30, Logik.naechsteGroesse(40, 40, -1))
        assertEquals(65 to 65, Logik.naechsteGroesse(65, 65, 1)) // am Ende bleibt es
        assertEquals(30 to 30, Logik.naechsteGroesse(30, 30, -1))
        assertEquals(65 to 65, Logik.naechsteGroesse(50, 55, 1)) // alte Größe dazwischen
        assertEquals(50 to 50, Logik.naechsteGroesse(50, 55, -1))
    }

    @Test
    fun `modus aus deutsch englisch und kurz`() {
        assertEquals(Logik.BILD_IM_BILD, Logik.modus("Bild-im-Bild"))
        assertEquals(Logik.BILD_IM_BILD, Logik.modus("pip"))
        assertEquals(Logik.VOLLBILD, Logik.modus(" Vollbild "))
        assertEquals(Logik.VOLLBILD, Logik.modus("fullscreen"))
        assertEquals(Logik.AUS, Logik.modus("off"))
        assertEquals(Logik.AUS, Logik.modus("aus"))
        assertNull(Logik.modus("riesig"))
        assertNull(Logik.modus(null))
    }

    @Test
    fun `einrichtungsseite zeigt den modus`() {
        val e = Einstellungen("", emptyList(), 0, true, "oben rechts", 50, 50, 95, true, "", "1.7.5", modus = Logik.VOLLBILD)
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("im <b>Vollbild</b>"))
        assertTrue(seite.contains("value=\"vollbild\"><button class=\"an\">Vollbild"))
        assertFalse(seite.contains("<button class=\"an\">groß"))
        val aus = Einrichtung.seite(e.copy(sichtbar = false, modus = Logik.AUS))
        assertTrue(aus.contains("Stick läuft normal"))
        val klein = Einrichtung.seite(e.copy(modus = Logik.BILD_IM_BILD))
        assertTrue(klein.contains("<button class=\"an\">groß"))
    }

    @Test
    fun `json maskiert sonderzeichen`() {
        assertEquals("\"Wohnzimmer \\\"TV\\\"\"", Logik.json("Wohnzimmer \"TV\""))
        assertEquals("\"a\\\\b\\nc\"", Logik.json("a\\b\nc"))
        assertEquals("\"\\u0001\"", Logik.json("\u0001"))
        assertEquals("\"Größe\"", Logik.json("Größe"))
    }

    @Test
    fun `formular liest felder der einrichtungsseite`() {
        val f = Logik.formular("aktion=speichern&quellen=HA+%3D+http%3A%2F%2Fha.local%3A8123%0D%0AJellyfin+%3D+http%3A%2F%2F100.64.0.5%3A8096&autostart=on&token_neu=")!!
        assertEquals("speichern", f["aktion"])
        assertEquals("HA = http://ha.local:8123\r\nJellyfin = http://100.64.0.5:8096", f["quellen"])
        assertEquals("on", f["autostart"])
        assertEquals("", f["token_neu"])
        assertEquals(emptyMap<String, String>(), Logik.formular(""))
        assertNull(Logik.formular("a=%zz"))
    }

    @Test
    fun `sekunden fuers automatische ausblenden`() {
        assertNull(Logik.sekunden(null))
        assertNull(Logik.sekunden(" "))
        assertEquals(30, Logik.sekunden("30"))
        assertEquals(86400, Logik.sekunden("86400"))
        for (falsch in listOf("0", "-5", "86401", "bald", "1.5")) assertEquals(-1, Logik.sekunden(falsch))
    }

    @Test
    fun `einrichtung nur ueber adressen aus dem eigenen netz`() {
        for (gut in listOf("192.168.178.50:8765", "10.0.2.15", "firetv:8765", "localhost:8765", "stick.fritz.box:8765", "Wohnzimmer.local", "[fe80::1]:8765")) {
            assertTrue("sollte erlaubt sein: $gut", Logik.lokalerHost(gut))
        }
        for (boese in listOf("boese.example.com:8765", "192.168.178.50.boese.example", "a.b", "", null, "local", "x.local.example.org", "ha lo")) {
            if (boese == "local") continue // Name ohne Punkt ist erlaubt
            assertFalse("sollte abgelehnt werden: $boese", Logik.lokalerHost(boese))
        }
    }

    @Test
    fun `tailscale-adressen erkennen`() {
        for (ja in listOf("http://100.64.0.5:8096", "http://100.127.255.254", "https://jellyfin.tail1234.ts.net/web/",
                "http://JELLYFIN.Tail1234.TS.NET:8096", "100.100.1.2:8096", "http://nutzer@100.80.1.2:8096")) {
            assertTrue("sollte Tailscale sein: $ja", Logik.tailscaleAdresse(ja))
        }
        for (nein in listOf("http://100.63.255.255", "http://100.128.0.1", "http://192.168.178.20:8096", "http://jellyfin-server:8096",
                "http://ts.net.boese.example", "http://boese-ts.net", "http://100.300.1.1", "", null)) {
            assertFalse("sollte nicht Tailscale sein: $nein", Logik.tailscaleAdresse(nein))
        }
    }

    @Test
    fun `formulare nur von der eigenen seite`() {
        assertTrue(Logik.eigenerUrsprung("http://192.168.178.50:8765", "192.168.178.50:8765"))
        assertTrue(Logik.eigenerUrsprung(null, "192.168.178.50:8765")) // curl, Home Assistant
        assertFalse(Logik.eigenerUrsprung("https://boese.example", "192.168.178.50:8765"))
        assertFalse(Logik.eigenerUrsprung("http://192.168.178.50:9999", "192.168.178.50:8765"))
        assertFalse(Logik.eigenerUrsprung("null", "192.168.178.50:8765"))
        assertFalse(Logik.eigenerUrsprung("http://192.168.178.50:8765", null))
    }

    @Test
    fun `html maskiert sonderzeichen`() {
        assertEquals("&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt; &amp; &#39;", Logik.html("<script>alert(\"x\")</script> & '"))
    }

    @Test
    fun `einrichtungsseite zeigt den stand und maskiert eingaben`() {
        val quellenText = "Küche <b> = http://ha.local:8123/kueche\n\"Böse\"</textarea><script>x</script> = http://x.example"
        val e = Einstellungen(
            quellenText = quellenText, quellen = Logik.quellen(quellenText), aktiv = 0, sichtbar = true,
            ecke = "unten links", breite = 40, hoehe = 45, deckkraft = 85, autostart = true,
            token = "ge\"heim", version = "1.4.0",
        )
        val seite = Einrichtung.seite(e, meldung = "Gespeichert.", fehler = "<nein>")
        assertFalse(seite.contains("<script>"))
        assertFalse(seite.contains("</textarea><script"))
        assertTrue(seite.contains("Küche &lt;b&gt;"))
        assertTrue(seite.contains("value=\"ge&quot;heim\""))
        assertTrue(seite.contains("<option selected>unten links</option>"))
        assertTrue(seite.contains("name=\"autostart\" checked"))
        assertTrue(seite.contains("zu sehen"))
        assertTrue(seite.contains("Gespeichert."))
        assertTrue(seite.contains("&lt;nein&gt;"))
        assertTrue(Einrichtung.anmeldung(falsch = true).contains("stimmt nicht"))
    }

    @Test
    fun `einrichtungsseite laesst den browser die eigene herkunft senden`() {
        // Mit „no-referrer“ schickt Chrome beim Absenden „Origin: null“, und jedes Speichern wurde
        // als fremd verworfen. „same-origin“ nennt die eigene Adresse und gibt sie an niemand anderen weiter.
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 35, 95, true, "", "1.7.0")
        for (seite in listOf(Einrichtung.seite(e), Einrichtung.anmeldung(false), Einrichtung.hinweis("x"))) {
            assertTrue(seite.contains("<meta name=\"referrer\" content=\"same-origin\">"))
        }
    }

    @Test
    fun `adresse der einrichtungsseite`() {
        assertEquals("/einrichtung", Einrichtung.adresse(""))
        assertEquals("/einrichtung?token=a%26b&m=Gespeichert.", Einrichtung.adresse("a&b", meldung = "Gespeichert."))
    }

    @Test
    fun `jsonObjekt haelt zahlen und wahrheitswerte auseinander`() {
        assertEquals(
            "{\"android\":\"13\",\"sdk\":33,\"ram_total_mb\":1894,\"overlay\":true,\"last_error\":null,\"device\":\"Amlogic \\\"Stick\\\"\"}",
            Logik.jsonObjekt(listOf("android" to "13", "sdk" to 33, "ram_total_mb" to 1894L, "overlay" to true, "last_error" to null, "device" to "Amlogic \"Stick\"")),
        )
        assertEquals("{}", Logik.jsonObjekt(emptyList()))
    }

    @Test
    fun `einrichtungsseite zeigt die diagnose`() {
        val e = Einstellungen(
            quellenText = "A = http://a.local", quellen = Logik.quellen("A = http://a.local"), aktiv = 0, sichtbar = false,
            ecke = "oben rechts", breite = 30, hoehe = 35, deckkraft = 95, autostart = true, token = "", version = "1.6.0",
            diagnose = listOf(
                Messwert("device", "Gerät", "Amlogic <Stick>"), Messwert("overlay", "Darf über anderen Apps zeigen", true),
                Messwert("ram_low", "Android meldet Speichermangel", false), Messwert("last_error", "Letzter Ladefehler", null),
            ),
        )
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("<h2>Diagnose</h2>"))
        assertTrue(seite.contains("<td>Amlogic &lt;Stick&gt;</td>"))
        assertTrue(seite.contains("Darf über anderen Apps zeigen</th><td>ja</td>"))
        assertTrue(seite.contains("Android meldet Speichermangel</th><td>nein</td>"))
        assertTrue(seite.contains("Letzter Ladefehler</th><td>–</td>"))
        assertFalse(Einrichtung.seite(e.copy(diagnose = emptyList())).contains("Diagnose"))
    }

    @Test
    fun `kamera als quelle`() {
        assertEquals("camera.klingel", Logik.kamera(" Camera.Klingel "))
        assertNull(Logik.kamera("camera.klingel/../x"))
        assertNull(Logik.kamera("http://camera.klingel"))
        assertEquals("camera.klingel", Logik.zumAbspielen("camera.klingel"))
        assertEquals(
            listOf(Quelle("Klingel", "camera.klingel"), Quelle("camera.garten", "camera.garten")),
            Logik.quellen("Klingel = camera.klingel\ncamera.garten"),
        )
        assertEquals("http://ha.local:8123/api/camera_proxy_stream/camera.klingel", Logik.kameraAdresse("http://ha.local:8123/", "camera.klingel"))
        assertTrue(Logik.hinweisSeite("<x>").contains("&lt;x&gt;"))
    }

    @Test
    fun fernbedienungVomHandy() {
        assertEquals("hoch", Logik.taste(" Up "))
        assertEquals("zurück", Logik.taste("back"))
        assertEquals("löschen", Logik.taste("Backspace"))
        assertNull(Logik.taste("springen"))
        // Text kommt als JSON-Zeichenkette in die Seite, Anführungszeichen können nichts ausbrechen
        val js = Logik.tippenJs("a\"b');alert(1)//")
        assertTrue(js.endsWith("(\"a\\\"b');alert(1)//\");"))
        assertTrue(js.contains("shadowRoot.activeElement"))
        assertEquals("lauter", Logik.lautstaerke("+"))
        assertEquals("stumm", Logik.lautstaerke("mute"))
        assertNull(Logik.lautstaerke("laut"))
        assertTrue(Logik.spulenJs(-10).contains("+(-10)"))
        assertTrue(Logik.youtubeSpulenJs(10).contains("seekTo"))
        assertTrue(Logik.youtubeSeite("dQw4w9WgXcQ").contains("listening"))
    }

    @Test
    fun filmAppErkennen() {
        assertTrue(Logik.filmApp("org.jellyfin.androidtv", Logik.STANDARD_DEZENT_APPS))
        assertTrue(Logik.filmApp("com.netflix.ninja", "org.jellyfin.androidtv, com.netflix.ninja"))
        assertFalse(Logik.filmApp("com.google.android.tvlauncher", Logik.STANDARD_DEZENT_APPS))
        assertFalse(Logik.filmApp(null, Logik.STANDARD_DEZENT_APPS))
        assertFalse(Logik.filmApp("org.jellyfin.androidtv", "kaputt!!"))
    }

    @Test
    fun fehlerSeiteNenntRechnerUndHinweis() {
        val seite = Logik.fehlerSeite("jellyfin.<x>", "net::ERR_NAME_NOT_RESOLVED", "Tailscale auf dem Stick ist aus", 15)
        assertTrue(seite.contains("jellyfin.&lt;x&gt; antwortet gerade nicht"))
        assertTrue(seite.contains("Tailscale auf dem Stick ist aus"))
        assertTrue(seite.contains("alle 15 Sekunden"))
        assertFalse(Logik.fehlerSeite("ha", "HTTP 502", "", 15).contains("#41bdf5;margin-top"))
        assertTrue(Logik.fehlerSeite("", "x", "", 15).contains("Seite antwortet"))
    }

    @Test
    fun `favoriten speichern und lesen`() {
        val a = Favorit("Fußball", 50, 50, "unten links", "Waipu", false)
        val b = Favorit("Kino", 30, 30, "oben rechts", "Jellyfin", true)
        val text = Logik.favoritenText(listOf(a, b))
        assertEquals(listOf(a, b), Logik.favoriten(text))
        // kaputte Zeilen und doppelte Namen (egal ob groß oder klein) fallen weg
        assertEquals(listOf(a, b), Logik.favoriten(text + "\nkaputt|1|2\nX|95|50|unten links|Y|0\nFUSSBALL|30|30|oben links||0".replace("FUSSBALL", "FUßBALL")))
        // gleicher Name ersetzt, egal ob groß oder klein
        val neu = Logik.favoritMerken(listOf(a, b), a.copy(name = "fußball", breite = 65, hoehe = 65))!!
        assertEquals(2, neu.size)
        assertEquals(65, neu[0].breite)
        val voll = (1..Logik.MAX_FAVORITEN).map { Favorit("F$it", 30, 30, "oben rechts", "", false) }
        assertNull(Logik.favoritMerken(voll, Favorit("noch einer", 30, 30, "oben rechts", "", false)))
        assertNull(Logik.favoritName(" "))
        assertNull(Logik.favoritName("a|b"))
        assertEquals("Kino", Logik.favoritName(" Kino "))
    }

    @Test
    fun `einrichtungsseite zeigt favoriten`() {
        val e = Einstellungen("", emptyList(), 0, true, "oben rechts", 30, 30, 95, true, "", "1.9.0", favoriten = listOf("Kino"))
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("value=\"favorite\"><input type=\"hidden\" name=\"wert\" value=\"Kino\"><button class=\"\">Kino</button>"))
        assertTrue(seite.contains("✕ Kino"))
        assertFalse(Einrichtung.seite(e.copy(favoriten = emptyList())).contains("Favoriten löschen"))
    }

    @Test
    fun `wiederholen fuer youtube und andere seiten`() {
        assertFalse(Logik.youtubeSeite("dQw4w9WgXcQ").contains("loop=1"))
        assertTrue(Logik.youtubeSeite("dQw4w9WgXcQ", wiederholen = true).contains("rel=0&amp;loop=1&amp;playlist=dQw4w9WgXcQ&amp;enablejsapi=1"))
        assertTrue(Logik.wiederholenJs(true).contains("m.loop=true"))
        assertTrue(Logik.wiederholenJs(false).contains("window.spotlightWiederholen=false"))
        val e = Einstellungen("", emptyList(), 0, true, "oben rechts", 30, 30, 95, true, "", "1.9.0", wiederholen = true)
        assertTrue(Einrichtung.seite(e).contains("value=\"off\"><button class=\"an\">Wiederholen: an</button>"))
        assertTrue(Einrichtung.seite(e.copy(wiederholen = false)).contains("Wiederholen: aus"))
    }

    @Test
    fun `youtube playlisten`() {
        val l = "PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"
        assertEquals(YouTube(null, l), Logik.youtube("https://www.youtube.com/playlist?list=$l"))
        assertEquals(YouTube("dQw4w9WgXcQ", l), Logik.youtube("https://youtube.com/watch?v=dQw4w9WgXcQ&list=$l&index=3"))
        assertEquals(YouTube("dQw4w9WgXcQ", l), Logik.youtube("https://youtu.be/dQw4w9WgXcQ?list=$l&si=abc"))
        assertEquals(YouTube("dQw4w9WgXcQ", null), Logik.youtube("https://youtu.be/dQw4w9WgXcQ"))
        assertNull(Logik.youtube("https://www.youtube.com/playlist?list=kurz"))
        assertNull(Logik.youtube("https://example.com/playlist?list=$l"))
        // Link fürs Fenster und zurück
        val nur = Logik.zumAbspielen("https://www.youtube.com/playlist?list=$l")!!
        assertEquals("https://www.youtube.com/embed/videoseries?autoplay=1&list=$l", nur)
        assertEquals(YouTube(null, l), Logik.youtube(nur))
        assertNull(Logik.youtubeId(nur)) // „videoseries“ ist kein Video
        assertEquals("https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1&list=$l", Logik.zumAbspielen("https://youtube.com/watch?v=dQw4w9WgXcQ&list=$l"))
        // Seite: ganze Liste, mit Wiederholen von vorn
        val seite = Logik.youtubeSeite(YouTube(null, l), wiederholen = true)
        assertTrue(seite, "embed/videoseries?autoplay=1&amp;playsinline=1&amp;rel=0&amp;list=$l&amp;loop=1&amp;enablejsapi=1" in seite)
        assertFalse(seite.contains("playlist="))
    }

    @Test
    fun `video befehle`() {
        assertEquals("next", Logik.videoBefehl(" Nächstes "))
        assertEquals("previous", Logik.videoBefehl("prev"))
        assertEquals("forward", Logik.videoBefehl("vorspulen"))
        assertEquals("rewind", Logik.videoBefehl("-10"))
        assertNull(Logik.videoBefehl("springen"))
        assertTrue(Logik.youtubeBefehlJs("nextVideo").contains("func:'nextVideo'"))
        assertTrue(Logik.medienJs(false).contains("m.pause()"))
        val e = Einstellungen("", emptyList(), 0, true, "oben rechts", 30, 30, 95, true, "", "1.11.0")
        assertTrue(Einrichtung.seite(e).contains("value=\"next\"><button class=\"\">⏭ Nächstes</button>"))
    }

    @Test
    fun startModus() {
        assertEquals(Logik.ZULETZT, Logik.startModus("Zuletzt"))
        assertEquals(Logik.ZULETZT, Logik.startModus("last"))
        assertEquals(Logik.VOLLBILD, Logik.startModus("vollbild"))
        assertEquals(Logik.BILD_IM_BILD, Logik.startModus("pip"))
        assertEquals(Logik.AUS, Logik.startModus("aus"))
        assertEquals(null, Logik.startModus("quatsch"))
        assertEquals(null, Logik.startModus(null))
    }

    @Test
    fun startModusAufDerSeite() {
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 30, 95, true, "", "1.12.0", startModus = Logik.VOLLBILD)
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("<option value=\"vollbild\" selected>Vollbild</option>"))
        assertTrue(seite.contains("name=\"start_modus\""))
    }

    @Test
    fun waipuAlsPc() {
        assertTrue(Logik.alsPc("https://play.waipu.tv"))
        assertTrue(Logik.alsPc("https://auth.waipu.tv/login"))
        assertTrue(Logik.alsPc(" https://waipu.tv/ "))
        assertFalse(Logik.alsPc("https://notwaipu.tv"))
        assertFalse(Logik.alsPc("https://youtube.com/?q=waipu.tv"))
        assertFalse(Logik.alsPc("camera.klingel"))
        assertFalse(Logik.alsPc(null))
    }

    @Test
    fun pcKennung() {
        val tv = "Mozilla/5.0 (Linux; Android 14; Stick Build/UP1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/130.0.6723.102 Safari/537.36"
        val pc = Logik.pcKennung(tv)
        assertTrue(pc.contains("Windows NT 10.0"))
        assertTrue(pc.contains("Chrome/130.0.6723.102 "))
        assertFalse(pc.contains("Android"))
        assertFalse(pc.contains("wv"))
        assertTrue(Logik.pcKennung(null).contains("Chrome/"))
    }

    @Test
    fun updateVersionen() {
        assertEquals("1.12.1", Logik.tagVersion("v1.12.1"))
        assertEquals("1.12.1", Logik.tagVersion("1.12.1"))
        assertEquals("1.30.0", Logik.tagVersion("mobile-v1.30.0"))
        assertTrue(Logik.neuer("1.29.0", "mobile-v1.30.0"))
        assertNull(Logik.tagVersion("neu"))
        assertNull(Logik.tagVersion(null))
        assertTrue(Logik.neuer("1.9.2", "1.10.0"))
        assertTrue(Logik.neuer("1.12.0", "v1.12.1"))
        assertTrue(Logik.neuer("1.12", "1.12.1"))
        assertFalse(Logik.neuer("1.12.1", "1.12.1"))
        assertFalse(Logik.neuer("1.12.1", "1.12.0"))
        assertFalse(Logik.neuer("1.12.1", "kaputt"))
        assertTrue(Logik.neuer("", "1.0.0"))
    }

    @Test
    fun updateApk() {
        assertTrue(Logik.istStickApk("spotlight-1.27.0.apk"))
        assertTrue(Logik.istStickApk("bildfenster-1.12.1.apk"))
        assertFalse(Logik.istStickApk("spotlight-test-1.26.0-90.apk"))
        assertFalse(Logik.istStickApk("spotlight-handy-1.26.0.apk"))
        assertFalse(Logik.istStickApk("spotlight-handy-1.12.1.apk"))
        assertFalse(Logik.istStickApk("bildfenster-1.12.1.apk.sha256"))
        assertFalse(Logik.istStickApk(null))
    }

    @Test
    fun updateAufDerSeite() {
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 30, 95, true, "", "1.13.0",
            update = UpdateStand(neu = "1.14.0", tokenGesetzt = true))
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("Version <b>1.14.0</b> ist da."))
        assertTrue(seite.contains("Jetzt installieren"))
        assertTrue(seite.contains("name=\"github_token_neu\""))
        assertTrue(seite.contains("GitHub-Token löschen"))
        val ohne = Einrichtung.seite(e.copy(update = UpdateStand()))
        assertFalse(ohne.contains("Jetzt installieren"))
        assertTrue(ohne.contains("Nach Update suchen"))
    }

    @Test
    fun klickJs() {
        val js = Logik.klickJs(" Jetzt Fernsehen ")
        assertTrue(js.contains("==\"jetzt fernsehen\""))
        assertTrue(js.contains("0<=0"))
        val warten = Logik.klickJs("a'b\"</script>", sekunden = 60)
        assertTrue(warten.contains("n>=60"))
        assertFalse(warten.contains("a'b\"<"))
    }

    @Test
    fun `handy apk im release und im zwischenspeicher`() {
        assertTrue(Logik.istHandyApk("spotlight-handy-1.14.0.apk"))
        assertFalse(Logik.istHandyApk("spotlight-handy-test-1.14.0.apk"))
        assertFalse(Logik.istHandyApk("bildfenster-1.14.0.apk"))
        assertFalse(Logik.istHandyApk(null))
        assertEquals("1.14.0", Logik.handyDateiVersion("handy-1.14.0.apk"))
        assertNull(Logik.handyDateiVersion("handy-laden.tmp"))
        assertNull(Logik.handyDateiVersion("update.apk"))
    }

    @Test
    fun `hinweis text`() {
        assertEquals("Waschmaschine fertig", Logik.hinweisText("  Waschmaschine fertig "))
        assertEquals("a\nb", Logik.hinweisText("a\r\nb"))
        assertNull(Logik.hinweisText("   "))
        assertNull(Logik.hinweisText(null))
        assertNull(Logik.hinweisText("x".repeat(Logik.MAX_HINWEIS + 1)))
    }

    @Test
    fun `neuerungen aus dem release text`() {
        val text = "## 1.14.0\n\n- **Hinweise** im Fenster per `/notify`\n- Zweiter Punkt\nFließtext\n* Dritter"
        assertEquals("• Hinweise im Fenster per /notify\n• Zweiter Punkt\n• Dritter", Logik.neuerungen(text))
        assertEquals("• Hinweise im Fenster per /notify", Logik.neuerungen(text, max = 1))
        assertEquals("", Logik.neuerungen(null))
        assertEquals("", Logik.neuerungen("nur Text"))
    }

    @Test
    fun `zoom kennt stufen zahlen und normal`() {
        assertEquals(90, Logik.zoom("kleiner", 100))
        assertEquals(67, Logik.zoom("-", 75))
        assertEquals(110, Logik.zoom("größer", 100))
        assertEquals(75, Logik.zoom("groesser", 70))
        assertEquals(33, Logik.zoom("kleiner", 33))
        assertEquals(200, Logik.zoom("+", 200))
        assertEquals(100, Logik.zoom("normal", 67))
        assertEquals(60, Logik.zoom(" 60 % ", 100))
        assertNull(Logik.zoom("10", 100))
        assertNull(Logik.zoom("riesig", 100))
        assertNull(Logik.zoom(null, 100))
    }

    @Test
    fun `seitengroesse wird je rechner gemerkt`() {
        val text = Logik.zoomText(mapOf("jellyfin.beispiel.ts.net" to 67, "example.org" to 100))
        assertEquals("jellyfin.beispiel.ts.net = 67", text)
        assertEquals(67, Logik.zoomFuer(text, "https://Jellyfin.beispiel.ts.net/web/#/home.html"))
        assertEquals(100, Logik.zoomFuer(text, "https://example.org/"))
        assertEquals(100, Logik.zoomFuer(text, null))
        assertEquals(mapOf("a" to 50), Logik.zooms("a = 50\nkaputt\nb = 5\n= 70"))
    }

    @Test
    fun `zoom skript rechnet die breite um`() {
        val js = Logik.zoomJs(960, 50)
        assertTrue(js.contains("width=1920, initial-scale=0.500, minimum-scale=0.500, maximum-scale=0.500"))
        assertTrue(Logik.zoomJs(960, 100).contains("normal=100==100"))
    }

    @Test
    fun `klick findet auch logos ueber alt und aria-label`() {
        val js = Logik.klickJs("ZDF")
        assertTrue(js.contains("aria-label"))
        assertTrue(js.contains("img[alt]"))
        assertTrue(js.contains("==\"zdf\""))
    }

    @Test
    fun `schlaf minuten`() {
        assertEquals(30, Logik.schlafMinuten("30"))
        assertEquals(45, Logik.schlafMinuten(" 45 min"))
        assertEquals(0, Logik.schlafMinuten("aus"))
        assertEquals(0, Logik.schlafMinuten(null))
        assertNull(Logik.schlafMinuten("601"))
        assertNull(Logik.schlafMinuten("-5"))
        assertNull(Logik.schlafMinuten("bald"))
        assertEquals(0, Logik.restMinuten(0, 1000))
        assertEquals(1, Logik.restMinuten(61_000, 60_000))
        assertEquals(2, Logik.restMinuten(120_001, 1))
    }

    @Test
    fun `dezent als modus und startmodus`() {
        assertEquals(Logik.DEZENT, Logik.modus("Dezent"))
        assertEquals(Logik.DEZENT, Logik.modus("subtle"))
        assertEquals(Logik.DEZENT, Logik.startModus("dezent"))
        assertTrue(Logik.DEZENT in Logik.MODI)
    }

    @Test
    fun `schalter versteht an aus und umschalten`() {
        assertEquals(true, Logik.schalter("on", false))
        assertEquals(false, Logik.schalter("Aus", true))
        assertEquals(true, Logik.schalter(null, false))
        assertEquals(false, Logik.schalter("toggle", true))
        assertNull(Logik.schalter("vielleicht", true))
    }

    @Test
    fun `apps nimmt nur paketnamen`() {
        assertEquals(listOf("org.jellyfin.androidtv", "com.netflix.ninja"), Logik.apps(" org.jellyfin.androidtv, com.netflix.ninja\norg.jellyfin.androidtv"))
        assertEquals(emptyList<String>(), Logik.apps(""))
        assertNull(Logik.apps("Jellyfin"))
        assertNull(Logik.apps("org.jellyfin.androidtv; <script>"))
    }

    @Test
    fun `dezent greift von hand oder bei film-app, nie im vollbild oder beim aufblenden`() {
        val apps = listOf("org.jellyfin.androidtv")
        assertTrue(Logik.dezent(true, false, null, apps, vollbild = false, aufgeblendet = false))
        assertTrue(Logik.dezent(false, true, "org.jellyfin.androidtv", apps, vollbild = false, aufgeblendet = false))
        assertFalse(Logik.dezent(false, false, "org.jellyfin.androidtv", apps, vollbild = false, aufgeblendet = false))
        assertFalse(Logik.dezent(false, true, "com.google.android.tvlauncher", apps, vollbild = false, aufgeblendet = false))
        assertFalse(Logik.dezent(true, true, "org.jellyfin.androidtv", apps, vollbild = true, aufgeblendet = false))
        assertFalse(Logik.dezent(true, true, "org.jellyfin.androidtv", apps, vollbild = false, aufgeblendet = true))
    }

    @Test
    fun `einrichtung zeigt dezent`() {
        val e = Einstellungen("", emptyList(), 0, true, "oben rechts", 30, 30, 95, true, "", "1.16.0", modus = Logik.DEZENT,
            dezent = DezentStand(aktiv = true, erlaubt = false))
        val html = Einrichtung.seite(e)
        assertTrue(html.contains("name=\"dezent_groesse\""))
        assertTrue(html.contains("GET_USAGE_STATS allow"))
        assertTrue(html.contains("<b>dezent</b> zu sehen"))
    }

    @Test
    fun `navi-skript ist einmalig und greift nicht bei eigener navigation`() {
        assertTrue(Logik.NAVI_JS.startsWith("(function(){"))
        assertTrue(Logik.NAVI_JS.contains("if(window.spotlightNavi)return;"))
        assertTrue(Logik.NAVI_JS.contains("e.defaultPrevented"))
        assertTrue(Logik.NAVI_JS.contains("shadowRoot"))
    }

    @Test
    fun `seitengroesse an fenster anpassen`() {
        assertEquals(Logik.ANPASSEN, Logik.zoom("anpassen", 100))
        assertEquals(33, Logik.zoom("größer", Logik.ANPASSEN))
        val text = Logik.zoomText(mapOf("192.168.178.20" to Logik.ANPASSEN, "jellyfin.example" to 67))
        assertTrue(text.contains("192.168.178.20 = anpassen"))
        assertEquals(Logik.ANPASSEN, Logik.zoomFuer(text, "http://192.168.178.20:8123/dashboard-tv/tv"))
        assertEquals(67, Logik.zoomFuer(text, "https://jellyfin.example/web"))
        // 40 % von 960 CSS-Pixeln = 384: Seite rechnet mit 960, Maßstab 0,4
        assertTrue(Logik.anpassenJs(384, 960).contains("width=960, initial-scale=0.400"))
        // Dezent 20 %: nicht unter 0,25, die Seite rechnet dann mit 768 statt 960
        assertTrue(Logik.anpassenJs(192, 960).contains("width=768, initial-scale=0.250"))
        assertTrue(Logik.zoomJs(960, 50).contains("width=1920, initial-scale=0.500"))
    }

    @Test
    fun `quelle setzen ersetzt die zeile oder haengt an`() {
        val text = "Home Assistant = http://192.168.178.20:8123\nJellyfin = https://jellyfin.beispiel.ts.net\n"
        val neu = Logik.quelleSetzen(text, "home assistant", "http://192.168.178.20:8123/dashboard-tv/tv?kiosk=1")!!
        assertEquals("Home Assistant = http://192.168.178.20:8123/dashboard-tv/tv?kiosk=1\nJellyfin = https://jellyfin.beispiel.ts.net\n", neu)
        assertEquals("http://192.168.178.20:8123/dashboard-tv/tv?kiosk=1", Logik.quellen(neu)[0].url)
        val dazu = Logik.quelleSetzen(text, "Unraid", "http://tower.local/Dashboard")!!
        assertEquals(3, Logik.quellen(dazu).size)
        assertTrue(dazu.endsWith("\nUnraid = http://tower.local/Dashboard"))
        assertNull(Logik.quelleSetzen(text, "", "http://a.b"))
        assertNull(Logik.quelleSetzen(text, "a=b", "http://a.b"))
        assertNull(Logik.quelleSetzen(text, "X", "ftp://a.b"))
    }

    @Test
    fun `link mit name oder gleichheitszeichen davor wird geoeffnet`() {
        assertEquals("http://192.168.178.20:8123/dashboard-tv/tv", Logik.zumAbspielen("= http://192.168.178.20:8123/dashboard-tv/tv"))
        assertEquals("https://x.de/a?b=1", Logik.zumAbspielen("Home Assistant = https://x.de/a?b=1"))
        assertEquals("https://x.de/a?b=1", Logik.zumAbspielen("https://x.de/a?b=1"))
    }
}
