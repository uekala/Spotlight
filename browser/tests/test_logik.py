import unittest

from spotlight_browser import logik


class LogikTest(unittest.TestCase):
    def test_adresse_laesst_nur_http_und_https_durch(self):
        self.assertEqual("http://homeassistant.local:8123", logik.adresse(" http://homeassistant.local:8123 "))
        self.assertEqual("HTTPS://example.org/a?b=c", logik.adresse("HTTPS://example.org/a?b=c"))
        for boese in ["javascript:alert(1)", "JavaScript:alert(1)", "file:///etc/passwd", "content://x", "data:text/html,x",
                      "about:blank", "intent://x#Intent;end", "ftp://server/datei", "http://", "", "   ", "http://a b", None]:
            self.assertIsNone(logik.adresse(boese), boese)

    def test_adresse_ergaenzt_fehlendes_schema(self):
        self.assertEqual("http://homeassistant.local:8123", logik.adresse("homeassistant.local:8123"))
        self.assertEqual("http://192.168.178.20:8096/web", logik.adresse("192.168.178.20:8096/web"))
        self.assertEqual("http://tower.local", logik.adresse("tower.local"))

    def test_quellen(self):
        q = logik.quellen(
            "Home Assistant = http://homeassistant.local:8123/dashboard/0?kiosk=1\n\n"
            "  Jellyfin=100.64.0.5:8096  \n"
            "https://www.youtube.com/embed/abc?autoplay=1\n"
            "tower.local\nNotiz ohne Adresse\n= http://ohne-namen.example\nBöse = javascript:alert(1)\n"
        )
        self.assertEqual([
            ("Home Assistant", "http://homeassistant.local:8123/dashboard/0?kiosk=1"),
            ("Jellyfin", "http://100.64.0.5:8096"),
            ("www.youtube.com", "https://www.youtube.com/embed/abc?autoplay=1"),
            ("tower.local", "http://tower.local"),
        ], q)

    def test_groesse(self):
        self.assertEqual((40, 45), logik.groesse("groß"))
        self.assertEqual((40, 45), logik.groesse(" Gross "))
        self.assertEqual((50, 55), logik.groesse("sehr groß"))
        self.assertEqual((33, 60), logik.groesse("33 % x 60 %"))
        for falsch in ["riesig", "5x50", "50x95", "40", "40x", "axb", "", None]:
            self.assertIsNone(logik.groesse(falsch), falsch)

    def test_sekunden(self):
        self.assertIsNone(logik.sekunden(None))
        self.assertIsNone(logik.sekunden(" "))
        self.assertEqual(30, logik.sekunden("30"))
        for falsch in ["0", "-5", "86401", "bald", "1.5"]:
            self.assertEqual(-1, logik.sekunden(falsch), falsch)

    def test_lokaler_host(self):
        for gut in ["192.168.178.50:8765", "10.0.2.15", "tower:8765", "localhost:8765", "tower.fritz.box:8765", "Wohnzimmer.local", "[fe80::1]:8765"]:
            self.assertTrue(logik.lokaler_host(gut), gut)
        for boese in ["boese.example.com:8765", "192.168.178.50.boese.example", "a.b", "", None, "x.local.example.org", "ha lo"]:
            self.assertFalse(logik.lokaler_host(boese), boese)

    def test_eigener_ursprung(self):
        self.assertTrue(logik.eigener_ursprung("http://192.168.178.50:8765", "192.168.178.50:8765"))
        self.assertTrue(logik.eigener_ursprung(None, "192.168.178.50:8765"))
        self.assertFalse(logik.eigener_ursprung("https://boese.example", "192.168.178.50:8765"))
        self.assertFalse(logik.eigener_ursprung("http://192.168.178.50:9999", "192.168.178.50:8765"))
        self.assertFalse(logik.eigener_ursprung("null", "192.168.178.50:8765"))
        self.assertFalse(logik.eigener_ursprung("http://192.168.178.50:8765", None))


if __name__ == "__main__":
    unittest.main()
