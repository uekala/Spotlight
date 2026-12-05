package de.uekala.spotlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FunktionenTest {

    @Test
    fun `bestehende installation behaelt alles wie bisher`() {
        val neu = Funktionen.umstellen(mapOf("aktiv" to 2, "ha_adresse" to "http://ha:8123"))
        for (f in Funktionen.ALLE) assertEquals(f.name, true, neu[Funktionen.schluessel(f.name)])
        assertEquals(Funktionen.ALTE_QUELLEN, neu["quellen"])
        assertEquals(Funktionen.ALTE_DEZENT_APPS, neu["dezent_apps"])
        assertEquals(true, neu["dezent_auto"])
        assertEquals(true, neu["update_auto"])
        assertEquals(true, neu[Funktionen.UMGESTELLT])
    }

    @Test
    fun `gespeicherte werte werden nicht ueberschrieben`() {
        val neu = Funktionen.umstellen(mapOf("quellen" to "A = http://a", "dezent_apps" to "", "dezent_auto" to false, "update_auto" to false))
        assertFalse(neu.containsKey("quellen"))
        assertFalse(neu.containsKey("dezent_apps"))
        assertFalse(neu.containsKey("dezent_auto"))
        assertFalse(neu.containsKey("update_auto"))
    }

    @Test
    fun `neue installation startet schlank`() {
        val neu = Funktionen.umstellen(emptyMap<String, Any>())
        for (f in Funktionen.ALLE) assertEquals(f.name, f.beiNeuen, neu[Funktionen.schluessel(f.name)])
        assertEquals(false, neu[Funktionen.schluessel(Funktionen.AMBILIGHT)])
        assertEquals(true, neu[Funktionen.schluessel(Funktionen.UPDATES)])
        assertEquals(false, neu["dezent_auto"])
        assertEquals(false, neu["update_auto"])
        assertFalse(neu.containsKey("quellen"))
    }

    @Test
    fun `nur einmal umstellen`() {
        assertTrue(Funktionen.umstellen(mapOf(Funktionen.UMGESTELLT to true, "aktiv" to 1)).isEmpty())
    }

    @Test
    fun `befehl schaltet ein aus und um`() {
        val stand = mapOf("ambilight" to true, "vpn" to false)
        val an = { n: String -> stand[n] == true }
        assertEquals("ambilight" to false, Funktionen.befehl("ambilight:off", an))
        assertEquals("ambilight" to false, Funktionen.befehl("ambilight", an))
        assertEquals("vpn" to true, Funktionen.befehl(" VPN=on ", an))
        assertEquals("updates" to true, Funktionen.befehl("updates an", an))
        assertNull(Funktionen.befehl("ambilight:vielleicht", an))
        assertNull(Funktionen.befehl("gibtsnicht:on", an))
        assertNull(Funktionen.befehl(null, an))
    }

    @Test
    fun `status und seite zeigen die schalter`() {
        val json = Funktionen.json { it == Funktionen.UPDATES }
        assertTrue(json.contains("\"updates\":true"))
        assertTrue(json.contains("\"ambilight\":false"))
        val e = Einstellungen("", emptyList(), 0, false, "oben rechts", 30, 35, 95, true, "", "1.24.0",
            funktionen = Funktionen.ALLE.associate { it.name to (it.name == Funktionen.HOME_ASSISTANT) })
        val seite = Einrichtung.seite(e)
        assertTrue(seite.contains("<h2>Funktionen</h2>"))
        assertTrue(seite.contains("<h2>Home Assistant</h2>"))
        assertFalse(seite.contains("<h2>Ambilight</h2>"))
        assertFalse(seite.contains("<h2>Updates</h2>"))
        assertFalse(seite.contains("update_auto"))
        assertTrue(seite.contains("value=\"ambilight:on\""))
        val alles = Einrichtung.seite(e.copy(funktionen = Funktionen.ALLE.associate { it.name to true }))
        assertTrue(alles.contains("<h2>Ambilight</h2>"))
        assertTrue(alles.contains("<h2>Updates</h2>"))
        assertTrue(alles.contains("updates_felder"))
    }
}
