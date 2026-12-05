#!/usr/bin/env bash
# Startet das Abbild, steuert es über HTTP und prüft, dass Einstellungen einen Neustart überstehen
# und der Dienst im Container nicht als root läuft. Läuft in der CI (.github/workflows/browser.yml).
#
#   bash browser/probelauf.sh <Abbild>
set -euo pipefail

ABBILD="${1:?Name des Abbilds fehlt}"
NAME="spotlight-probe"
PORT=18765
DATEN="$(mktemp -d)"
BASIS="http://127.0.0.1:$PORT"

aufraeumen() { docker rm -f "$NAME" > /dev/null 2>&1 || true; sudo rm -rf "$DATEN" 2>/dev/null || rm -rf "$DATEN" || true; }
trap aufraeumen EXIT
abbruch() { echo "::error::Browser-Fassung: $*"; docker logs "$NAME" 2>&1 | tail -n 30 || true; exit 1; }

starten() {
  docker rm -f "$NAME" > /dev/null 2>&1 || true
  docker run -d --name "$NAME" -p "$PORT:8765" -v "$DATEN:/data" "$@" "$ABBILD" > /dev/null
  for i in $(seq 1 30); do
    curl -fs -m 2 "$BASIS/gesund" > /dev/null && return 0
    sleep 1
  done
  abbruch "Container antwortet nicht"
}

erwarte() { # erwarte <Status> <Pfad> [Text in der Antwort]
  local code; code="$(curl -s -m 10 -o /tmp/antwort -w '%{http_code}' "$BASIS/$2" || true)"
  echo "/$2 -> $code $(head -c 300 /tmp/antwort)"
  [[ "$code" == "$1" ]] || abbruch "/$2 lieferte $code statt $1"
  if [[ -n "${3:-}" ]]; then grep -qF -- "$3" /tmp/antwort || abbruch "/$2: „$3“ fehlt in der Antwort"; fi
}

echo "== Erster Start mit Token aus der Umgebung"
starten -e SPOTLIGHT_TOKEN=probe
erwarte 403 status
erwarte 200 "status?token=probe" '"visible":false'
grep -qE '"version":"[0-9]+\.[0-9]+\.[0-9]+"' /tmp/antwort || abbruch "Version fehlt im Status"
erwarte 200 "show?token=probe"
erwarte 200 "corner?token=probe&value=unten%20links"
erwarte 400 "url?token=probe&value=javascript%3Aalert(1)" 'http'
erwarte 200 "anzeige?token=probe" 'EventSource'
erwarte 200 "einrichtung?token=probe" 'name="quellen"'

echo "== Läuft nicht als root, Einstellungen gehören 99:100"
NUTZER="$(docker exec "$NAME" sh -c 'cat /proc/1/status | grep -E "^Uid:" | awk "{print \$2}"')"
[[ "$NUTZER" == "99" ]] || abbruch "Dienst läuft als Nutzer $NUTZER statt 99"
BESITZER="$(docker exec "$NAME" stat -c '%u:%g %a' /data/spotlight.json)"
[[ "$BESITZER" == "99:100 600" ]] || abbruch "spotlight.json: $BESITZER statt 99:100 600"

echo "== Zustand des Containers"
for i in $(seq 1 20); do
  ZUSTAND="$(docker inspect -f '{{.State.Health.Status}}' "$NAME")"
  [[ "$ZUSTAND" == "healthy" ]] && break
  sleep 2
done
[[ "$ZUSTAND" == "healthy" ]] || abbruch "Container meldet „$ZUSTAND“ statt healthy"

echo "== Neustart ohne Token in der Umgebung: gespeicherte Einstellungen gelten"
starten
erwarte 403 status
erwarte 200 "status?token=probe" '"visible":true'
grep -qF '"corner":"unten links"' /tmp/antwort || abbruch "Ecke hat den Neustart nicht überstanden"

echo "== Sauberes Beenden"
START=$(date +%s)
docker stop "$NAME" > /dev/null
DAUER=$(( $(date +%s) - START ))
[[ "$DAUER" -lt 8 ]] || abbruch "docker stop brauchte $DAUER s – SIGTERM wird nicht behandelt"

echo "Browser-Fassung ok"
