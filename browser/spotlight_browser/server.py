"""HTTP-Server: dieselbe Steuerung wie die App auf dem Stick, dazu Anzeige und Einrichtung."""
from __future__ import annotations

import hmac
import json
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

from . import logik, seiten
from .zustand import BEFEHLE, Zustand

MAX_INHALT = 64 * 1024
JSON = "application/json; charset=utf-8"
HTML = "text/html; charset=utf-8"


def einbettbar(adr: str, wartezeit: float = 4.0) -> str:
    """Ruft die Adresse einmal ab und sagt, ob die Seite sich in einer anderen anzeigen lässt."""
    # Nur http und https, auch nach Weiterleitungen – keine Dateien, kein FTP.
    oeffner = urllib.request.OpenerDirector()
    for klasse in (urllib.request.HTTPHandler, urllib.request.HTTPSHandler, urllib.request.HTTPRedirectHandler,
                   urllib.request.HTTPDefaultErrorHandler, urllib.request.HTTPErrorProcessor):
        oeffner.add_handler(klasse())
    anfrage = urllib.request.Request(adr, headers={"User-Agent": "Mozilla/5.0 (Spotlight)", "Accept": "text/html"})
    try:
        with oeffner.open(anfrage, timeout=wartezeit) as antwort:
            kopf = antwort.headers
    except urllib.error.HTTPError as fehler:
        kopf = fehler.headers  # auch eine Anmeldeseite (401/403) verrät, ob Einbetten erlaubt ist
    except Exception:  # noqa: BLE001 – Netzfehler jeder Art heißen hier dasselbe
        return "nicht erreichbar"
    if kopf.get("X-Frame-Options"):
        return "nein – die Seite verbietet es (X-Frame-Options)"
    for richtlinie in kopf.get_all("Content-Security-Policy") or []:
        for teil in richtlinie.split(";"):
            woerter = teil.strip().split()
            if woerter and woerter[0].lower() == "frame-ancestors" and "*" not in woerter[1:]:
                return "nein – die Seite verbietet es (frame-ancestors)"
    return "ja"


class Bearbeiter(BaseHTTPRequestHandler):
    server_version = "Spotlight"
    sys_version = ""
    protocol_version = "HTTP/1.1"

    # ---- Hilfen ----

    @property
    def z(self) -> Zustand:
        return self.server.zustand  # type: ignore[attr-defined]

    def log_message(self, format, *args):  # noqa: A002 – Name von der Basisklasse vorgegeben
        if getattr(self.server, "laut", False):
            super().log_message(format, *args)

    def _gleich(self, a: str | None) -> bool:
        return a is not None and hmac.compare_digest(a.encode(), self.z.token.encode())

    def _bearer(self) -> str | None:
        wert = self.headers.get("Authorization", "")
        return wert[7:].strip() if wert.lower().startswith("bearer ") else None

    def _senden(self, code: int, typ: str, text: str, ziel: str | None = None, schliessen: bool = False) -> None:
        daten = text.encode()
        self.send_response(code)
        self.send_header("Content-Type", typ)
        if ziel:
            self.send_header("Location", ziel)
        # Seiten enthalten das Token: nicht zwischenspeichern, nicht in fremde Seiten einbetten.
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Length", str(len(daten)))
        if schliessen:
            self.send_header("Connection", "close")
            self.close_connection = True
        self.end_headers()
        self.wfile.write(daten)

    def _json(self, code: int, daten: dict) -> None:
        self._senden(code, JSON, json.dumps(daten, ensure_ascii=False, separators=(",", ":")))

    def _ergebnis(self, grund: str | None) -> None:
        if grund is None:
            self._json(200, {"ok": True})
        else:
            self._json(400, {"ok": False, "fehler": grund})

    # ---- Anfragen ----

    def do_GET(self) -> None:  # noqa: N802 – Name von der Basisklasse vorgegeben
        teile = urlsplit(self.path)
        pfad = teile.path.strip("/")
        try:
            werte = logik.formular(teile.query)
        except (UnicodeDecodeError, ValueError):
            return self._json(400, {"ok": False, "fehler": "anfrage nicht lesbar"})
        if pfad == "gesund":
            return self._senden(200, "text/plain; charset=utf-8", "ok")
        if pfad == "einrichtung":
            return self._einrichtung_zeigen(werte)
        if pfad == "anzeige":
            return self._anzeige(werte)
        if pfad == "" and "text/html" in self.headers.get("Accept", ""):
            return self._senden(303, HTML, "", ziel="/einrichtung")
        erlaubt = not self.z.token or self._gleich(werte.get("token")) or self._gleich(self._bearer())
        if not erlaubt:
            return self._json(403, {"ok": False, "fehler": "token"})
        if pfad == "ereignisse":
            return self._ereignisse()
        if pfad in BEFEHLE:
            return self._ergebnis(self.z.befehl(pfad, werte.get("value"), logik.sekunden(werte.get("seconds"))))
        if pfad in ("", "status"):
            return self._json(200, self.z.status())
        self._json(404, {"ok": False, "fehler": "unbekannt"})

    def do_POST(self) -> None:  # noqa: N802
        if urlsplit(self.path).path.strip("/") != "einrichtung":
            return self._json(404, {"ok": False, "fehler": "unbekannt"})
        laenge = int(self.headers.get("Content-Length") or 0) if (self.headers.get("Content-Length") or "0").isdigit() else 0
        if laenge > MAX_INHALT:
            return self._senden(400, HTML, seiten.hinweis("Die Eingabe ist zu groß."), schliessen=True)
        try:
            felder = logik.formular(self.rfile.read(laenge).decode("utf-8"))
        except (UnicodeDecodeError, ValueError):
            return self._senden(400, HTML, seiten.hinweis("Die Eingabe war nicht lesbar."))
        host = self.headers.get("Host")
        if not logik.lokaler_host(host):
            return self._fremder_host()
        # Ein Formular von einer fremden Webseite darf hier nichts ändern.
        if not logik.eigener_ursprung(self.headers.get("Origin"), host):
            return self._senden(403, HTML, seiten.hinweis("Die Eingabe kam nicht von dieser Seite und wurde verworfen."))
        if self.z.token and not self._gleich(felder.get("token")):
            return self._senden(403, HTML, seiten.anmeldung("/einrichtung", falsch=True))
        aktion = felder.get("aktion", "")
        geprueft = None
        if aktion == "speichern":
            grund = self.z.speichern(felder)
        elif aktion == "pruefen":
            grund = None
            self.server.pruefung = {name: einbettbar(adr) for name, adr in self._zu_pruefen()}  # type: ignore[attr-defined]
            geprueft = "1"
        elif aktion in BEFEHLE:
            grund = self.z.befehl(aktion, felder.get("wert"))
        else:
            grund = "unbekannte aktion"
        fehler = f"Das hat nicht geklappt: {grund}" if grund else None
        meldung = "Gespeichert." if not grund and aktion == "speichern" else None
        # Nach dem Absenden zurück zur Seite, damit „Neu laden“ im Browser nichts doppelt schickt.
        self._senden(303, HTML, "", ziel=seiten.adresse("/einrichtung", self.z.token, m=meldung, f=fehler, p=geprueft))

    def _zu_pruefen(self) -> list[tuple[str, str]]:
        liste = list(self.z.quellen())
        if self.z.hauptbild:
            liste.insert(0, ("Großes Bild", self.z.hauptbild))
        return liste

    def _fremder_host(self) -> None:
        self._senden(403, HTML, seiten.hinweis("Diese Seite geht nur über die IP-Adresse oder einen Namen aus dem Heimnetz, z. B. http://192.168.178.20:8765/"))

    def _seite_erlaubt(self, werte: dict[str, str], pfad: str) -> bool:
        """Prüft Host und Token für eine Seite; schickt sonst selbst die passende Antwort."""
        if not logik.lokaler_host(self.headers.get("Host")):
            self._fremder_host()
            return False
        angegeben = werte.get("token")
        if self.z.token and not self._gleich(angegeben):
            self._senden(200 if angegeben is None else 403, HTML, seiten.anmeldung(pfad, falsch=angegeben is not None))
            return False
        return True

    def _einrichtung_zeigen(self, werte: dict[str, str]) -> None:
        if not self._seite_erlaubt(werte, "/einrichtung"):
            return
        pruefung = getattr(self.server, "pruefung", None) if werte.get("p") else None
        self._senden(200, HTML, seiten.einrichtung(self.z, pruefung, werte.get("m"), werte.get("f")))

    def _anzeige(self, werte: dict[str, str]) -> None:
        if self._seite_erlaubt(werte, "/anzeige"):
            self._senden(200, HTML, seiten.anzeige(self.z.token))

    def _ereignisse(self) -> None:
        """Ereignisstrom für die Anzeige: schickt den Zustand sofort und bei jeder Änderung."""
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Accel-Buffering", "no")  # falls ein nginx davorsteht
        self.send_header("Connection", "close")
        self.close_connection = True
        self.end_headers()
        self.z.anzeige_zaehlen(+1)
        try:
            bekannt = -1
            while not getattr(self.server, "endet", False):
                stand = self.z.stand
                if stand != bekannt:
                    bekannt = stand
                    daten = json.dumps(self.z.status(), ensure_ascii=False, separators=(",", ":"))
                    self.wfile.write(f"data: {daten}\n\n".encode())
                else:
                    self.wfile.write(b": da\n\n")  # hält die Verbindung offen und bemerkt geschlossene Anzeigen
                self.wfile.flush()
                self.z.warten(bekannt, 15.0)
        except OSError:
            pass  # Anzeige geschlossen
        finally:
            self.z.anzeige_zaehlen(-1)


class Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, adresse: tuple[str, int], zustand: Zustand, laut: bool = False):
        super().__init__(adresse, Bearbeiter)
        self.zustand = zustand
        self.laut = laut
        self.pruefung: dict[str, str] | None = None
        self.endet = False

    def beenden(self) -> None:
        self.endet = True
        with self.zustand.geaendert:
            self.zustand.geaendert.notify_all()
        self.shutdown()
        self.server_close()
