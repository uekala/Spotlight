#!/usr/bin/env bash
# Nimmt die Bildschirmfotos fürs README mit der echten App auf (Testversion im Emulator oder auf
# einem per adb verbundenen Gerät). Alle Inhalte sind erfunden: tools/bilder/seiten/.
# Läuft in der CI (.github/workflows/app-bilder.yml).
#
#   bash tools/bilder/aufnehmen.sh <testversion.apk> [Ausgabeordner] [handy-testversion.apk]
set -euo pipefail

APK="${1:?Pfad zur Testversion (app-debug.apk) fehlt}"
AUS="${2:-bilder-aus}"
HANDY_APK="${3:-}"
HIER="$(cd "$(dirname "$0")" && pwd)"
PKG="de.uekala.bildfenster.test"
PORT=8765
SEITE_PORT=8099
SEITEN="http://10.0.2.2:$SEITE_PORT" # 10.0.2.2 ist im Emulator der Rechner, auf dem er läuft
mkdir -p "$AUS"

steuerung() { # steuerung <Befehl> [Wert]
  local code
  local versuch
  for versuch in 1 2; do # der Emulator in der CI bleibt gelegentlich sekundenlang stehen
    code="$(curl -s -m 15 -o /dev/null -w '%{http_code}' -G "http://127.0.0.1:$PORT/$1" --data-urlencode "value=${2:-}" || true)"
    [[ "$code" != "000" ]] && break
    sleep 5
  done
  echo "/$1 ${2:-} -> $code"
  if [[ "$code" != "200" && "$code" != "202" ]]; then
    echo "::error::Bilder: /$1 lieferte $code"
    adb shell pidof "$PKG" || echo "App läuft nicht mehr"
    adb logcat -d -s AndroidRuntime:E ActivityManager:E Spotlight:V chromium:E libc:F DEBUG:F | grep -v "gms" | tail -n 80 || true
    exit 1
  fi
}

foto() { sleep "${2:-8}"; adb exec-out screencap -p > "$AUS/$1.png"; echo "Bild $1.png"; }

python3 -m http.server "$SEITE_PORT" --directory "$HIER/seiten" > /dev/null 2>&1 &
SEITE_PID=$!
trap 'kill "$SEITE_PID" 2>/dev/null || true' EXIT

# Gleich nach dem Start ist der Emulator noch mit sich selbst beschäftigt (Last über 20). Erst
# anfangen, wenn er zur Ruhe gekommen ist – sonst beendet Android unter der Last auch mal die App.
for i in $(seq 1 30); do
  LAST="$(adb shell cat /proc/loadavg | cut -d' ' -f1 | cut -d. -f1)"
  [[ "${LAST:-99}" -lt 4 ]] && break
  sleep 5
done
echo "Last im Emulator: ${LAST:-?}"

adb shell wm size 1920x1080
adb shell wm density 320
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install -r "$APK"
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb forward "tcp:$PORT" "tcp:$PORT"

adb shell am start -W -n "$PKG/de.uekala.spotlight.MainActivity"
for i in $(seq 1 30); do
  [[ "$(curl -s -m 5 -o /dev/null -w '%{http_code}' "http://127.0.0.1:$PORT/status" || true)" == "200" ]] && break
  sleep 1
done
foto einstellungen 4

# Fernsehbild als Kulisse im Vollbild, darüber das Fenster
adb shell am start -W -n "$PKG/de.uekala.spotlight.KulisseActivity" -d "$SEITEN/fernsehen.html"
sleep 10 # der Emulator rechnet ohne Grafikkarte; erst die Kulisse fertig zeichnen lassen
steuerung opacity 100
steuerung size mittel
steuerung corner "oben rechts"
steuerung url "$SEITEN/dashboard.html"
foto fenster-dashboard 10

steuerung size groß
steuerung corner "unten rechts"
steuerung url "$SEITEN/kamera.html"
foto fenster-klingel

steuerung hide

# Einrichtungsseite mit erfundenen Quellen und einem Favoriten; das HTML wird außerhalb des
# Emulators in Handy-Breite zum Bild: node tools/bilder/einrichtung-foto.js <html> <png>.
formular() { curl -s -m 15 -o /dev/null -w "Formular $1 -> %{http_code}\n" "http://127.0.0.1:$PORT/einrichtung" "${@:2}" --data-urlencode "aktion=$1" || true; }
formular speichern --data-urlencode $'quellen=Home Assistant = http://homeassistant.local:8123/dashboard-spotlight/0?kiosk\nJellyfin = https://jellyfin.example.ts.net\nKlingel = camera.klingel' \
  --data-urlencode "ecke=oben rechts" --data-urlencode breite=40 --data-urlencode hoehe=40 --data-urlencode deckkraft=100 --data-urlencode autostart=on
formular favorite_save --data-urlencode "wert=Fußball"
formular favorite_save --data-urlencode "wert=Klingel groß"
curl -s -m 15 "http://127.0.0.1:$PORT/einrichtung" > "$AUS/einrichtung.html"
echo "Einrichtungsseite: $(wc -c < "$AUS/einrichtung.html") Bytes"

# Handy-App: Fernsehbild auf Handy-Hochformat stellen, Adresse des Sticks vorgeben, Foto
if [[ -n "$HANDY_APK" ]]; then
  HPKG="de.uekala.bildfenster.handy.test"
  adb install -r "$HANDY_APK"
  adb shell am force-stop "$HPKG"
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" '<map>' \
    '<string name="unterwegs">127.0.0.1:8765</string>' '<string name="zuletzt">http://127.0.0.1:8765</string>' '</map>' > /tmp/spotlight_handy.xml
  adb push /tmp/spotlight_handy.xml /data/local/tmp/spotlight_handy.xml
  adb shell chmod 644 /data/local/tmp/spotlight_handy.xml
  adb shell run-as "$HPKG" mkdir -p shared_prefs
  adb shell run-as "$HPKG" cp /data/local/tmp/spotlight_handy.xml shared_prefs/spotlight_handy.xml
  steuerung source "Home Assistant"
  steuerung hide
  adb shell wm size 1080x2340
  adb shell wm density 420
  adb shell am start -W -n "$HPKG/de.uekala.spotlight.handy.MainActivity"
  foto handy-app 10
  adb shell wm size reset
  adb shell wm density reset
fi

# Meldet Android „reagiert nicht“, liegt ein Dialog über den Bildern – dann sind sie unbrauchbar.
adb logcat -d -s ActivityManager:E ActivityTaskManager:E InputDispatcher:E WindowManager:E > "$AUS/../anr.txt" 2>/dev/null || true
# (Hänger der Google-Dienste gleich nach dem Start des Emulators zählen nicht, die zeigen keinen Dialog.)
if grep -A 6 "ANR in $PKG" "$AUS/../anr.txt"; then
  echo "::error::Bilder: Android hat „reagiert nicht“ gemeldet – Bilder verwerfen"
  exit 1
fi
