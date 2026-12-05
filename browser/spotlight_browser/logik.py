"""Reine Logik ohne Netz und Dateien – dieselben Regeln wie in der App (Logik.kt)."""
from __future__ import annotations

import re
from urllib.parse import parse_qsl

ECKEN = ["oben rechts", "unten rechts", "unten links", "oben links"]
# Größenstufen: Name, Breite %, Höhe %
GROESSEN = [("klein", 25, 30), ("mittel", 30, 35), ("groß", 40, 45), ("sehr groß", 50, 55)]
MAX_SEKUNDEN = 86_400

_ANDERES_SCHEMA = re.compile(r"^[a-z][a-z0-9+.-]*:(?!\d)")
_IPV4 = re.compile(r"^\d{1,3}(\.\d{1,3}){3}$")
_LOKALE_ENDUNGEN = (".local", ".lan", ".home", ".home.arpa", ".internal", ".localdomain", ".fritz.box")


def adresse(roh: str | None) -> str | None:
    """Macht aus einer Eingabe eine Adresse fürs Fenster oder gibt None zurück.

    Erlaubt sind nur http und https; fehlt das Schema, wird http:// ergänzt.
    """
    text = (roh or "").strip()
    if not text or any(z.isspace() for z in text):
        return None
    klein = text.lower()
    if klein.startswith(("http://", "https://")):
        return text if rechner(text) else None
    if "://" in text or _ANDERES_SCHEMA.search(klein):
        return None
    return "http://" + text


def rechner(adr: str) -> str:
    rest = adr.split("://", 1)[-1].split("/", 1)[0].split("?", 1)[0]
    return rest.rsplit("@", 1)[-1].split(":", 1)[0]


def quellen(text: str) -> list[tuple[str, str]]:
    """Quellenliste, eine pro Zeile: „Name = Adresse“ oder nur eine Adresse."""
    ergebnis = []
    for roh in text.splitlines():
        zeile = roh.strip()
        if not zeile:
            continue
        klein = zeile.lower()
        i = zeile.find("=")
        if klein.startswith(("http://", "https://")):
            adr = adresse(zeile)
            name = rechner(adr) if adr else ""
        elif i < 0:
            adr = adresse(zeile) if ("." in zeile or ":" in zeile) else None
            name = rechner(adr) if adr else ""
        elif i == 0:
            continue
        else:
            adr = adresse(zeile[i + 1:])
            name = zeile[:i].strip()
        if adr:
            ergebnis.append((name, adr))
    return ergebnis


def groesse(wert: str | None) -> tuple[int, int] | None:
    """Größe als Stufe („groß“) oder als „Breite x Höhe“ in Prozent, jeweils 10–90."""
    text = (wert or "").strip().lower()
    for name, b, h in GROESSEN:
        if text in (name, name.replace("ß", "ss")):
            return b, h
    teile = re.split(r"[x×]", text.replace("%", ""))
    if len(teile) != 2:
        return None
    try:
        b, h = int(teile[0].strip()), int(teile[1].strip())
    except ValueError:
        return None
    return (b, h) if 10 <= b <= 90 and 10 <= h <= 90 else None


def sekunden(wert: str | None) -> int | None:
    """Sekunden bis zum automatischen Ausblenden: None = nicht angegeben, -1 = ungültig."""
    text = (wert or "").strip()
    if not text:
        return None
    if not re.fullmatch(r"\d{1,6}", text):
        return -1
    n = int(text)
    return n if 1 <= n <= MAX_SEKUNDEN else -1


def lokaler_host(host: str | None) -> bool:
    """Ob die Kopfzeile „Host“ nach dem eigenen Netz aussieht (Schutz vor DNS-Rebinding)."""
    name = (host or "").strip().lower()
    if name.startswith("["):
        return "]" in name
    name = name.split(":", 1)[0]
    if not name:
        return False
    if _IPV4.match(name):
        return True
    if not re.fullmatch(r"[a-z0-9.-]+", name):
        return False
    return "." not in name or name.endswith(_LOKALE_ENDUNGEN)


def eigener_ursprung(origin: str | None, host: str | None) -> bool:
    """Ob ein Formular von der eigenen Seite kommt (Kopfzeile „Origin“ passt zu „Host“)."""
    o = (origin or "").strip().lower()
    if not o:
        return True
    h = (host or "").strip().lower()
    return bool(h) and "://" in o and o.split("://", 1)[1] == h


def formular(text: str) -> dict[str, str]:
    """Formulardaten oder Adressteil hinter dem Fragezeichen; der erste Wert je Name gilt."""
    werte: dict[str, str] = {}
    for name, wert in parse_qsl(text, keep_blank_values=True, encoding="utf-8", errors="strict"):
        werte.setdefault(name, wert)
    return werte
