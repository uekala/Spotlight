"""Start: python -m spotlight_browser"""
import os
import signal
import threading

from .server import Server
from .zustand import Zustand


def rechte_abgeben(daten: str) -> None:
    """Als root gestartet (üblich im Container): Datenordner übergeben und als einfacher Nutzer weiterlaufen.

    PUID/PGID wie bei vielen Heimserver-Abbildern; Vorgabe 99:100 ist auf Unraid „nobody:users“.
    """
    if os.geteuid() != 0:
        return
    uid, gid = int(os.environ.get("PUID", "99")), int(os.environ.get("PGID", "100"))
    os.makedirs(daten, exist_ok=True)
    for pfad in [daten] + [os.path.join(daten, name) for name in os.listdir(daten) if name.startswith(("spotlight", ".spotlight"))]:
        try:
            os.chown(pfad, uid, gid)
        except OSError as fehler:
            print(f"Besitzer von {pfad} nicht änderbar: {fehler}", flush=True)
    os.setgroups([])
    os.setgid(gid)
    os.setuid(uid)


def umgebung(name: str, vorgabe: str = "") -> str:
    """SPOTLIGHT_<name>; alte Installationen setzen noch BILDFENSTER_<name>."""
    return os.environ.get("SPOTLIGHT_" + name, os.environ.get("BILDFENSTER_" + name, vorgabe))


def main() -> None:
    port = int(umgebung("PORT", "8765"))
    daten = umgebung("DATEN", "/data")
    rechte_abgeben(daten)
    zustand = Zustand(
        datei=os.path.join(daten, "spotlight.json"),
        version=umgebung("VERSION", ""),
        token=umgebung("TOKEN", ""),
    )
    server = Server(("0.0.0.0", port), zustand, laut=umgebung("PROTOKOLL") == "1")
    # docker stop schickt SIGTERM: sauber beenden statt nach zehn Sekunden abgeschossen zu werden
    signal.signal(signal.SIGTERM, lambda *_: threading.Thread(target=server.beenden).start())
    print(f"Spotlight im Browser {zustand.version} läuft auf Port {port}. Einrichtung: http://<Adresse>:{port}/", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
