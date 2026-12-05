#!/usr/bin/env bash
# Probelauf der Testversion in einem laufenden Emulator (oder auf einem per adb verbundenen Gerät):
# installieren, Overlay-Recht geben, Fenster über die HTTP-Steuerung ein- und ausblenden und am
# Bildschirmfoto prüfen, dass die Seite wirklich an der richtigen Stelle zu sehen ist.
# Läuft in der CI (.github/workflows/probelauf.yml).
#
#   bash tools/probelauf.sh <testversion.apk> [Ausgabeordner]
set -euo pipefail

APK="${1:?Pfad zur Testversion (app-debug.apk) fehlt}"
AUS="${2:-probelauf}"
HIER="$(cd "$(dirname "$0")" && pwd)"
PKG="de.uekala.bildfenster.test"
PORT=8765
SEITE_PORT=8099
mkdir -p "$AUS"
WORK="$(mktemp -d)"
ANTWORT="$WORK/antwort.json"

schritt() { echo; echo "== $*"; }

abbruch() {
  echo "::error::Probelauf: $*"
  adb logcat -d -s Spotlight:V AndroidRuntime:E > "$AUS/logcat.txt" 2>/dev/null || true
  tail -n 60 "$AUS/logcat.txt" || true
  adb exec-out screencap -p > "$AUS/fehler.png" 2>/dev/null || true
  exit 1
}

# Ruft die Steuerung auf, legt die Antwort in $ANTWORT ab und gibt den HTTP-Status aus.
steuerung() { : > "$ANTWORT"; curl -s -m 15 -o "$ANTWORT" -w '%{http_code}' "http://127.0.0.1:$PORT/$1" || true; }

# Keine Antwort (000): festhalten, was die App gerade tut. Der Emulator in der CI rechnet ohne
# Grafikkarte und bleibt gelegentlich sekundenlang stehen; ob es das war, zeigt die Wiederholung.
diagnose() {
  echo "--- keine Antwort auf /$1 – Zustand der App:"
  local pid; pid="$(adb shell pidof "$PKG" || true)"
  echo "Prozess: ${pid:-läuft nicht}"
  adb shell uptime || true
  adb shell top -b -n 1 -m 8 2>/dev/null | tail -n 9 || true
  # Warum ein Prozess endete, steht im Ereignisprotokoll (am_kill, am_anr, am_crash, am_proc_died).
  adb logcat -b events -d 2>/dev/null | grep -E "am_kill|am_anr|am_crash|am_proc_died|am_low_memory|am_wtf" | grep -E "bildfenster|webview|sandboxed" | tail -n 20 || true
  adb logcat -d 2>/dev/null | grep -E "bildfenster|Spotlight" | grep -E " [EWF] |died|Kill|ANR|crash|exit" | tail -n 40 || true
  adb logcat -d 2>/dev/null | grep -E "ANR in|FATAL EXCEPTION|Fatal signal|lowmemorykiller: Kill|DEBUG   :" | tail -n 30 || true
  echo "---"
}

erwarte() { # erwarte <Status> <Pfad> [Text, der in der Antwort stehen muss]
  local code; code="$(steuerung "$2")"
  if [[ "$code" == "000" ]]; then
    diagnose "$2"
    # toggle nicht wiederholen: Wäre der erste Aufruf doch angekommen, schaltete der zweite zurück.
    if [[ "$2" != toggle* ]]; then
      sleep 5
      code="$(steuerung "$2")"
      echo "::warning::Probelauf: /$2 antwortete erst beim zweiten Versuch ($code)"
    fi
  fi
  echo "/$2 -> $code $(cat "$ANTWORT" 2>/dev/null || true)"
  [[ "$code" == "$1" ]] || abbruch "/$2 lieferte $code statt $1"
  if [[ -n "${3:-}" ]]; then grep -qF -- "$3" "$ANTWORT" || abbruch "/$2: „$3“ fehlt in der Antwort"; fi
}

# Wartet, bis das Fenster in der Ecke zu sehen (ja) oder verschwunden (nein) ist.
fenster() { # fenster <Ecke> <Breite %> <Höhe %> <ja|nein> <Name fürs Bild>
  local i
  for i in $(seq 1 30); do
    adb exec-out screencap > "$WORK/bild.raw"
    if python3 "$HIER/probelauf_bild.py" "$WORK/bild.raw" "$1" "$2" "$3" "$4"; then
      adb exec-out screencap -p > "$AUS/$5.png"
      return 0
    fi
    sleep 2
  done
  abbruch "Fenster $1 (${2}x${3} %) sollte sichtbar=$4 sein – siehe fehler.png"
}

schritt "Testseite bereitstellen"
printf '%s' '<!doctype html><meta name="viewport" content="width=device-width"><title>Probe</title><body style="margin:0;background:#ff00ff"></body>' > "$WORK/probe.html"
python3 -m http.server "$SEITE_PORT" --directory "$WORK" > /dev/null 2>&1 &
SEITE_PID=$!
trap 'kill "$SEITE_PID" 2>/dev/null || true' EXIT
# 10.0.2.2 ist im Emulator der Rechner, auf dem er läuft
SEITE="http%3A%2F%2F10.0.2.2%3A$SEITE_PORT%2Fprobe.html"
SEITEN_KLAR="http://10.0.2.2:$SEITE_PORT"

schritt "Warten, bis der Emulator zur Ruhe gekommen ist"
# Gleich nach dem Start ist der Emulator noch mit sich selbst beschäftigt (Last über 20). Erst
# anfangen, wenn er zur Ruhe gekommen ist – sonst beendet Android unter der Last auch mal die App.
for i in $(seq 1 30); do
  LAST="$(adb shell cat /proc/loadavg | cut -d' ' -f1 | cut -d. -f1)"
  [[ "${LAST:-99}" -lt 4 ]] && break
  sleep 5
done
echo "Last im Emulator: ${LAST:-?}"

schritt "Bildschirm wie am Fernseher: 1920 x 1080"
adb shell wm size 1920x1080
adb shell wm density 320
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true

schritt "Installieren mit demselben Skript wie am echten Stick"
# Ohne IP-Adresse nimmt das Skript das schon verbundene Gerät; es installiert, gibt das Overlay-Recht,
# öffnet die App und wartet, bis die Steuerung antwortet.
PAKET="$PKG" PORT="$PORT" bash "$HIER/installieren.sh" "$APK" || abbruch "installieren.sh ist fehlgeschlagen"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
erwarte 200 diagnose '"overlay":true'
grep -qE '"sdk":34,.*"ram_total_mb":[0-9]{3,},.*"webview":"[a-z.]+ [0-9.]+".*"starts":1,"restarts":0,' "$ANTWORT" || abbruch "Diagnose unvollständig"
erwarte 200 status
grep -qF '"sources":["YouTube"]' "$ANTWORT" || abbruch "Quellenliste fehlt im Status"
# Neue Installation: nur der Kern und Updates sind an
grep -qF '"features":{"home_assistant":false,"ambilight":false,"site_tweaks":false,"vpn":false,"updates":true}' "$ANTWORT" || abbruch "Funktionsschalter einer neuen Installation falsch"
erwarte 400 "ambilight?value=on" 'ausgeschaltet'
erwarte 400 "feature?value=gibtsnicht:on"
adb exec-out screencap -p > "$AUS/1-einstellungen.png"

schritt "Gefährliche und unbekannte Eingaben werden abgelehnt"
erwarte 400 "url?value=javascript%3Aalert(1)" 'http'
erwarte 400 "url?value=file%3A%2F%2F%2Fsdcard%2Fx.html"
erwarte 400 "source?value=gibt-es-nicht" 'quelle unbekannt'
erwarte 400 "size?value=riesig"
erwarte 400 "opacity?value=5"
erwarte 400 "url?value=%zz"
erwarte 404 "quatsch"
erwarte 200 status

schritt "Seite einblenden: oben rechts, 30 x 35 %"
# Beim ersten Einblenden lädt Android den Browser; dauert das länger, antwortet die App mit 202.
START=$(date +%s)
CODE="$(steuerung "url?value=$SEITE")"
echo "/url -> $CODE $(cat "$ANTWORT") nach $(( $(date +%s) - START )) s"
[[ "$CODE" == "200" || "$CODE" == "202" ]] || abbruch "/url lieferte $CODE"
for i in $(seq 1 30); do
  [[ "$(steuerung status)" == "200" ]] && grep -qF '"visible":true' "$ANTWORT" && break
  sleep 2
done
erwarte 200 status '"visible":true'
fenster "oben rechts" 30 35 ja 2-oben-rechts

schritt "Ecke und Größe wechseln"
erwarte 200 "corner?value=unten%20links"
erwarte 200 "size?value=gro%C3%9F"
erwarte 200 "opacity?value=100"
erwarte 200 status '"corner":"unten links","width":50,"height":50,"opacity":100'
fenster "unten links" 50 50 ja 3-unten-links
# 100 % heißt wirklich deckend – Android 12+ zeigt unberührbare Overlays sonst nur mit 80 %
fenster "unten links" 50 50 deckend 3-unten-links
fenster "oben rechts" 30 35 nein 3-unten-links

schritt "Ausblenden und wieder einblenden"
erwarte 200 hide
erwarte 200 status
fenster "unten links" 50 50 nein 4-ausgeblendet
erwarte 200 toggle
erwarte 200 status '"visible":true'
fenster "unten links" 50 50 ja 5-wieder-da

schritt "Vollbild, Zurück-Taste, Bild im Bild, Aus"
erwarte 400 "mode?value=riesig" 'modus unbekannt'
erwarte 200 "mode?value=vollbild"
erwarte 200 status '"visible":true,"mode":"vollbild"'
fenster vollbild 100 100 deckend 6-vollbild
# Im Vollbild bekommt das Fenster die Fernbedienung: Zurück führt ins Bild im Bild.
adb shell input keyevent KEYCODE_BACK
for i in $(seq 1 10); do
  [[ "$(steuerung status)" == "200" ]] && grep -qF '"mode":"bild im bild"' "$ANTWORT" && break
  sleep 1
done
erwarte 200 status '"mode":"bild im bild"'
fenster "unten links" 50 50 ja 7-zurueck-im-bild
erwarte 200 "size?value=gr%C3%B6%C3%9Fer"
erwarte 200 status '"width":65,"height":65'
erwarte 200 "size?value=kleiner"
erwarte 200 status '"width":50,"height":50'
erwarte 200 "mode?value=aus"
erwarte 200 status '"visible":false,"mode":"aus"'
fenster "unten links" 50 50 nein 8-aus
erwarte 200 "mode?value=pip"
erwarte 200 status '"visible":true,"mode":"bild im bild"'
fenster "unten links" 50 50 ja 9-bild-im-bild

schritt "Automatisch ausblenden nach 6 Sekunden"
erwarte 400 "show?seconds=0" 'seconds'
erwarte 200 "show?seconds=6"
erwarte 200 status '"visible":true'
grep -qE '"hides_in":[1-6],' "$ANTWORT" || abbruch "Restzeit fehlt im Status"
sleep 9
erwarte 200 status '"visible":false,'
erwarte 200 show
erwarte 200 status '"hides_in":0,'

schritt "Einrichtung im Browser"
seite() { # seite <Status> <curl-Argumente…> – Antwort liegt danach in $ANTWORT
  local soll="$1"; shift
  local code; code="$(curl -s -m 15 -o "$ANTWORT" -w '%{http_code}' "$@" || true)"
  [[ "$code" == "$soll" ]] || abbruch "Einrichtung: $* lieferte $code statt $soll"
}
EINR="http://127.0.0.1:$PORT/einrichtung"
seite 303 -H "Accept: text/html" "http://127.0.0.1:$PORT/"
seite 200 "$EINR"
grep -qF 'name="quellen"' "$ANTWORT" || abbruch "Einrichtungsseite ohne Quellenfeld"
# Seite zum Ansehen aufheben (Artefakt) und ins Protokoll legen
cp "$ANTWORT" "$AUS/einrichtung.html"
echo "::group::Einrichtungsseite (base64)"; echo "SEITE-ANFANG"; base64 -w 100 "$ANTWORT"; echo "SEITE-ENDE"; echo "::endgroup::"
grep -qF '<option selected>unten links</option>' "$ANTWORT" || abbruch "Einrichtungsseite zeigt die Ecke nicht"
# über einen fremden Namen (umgebogene Internet-Adresse) gibt es die Seite nicht
seite 403 -H "Host: boese.example.com" "$EINR"
# ein Formular von einer fremden Webseite ändert nichts
seite 403 -H "Origin: https://boese.example" --data-urlencode "aktion=hide" "$EINR"
erwarte 200 status '"visible":true'
# Knopf „Ausblenden“ und Speichern wie aus dem Browser
seite 303 -H "Origin: http://127.0.0.1:$PORT" --data-urlencode "aktion=hide" "$EINR"
erwarte 200 status '"visible":false,'
seite 303 -H "Origin: http://127.0.0.1:$PORT" --data-urlencode "aktion=speichern" \
  --data-urlencode "quellen=Probe = $SEITEN_KLAR/probe.html
Zweite <Quelle> = tower.local" \
  --data-urlencode "ecke=oben links" --data-urlencode "breite=25" --data-urlencode "hoehe=30" \
  --data-urlencode "deckkraft=100" --data-urlencode "token_neu=probe-token" "$EINR"
# ab jetzt gilt das Token – für die Steuerung und für die Seite
erwarte 403 status
erwarte 200 "status?token=probe-token" '"source":"Probe"'
grep -qF '"corner":"oben links","width":25,"height":30,"opacity":100' "$ANTWORT" || abbruch "Gespeicherte Werte fehlen im Status"
grep -qF '"sources":["Probe","Zweite <Quelle>"]' "$ANTWORT" || abbruch "Gespeicherte Quellen fehlen im Status"
seite 200 "$EINR"
grep -qF 'name="token" type="password"' "$ANTWORT" || abbruch "Seite fragt nicht nach dem Token"
seite 403 "$EINR?token=falsch"
seite 200 "$EINR?token=probe-token"
grep -qF 'Zweite &lt;Quelle&gt;' "$ANTWORT" || abbruch "Quellenname ist auf der Seite nicht maskiert"
seite 403 --data-urlencode "aktion=show" "$EINR"
# die gespeicherte Quelle erscheint in der neuen Ecke
seite 303 --data-urlencode "token=probe-token" --data-urlencode "aktion=show" "$EINR"
fenster "oben links" 25 30 deckend 6-eingerichtet
# ungültige Eingabe: nichts wird übernommen
seite 303 --data-urlencode "token=probe-token" --data-urlencode "aktion=speichern" --data-urlencode "quellen=nur text" "$EINR"
erwarte 200 "status?token=probe-token" '"sources":["Probe","Zweite <Quelle>"]'
# Token wieder entfernen, damit der Rest des Probelaufs ohne auskommt
seite 303 --data-urlencode "token=probe-token" --data-urlencode "aktion=speichern" \
  --data-urlencode "quellen=Probe = $SEITEN_KLAR/probe.html" --data-urlencode "token_neu=" "$EINR"
erwarte 200 status '"visible":true'

schritt "Dienst abbrechen: Android startet ihn neu, das Fenster kommt von selbst wieder"
# Stand der Zähler vorher merken. Im Emulator beendet Android die App gelegentlich schon von sich aus,
# wenn kurz nach dem Start die Google-Dienste neu starten („depends on provider … FontsProvider in
# dying proc com.google.android.gms.persistent“) – deshalb zählt der Vergleich, nicht der feste Wert.
zaehler() { grep -oE "\"$1\":[0-9]+" "$ANTWORT" | cut -d: -f2; }
erwarte 200 diagnose
NEUSTARTS_VORHER="$(zaehler restarts)"
adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME > /dev/null
adb shell am kill "$PKG" || true
PID_ALT="$(adb shell pidof "$PKG" || true)"
if [[ -n "$PID_ALT" ]]; then adb shell run-as "$PKG" kill "$PID_ALT" || true; fi
for i in $(seq 1 60); do
  [[ "$(steuerung status)" == "200" ]] && grep -qF '"visible":true' "$ANTWORT" && break
  sleep 2
done
erwarte 200 status '"visible":true'

schritt "Diagnose zählt den Neustart und steht auf der Einrichtungsseite"
erwarte 200 diagnose
NEUSTARTS="$(zaehler restarts)"
echo "Unerwartete Neustarts: vorher $NEUSTARTS_VORHER, jetzt $NEUSTARTS"
[[ "$NEUSTARTS" -gt "$NEUSTARTS_VORHER" ]] || abbruch "Diagnose hat den Neustart nicht gezählt ($NEUSTARTS_VORHER -> $NEUSTARTS)"
seite 200 "$EINR"
grep -qE 'Dienst unerwartet neu gestartet</th><td>[1-9][0-9]*</td>' "$ANTWORT" || abbruch "Diagnose fehlt auf der Einrichtungsseite"

schritt "Ambilight: Farbe des Bildes an ein nachgestelltes Home Assistant"
HA_PORT=8124
HA_LOG="$WORK/ha.jsonl"
: > "$HA_LOG"
python3 "$HIER/probelauf_ha.py" "$HA_PORT" "$HA_LOG" > /dev/null 2>&1 &
HA_PID=$!
trap 'kill "$SEITE_PID" "$HA_PID" 2>/dev/null || true' EXIT
erwarte 200 "feature?value=ambilight:on"
erwarte 200 "feature?value=home_assistant:on"
erwarte 200 status '"ambilight":true'
# ohne Einrichtung lehnt die App ab
erwarte 400 "ambilight?value=on" 'home assistant'
erwarte 400 "ambilight?value=vielleicht"
seite 303 -H "Origin: http://127.0.0.1:$PORT" --data-urlencode "aktion=ambilight_speichern" \
  --data-urlencode "ha_adresse=http://10.0.2.2:$HA_PORT" --data-urlencode "ha_token_neu=ha-probe" \
  --data-urlencode "lichter=light.probe_gruppe" --data-urlencode "helligkeit=70" "$EINR"
seite 200 "$EINR"
grep -qF 'value="light.probe_gruppe"' "$ANTWORT" || abbruch "Ambilight-Licht fehlt auf der Einrichtungsseite"
grep -qF 'ha-probe' "$ANTWORT" && abbruch "Das Token von Home Assistant steht in der Seite"
# Mitlesen ohne Rückfrage erlauben, wie es das Installationsskript macht
adb shell appops set "$PKG" PROJECT_MEDIA allow
CODE="$(steuerung "ambilight?value=on")"
echo "/ambilight?value=on -> $CODE $(cat "$ANTWORT")"
[[ "$CODE" == "200" || "$CODE" == "202" ]] || abbruch "/ambilight lieferte $CODE"
for i in $(seq 1 30); do
  [[ "$(steuerung status)" == "200" ]] && grep -qF '"ambilight_running":true' "$ANTWORT" && grep -qF '"light/turn_on"' "$HA_LOG" 2>/dev/null && break
  sleep 2
done
adb exec-out screencap -p > "$AUS/7-ambilight.png"
echo "::group::Anfragen an Home Assistant"; cat "$HA_LOG"; echo "::endgroup::"
erwarte 200 status '"ambilight":true,"ambilight_running":true'
grep -qF '"scene_id": "spotlight_vorher", "snapshot_entities": ["light.probe_gruppe", "light.probe_1", "light.probe_2"]' "$HA_LOG" || abbruch "Lichtzustand nicht festgehalten"
grep -F '/api/services/light/turn_on' "$HA_LOG" | grep -qE '"entity_id": \["light.probe_gruppe"\], "rgb_color": \[[0-9]+, [0-9]+, [0-9]+\], "brightness_pct": [0-9]+' || abbruch "Keine Farbe an Home Assistant gesendet"
grep -qF '"auth": "Bearer ha-probe"' "$HA_LOG" || abbruch "Token von Home Assistant nicht mitgeschickt"
erwarte 200 diagnose '"ambilight":"'
seite 200 "$EINR"
grep -qF 'class="farbe"' "$ANTWORT" || abbruch "Einrichtungsseite zeigt die Farbe nicht"
erwarte 200 "ambilight?value=off"
for i in $(seq 1 10); do grep -qF '/api/services/scene/turn_on' "$HA_LOG" && break; sleep 1; done
grep -qF '"entity_id": "scene.spotlight_vorher"' "$HA_LOG" || abbruch "Lichtzustand nach dem Ausschalten nicht wiederhergestellt"
erwarte 200 status '"ambilight":false,"ambilight_running":false'

schritt "Update der App: Steuerung startet von selbst wieder"
# adb install -r beendet die App wie ein Update über Obtainium. Danach nichts öffnen – die
# Steuerung muss allein wieder antworten.
# Wie beim Einschalten gilt das nur mit Autostart; das Speichern oben ohne Haken hat ihn abgeschaltet.
seite 303 --data-urlencode "aktion=speichern" --data-urlencode "quellen=Probe = $SEITEN_KLAR/probe.html" \
  --data-urlencode "autostart=on" "$EINR"
adb install -r "$APK" > /dev/null
for i in $(seq 1 30); do
  [[ "$(steuerung status)" == "200" ]] && break
  sleep 2
done
erwarte 200 status

schritt "Aufräumen"
erwarte 200 hide
adb logcat -d -s Spotlight:V AndroidRuntime:E > "$AUS/logcat.txt" || true
# Abstürze anderer Apps im Emulator (Google-Dienste, Gmail) zählen nicht.
if grep -q "Process: de.uekala.bildfenster" "$AUS/logcat.txt"; then abbruch "Absturz im Protokoll – siehe logcat.txt"; fi

echo
echo "Probelauf ok"
echo "::notice::Probelauf im Emulator ok: Steuerung, Einblenden in zwei Ecken, Ausblenden, Wiederherstellen und Ambilight geprüft"
