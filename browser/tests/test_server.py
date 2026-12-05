"""Der Server als Ganzes: echte HTTP-Anfragen gegen einen Server auf einem freien Port."""
import http.client
import json
import os
import tempfile
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, HTTPServer
from urllib.parse import urlencode

from spotlight_browser import server as server_modul
from spotlight_browser.server import Server
from spotlight_browser.zustand import Zustand


class Antwort:
    def __init__(self, r):
        self.code = r.status
        self.kopf = r.headers
        self.text = r.read().decode()

    def json(self):
        return json.loads(self.text)


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.ordner = tempfile.TemporaryDirectory()
        self.datei = os.path.join(self.ordner.name, "spotlight.json")
        self._starten()

    def _starten(self):
        self.zustand = Zustand(self.datei, version="test")
        self.server = Server(("127.0.0.1", 0), self.zustand)
        self.port = self.server.server_address[1]
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    def tearDown(self):
        self.server.beenden()
        self.ordner.cleanup()

    def hole(self, pfad, kopf=None):
        c = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        c.request("GET", pfad, headers=kopf or {})
        a = Antwort(c.getresponse())
        c.close()
        return a

    def sende(self, felder, kopf=None):
        c = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        k = {"Content-Type": "application/x-www-form-urlencoded"}
        k.update(kopf or {})
        c.request("POST", "/einrichtung", body=urlencode(felder), headers=k)
        a = Antwort(c.getresponse())
        c.close()
        return a

    def test_befehle_und_status(self):
        s = self.hole("/status").json()
        self.assertFalse(s["visible"])
        self.assertEqual(["Home Assistant", "Unraid"], s["sources"])
        self.assertEqual({"ok": True}, self.hole("/show").json())
        self.assertTrue(self.hole("/status").json()["visible"])
        self.assertEqual(200, self.hole("/source?value=unraid").code)
        self.assertEqual("Unraid", self.hole("/status").json()["source"])
        self.assertEqual(200, self.hole("/corner?value=unten%20links").code)
        self.assertEqual(200, self.hole("/size?value=gro%C3%9F").code)
        self.assertEqual(200, self.hole("/opacity?value=85").code)
        self.assertEqual(200, self.hole("/url?value=https%3A%2F%2Fexample.org%2Fx").code)
        self.assertEqual(200, self.hole("/main?value=http%3A%2F%2Ftv.local%2F").code)
        s = self.hole("/status").json()
        self.assertEqual(("unten links", 40, 45, 85, "https://example.org/x", "http://tv.local/"),
                         (s["corner"], s["width"], s["height"], s["opacity"], s["url"], s["main"]))
        self.assertEqual(200, self.hole("/toggle").code)
        self.assertFalse(self.hole("/status").json()["visible"])
        self.assertEqual(200, self.hole("/main").code)
        self.assertEqual("", self.hole("/status").json()["main"])

    def test_falsche_eingaben_werden_abgelehnt(self):
        for pfad, grund in [("/url?value=javascript%3Aalert(1)", "http"), ("/url?value=file%3A%2F%2F%2Fetc%2Fpasswd", "http"),
                            ("/main?value=javascript%3Aalert(1)", "http"), ("/source?value=gibt-es-nicht", "quelle unbekannt"),
                            ("/size?value=riesig", "größe"), ("/opacity?value=5", "deckkraft"), ("/corner?value=mitte", "ecke"),
                            ("/show?seconds=0", "seconds")]:
            a = self.hole(pfad)
            self.assertEqual(400, a.code, pfad)
            self.assertIn(grund, a.json()["fehler"])
        self.assertEqual(404, self.hole("/quatsch").code)
        self.assertFalse(self.hole("/status").json()["visible"])

    def test_automatisch_ausblenden(self):
        self.assertEqual(200, self.hole("/show?seconds=1").code)
        s = self.hole("/status").json()
        self.assertTrue(s["visible"])
        self.assertEqual(1, s["hides_in"])
        time.sleep(1.6)
        self.assertFalse(self.hole("/status").json()["visible"])
        # ein neues Einblenden ohne Zeit hebt die Zeit auf
        self.hole("/show?seconds=1")
        self.hole("/show")
        time.sleep(1.6)
        self.assertTrue(self.hole("/status").json()["visible"])

    def test_token(self):
        self.zustand.token = "geheim"
        self.assertEqual(403, self.hole("/status").code)
        self.assertEqual(403, self.hole("/show?token=falsch").code)
        self.assertEqual(403, self.hole("/ereignisse").code)
        self.assertEqual(200, self.hole("/status?token=geheim").code)
        self.assertEqual(200, self.hole("/status", {"Authorization": "Bearer geheim"}).code)
        self.assertEqual("ok", self.hole("/gesund").text)  # für den Zustandstest des Containers, verrät nichts
        for seite in ("/einrichtung", "/anzeige"):
            a = self.hole(seite)
            self.assertEqual(200, a.code)
            self.assertIn('type="password"', a.text)
            self.assertEqual(403, self.hole(seite + "?token=falsch").code)
            self.assertNotIn('type="password"', self.hole(seite + "?token=geheim").text)
        self.assertEqual(403, self.sende({"aktion": "show"}).code)
        self.assertEqual(303, self.sende({"aktion": "show", "token": "geheim"}).code)
        self.assertTrue(self.zustand.sichtbar)

    def test_seiten_lassen_den_browser_die_eigene_herkunft_senden(self):
        # Mit „no-referrer“ schickt Chrome beim Absenden „Origin: null“ und jedes Speichern wurde
        # als fremd verworfen. „same-origin“ nennt die eigene Adresse und gibt sie niemand anderem.
        for pfad in ("/einrichtung", "/anzeige"):
            self.assertIn('<meta name="referrer" content="same-origin">', self.hole(pfad, {"Accept": "text/html"}).text)

    def test_einrichtung_speichert_und_bleibt_erhalten(self):
        a = self.sende({"aktion": "speichern", "quellen": "Küche <b> = http://ha.local:8123/kueche\r\nZwei = tower.local",
                        "ecke": "oben links", "breite": "25", "hoehe": "30", "deckkraft": "90",
                        "hauptbild": "tv.local/live", "token_neu": "neu&geheim"},
                       {"Origin": f"http://127.0.0.1:{self.port}"})
        self.assertEqual(303, a.code)
        self.assertEqual("/einrichtung?token=neu%26geheim&m=Gespeichert.", a.kopf["Location"])
        s = self.hole("/status?token=neu%26geheim").json()
        self.assertEqual((["Küche <b>", "Zwei"], "oben links", 25, 30, 90, "http://tv.local/live"),
                         (s["sources"], s["corner"], s["width"], s["height"], s["opacity"], s["main"]))
        seite = self.hole("/einrichtung?token=neu%26geheim&m=Gespeichert.").text
        self.assertIn("Küche &lt;b&gt;", seite)
        self.assertNotIn("<b> =", seite)
        self.assertIn('value="neu&amp;geheim"', seite)
        self.assertIn("<option selected>oben links</option>", seite)
        # ungültige Eingabe ändert nichts
        a = self.sende({"aktion": "speichern", "quellen": "nur text", "token": "neu&geheim"})
        self.assertIn("f=", a.kopf["Location"])
        self.assertEqual(["Küche <b>", "Zwei"], self.hole("/status?token=neu%26geheim").json()["sources"])
        # Neustart: Einstellungen kommen aus der Datei
        self.server.beenden()
        self._starten()
        s = self.hole("/status?token=neu%26geheim").json()
        self.assertEqual((["Küche <b>", "Zwei"], "oben links", "http://tv.local/live"), (s["sources"], s["corner"], s["main"]))
        self.assertEqual(0o600, os.stat(self.datei).st_mode & 0o777)

    def test_fremde_seiten_und_namen_kommen_nicht_durch(self):
        self.assertEqual(403, self.sende({"aktion": "show"}, {"Origin": "https://boese.example"}).code)
        self.assertEqual(403, self.sende({"aktion": "show"}, {"Host": "boese.example.com"}).code)
        self.assertEqual(403, self.hole("/einrichtung", {"Host": "boese.example.com"}).code)
        self.assertEqual(403, self.hole("/anzeige", {"Host": "boese.example.com"}).code)
        self.assertFalse(self.zustand.sichtbar)
        a = self.hole("/einrichtung")
        self.assertEqual("DENY", a.kopf["X-Frame-Options"])
        self.assertEqual("no-store", a.kopf["Cache-Control"])

    def test_startseite_im_browser_fuehrt_zur_einrichtung(self):
        a = self.hole("/", {"Accept": "text/html,application/xhtml+xml"})
        self.assertEqual((303, "/einrichtung"), (a.code, a.kopf["Location"]))
        self.assertIn("visible", self.hole("/").json())

    def test_anzeige_bekommt_aenderungen_sofort(self):
        self.assertIn("EventSource", self.hole("/anzeige").text)
        c = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        c.request("GET", "/ereignisse")
        r = c.getresponse()
        self.assertEqual("text/event-stream; charset=utf-8", r.headers["Content-Type"])

        def naechstes():
            while True:
                zeile = r.fp.readline().decode().strip()
                if zeile.startswith("data: "):
                    return json.loads(zeile[6:])

        self.assertFalse(naechstes()["visible"])
        self.assertEqual(1, self.hole("/status").json()["displays"])
        self.hole("/show")
        erstes = naechstes()
        self.assertTrue(erstes["visible"])
        self.hole("/reload")
        self.assertEqual(erstes["reload"] + 1, naechstes()["reload"])
        c.close()

    def test_einbett_pruefung(self):
        class Fremd(BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(200)
                if self.path == "/verboten":
                    self.send_header("X-Frame-Options", "SAMEORIGIN")
                if self.path == "/csp":
                    self.send_header("Content-Security-Policy", "default-src 'self'; frame-ancestors 'self'")
                self.send_header("Content-Length", "0")
                self.end_headers()

            def log_message(self, *a):
                pass

        fremd = HTTPServer(("127.0.0.1", 0), Fremd)
        threading.Thread(target=fremd.serve_forever, daemon=True).start()
        basis = f"http://127.0.0.1:{fremd.server_address[1]}"
        try:
            self.assertEqual("ja", server_modul.einbettbar(basis + "/frei"))
            self.assertTrue(server_modul.einbettbar(basis + "/verboten").startswith("nein"))
            self.assertTrue(server_modul.einbettbar(basis + "/csp").startswith("nein"))
            self.assertEqual("nicht erreichbar", server_modul.einbettbar("http://127.0.0.1:9/", wartezeit=1))
            self.sende({"aktion": "speichern", "quellen": f"Frei = {basis}/frei\nZu = {basis}/verboten"})
            a = self.sende({"aktion": "pruefen"})
            self.assertEqual("/einrichtung?p=1", a.kopf["Location"])
            seite = self.hole("/einrichtung?p=1").text
            self.assertIn('<td>Frei</td><td class="ja">ja</td>', seite)
            self.assertIn('<td>Zu</td><td class="nein">nein', seite)
        finally:
            fremd.shutdown()
            fremd.server_close()


if __name__ == "__main__":
    unittest.main()
