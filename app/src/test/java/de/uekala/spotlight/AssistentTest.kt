package de.uekala.spotlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistentTest {

    @Test
    fun `neue installation bekommt den assistenten`() {
        assertTrue(Assistent.noetig(emptyMap<String, Any>()))
        // Was Spotlight beim ersten Start selbst schreibt, zählt nicht als eingerichtet.
        assertTrue(Assistent.noetig(Funktionen.umstellen(emptyMap<String, Any>())))
    }

    @Test
    fun `bestehende installation nie`() {
        assertFalse(Assistent.noetig(mapOf("quellen" to "A = http://a")))
        assertFalse(Assistent.noetig(mapOf(Funktionen.UMGESTELLT to true, "aktiv" to 1)))
        assertFalse(Assistent.noetig(mapOf(Assistent.FERTIG to false)))
    }

    @Test
    fun `vorlagen an und aus`() {
        val yt = Assistent.VORLAGEN.first { it.name == "YouTube" }
        val jf = Assistent.VORLAGEN.first { it.name == "Jellyfin" }
        var q = Assistent.umschalten("", yt)
        assertEquals("YouTube = https://m.youtube.com", q)
        q = Assistent.umschalten(q, jf)
        assertTrue(Assistent.gewaehlt(q, jf))
        assertTrue(Assistent.beispielOffen(q))
        q = Assistent.umschalten(q, yt)
        assertFalse(Assistent.gewaehlt(q, yt))
        assertEquals(1, q.lines().size)
        assertFalse(Assistent.beispielOffen(q.replace("192.168.178.10", "10.0.0.5")))
        // Eigene Adresse unter dem Namen der Vorlage wird beim Abwählen mit entfernt.
        assertEquals("", Assistent.umschalten("jellyfin = http://x:8096", jf))
    }

    @Test
    fun `token gut lesbar`() {
        val t = Assistent.zufallsToken()
        assertTrue(t, Regex("[a-z2-9]{4}-[a-z2-9]{4}-[a-z2-9]{4}").matches(t))
        assertFalse(t.any { it in "l1o0i" })
    }

    @Test
    fun `handy link`() {
        val link = Assistent.handyLink("192.168.178.50:8765", "ab cd&")
        assertTrue(link.startsWith("spotlight://verbinden?adresse=192.168.178.50%3A8765&token="))
        assertEquals("ab cd&", java.net.URLDecoder.decode(link.substringAfter("token="), "UTF-8"))
        assertEquals("spotlight://verbinden?adresse=10.0.0.2%3A8765", Assistent.handyLink("10.0.0.2:8765", ""))
    }

    @Test
    fun `einrichtungsseite verlinkt die handy-app nur mit adresse`() {
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 35, 95, true, "t&1", "1.28.0",
            emptyList(), funktionen = emptyMap())
        assertFalse(Einrichtung.seite(e).contains("spotlight://"))
        assertTrue(Einrichtung.seite(e, stick = "192.168.178.50:8765").contains("spotlight://verbinden?adresse=192.168.178.50%3A8765&amp;token=t%261"))
    }

    @Test
    fun `merker des assistenten macht keine bestehende installation`() {
        val neu = Funktionen.umstellen(mapOf(Assistent.FERTIG to false))
        assertEquals(false, neu[Funktionen.schluessel(Funktionen.AMBILIGHT)])
        assertFalse(neu.containsKey("quellen"))
    }
}
