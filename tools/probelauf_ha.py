"""Nachgestelltes Home Assistant für den Probelauf: nimmt Dienstaufrufe an und schreibt sie
Zeile für Zeile (Pfad, Kopfzeile Authorization, Inhalt) in eine Datei.

    python3 tools/probelauf_ha.py <Port> <Protokolldatei>
"""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1])
PROTOKOLL = sys.argv[2]


class Ha(BaseHTTPRequestHandler):
    def _antwort(self, code, inhalt):
        daten = json.dumps(inhalt).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(daten)))
        self.end_headers()
        self.wfile.write(daten)

    def _merken(self, inhalt):
        with open(PROTOKOLL, "a", encoding="utf-8") as f:
            f.write(json.dumps({"pfad": self.path, "auth": self.headers.get("Authorization"), "inhalt": inhalt}) + "\n")

    def do_GET(self):
        self._merken(None)
        if self.headers.get("Authorization") != "Bearer ha-probe":
            return self._antwort(401, {"message": "unauthorized"})
        if self.path == "/api/states/light.probe_gruppe":
            return self._antwort(200, {"entity_id": "light.probe_gruppe", "state": "on",
                                       "attributes": {"entity_id": ["light.probe_1", "light.probe_2"]}})
        self._antwort(404, {"message": "not found"})

    def do_POST(self):
        laenge = int(self.headers.get("Content-Length") or 0)
        roh = self.rfile.read(laenge).decode()
        try:
            inhalt = json.loads(roh)
        except ValueError:
            inhalt = roh
        self._merken(inhalt)
        if self.headers.get("Authorization") != "Bearer ha-probe":
            return self._antwort(401, {"message": "unauthorized"})
        self._antwort(200, [])

    def log_message(self, *args):
        pass


ThreadingHTTPServer(("0.0.0.0", PORT), Ha).serve_forever()
