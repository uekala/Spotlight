#!/usr/bin/env bash
# Bringt Spotlight auf einen Stick mit Android TV, Google TV oder Fire OS (macOS, Linux).
# Für Windows gibt es daneben installieren.ps1.
#
#   bash tools/installieren.sh <spotlight-x.y.z.apk> [IP-Adresse des Sticks]
#
# Vorher am Stick die Entwickleroptionen einschalten (Einstellungen → Info → siebenmal auf „Build“)
# und dort das Debugging über Netzwerk bzw. USB. Ohne IP-Adresse nimmt das Skript das Gerät,
# das schon mit adb verbunden ist.
set -euo pipefail

APK="${1:?Pfad zur APK-Datei fehlt – bash tools/installieren.sh spotlight-1.27.0.apk 192.168.178.50}"
IP="${2:-}"
PAKET="${PAKET:-de.uekala.bildfenster}"
PORT="${PORT:-8765}"

command -v adb > /dev/null || { echo "adb fehlt. Die „Android SDK Platform-Tools“ von developer.android.com laden und in den Pfad legen."; exit 1; }
[[ -f "$APK" ]] || { echo "Datei nicht gefunden: $APK"; exit 1; }

if [[ -n "$IP" ]]; then
  echo "== Verbinde mit $IP – am Fernseher die Frage „Debugging zulassen?“ mit „Immer zulassen“ bestätigen"
  adb connect "$IP:5555"
  export ANDROID_SERIAL="$IP:5555"
  for i in $(seq 1 30); do
    [[ "$(adb get-state 2>/dev/null || true)" == "device" ]] && break
    sleep 2
  done
fi
[[ "$(adb get-state 2>/dev/null || true)" == "device" ]] || { echo "Kein Gerät verbunden. IP-Adresse und Debugging am Stick prüfen."; exit 1; }

echo "== Gerät: $(adb shell getprop ro.product.manufacturer | tr -d '\r') $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r')"

echo "== Installiere $(basename "$APK")"
adb install -r "$APK"

echo "== Erlaube das Anzeigen über anderen Apps"
adb shell appops set "$PAKET" SYSTEM_ALERT_WINDOW allow

echo "== Erlaube Ambilight das Mitlesen des Bildes, ohne jedes Mal zu fragen"
adb shell appops set "$PAKET" PROJECT_MEDIA allow || echo "   (geht auf diesem Gerät nicht – dann fragt der Fernseher beim Start von Ambilight)"

echo "== Erlaube Spotlight, eigene Updates zu installieren"
adb shell appops set "$PAKET" REQUEST_INSTALL_PACKAGES allow || true
# Dezent: sehen, ob die Jellyfin-App vorne läuft
adb shell appops set "$PAKET" GET_USAGE_STATS allow || true

echo "== Öffne Spotlight – dabei startet die Steuerung"
adb shell am start -W -n "$PAKET/de.uekala.spotlight.MainActivity" > /dev/null

# Über adb weiterleiten, damit die Prüfung auch ohne IP-Adresse geht
adb forward "tcp:$PORT" "tcp:$PORT" > /dev/null
OK=""
for i in $(seq 1 30); do
  if DIAGNOSE="$(curl -fs -m 5 "http://127.0.0.1:$PORT/diagnose" 2>/dev/null)"; then OK=1; break; fi
  sleep 1
done
if [[ -z "$OK" ]]; then
  echo "Die Steuerung antwortet nicht. Ist in der App ein Token gesetzt, ist das normal – sonst bitte dieses Protokoll ansehen:"
  adb logcat -d -s Spotlight AndroidRuntime | tail -n 40
  exit 1
fi

echo
echo "Fertig. Diagnose des Geräts:"
echo "$DIAGNOSE" | tr ',' '\n' | sed 's/[{}"]//g; s/^/  /'
echo
if [[ -n "$IP" ]]; then
  echo "Jetzt am Handy oder PC öffnen: http://$IP:$PORT/"
else
  echo "Jetzt am Handy oder PC öffnen: http://<IP-Adresse des Sticks>:$PORT/"
fi
