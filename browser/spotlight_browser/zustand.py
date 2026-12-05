"""Zustand des Fensters: Einstellungen, Befehle, Speichern in einer Datei."""
from __future__ import annotations

import json
import os
import tempfile
import threading
import time

from . import logik

STANDARD_QUELLEN = (
    "Home Assistant = http://homeassistant.local:8123\n"
    "Unraid = http://tower.local"
)
BEFEHLE = {"show", "hide", "toggle", "reload", "next", "source", "url", "corner", "size", "opacity", "main"}
_MIT_ZEIT = {"show", "toggle", "source", "next", "url"}
_GESPEICHERT = ("quellen_text", "aktiv", "sichtbar", "ecke", "breite", "hoehe", "deckkraft", "token", "hauptbild", "ausblenden_um")


class Zustand:
    """Alles, was die Anzeige wissen muss. Jede Änderung zählt `stand` hoch und weckt die Anzeigen."""

    def __init__(self, datei: str | None = None, version: str = "", token: str = ""):
        self.datei = datei
        self.version = version
        self.quellen_text = STANDARD_QUELLEN
        self.aktiv = 0
        self.sichtbar = False
        self.ecke = logik.ECKEN[0]
        self.breite, self.hoehe = 30, 35
        self.deckkraft = 100
        self.token = token
        self.hauptbild = ""
        self.ausblenden_um = 0.0
        self.url_einmalig: str | None = None  # Adresse aus dem Befehl „url“, wird nicht gespeichert
        self.neu_laden = 0
        self.stand = 0
        self.anzeigen = 0  # wie viele Anzeigen gerade verbunden sind
        self.geaendert = threading.Condition()
        self._uhr: threading.Timer | None = None
        self._laden()
        with self.geaendert:
            rest = self.ausblenden_um - time.time()
            if self.sichtbar and self.ausblenden_um:
                if rest > 0:
                    self._uhr_stellen(rest)
                else:
                    self.sichtbar, self.ausblenden_um = False, 0.0

    # ---- Lesen ----

    def quellen(self) -> list[tuple[str, str]]:
        return logik.quellen(self.quellen_text)

    def aktuelle_quelle(self) -> tuple[str, str] | None:
        q = self.quellen()
        return q[max(0, min(self.aktiv, len(q) - 1))] if q else None

    def status(self) -> dict:
        with self.geaendert:
            aktuell = self.aktuelle_quelle()
            rest = max(0, int(self.ausblenden_um - time.time() + 0.999)) if self.sichtbar and self.ausblenden_um else 0
            return {
                "visible": self.sichtbar,
                "source": aktuell[0] if aktuell else "",
                "url": self.url_einmalig or (aktuell[1] if aktuell else ""),
                "corner": self.ecke,
                "width": self.breite,
                "height": self.hoehe,
                "opacity": self.deckkraft,
                "sources": [name for name, _ in self.quellen()],
                "hides_in": rest,
                "main": self.hauptbild,
                "displays": self.anzeigen,
                "reload": self.neu_laden,
                "version": self.version,
            }

    def warten(self, bekannt: int, hoechstens: float) -> int:
        """Wartet, bis sich der Stand geändert hat (oder die Zeit um ist), und gibt ihn zurück."""
        with self.geaendert:
            if self.stand == bekannt:
                self.geaendert.wait(hoechstens)
            return self.stand

    def anzeige_zaehlen(self, schritt: int) -> None:
        with self.geaendert:
            self.anzeigen = max(0, self.anzeigen + schritt)

    # ---- Befehle ----

    def befehl(self, cmd: str, wert: str | None = None, sekunden: int | None = None) -> str | None:
        """Führt einen Befehl aus. Gibt None zurück, wenn es geklappt hat, sonst den Grund."""
        if sekunden == -1:
            return f"seconds 1 bis {logik.MAX_SEKUNDEN}"
        with self.geaendert:
            grund = self._befehl(cmd, wert)
            if grund is None:
                if cmd in _MIT_ZEIT and self.sichtbar:
                    self._uhr_stoppen()
                    if sekunden:
                        self.ausblenden_um = time.time() + sekunden
                        self._uhr_stellen(sekunden)
                self._melden()
            return grund

    def _befehl(self, cmd: str, wert: str | None) -> str | None:
        if cmd == "show":
            return self._zeigen()
        if cmd == "hide":
            self._ausblenden()
        elif cmd == "toggle":
            if self.sichtbar:
                self._ausblenden()
            else:
                return self._zeigen()
        elif cmd == "reload":
            self.url_einmalig = None
            self.neu_laden += 1
        elif cmd == "next":
            n = len(self.quellen())
            if n:
                self.aktiv = (self.aktiv + 1) % n
            self.url_einmalig = None
            return self._zeigen()
        elif cmd == "source":
            q = self.quellen()
            text = (wert or "").strip()
            idx = int(text) - 1 if text.isdigit() else next((i for i, (n, _) in enumerate(q) if n.lower() == text.lower()), -1)
            if not 0 <= idx < len(q):
                return "quelle unbekannt"
            self.aktiv = idx
            self.url_einmalig = None
            return self._zeigen()
        elif cmd == "url":
            ziel = logik.adresse(wert)
            if not ziel:
                return "nur http- und https-adressen"
            self.url_einmalig = ziel
            self.sichtbar = True
        elif cmd == "main":
            if (wert or "").strip():
                ziel = logik.adresse(wert)
                if not ziel:
                    return "nur http- und https-adressen"
                self.hauptbild = ziel
            else:
                self.hauptbild = ""
        elif cmd == "corner":
            if wert not in logik.ECKEN:
                return "ecke unbekannt"
            self.ecke = wert
        elif cmd == "size":
            g = logik.groesse(wert)
            if not g:
                return "größe unbekannt"
            self.breite, self.hoehe = g
        elif cmd == "opacity":
            text = (wert or "").strip().removesuffix("%").strip()
            if not text.isdigit() or not 20 <= int(text) <= 100:
                return "deckkraft 20 bis 100"
            self.deckkraft = int(text)
        else:
            return "unbekannt"
        return None

    def _zeigen(self) -> str | None:
        if not self.url_einmalig and not self.aktuelle_quelle():
            return "keine quelle eingetragen"
        self.sichtbar = True
        return None

    def _ausblenden(self) -> None:
        self._uhr_stoppen()
        self.sichtbar = False

    def speichern(self, f: dict[str, str]) -> str | None:
        """Übernimmt die Felder der Einrichtungsseite. Erst alles prüfen, dann speichern."""
        with self.geaendert:
            if "quellen" not in f:
                return "quellen fehlen"
            text = f["quellen"].replace("\r\n", "\n").strip()
            if not logik.quellen(text):
                return "keine brauchbare Quelle – eine pro Zeile: Name = Adresse"
            ecke = f.get("ecke", self.ecke)
            if ecke not in logik.ECKEN:
                return "ecke unbekannt"

            def zahl(name: str, von: int, bis: int, alt: int) -> int | None:
                roh = f.get(name, "").strip()
                if not roh:
                    return alt
                return int(roh) if roh.isdigit() and von <= int(roh) <= bis else None

            breite = zahl("breite", 10, 90, self.breite)
            hoehe = zahl("hoehe", 10, 90, self.hoehe)
            deckkraft = zahl("deckkraft", 20, 100, self.deckkraft)
            if breite is None:
                return "breite 10 bis 90"
            if hoehe is None:
                return "höhe 10 bis 90"
            if deckkraft is None:
                return "deckkraft 20 bis 100"
            token = f.get("token_neu", self.token).strip()
            if any(z.isspace() or not z.isprintable() for z in token):
                return "token ohne leerzeichen"
            haupt_roh = f.get("hauptbild", self.hauptbild).strip()
            hauptbild = logik.adresse(haupt_roh) if haupt_roh else ""
            if hauptbild is None:
                return "hauptbild: nur http- und https-adressen"

            self.quellen_text = text
            self.aktiv = max(0, min(self.aktiv, len(self.quellen()) - 1))
            self.ecke, self.breite, self.hoehe, self.deckkraft = ecke, breite, hoehe, deckkraft
            self.token, self.hauptbild = token, hauptbild
            self.url_einmalig = None
            self._melden()
            return None

    # ---- intern ----

    def _melden(self) -> None:
        self.stand += 1
        self._sichern()
        self.geaendert.notify_all()

    def _uhr_stellen(self, sek: float) -> None:
        self._uhr = threading.Timer(sek, self._zeit_um)
        self._uhr.daemon = True
        self._uhr.start()

    def _uhr_stoppen(self) -> None:
        if self._uhr:
            self._uhr.cancel()
            self._uhr = None
        self.ausblenden_um = 0.0

    def _zeit_um(self) -> None:
        with self.geaendert:
            # nur, wenn inzwischen keine neue Zeit gestellt wurde
            if self.sichtbar and self.ausblenden_um and self.ausblenden_um <= time.time() + 0.5:
                self.sichtbar, self.ausblenden_um, self._uhr = False, 0.0, None
                self._melden()

    def _laden(self) -> None:
        if not self.datei or not os.path.exists(self.datei):
            return
        try:
            with open(self.datei, encoding="utf-8") as fh:
                daten = json.load(fh)
        except (OSError, ValueError):
            return  # kaputte Datei: mit den Vorgaben starten, beim nächsten Speichern wird sie ersetzt
        for name in _GESPEICHERT:
            if name in daten and isinstance(daten[name], type(getattr(self, name))):
                setattr(self, name, daten[name])
        if self.ecke not in logik.ECKEN:
            self.ecke = logik.ECKEN[0]

    def _sichern(self) -> None:
        if not self.datei:
            return
        daten = {name: getattr(self, name) for name in _GESPEICHERT}
        ordner = os.path.dirname(self.datei) or "."
        try:
            os.makedirs(ordner, exist_ok=True)
            fd, tmp = tempfile.mkstemp(dir=ordner, prefix=".spotlight-")
            with os.fdopen(fd, "w", encoding="utf-8") as fh:
                json.dump(daten, fh, ensure_ascii=False, indent=1)
            os.chmod(tmp, 0o600)  # enthält das Token
            os.replace(tmp, self.datei)
        except OSError as fehler:
            print(f"Einstellungen nicht gespeichert: {fehler}", flush=True)
