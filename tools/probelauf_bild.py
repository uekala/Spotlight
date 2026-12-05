"""Prüft an einem rohen Bildschirmfoto (adb exec-out screencap), ob das Fenster mit der
magentafarbenen Testseite in der genannten Ecke zu sehen ist.

    python3 probelauf_bild.py <bild.raw> <Ecke oder vollbild> <Breite %> <Höhe %> <ja|nein|deckend>

„deckend“ verlangt zusätzlich die reine Farbe der Testseite, also ein Fenster mit 100 % Deckkraft.
Rückgabe 0, wenn das Bild zur Erwartung passt.
"""
import struct
import sys


def main() -> int:
    pfad, ecke, breite, hoehe, erwartet = sys.argv[1:6]
    daten = open(pfad, "rb").read()
    if len(daten) < 12:
        print("Bildschirmfoto leer")
        return 1
    w, h = struct.unpack_from("<II", daten, 0)
    pixel = daten[len(daten) - w * h * 4:]  # der Kopf davor ist je nach Android-Version 12 oder 16 Bytes lang
    if len(pixel) != w * h * 4:
        print(f"Bildschirmfoto unvollständig ({w} x {h})")
        return 1

    # Dieselbe Rechnung wie in OverlayService.parameter()
    # „vollbild“: das Fenster deckt das ganze Bild, ohne Rand
    rand = 0 if ecke == "vollbild" else int(w * 0.02)
    fb, fh = w * int(breite) // 100, h * int(hoehe) // 100
    links = w - rand - fb if "rechts" in ecke else rand
    oben = rand if "oben" in ecke else h - rand - fh

    def magenta(x: int, y: int) -> bool:
        r, g, b = pixel[(y * w + x) * 4:(y * w + x) * 4 + 3]
        if erwartet == "deckend":
            return r > 245 and g < 10 and b > 245
        return r > 190 and g < 80 and b > 190

    # Fünf Punkte im Fenster: Mitte und nahe den vier Ecken
    punkte = [(links + fb * a // 10, oben + fh * c // 10) for a, c in ((5, 5), (1, 1), (9, 1), (1, 9), (9, 9))]
    treffer = sum(magenta(x, y) for x, y in punkte)
    print(f"{ecke} {breite}x{hoehe} % auf {w} x {h}: {treffer} von {len(punkte)} Punkten zeigen die Testseite")
    return 0 if treffer == (0 if erwartet == "nein" else len(punkte)) else 1


if __name__ == "__main__":
    sys.exit(main())
