<p align="center">
  <img src="docs/logo/spotlight-logo-512.png" alt="Spotlight-Logo: ein Bildschirm mit kleinem Fenster und bunt leuchtendem Rand" width="144">
</p>

<h1 align="center">Spotlight</h1>

<p align="center"><b>Bild im Bild für den Beamer – und das Licht im Raum spielt mit.</b></p>

![Beamerbild mit kleinem Fenster oben rechts, die Deckenlampe leuchtet in der Farbe des Bildes, daneben die Handy-App](docs/bilder/so-sieht-es-aus.png)

Spotlight ist eine App für Google TV, Android TV und Fire TV. Die TV-App läuft wie gewohnt im großen Bild,
darüber liegt ein kleines Fenster mit Home Assistant, Jellyfin, YouTube, einer Kamera oder einer beliebigen Webseite.
Auf Wunsch färbt Spotlight dabei die Lampen im Raum passend zum Bild (Ambilight). Bedient wird alles
vom Handy: mit der eigenen Fernbedienungs-App, im Browser oder aus Home Assistant.

Gedacht für Beamer mit eigenem System (etwa mit VIDAA, Tizen oder webOS): Der Stick hängt am HDMI-Eingang.

_Die Paket-ID `de.uekala.bildfenster` stammt aus der Anfangszeit der App und bleibt, damit Updates ohne Neuinstallation gehen._

**Inhalt:** [Funktionen](#funktionen) · [Schnellstart](#schnellstart) · [Welche Geräte gehen](#welche-geräte-gehen) ·
[Auf den Stick bringen](#auf-den-stick-bringen) · [Handy-App](#fernbedienung-fürs-handy) ·
[Jellyfin über Tailscale](#jellyfin-beim-freund-über-tailscale) · [Updates](#updates) ·
[Beim Einschalten zeigen](#beim-einschalten-zeigen) · [YouTube und Waipu.tv](#youtube-und-waiputv) ·
[Home Assistant](#home-assistant) · [Ambilight](#ambilight) · [Releases](#apk-bauen-und-releases)

## Funktionen

**Fenster**
- Vier Modi: **Bild im Bild** (Fenster in der Ecke), **Dezent** (klein, durchsichtig, abgedunkelt, zum Nebenbei-Schauen beim Film), **Vollbild** (nur das Fenster, z. B. Jellyfin) und **Aus** (Stick ganz normal)
- **Von selbst dezent**, solange die Jellyfin-App läuft; `/peek` zeigt es kurz normal
- Vier Ecken, Größen von klein (30 %) bis sehr groß (65 %) im Seitenverhältnis 16:9 oder frei in Prozent, Deckkraft bis ganz deckend
- Mehrere Quellen, umschaltbar; dazu jeder Link auf Zuruf: Webseiten, **YouTube-Videos und -Playlists** (mit Vor, Zurück, Pause) und **Kameras aus Home Assistant** (`camera.klingel`)
- **Wiederholen**: Videos im Fenster laufen in Schleife
- **Favoriten**: Größe, Ecke, Quelle und Modus unter einem Namen merken und per Knopf zurückholen
- Blendet sich auf Wunsch nach einer Zeit von selbst aus (`seconds=30`), etwa für die Türklingel
- Im Bild im Bild steuert die Fernbedienung weiter die TV-App; im Vollbild bedient sie das Fenster
- **Waipu.tv im Web-Player**: Spotlight gibt sich dort als PC-Browser aus und klickt die Begrüßung „Jetzt fernsehen“ selbst weg
- **Knopf im Fenster drücken** per Aufschrift, für Knöpfe, an die die Fernbedienung nicht herankommt
- **Hinweise im Bild**: kurzer Text oben über allem, etwa „Waschmaschine fertig“ aus Home Assistant
- **Schlaf-Timer**: nach 30, 60 oder 90 Minuten Ambilight und Fenster aus, Home Assistant kann den Beamer gleich mit ausschalten
- **Meldet Störungen**: Lädt das Fenster nicht (etwa weil Tailscale aus ist), erfährt es Home Assistant und die Handy-App

**Nur was du brauchst**
- Home Assistant, Ambilight, Seiten-Anpassungen (Waipu), Tailscale und Updates sind **Funktionen zum Einschalten** (Einrichtungsseite → „Funktionen“ oder `/feature?value=ambilight:on`). Neue Installationen starten nur mit dem Fenster und der Update-Suche

**Ambilight**
- Färbt Lampen aus Home Assistant passend zum Bild, auf Wunsch **links und rechts getrennt** nach Bildhälfte
- Wertet **automatisch das größere Bild** aus (Fenster oder Hintergrund) und weicht aus, wenn eines schwarz ist
- Drei Stile: **ruhig** (Filme), **normal**, **dynamisch** (Musik, Sport); höchste Helligkeit einstellbar
- **Langsame Lampen**: Lampen, die bei schnellen Wechseln flackern (etwa Zigbee-Streifen), folgen immer im ruhigen Tempo, die anderen bleiben schnell
- Stellt beim Ausschalten das Licht wieder her, wie es vorher war, und schaltet sich nach einem Neustart nicht von selbst wieder ein
- Mit Home Assistant leicht **nur im Kino-Modus** zu nutzen, beim normalen Fernsehen bleibt das Licht normal

**Bedienen**
- **Handy-App** als Fernbedienung, mit **Teilen → An Spotlight senden** aus YouTube und dem Browser und einer Schnellkachel „Bild im Bild“
- **QR-Code** am Fernseher öffnet die Einrichtungsseite am Handy
- **Einrichtungsseite** im Browser am Handy oder PC, ohne Tippen mit der Fernbedienung
- **Home Assistant**: alle Befehle per HTTP, Zustand als Sensor, fertiges Dashboard und Schalter
- Unterwegs und beim Freund über **Tailscale**
- Startet nach dem Einschalten von selbst, eigene Kachel „Spotlight ein/aus“, Diagnose für die Fehlersuche

**Von selbst**
- **Updates ohne PC**: Spotlight holt neue Versionen aus den GitHub-Releases, zeigt, was neu ist, und installiert sie selbst, auf Wunsch automatisch. Die Handy-App holt ihre Updates über den Stick
- **Beim Einschalten zeigen**: nach dem Einschalten gleich im Vollbild, als Bild im Bild oder wie zuletzt
- Verbindet Tailscale nach einem Neustart von selbst, wenn eine Quelle darüber läuft

## So sieht es aus

![Fernsehbild mit kleinem Fenster oben rechts, darin ein Dashboard](docs/bilder/fenster-dashboard.png)

*Das Dashboard im kleinen Fenster, während das Fernsehbild weiterläuft.*

![Fernsehbild mit größerem Fenster unten rechts, darin das Bild der Türkamera](docs/bilder/fenster-klingel.png)

*Es klingelt: Home Assistant blendet die Türkamera ein und nach 30 Sekunden wieder aus.*

<p>
  <img src="docs/bilder/einrichtung-im-browser.png" alt="Einrichtungsseite von Spotlight im Browser am Handy" width="300">
  &nbsp;&nbsp;
  <img src="docs/bilder/handy-app.png" alt="Handy-App von Spotlight als Fernbedienung" width="300">
</p>

*Links die Einrichtungsseite im Browser, rechts die Handy-App.*

Die Bildschirmfotos stammen aus der echten App im Emulator, die Inhalte sind erfunden (`tools/bilder/`).
Das Bild ganz oben ist eine Zeichnung.

**Ohne Stick, im Browser:** Dasselbe Fenster gibt es als Webseite aus einem Docker-Container, für PC, Tablet
oder Wandpanel und mit denselben Befehlen – siehe [Spotlight im Browser](browser/README.md).

## Schnellstart

1. Auf dem Stick Entwickleroptionen und Debugging einschalten (siehe [Auf den Stick bringen](#auf-den-stick-bringen)).
2. `spotlight-X.Y.Z.apk` aus dem [neuesten Release](../../releases/latest) laden und mit `adb` installieren:
   ```
   adb connect IP-DES-STICKS:5555
   adb install -r spotlight-X.Y.Z.apk
   adb shell appops set de.uekala.bildfenster SYSTEM_ALERT_WINDOW allow
   adb shell appops set de.uekala.bildfenster PROJECT_MEDIA allow
   adb shell appops set de.uekala.bildfenster REQUEST_INSTALL_PACKAGES allow
   adb shell appops set de.uekala.bildfenster GET_USAGE_STATS allow
   adb shell settings put secure attentive_timeout -1
   adb shell am start -n de.uekala.bildfenster/de.uekala.spotlight.MainActivity
   ```
   Bei Android TV 11 und neuer mit **WLAN-Debugging** steht dort statt `5555` ein wechselnder Port; dann
   jeden Befehl mit `adb -s IP:PORT …` schicken. Die letzte Zeile vor dem Start verhindert, dass der Fernseher
   mitten im Film „Schalten Sie Ihr Gerät aus“ meldet.
3. Beim ersten Start führt ein **Einrichtungs-Assistent** durch vier kurze Schritte, alles mit der Fernbedienung:
   Overlay-Erlaubnis, Quellen (Vorlagen für YouTube, Home Assistant, Jellyfin oder eine eigene Seite),
   welche Funktionen du willst, und ein Token, das die Steuerung im Heimnetz schützt. Am Ende zeigt er einen
   QR-Code: Mit dem Handy scannen, schon ist die Einrichtungsseite offen und das Token eingetragen. Dort verbindet
   **Handy-App mit diesem Stick verbinden** die Handy-App mit einem Tipp. Später startet der Assistent über
   „Einrichtungs-Assistent noch einmal“ in den Einstellungen; wer Spotlight schon nutzte, sieht ihn nicht von selbst.
4. Ab dann braucht es für neue Versionen keinen PC und kein `adb` mehr (siehe [Updates](#updates)).

## APK bauen und Releases

Bei jedem Push auf `main` und in Pull Requests baut GitHub Actions eine **Testversion**
(„Spotlight Test“, `de.uekala.bildfenster.test`, mit Debug-Schlüssel). Du findest sie unter
**Actions → letzter Lauf → Artifacts**. Sie läuft neben der echten App und überschreibt sie nie.
Beide nutzen denselben Steuer-Port, deshalb nicht gleichzeitig laufen lassen.

Ein **Release** entsteht gezielt: `appVersion` in `gradle.properties` erhöhen, Abschnitt im
`CHANGELOG.md` ergänzen, auf `main` bringen und dann **Actions → APK bauen → Run workflow** mit
„Release anlegen“ starten (Branch `main`). Ein gepushter Tag `mobile-vX.Y.Z` geht auch. Die CI signiert beide
APKs (`spotlight-X.Y.Z.apk` für den Stick, `spotlight-handy-X.Y.Z.apk` fürs Handy) mit dem dauerhaften
Schlüssel und hängt sie an das GitHub-Release. Der Stick holt sie sich dann selbst (siehe [Updates](#updates)).

Das Release legt der gemeinsame Workflow `uekala/.github` (`apk-release.yml`) an: erst als Entwurf,
dann APKs anhängen und prüfen, dann veröffentlichen. Neben jeder Stick-APK liegt eine `.sha256`.
**Tags:** Ab 1.30.0 heißen die Tags nach dem gemeinsamen Schema `mobile-vX.Y.Z` (vorher `vX.Y.Z`).
Der eingebaute Updater versteht das ab 1.29.0. Ein Stick mit älterer Version erst auf 1.29.x bringen
(Release `v1.29.0` von Hand installieren), danach geht es wieder von selbst. Das Browser-Abbild
`ghcr.io/uekala/spotlight-browser` bekommt dieselbe Versionsnummer.

Jeder Pull Request läuft außerdem einmal im Android-Emulator (**Probelauf im Emulator**,
`tools/probelauf.sh`): Die Testversion wird installiert, über HTTP gesteuert wie aus Home Assistant
und am Bildschirmfoto geprüft – Fenster in der richtigen Ecke und Größe, ausgeblendet, wieder da.
Die Bilder hängen als Artefakt `probelauf-bilder` am Lauf.

Lokal geht auch `./gradlew assembleDebug` (Android SDK nötig) oder das Projekt in Android Studio öffnen.

## Signatur

Releases signiert ein dauerhafter Schlüssel, der nur in den GitHub-Secrets liegt. Jedes Release
installiert sich deshalb als Update über die vorhandene App. Bis 1.1 war Spotlight nur mit
wechselnden Debug-Schlüsseln gebaut: Beim Umstieg auf 1.2.0 die alte App einmal deinstallieren.

Einrichtung (einmalig, am eigenen Rechner mit JDK und angemeldetem `gh`, im ausgecheckten Repo):

```bash
bash tools/setup-android-signing.sh
```

Das Skript erzeugt den Schlüssel, trägt ihn als Secrets ein (`ANDROID_KEYSTORE_BASE64`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) und den Fingerabdruck als
Variable `ANDROID_SIGNING_CERT_SHA256`. Keystore und Passwort danach in den Passwortmanager und die
Datei vom Rechner löschen.

| Datei | Zweck |
|---|---|
| `tools/signatur.conf` | Repo und, nur bei Schlüsselrotation, der alte Schlüssel |
| `tools/sign-release.sh` | signiert die Release-APK |
| `tools/verify-apk-signature.sh` | prüft Signatur und Fingerabdruck |
| `tools/signatur-probe.sh` | Probelauf mit Wegwerf-Schlüsseln bei jedem Build |
| `tools/setup-android-signing.sh` | einmalige Einrichtung der Secrets |

## Welche Geräte gehen

Spotlight braucht ein Gerät mit Android (ab Version 8), auf dem sich Apps per ADB installieren lassen.

| Gerät | Geht? |
|---|---|
| Google TV und Android TV (Google TV Streamer, Chromecast mit Google TV, Xiaomi TV Stick, Nvidia Shield, waipu.tv-Stick) | ja |
| Fire TV mit Fire OS (Fire TV Stick 4K Plus, 4K Max, Cube und ältere Sticks) | ja |
| Fire TV mit Vega OS (Fire TV Stick 4K Select, Fire TV Stick HD 2. Generation, Fire TV Stick 4K 3. Generation) | nein – dort laufen keine Android-Apps |
| Fernseher und Beamer mit eigenem System (VIDAA, Tizen, webOS) | nein – dafür einen Stick anschließen oder [Spotlight im Browser](browser/README.md) |

Mehr Arbeitsspeicher hilft: Neben der TV-App läuft dauerhaft ein Browserfenster. Mit 2 GB kann es
knapp werden; ob Android die App deshalb beendet, zeigt die Diagnose (siehe unten).

Manche Oberflächen, etwa die des waipu.tv-Sticks, zeigen von Hand installierte Apps nicht an.
Das stört kaum: Das Installationsskript öffnet die App, danach startet sie nach jedem Einschalten
von selbst, und eingerichtet wird sie im Browser am Handy. Am Stick findest du sie sonst unter
Einstellungen → Apps → Spotlight → Öffnen.

## Auf den Stick bringen

1. Auf dem Stick die Entwickleroptionen einschalten:
   - Google TV und Android TV: Einstellungen → System (oder Geräteeinstellungen) → Info, siebenmal auf **Build** drücken.
   - Fire TV: Einstellungen → Mein Fire TV → Info, siebenmal auf den Namen drücken.

   Danach in den Entwickleroptionen das **Debugging** (USB bzw. Netzwerk, bei Fire TV „ADB-Debugging“) einschalten
   und die IP-Adresse des Sticks notieren (Einstellungen → Netzwerk).
2. APK aus dem neuesten Release laden und mit dem Skript installieren. Es verbindet sich, installiert,
   gibt das Overlay-Recht, öffnet die App und zeigt am Ende die Diagnose des Geräts:
   ```
   bash tools/installieren.sh spotlight-X.Y.Z.apk 192.168.178.50
   ```
   Unter Windows:
   ```
   powershell -ExecutionPolicy Bypass -File tools\installieren.ps1 spotlight-X.Y.Z.apk 192.168.178.50
   ```
   Beide brauchen `adb` aus den „Android SDK Platform-Tools“. Beim ersten Verbinden fragt der Stick
   am Bildschirm, ob er den PC zulassen soll.
3. Von Hand geht es auch:
   ```
   adb connect 192.168.178.50:5555
   adb install spotlight-X.Y.Z.apk
   adb shell appops set de.uekala.bildfenster SYSTEM_ALERT_WINDOW allow
   adb shell appops set de.uekala.bildfenster PROJECT_MEDIA allow
   adb shell appops set de.uekala.bildfenster REQUEST_INSTALL_PACKAGES allow
   adb shell appops set de.uekala.bildfenster GET_USAGE_STATS allow
   adb shell am start -n de.uekala.bildfenster/de.uekala.spotlight.MainActivity
   ```
   Das Overlay-Recht hat auf Google TV und vielen Fire-TV-Versionen keinen Dialog, deshalb der Befehl.
   Wer Spotlight nur übers Handy oder Home Assistant bedient, sollte außerdem die Abschaltung ohne
   Tastendruck abstellen. Sonst meldet der Fernseher irgendwann „Schalten Sie Ihr Gerät aus“, auch
   mitten im Video, denn Befehle übers Netz zählen für Android nicht als Tastendruck:
   ```
   adb shell settings put secure attentive_timeout -1
   ```
4. Spotlight öffnen (ab dann ist auch die Steuerung aus Home Assistant erreichbar), unter **Quellen** die Adressen eintragen, dann ganz oben **Fenster zeigen und zurück zur TV-App**.
   Quelle, Position, Größe und Deckkraft wechselst du unter **Fenster** per Knopf – das wirkt sofort. Eigene Prozentwerte, Port und Token stehen unter **Erweitert**.

   ![Einstellungen von Spotlight](docs/bilder/einstellungen.png)

5. Einmal **Bei aktueller Quelle anmelden** für Home Assistant und für Jellyfin.
   Danach ist das kleine Fenster angemeldet.

### Einrichten am Handy oder PC

Sobald Spotlight einmal geöffnet wurde, zeigt die App oben eine Adresse wie `http://192.168.178.50:8765/`
und darunter einen QR-Code: Mit der Handy-Kamera scannen, und die Seite ist offen, das Token gleich dabei.
Im Browser am Handy oder PC (gleiches WLAN) kannst du dort:

- das Fenster zeigen, ausblenden, neu laden, Quelle und Größe wechseln
- die Quellen bequem mit der Tastatur eintragen, dazu Ecke, Größe, Deckkraft, Autostart und Token

Ganz unten steht die **Diagnose**: Android-Version, Arbeitsspeicher, ob das Overlay-Recht da ist,
und Zähler für Neustarts und Ladefehler. Steigt „Dienst unerwartet neu gestartet“, hat Android die
App beendet – meist wegen Speichermangel, manchmal auch, weil die Google-Dienste neu gestartet sind.
Das Fenster kommt danach von selbst wieder. Dieselben Werte gibt es als JSON unter `/diagnose`.

Ist ein Token gesetzt, fragt die Seite danach. Sie funktioniert nur über die IP-Adresse oder einen
Namen aus dem Heimnetz, und Eingaben von fremden Webseiten verwirft sie.
Anmelden bei Home Assistant oder Jellyfin und der Port bleiben in der App am Fernseher.

Tipp: Gib dem Stick in deinem Router eine feste IP, damit Home Assistant ihn immer findet.

## Fernbedienung fürs Handy

Neben der App für den Stick gibt es eine kleine **Handy-App** (Android, Ordner `handy/`). Sie
bedient Spotlight über dieselbe Schnittstelle wie Home Assistant und die Einrichtungsseite:
Modus (Bild im Bild, Vollbild, Aus), Quelle, Link öffnen, Video (Vorheriges, Pause, Weiter, Nächstes),
Wiederholen, Knopf im Fenster drücken, Hinweis zeigen, Größe, Ecke, Ambilight (an/aus, Stil, Helligkeit,
welches Bild es auswertet), Favoriten und was beim Einschalten erscheint. Der Zustand oben aktualisiert sich
alle paar Sekunden, die gerade aktiven Knöpfe sind blau.

- **Teilen**: In YouTube, im Browser oder in einer anderen App auf „Teilen“ tippen und
  **An Spotlight senden** wählen. Der Link läuft dann im Fenster, YouTube-Videos spielen gleich ab.
- **Zu Hause und unterwegs**: Unter „Verbindung“ die Adresse im WLAN (oder **Im WLAN suchen**) und
  die Tailscale-Adresse des Sticks (`100.…`, steht in der Tailscale-App) eintragen. Die App nimmt
  von selbst die Adresse, die antwortet, und merkt sich die zuletzt erreichte.
- Ist auf dem Stick ein Token gesetzt, gehört es ebenfalls unter „Verbindung“.
- **Schneller verbinden**: Auf der Einrichtungsseite des Sticks (am Handy geöffnet, etwa per QR-Code vom
  Fernseher) auf **Handy-App mit diesem Stick verbinden** tippen. Die App übernimmt Adresse und Token selbst.
- **Updates**: „Nach Updates suchen“ fragt über den Stick bei GitHub nach (dafür braucht der Stick
  sein GitHub-Token, siehe [Updates](#updates)) und zeigt, was neu ist. Neue Stick-Version: „Stick auf X
  aktualisieren“. Neue Handy-App: „Handy-App X laden“. Der Stick holt sie von GitHub, das Handy
  lädt sie von ihm (ohne GitHub-Anmeldung) und legt sie in Downloads ab. Dort antippen und installieren.
  Die Handy-App installiert bewusst nicht selbst: Mit dieser Berechtigung sperrte Google Play Protect sie als „schädlich“.
  Mit einem Stick vor 1.14.0 öffnet der Knopf wie früher den Download im Browser.
- **Schnellkachel**: In den Schnelleinstellungen des Handys (herunterwischen, Stift) die Kachel
  **Bild im Bild** hinzufügen. Ein Tipp schaltet das Fenster als Bild im Bild ein oder aus.

Installieren: `spotlight-handy-X.Y.Z.apk` aus dem Release aufs Handy laden und öffnen
(Android fragt einmal, ob der Browser bzw. die Dateien-App Apps installieren darf). Die Testversion
aus einem Pull Request heißt `spotlight-handy-test-…` und läuft neben der echten.

**Obtainium** braucht es seit dem eingebauten Updater (1.13.0) nicht mehr. Wer es weiter nutzt, trägt unter
„Filter für APKs“ `^spotlight-[0-9]` ein, damit der Stick nicht die Handy-App wählt.

## Jellyfin beim Freund (über Tailscale)

Der Stick muss selbst im Tailnet sein, sonst kommt er nicht an den Jellyfin-Server.

1. Die **Tailscale**-App auf dem Stick installieren. Auf Google TV kommt sie aus dem Play Store, auf Fire TV aus dem Amazon Appstore.
   Danach mit deinem Tailscale-Konto anmelden.
2. Dein Freund teilt den Jellyfin-Rechner mit dir (Tailscale-Admin → Machines → Share), falls er das noch nicht getan hat.
3. In der Quellenliste die Tailscale-Adresse eintragen:
   `Jellyfin = http://100.x.y.z:8096` oder den vollen MagicDNS-Namen, z. B. `http://jellyfin-server.tailXXXX.ts.net:8096`.
   Beides steht in der Tailscale-App unter dem geteilten Rechner. Der kurze Name (`http://jellyfin-server:8096`)
   geht bei geteilten Rechnern nicht, Tailscale löst dort nur den vollen Namen auf.
   Gibt dein Freund Jellyfin mit `tailscale serve` frei (oft bei einem eigenen Tailscale-Container für Jellyfin),
   gilt die https-Adresse ohne Port: `Jellyfin = https://jellyfin.tailXXXX.ts.net`. Dann antwortet Port 8096
   nicht (`ERR_CONNECTION_ABORTED`). Am schnellsten probierst du beide Adressen im Browser am Handy mit Tailscale aus.
   Für `.ts.net`-Namen muss in der Tailscale-App am Stick **Use Tailscale DNS** an sein.
4. Einmal in der App am Fernseher **Bei aktueller Quelle anmelden** wählen und dich bei Jellyfin anmelden.
   Das kleine Fenster ist danach angemeldet.
5. Im großen Bild kannst du die normale Jellyfin-App für Android TV nutzen. Sie läuft über dasselbe Tailscale.

Im kleinen Fenster lässt sich Jellyfin nicht direkt bedienen, weil die Fernbedienung bei der TV-App bleibt.
Steuern kannst du es mit der Jellyfin-App auf dem Handy über **Wiedergabe auf…** bzw. **Fernsteuerung**.
Das kleine Fenster taucht dort als eigene Sitzung auf.

**Wenn Jellyfin zu groß ist** und das Menü nicht aufs Bild passt: auf der Einrichtungsseite unter
**Seitengröße** auf `67 %` oder `50 %` stellen (oder `/zoom?value=kleiner`). Die Seite rechnet dann mit einem
breiteren Bildschirm, alles wird kleiner und mehr passt drauf. Spotlight merkt sich das je Seite.
Hilft das allein nicht, in Jellyfin unter **Einstellungen → Anzeige → Anzeigemodus** `Desktop` wählen.
Die Steuerung aus Home Assistant geht weiter über dein Heimnetz. Tailscale stört das nicht.

**Wenn das Fenster schwarz bleibt:** Unten auf der Einrichtungsseite zeigt die Diagnose „VPN aktiv (z. B. Tailscale)“.
Steht dort `nein`, ist Tailscale auf dem Stick aus, und „Letzter Ladefehler“ endet mit
„Tailscale auf dem Stick ist aus“. Tailscale in der App wieder einschalten. Bietet die Tailscale-App
oder Android ein automatisches Verbinden beim Start (Always-on VPN) an, schalte es ein, damit es nach einem
Neustart des Sticks von selbst läuft. Am Fernseher ist die Einstellung oft versteckt, per adb geht es so:
```
adb shell settings put secure always_on_vpn_app com.tailscale.ipn
adb shell settings put secure always_on_vpn_lockdown 0
```
Ab 1.13.2 bittet Spotlight die Tailscale-App außerdem selbst ums Verbinden, wenn eine Quelle über Tailscale
läuft und das VPN aus ist. Das klappt nur, wenn Tailscale angemeldet ist und die VPN-Erlaubnis schon hat.
Das Fenster versucht es alle 15 Sekunden neu.

Die Einrichtungsseite des Sticks erreichst du über Tailscale mit seiner IP: `http://100.x.y.z:8765/`.
Den MagicDNS-Namen des Sticks nimmt sie nicht an. Das schützt vor fremden Webseiten, die sich als Stick ausgeben.

## Updates

Ab 1.13.0 aktualisiert sich Spotlight selbst aus den GitHub-Releases. Auf der Einrichtungsseite unter
**Updates** suchst du per Knopf nach einer neuen Version, siehst, was neu ist, und installierst sie. Aus Home Assistant geht es mit
`befehl: update` (`wert: check` sucht nur). `/status` meldet `update_available`, `update_state` und `update_notes`.

- Solange das Repo privat ist, braucht Spotlight ein GitHub-Token zum Lesen (Fine-grained, nur dieses
  Repo, Berechtigung „Contents: Read-only“). Es kommt unter **Einrichten** ins Feld „GitHub-Token für Updates“.
- Beim ersten Update fragt der Fernseher einmal nach. Danach ist Spotlight selbst der Installierer und
  installiert weitere Updates ohne Rückfrage (Android 12 und neuer).
- Mit „Updates von selbst installieren“ schaut Spotlight alle 6 Stunden nach und installiert, wenn das Fenster
  gerade nicht zu sehen ist und keine Rückfrage nötig ist. Sonst steht die neue Version nur auf der Seite.
- Lässt der Stick das Installieren nicht zu: einmal `adb shell appops set de.uekala.bildfenster REQUEST_INSTALL_PACKAGES allow`.
- Die Handy-App fragt über den Stick mit (Abschnitt **Updates** dort) und lädt eine neue Handy-App im Browser.
- Lief Ambilight vor dem Update, bleibt es danach aus, und das Licht wird zurückgestellt.

## Dezent beim Filmschauen

Läuft ein Film in der Jellyfin-App und Spotlight daneben, stört ein großes, helles Fenster. Im Modus
**Dezent** ist das Fenster kleiner (Standard 20 %), halb durchsichtig und abgedunkelt. Einstellen unter
**Einrichten → Dezent**: Größe, Deckkraft und wie stark es abgedunkelt wird. Abdunkeln hilft mehr als
Deckkraft, denn eine weiße Seite bleibt auch halb durchsichtig ein heller Fleck.

- **Von selbst:** Solange eine eingetragene App vorne läuft (Standard `org.jellyfin.androidtv`), ist das
  Fenster dezent, danach wieder normal. Dafür muss Spotlight sehen dürfen, welche App vorne ist, einmal am PC:
  `adb shell appops set de.uekala.bildfenster GET_USAGE_STATS allow`. Die Einrichtungsseite zeigt unter
  „Dezent“, welche App gerade vorne ist, so findest du Paketnamen weiterer Apps.
- **Von Hand:** Knopf „Dezent“ (Einrichtungsseite, Handy-App, App am Fernseher) oder `/mode?value=dezent`.
- **Kurz zeigen:** `/peek?seconds=15` zeigt das dezente Fenster normal und danach wieder dezent. Eine neue
  Adresse oder Quelle tut das von selbst, etwa wenn Home Assistant beim Klingeln die Kamera öffnet.

## Beim Einschalten zeigen

Unter **Einrichten → Beim Einschalten zeigen** legst du fest, was nach dem Einschalten des Sticks passiert:
nichts (der Stick wie gewohnt), **Vollbild**, **Bild im Bild** oder **wie beim Ausschalten**.
Mit Vollbild liegt Spotlight mit der zuletzt gewählten Quelle über dem Startbildschirm des Sticks, etwa
der waipu.tv-Oberfläche. Zurück auf der Fernbedienung macht daraus das kleine Fenster, die Home-Taste
führt weiter zum Startbildschirm des Sticks. Das gilt nach einem Neustart und beim Aufwachen aus dem Standby.
Aus Home Assistant geht es mit `befehl: start_mode`, `wert: vollbild`.

## YouTube und Waipu.tv

**Im großen Bild** nimmst du einfach die offiziellen Apps auf dem Stick. Das funktioniert immer.

**Im kleinen Fenster:**
- **YouTube** funktioniert. Weil das Fenster keine Eingaben annimmt, schickst du ihm das Video: auf der
  Einrichtungsseite bei **Im Fenster öffnen** den Link einfügen (Teilen → Link kopieren in der YouTube-App),
  oder aus Home Assistant mit `befehl: url`, `wert: "https://youtu.be/VIDEO-ID"`. YouTube-Links werden dabei
  von selbst zum eingebetteten Player, der gleich abspielt. Manche Videos erlauben das Einbetten nicht.
  Für Livestreams nimmst du die Video-ID des Streams.
- **Waipu.tv** läuft im Web-Player (`https://play.waipu.tv`, auf einem Stick mit Android TV 14 getestet).
  Spotlight lässt dafür den Kopierschutz (Widevine) zu und gibt sich bei waipu.tv als PC-Browser aus, weil Waipu
  den Web-Player auf Android-Geräten sonst sperrt. Anmelden einmal über **Bei aktueller Quelle anmelden**.
  Die Begrüßung „Jetzt fernsehen“ klickt Spotlight selbst weg. Ob es auf anderen Sticks geht, hängt an deren
  Kopierschutz; klappt es nicht, läuft Waipu im großen Bild und Home Assistant oder YouTube im kleinen.
  Ambilight sieht bei Waipu nur Schwarz (Kopierschutz), das Licht bleibt dann, wie es ist.
- **Knöpfe im Fenster**, an die die Fernbedienung nicht herankommt, drückst du per Aufschrift: auf der
  Einrichtungsseite unter **Bedienen** oder mit `befehl: click`, `wert: "Jetzt fernsehen"`.

## Home Assistant

`configuration.yaml`:

```yaml
rest_command:
  spotlight:
    url: "http://192.168.178.50:8765/{{ befehl }}?value={{ wert | default('') | urlencode }}&seconds={{ sekunden | default('') }}&token=DEIN_TOKEN"
```

| Befehl | Wert | Wirkung |
|---|---|---|
| `show`, `hide`, `toggle` | – | Fenster ein- oder ausblenden |
| `mode` | `bild im bild`, `vollbild`, `aus` (auch `pip`, `full`, `off`); leer oder `toggle` schaltet reihum | Modus |
| `source` | Name oder Nummer der Quelle | Quelle wechseln und einblenden |
| `next` | – | nächste Quelle |
| `url` | Adresse mit `http://` oder `https://`, YouTube-Link (auch Playlists) oder Kamera (`camera.klingel`) | beliebige Seite zeigen, wird nicht gespeichert |
| `corner` | `oben rechts`, `unten rechts`, `unten links`, `oben links` | Ecke |
| `size` | `klein` (30 %), `mittel` (40 %), `groß` (50 %), `sehr groß` (65 %), `größer`, `kleiner` oder `40x45` (Breite x Höhe in %, 10 bis 90) | Größe, zurück ins Bild im Bild |
| `opacity` | `20` bis `100` | Deckkraft in % |
| `reload` | – | Seite neu laden |
| `ambilight` | `on`, `off` oder `toggle` | Licht passend zum Bild färben (siehe [Ambilight](#ambilight)) |
| `ambilight_source` | `auto`, `fenster`, `hintergrund` | was Ambilight auswertet (Standard: `auto`, das größere Bild) |
| `ambilight_window` | `on`, `off` oder `toggle` | kurz für `ambilight_source` `fenster` bzw. `hintergrund` |
| `ambilight_style` | `ruhig`, `normal`, `dynamisch` | wie lebhaft das Licht folgt |
| `ambilight_brightness` | `5` bis `100` | höchste Helligkeit des Lichts in % |
| `favorite` | Name | gemerkten Favoriten zeigen (Größe, Ecke, Quelle, Modus) |
| `source_save` | Name einer Quelle | die Seite, die gerade im Fenster ist, als feste Adresse dieser Quelle merken (neue Quelle, wenn es sie nicht gibt); Handy-App: lange auf die Quelle drücken |
| `favorite_save`, `favorite_delete` | Name | jetzigen Stand als Favoriten merken bzw. löschen |
| `repeat` | `on`, `off` oder `toggle` | Videos im Fenster in Schleife (YouTube-Links und Videos auf Seiten wie Jellyfin) |
| `video` | `next`, `previous`, `pause`, `play` | YouTube im Fenster: nächstes/vorheriges Video der Playlist, Pause, weiter (`pause`/`play` auch für andere Seiten) |
| `zoom` | `kleiner`, `größer`, `normal`, `anpassen` oder `25` bis `200` (%) | Seitengröße der Seite im Fenster, wie Zoom im Browser; `anpassen` zeigt die Seite in jeder Fenstergröße wie im Vollbild, nur verkleinert (`/status` meldet dann `zoom: 0`); gemerkt je Rechnername |
| `click` | Aufschrift eines Knopfs, z. B. `Jetzt fernsehen`, oder Beschreibung eines Logos | Knopf auf der Seite im Fenster drücken |
| `notify` | Text (bis 200 Zeichen), leer nimmt ihn weg | Hinweis oben im Bild, auch bei Fenster aus; verschwindet nach 10 Sekunden oder `seconds` |
| `sleep` | Minuten (1 bis 600) oder `aus` | Schlaf-Timer: danach Ambilight und Fenster aus, Ereignis `spotlight_sleep` an Home Assistant |
| `start_mode` | `aus`, `bild im bild`, `vollbild`, `zuletzt` | was nach dem Einschalten des Sticks erscheint |
| `update` | `check` (nur suchen) oder `install` | neue Version aus den GitHub-Releases suchen bzw. installieren |
| `status` | – | Zustand als JSON |
| `diagnose` | – | Gerät, Speicher und Zähler als JSON, für die Fehlersuche |

`show`, `toggle`, `source`, `next`, `url`, `mode` und `favorite` nehmen zusätzlich `seconds` (1 bis 86400): Danach blendet
sich das Fenster von selbst aus, auch wenn Home Assistant inzwischen neu startet. Ein neues Einblenden
ohne `seconds` hebt das wieder auf.

Hat ein Befehl geklappt, kommt `{"ok":true}` (beim allerersten Einblenden nach dem Start manchmal
mit Status 202 und dem Hinweis „läuft noch“, weil Android dann erst den Browser lädt). Sonst antwortet die App mit Status 400 und dem Grund,
z. B. `{"ok":false,"fehler":"quelle unbekannt"}` oder `"overlay-berechtigung fehlt"`. Home Assistant
schreibt das dann als Warnung ins Protokoll.

Das Token darf statt in der Adresse auch in der Kopfzeile stehen (`Authorization: Bearer DEIN_TOKEN`),
dann taucht es in keinem Protokoll auf:

```yaml
rest_command:
  spotlight:
    url: "http://192.168.178.50:8765/{{ befehl }}?value={{ wert | default('') | urlencode }}"
    headers:
      authorization: "Bearer DEIN_TOKEN"
```

Ohne Token kann jedes Gerät im Heimnetz das Fenster steuern. Setz eines, wenn im Fenster eine
angemeldete Seite wie Home Assistant läuft.

Beispiel: Hinweis, wenn die Waschmaschine fertig ist (`sekunden` bestimmt hier, wie lange er steht).

```yaml
automation:
  - alias: Waschmaschine fertig im Bild
    triggers:
      - trigger: state
        entity_id: binary_sensor.waschmaschine_laeuft
        to: "off"
    actions:
      - action: rest_command.spotlight
        data: { befehl: notify, wert: "Waschmaschine fertig", sekunden: 20 }
```

Beispiel: Bei Klingeln die Türkamera für 30 Sekunden einblenden.

```yaml
automation:
  - alias: Klingel im Fenster
    triggers:
      - trigger: state
        entity_id: binary_sensor.tuerklingel
        to: "on"
    actions:
      - action: rest_command.spotlight
        data: { befehl: source, wert: "Home Assistant", sekunden: 30 }
```

### Zustand und Schalter

`status` liefert z. B.
`{"visible":true,"source":"Home Assistant","url":"http://…","corner":"oben rechts","width":30,"height":35,"opacity":95,"sources":["Home Assistant","Jellyfin"],"hides_in":0,"version":"1.14.0",…}`.
Dazu kommen unter anderem `mode`, `ambilight`, `ambilight_source`, `ambilight_style`, `repeat`, `zoom`, `favorites`,
`start_mode`, `update_available`, `update_state`, `update_notes`, `sleep_in` (Minuten bis zum Abschalten),
`load_error` (warum die Seite gerade nicht lädt, sonst `null`) und `vpn`. Damit wird das Fenster zu einem Schalter in Home Assistant:

```yaml
rest:
  - resource: "http://192.168.178.50:8765/status?token=DEIN_TOKEN"
    scan_interval: 15
    binary_sensor:
      - name: Spotlight sichtbar
        value_template: "{{ value_json.visible }}"
    sensor:
      - name: Spotlight Quelle
        value_template: "{{ value_json.source }}"

template:
  - switch:
      - name: Spotlight
        state: "{{ is_state('binary_sensor.spotlight_sichtbar', 'on') }}"
        turn_on:
          - action: rest_command.spotlight
            data: { befehl: show }
        turn_off:
          - action: rest_command.spotlight
            data: { befehl: hide }
```

### Ambilight nur im Kino-Modus

Wer Ambilight nur beim Filmabend will und nicht beim normalen Fernsehen, lässt es von Home Assistant schalten:
Ein Skript „Kino“ merkt sich das Licht (`scene.create`), dimmt die übrigen Lampen und schaltet Ambilight an;
„Kino beenden“ schaltet Ambilight aus und stellt die Szene wieder her. Die Automatik am Beamer schaltet
Ambilight beim Einschalten bewusst nicht an und ruft beim Ausschalten „Kino beenden“ auf.

```yaml
script:
  kino:
    sequence:
      - action: scene.create
        data: { scene_id: vor_kino, snapshot_entities: [light.wohnzimmer, light.flur] }
      - action: light.turn_off
        target: { entity_id: light.flur }
      - action: rest_command.spotlight
        data: { befehl: ambilight, wert: "on" }
  kino_beenden:
    sequence:
      - action: rest_command.spotlight
        data: { befehl: ambilight, wert: "off" }
      - delay: 4
      - action: scene.turn_on
        target: { entity_id: scene.vor_kino }
```

Die kurze Pause vor der Szene fängt langsame Lampen ab, die eine letzte Ambilight-Farbe erst spät zeigen.

### Ereignisse von Spotlight

Sind unter **Ambilight** Adresse und Token von Home Assistant eingetragen, meldet Spotlight zwei Ereignisse,
auf die eigene Automationen hören können:

| Ereignis | Wann | Daten |
|---|---|---|
| `spotlight_sleep` | Schlaf-Timer abgelaufen | – |
| `spotlight_load_error` | Seite im Fenster lädt nicht (einmal je Störung) | `error`, `url` |

```yaml
automation:
  - alias: Beamer aus nach Schlaf-Timer
    triggers:
      - trigger: event
        event_type: spotlight_sleep
    actions:
      - action: media_player.turn_off
        target: { entity_id: media_player.beamer }
  - alias: Spotlight-Fenster lädt nicht
    triggers:
      - trigger: event
        event_type: spotlight_load_error
    actions:
      - action: notify.mobile_app_handy
        data:
          title: Spotlight
          message: "Fenster lädt nicht: {{ trigger.event.data.error }}"
```

### Dashboard fürs Fenster

Für Home Assistant eignet sich eine schlanke Dashboard-Ansicht ohne Kopfzeile, z. B. mit `kiosk-mode` aus HACS
und der Adresse `http://homeassistant.local:8123/dashboard-spotlight/0?kiosk`.

## Kamera im Fenster

Eine Kamera aus Home Assistant lässt sich wie eine Seite zeigen: als Quelle (`Klingel = camera.klingel`)
oder per `url` mit `wert: camera.klingel`, gern mit `seconds`, damit sie von selbst wieder verschwindet.
Spotlight holt das Livebild mit Adresse und Token, die unter **Ambilight** eingetragen sind.

## Favoriten

Auf der Einrichtungsseite unter **Favoriten** den jetzigen Stand (Größe, Ecke, Quelle, Bild im Bild oder Vollbild)
unter einem Namen merken. Ein Knopf oder `favorite` mit dem Namen stellt ihn wieder her.

## Ambilight

Spotlight kann ein Licht in Home Assistant passend zum Fernsehbild färben, z. B. das Deckenlicht.
Die App liest dazu das Bild stark verkleinert mit (64 Punkte breit), wertet es mehrmals pro Sekunde aus
und schickt die Farbe per `light.turn_on` an Home Assistant, nur wenn sie sich spürbar geändert hat.
Wie lebhaft, bestimmt der **Stil**: ruhig (alle 1,5 s, weich überblenden, für Filme), normal (alle 0,4 s)
oder dynamisch (alle 0,25 s, für Musik und Sport). Die nächste Farbe geht immer erst, wenn Home Assistant
die letzte angenommen hat, so stauen sich keine Befehle bei den Lampen. Genommen wird die vorherrschende
kräftige Farbe im Bild, nicht der Mittelwert (der wäre fast immer weißlich); hat das Bild kaum Farbe,
leuchtet das Licht neutral.

Manche Lampen vertragen schnelle Wechsel nicht und flackern, etwa Zigbee-Streifen mit schwachem Funk.
Trag sie unter **Langsame Lampen** ein: Sie folgen dem ganzen Bild immer im ruhigen Tempo (höchstens alle 1,5 s,
weich überblenden), gleich welcher Stil gewählt ist. Die übrigen Lampen bleiben bei ihrem Stil. Eine Lampe in
diesem Feld zählt in den anderen Feldern nicht mit.

Ist das Fenster zu sehen, wertet Ambilight **automatisch das Bild aus, das mehr Platz einnimmt**: Ab der halben
Bildfläche (und im Vollbild) das Fenster, sonst das Bild dahinter. Ist das gewählte Bild schwarz (siehe unten,
YouTube-App und kopiergeschützte Videos), nimmt es das andere. Unter **Was Ambilight auswertet** lässt sich
das auch fest auf „Nur das Fenster“ oder „Nur das Bild hinter dem Fenster“ stellen.

Einrichten auf der Einrichtungsseite (`http://IP-des-Sticks:8765/`), Abschnitt **Ambilight**:

1. In Home Assistant unter Profil → Sicherheit ein **langlebiges Zugangstoken** anlegen.
2. Adresse von Home Assistant (am besten mit IP, z. B. `http://192.168.178.20:8123`), das Token und
   das Licht eintragen (z. B. `light.wohnzimmer`, mehrere durch Komma getrennt). Das Licht muss Farbe können.
   Wer mag, verteilt die Lampen auf **links** und **rechts**: Sie folgen dann ihrer Bildhälfte.
3. **Ambilight an**. Fragt der Fernseher „Aufnahme starten?“, mit der Fernbedienung bestätigen.

Beim Einschalten hält Home Assistant den Zustand der Lichter in der Szene `scene.spotlight_vorher`
fest; **Ambilight aus** stellt ihn wieder her und nach 5 Sekunden ein zweites Mal, falls eine langsame Lampe
noch eine letzte Farbe nachgeschoben hat. Lief Ambilight, als die App beendet wurde (Update, Neustart des
Sticks), bleibt es danach aus, und das Licht wird zurückgestellt. Wieder an schaltet es Home Assistant oder du
(etwa nur im [Kino-Modus](#ambilight-nur-im-kino-modus)).

Aus Home Assistant schalten: `rest_command.spotlight` mit `befehl: ambilight` und `wert: "on"` oder `"off"`.

Gut zu wissen:

- **Die YouTube-App des Fernsehers** gibt ihr Bild ebenfalls nicht heraus, sie spielt am Android-Bild
  vorbei. YouTube oder Jellyfin im Spotlight-Fenster gehen dagegen; mit „Automatisch“ folgt das Licht dann
  von selbst dem Fenster, weil das Bild dahinter schwarz ist.
- **Kopiergeschützte Videos** (sehr wahrscheinlich Waipu, Netflix, Prime Video) gibt Android nicht
  heraus, die App sieht dann nur Schwarz. Dann bleibt das Licht, wie es ist. Jellyfin, YouTube,
  Home Assistant und die Oberfläche des Sticks gehen.
- Ohne `adb shell appops set de.uekala.bildfenster PROJECT_MEDIA allow` (machen die Installationsskripte)
  fragt Android bei jedem Start nach der Aufnahme. Startet eine andere App eine Aufnahme oder ein
  Streaming zum Handy, beendet Android das Mitlesen; dann Ambilight wieder einschalten.
- Matter- und Zigbee-Lampen brauchen oft eine Sekunde oder mehr, bis sie eine neue Farbe zeigen. Die App
  wartet darauf nicht; antwortet Home Assistant nicht rasch, lässt sie zwei Sekunden Pause, damit sich
  nichts staut. Die Diagnose zeigt die letzte Antwortzeit (`ambilight_response_ms`).
- Der Stick rechnet dabei kaum: Das Verkleinern übernimmt die Grafik, ausgewertet werden gut 2000 Punkte.
- Braucht Android 10 oder neuer.

## Lizenz

Spotlight ist freie Software unter der [GNU General Public License v3.0](LICENSE): Du darfst es nutzen, verändern und weitergeben; veränderte Fassungen müssen ebenfalls unter der GPL-3.0 stehen und ihren Quelltext offenlegen.
