# Änderungen

## 1.30.0

- Releases tragen jetzt den Tag `mobile-vX.Y.Z` (gemeinsames Release-Schema aller eigenen Apps). Sticks und Handy-Apps ab 1.29.0 finden die Updates wie bisher. Ältere Versionen erst von Hand auf 1.29.x bringen

## 1.29.0

- Updates verstehen jetzt auch Release-Tags der Form `mobile-vX.Y.Z` (Stick und Handy-App). Vorbereitung auf das gemeinsame Release-Schema aller eigenen Apps: Ab 1.30.0 heißen die Tags `mobile-vX.Y.Z`. Wer 1.29.0 installiert hat, bekommt danach weiter Updates
- Releases entstehen über den gemeinsamen Workflow in `uekala/.github`: erst als Entwurf, veröffentlicht erst, wenn die APKs dranhängen. Neben der Stick-APK liegt eine `.sha256`
- Repo-Adresse klein geschrieben (`uekala/spotlight`)

## 1.28.1

- Handy-App: Knöpfe, die nur ein Zeichen zeigen (Pfeile, Löschen, Video, Lautstärke), haben für die Sprachausgabe einen Namen.
- Handy-App: Eine neue Rückmeldung ersetzt die vorige. Bei schnellem Tippen stauen sich die Meldungen nicht mehr.

## 1.28.0

- **Einrichtungs-Assistent**: Neue Installationen werden beim ersten Start in vier Schritten durch die Einrichtung geführt – Overlay-Erlaubnis, Quellen aus Vorlagen (YouTube, Home Assistant, Jellyfin, eigene Seite), Funktionen und ein Token für die Steuerung (wird auf Wunsch erzeugt, gut abtippbar). Am Ende ein QR-Code zur Einrichtungsseite am Handy. Wer Spotlight schon nutzt, sieht ihn nicht von selbst; in den Einstellungen startet er über „Einrichtungs-Assistent noch einmal“
- Einrichtungsseite: **Handy-App mit diesem Stick verbinden** öffnet die Handy-App und trägt Adresse und Token ein (Link `spotlight://verbinden`)
- Handy-App: übernimmt diesen Link

## 1.27.1

- Spotlight ist jetzt öffentlich: neues Repo mit frischem Verlauf, Lizenz GPL-3.0. Updates kommen wie bisher von selbst

## 1.27.0

- **Überall Spotlight**: Die letzten Reste des alten Namens „Bildfenster“ sind weg – im Code (Paket `de.uekala.spotlight`), in Protokoll, Benachrichtigung, Skripten, README und in der Browser-Fassung (Abbild `ghcr.io/uekala/spotlight-browser`, Variablen `SPOTLIGHT_…`, alte `BILDFENSTER_…` gehen weiter)
- Die Paket-ID `de.uekala.bildfenster` bleibt, damit Updates ohne Neuinstallation gehen und alle Einstellungen bleiben. `adb shell appops set de.uekala.bildfenster …` gilt also weiter
- Die APK heißt jetzt `spotlight-X.Y.Z.apk`. Releases tragen eine Zeit lang zusätzlich `bildfenster-X.Y.Z.apk`, damit ältere Versionen das Update finden
- Ambilight merkt sich das Licht in Home Assistant jetzt in `scene.spotlight_vorher` (vorher `scene.bildfenster_vorher`)
- Alte Verknüpfungen und Tastenbelegungen (etwa Button Mapper) auf „Spotlight ein/aus“ gehen weiter. Die Schnellkachel „Bild im Bild“ am Handy muss nach dem Update eventuell einmal neu hinzugefügt werden

## 1.26.0

- Handy-App neu sortiert: **Reiter** „Steuern“ (Fenster, Quelle, Ambilight, Fernbedienung, Video, Favoriten), „Mehr“ (Link, Größe, Ecke, Seitengröße, Ambilight-Feinheiten, Schlaf-Timer, Knopf drücken, Hinweis) und „Einrichtung“ (Start, Updates, Verbindung). Das Wichtigste ist ohne Scrollen da
- Handy-App: **Steuerkreuz** (Pfeile, OK, Zurück, Löschen) und **Text ins Fenster tippen**, etwa für Anmeldungen im Vollbild. Neu am Stick: `/key?value=hoch|runter|links|rechts|ok|zurück|löschen` und `/type?value=Text` (auch in Web-Komponenten wie der Anmeldung von Home Assistant)
- **Vor- und Zurückspulen** um 10 Sekunden (`/video?value=forward|rewind`), bei Jellyfin und YouTube im Fenster
- **Lautstärke** des Sticks lauter, leiser, stumm (`/volume`), `/status` meldet `volume` in %
- Handy-App: Seitengröße (kleiner, 100 %, größer, an Fenster anpassen), Schalter „Von selbst dezent“ und „Kino-Automatik“
- Handy-App: Knöpfe **reagieren sofort** (kurzes Vibrieren, leuchten gleich auf), nicht erst nach der Antwort des Sticks
- Handy-App: Im Modus Dezent stand oben fälschlich „Fenster aus“
- Handy-App: **Lange aufs App-Symbol drücken** bietet Bild im Bild, Vollbild, Fenster aus und deine Favoriten direkt an
- Handy-App: Beim ersten Start sucht sie den Stick **von selbst** im WLAN

## 1.25.0

- Neu: **Funktionen ein- und ausschalten**. Home Assistant, Ambilight, Seiten-Anpassungen (Waipu), Tailscale anstoßen und Updates von GitHub lassen sich auf der Einrichtungsseite unter „Funktionen“ oder per `/feature?value=ambilight:on|off` schalten. Abgeschaltete Funktionen verschwinden von der Einrichtungsseite und aus der Handy-App, `/status` meldet sie unter `features`
- **Bestehende Installationen ändern sich nicht**: Beim Update bleiben alle Funktionen an und alle Einstellungen, wie sie waren
- Neue Installationen starten schlank: nur das Fenster und die Update-Suche, als Quelle nur YouTube, nichts von selbst dezent, Updates werden gesucht, aber nicht von selbst installiert
- Kino-Automatik (1.24.0) startet Ambilight nur, wenn die Funktion Ambilight an ist; der Haken steht dann auch nur dort
- Updates: Ist „von selbst installieren“ aus, sucht Spotlight trotzdem alle 6 Stunden und zeigt die neue Version an

## 1.24.0

- Neu: **Kino-Automatik**. Kommt die Jellyfin-App (oder eine andere App aus der Liste unter „Dezent“) nach vorne, startet Ambilight von selbst. Ist sie 20 Sekunden weg, geht Ambilight aus und das Licht zurück. Home Assistant bekommt das Ereignis `spotlight_kino` (`active` true/false), damit kann es z. B. den Raum abdunkeln. Hat man Ambilight von Hand angeschaltet, bleibt es an. Einschalten auf der Einrichtungsseite unter „Dezent“ oder mit `/ambilight_auto?value=on`, `/status` meldet `ambilight_auto`. Braucht einmal `adb shell appops set de.uekala.bildfenster GET_USAGE_STATS allow`
- Ambilight im Kino: **Schwarze Balken** bei Breitwandfilmen (21:9) und alten Filmen (4:3) zählen nicht mehr mit. Das Licht ist dadurch so hell wie das eigentliche Bild, und dunkle Szenen gelten nicht zu früh als schwarz
- Ambilight aus: Das Licht geht in 3 Sekunden **sanft zurück** in den Zustand von vorher, statt schlagartig
- Fernseher/Beamer: Das Fenster hat im Bild im Bild und dezent **runde Ecken**, im Vollbild bleibt es randlos
- Fenster und Hinweis-Banner **blenden sanft ein und aus**, statt plötzlich ins Bild zu springen
- Antwortet eine Seite nicht (Jellyfin, Home Assistant startet), zeigt das Fenster statt der grellen weißen Fehlerseite von Chrome eine **ruhige dunkle Seite**: wer nicht antwortet, ob Tailscale auf dem Stick aus ist, und dass Spotlight es alle 15 Sekunden neu versucht

## 1.23.1

- „An Fenster anpassen“ im Modus Dezent: Bei sehr kleinem Fenster rechnet die Seite mit einer etwas schmaleren Breite, statt dass ein Rand abgeschnitten wird. Nach dem Umrechnen zeigt das kleine Fenster immer den Anfang der Seite
- `/status` meldet `mode: dezent` auch, wenn Spotlight von selbst dezent ist (Film-App vorne). Damit kann ein Home-Assistant-Dashboard im dezenten Fenster eine eigene, groß lesbare Ansicht zeigen

## 1.23.0

- **Fernbedienung erreicht jeden Knopf** im Vollbild und beim Anmelden, auch Knöpfe in Web-Komponenten wie „Anmelden“ bei Home Assistant. Spotlight sucht in Pfeilrichtung das nächste bedienbare Element. Seiten mit eigener Fernbedienungs-Steuerung (Jellyfin, Waipu) bleiben, wie sie sind
- Neu: Seitengröße **An Fenster anpassen** (`/zoom?value=anpassen`). Die Seite rechnet immer mit dem ganzen Bildschirm und wird auf das Fenster verkleinert: Ein Dashboard sieht im Bild im Bild und dezent aus wie ein kleines Vollbild, statt sich auf Handy-Breite umzubauen. Gemerkt je Seite
- Neu: **Seite als Quelle merken**. In der Handy-App lange auf eine Quelle drücken: Die Seite, die gerade im Fenster ist (etwa ein bestimmtes Home-Assistant-Dashboard), wird ihre feste Adresse, samt Pfad. Ein Druck auf die Quelle öffnet dann direkt diese Seite. Befehl `/source_save?value=Name`, fehlt die Quelle, kommt sie dazu
- „Link im Fenster öffnen“ nimmt auch eine Zeile aus der Quellenliste wie `Home Assistant = https://…`
- **Anmeldungen bleiben**: Spotlight schreibt Cookies nach jedem Laden, beim Ausblenden und vor einem Update sofort auf den Speicher, statt es Android zu überlassen. Ein Update oder Neustart kurz nach dem Anmelden meldete sonst manchmal wieder ab. Cookies von Anmeldediensten anderer Adressen (etwa bei Waipu) werden jetzt auch angenommen

## 1.22.0

- Neu: **Langsame Lampen** für Ambilight. Lampen, die bei schnellen Wechseln flackern (etwa ein Zigbee-Streifen in der Küche), folgen dem Bild immer im ruhigen Tempo, die übrigen Lampen bleiben bei ihrem Stil, z. B. normal oder dynamisch. Auf der Einrichtungsseite unter „Ambilight“ im Feld „Langsame Lampen“ eintragen

## 1.21.0

- Neu: **Schlaf-Timer**. `/sleep?value=60` schaltet nach 60 Minuten Ambilight (Licht zurück) und das Fenster aus und meldet `spotlight_sleep` an Home Assistant, etwa um den Beamer auszuschalten. Eine Minute vorher erscheint ein Hinweis. `aus` bricht ab, `/status` meldet `sleep_in`. Knöpfe auf der Einrichtungsseite und in der Handy-App
- Neu: **Warnung, wenn das Fenster nicht lädt**. `/status` meldet `load_error` (Grund, solange das Fenster zu sehen ist und nicht lädt) und `vpn`. Beim ersten Fehlschlag bekommt Home Assistant das Ereignis `spotlight_load_error` mit Grund und Adresse. Die Handy-App zeigt den Grund rot an
- „Knopf im Fenster drücken“ findet jetzt auch Kacheln ohne Text, die nur ein Logo mit Beschreibung tragen (alt-Text, aria-label, title). Bei Waipu lässt sich damit vielleicht der Sender per Name wechseln, ungetestet
- Ereignisse an Home Assistant nutzen Adresse und Token aus dem Abschnitt Ambilight

## 1.20.0

- Handy-App: Google Play Protect sperrte die Handy-App als „schädliche App“. Auslöser war die Berechtigung, selbst Apps zu installieren (seit 1.14.0 fürs Update über den Stick). Die ist wieder raus: Die neue Handy-App landet jetzt in **Downloads**, antippen und installieren
- Stick-App unverändert

## 1.16.0

- Neu: Modus **Dezent** zum Nebenbei-Schauen, während ein Film läuft. Das Fenster wird kleiner (20 %), halb durchsichtig und **abgedunkelt**, damit eine helle Seite nicht als heller Fleck im dunklen Film steht. Größe, Deckkraft und Abdunkeln stellst du auf der Einrichtungsseite unter „Dezent“ ein
- **Von selbst dezent**, solange die Jellyfin-App (oder eine andere eingetragene App) vorne läuft, danach wieder normal. Dafür einmal am PC `adb shell appops set de.uekala.bildfenster GET_USAGE_STATS allow`
- **Kurz zeigen**: `/peek` zeigt das dezente Fenster 10 Sekunden normal (`&seconds=30` für länger), ist es aus, blendet es sich so lange ein. Eine neue Adresse oder Quelle (etwa die Kamera, wenn es klingelt) zeigt das dezente Fenster ebenfalls kurz normal
- API: `/mode?value=dezent`, `/subtle?value=on|off|toggle`, `/subtle_auto?value=on|off`, `/peek`; `/status` meldet `subtle`, `subtle_auto`, `subtle_size`, `subtle_opacity`, `subtle_dim`, `foreground_app`
- Handy-App: Knöpfe **Dezent** und **Kurz zeigen**, „Beim Einschalten zeigen“ kennt Dezent

## 1.15.1

- Auswahlfelder im Fenster lassen sich wieder aufklappen, z. B. bei Jellyfin Version, Audio und Untertitel. Android kann ihre Liste in einem Fenster über anderen Apps nicht zeigen. Spotlight zeigt deshalb eine eigene Liste: mit OK öffnen, mit den Pfeiltasten wählen, mit OK übernehmen, mit Zurück schließen

## 1.15.0

- Neu: **Seitengröße** für die Seite im Fenster, wie Zoom im Browser. Ist Jellyfin zu groß und passt das Menü nicht aufs Bild, auf der Einrichtungsseite auf 67 % oder 50 % stellen. Die Seite rechnet dann mit einem breiteren Bildschirm, alles wird kleiner und mehr passt drauf. Spotlight merkt sich das je Seite (Rechnername) und passt es beim Wechsel zwischen Bild im Bild und Vollbild an
- API: `/zoom?value=kleiner|größer|normal|67`, `/status` meldet `zoom`

## 1.14.0

- Neu: **Hinweis im Bild**. `/notify?value=Waschmaschine fertig` zeigt den Text oben in der Mitte über allem, auch wenn das Fenster aus ist, und blendet ihn nach 10 Sekunden aus (`&seconds=30` für länger). Auch auf der Einrichtungsseite und in der Handy-App
- Neu: **QR-Code** in der App am Fernseher. Mit der Handy-Kamera scannen öffnet die Einrichtungsseite, mit Token
- Update-Hinweis zeigt die **Neuerungen** der neuen Version, auf der Einrichtungsseite, in der Handy-App und per `/status` (`update_notes`)
- Handy-App: **Update über den Stick**. Der Stick holt die neue Handy-App mit seinem GitHub-Token (`/handy_apk`), das Handy lädt sie von ihm und installiert sie. Keine Anmeldung bei GitHub mehr nötig. Beim ersten Mal fragt Android, ob Spotlight Apps installieren darf
- Handy-App: neue Knöpfe für **Video** (Vorheriges, Pause, Weiter, Nächstes), **Knopf im Fenster drücken**, **Hinweis zeigen**, **was Ambilight auswertet** (Automatisch, Fenster, Hintergrund) und **Beim Einschalten zeigen**
- Handy-App: **Schnellkachel „Bild im Bild“** für die Schnelleinstellungen des Handys, schaltet das Fenster ohne die App zu öffnen

## 1.13.5

- Ambilight schaltet sich nach einem Neustart der App (Update, Neustart des Sticks) nicht mehr von selbst ein. Stattdessen stellt Spotlight das Licht zurück, wie es vor Ambilight war. Bisher blieb sonst die letzte Farbe stehen und wurde beim nächsten Start als „vorher“ gemerkt
- Beim Ausschalten von Ambilight stellt Spotlight das Licht nach 5 Sekunden ein zweites Mal zurück. Langsame Lampen führten eine letzte Farbe manchmal erst nach der Szene aus, dann blieb das Licht bunt

## 1.13.4

- Handy-App: **Logo** oben neben „Spotlight“
- Handy-App: „Im WLAN suchen“ meldete „anderes WLAN“, obwohl der Stick erreichbar war (Handy und Stick in zwei verschiedenen Heimnetzen, die der Router verbindet). Die Suche fragt jetzt zuerst die gespeicherte Adresse; antwortet der Stick dort, ist alles in Ordnung
- Stick-App unverändert

## 1.13.3

- Handy-App: neuer Abschnitt **Updates**. „Nach Updates suchen“ lässt den Stick bei GitHub nachsehen (`/update?value=check`). Gibt es eine neue Version, erscheint „Stick auf X aktualisieren“, und der Stick installiert sie selbst
- Handy-App: Ist eine neuere Handy-App da, erscheint „Handy-App X laden“. Der Knopf öffnet den Download im Browser (bei GitHub angemeldet sein), danach die Datei öffnen und installieren
- Stick-App unverändert

## 1.13.2

- Tailscale nach einem Neustart: Läuft eine Quelle über Tailscale (etwa Jellyfin unter `*.ts.net`) und ist das VPN aus, bittet Spotlight die Tailscale-App beim Einschalten und bei jedem Ladeversuch, sich zu verbinden. Dauerhaft sicherer bleibt „Immer aktives VPN“ für Tailscale (siehe README)

## 1.13.1

- Waipu: Den Begrüßungsknopf „Jetzt fernsehen“ im Web-Player erreichte die Fernbedienung nicht. Spotlight klickt ihn jetzt selbst weg
- Neu: **Knopf im Fenster drücken** per Aufschrift, für Knöpfe, an die die Fernbedienung nicht herankommt. Auf der Einrichtungsseite unter „Bedienen“ und per `/click?value=Jetzt fernsehen`

## 1.13.0

- **Updates ohne PC**: Spotlight sucht neue Versionen in den GitHub-Releases und installiert sie selbst. Knöpfe „Nach Update suchen“ und „Jetzt installieren“ auf der Einrichtungsseite, `/update` (`check` oder `install`) für Home Assistant und die Handy-App, `/status` meldet `update_available` und `update_state`
- Alle 6 Stunden schaut Spotlight selbst nach und installiert, wenn das Fenster nicht zu sehen ist und Android nicht nachfragen muss. Abschaltbar unter „Einrichten“
- Für das private Repo ein Feld „GitHub-Token für Updates“ (wird nie angezeigt)
- Das erste Update muss man am Fernseher einmal bestätigen, danach geht es ohne Rückfrage. Die Installationsskripte erlauben das Installieren gleich mit

## 1.12.1

- Waipu: Der Web-Player meldete im Fenster „nur für Internet-Browser von PCs, Macs oder Tablets“. Für Seiten von waipu.tv gibt sich das Fenster (und „Bei aktueller Quelle anmelden“) jetzt als Chrome unter Windows aus. Ob Waipu danach auch abspielt, hängt am Kopierschutz des Sticks und lässt sich nur am Gerät prüfen

## 1.12.0

- **Beim Einschalten zeigen**: Spotlight kann gleich nach dem Einschalten des Sticks im Vollbild oder als Bild im Bild erscheinen, mit der zuletzt gewählten Quelle, oder so wie beim Ausschalten. Das gilt nach einem Neustart und beim Aufwachen aus dem Standby. Einstellbar auf der Einrichtungsseite unter „Einrichten“ und per `/start_mode?value=aus|bild im bild|vollbild|zuletzt`. Standard bleibt „nichts“, wie bisher
- `/status` meldet `start_mode`

## 1.11.1

- Neues **Logo und App-Icon**: ein Bildfenster mit bunt leuchtendem Rand (Ambilight). Auf dem Stick als Icon und als breites Banner im Android-TV-Startbildschirm, in der Handy-App als Icon und auf der Einrichtungsseite neben der Überschrift und im Browser-Tab
- README erneuert: Logo, Übersicht aller Funktionen, Schnellstart und neue Bilder von Einrichtungsseite und Handy-App
- Sonst keine Änderungen an den Apps

## 1.11.0

- Ambilight folgt **automatisch dem größeren Bild**: Nimmt das Fenster mindestens die Hälfte des Bildes ein (oder im Vollbild), zählt das Fenster, sonst das Bild dahinter. Ist das gewählte Bild schwarz, etwa bei der YouTube-App des Fernsehers oder Waipu, nimmt Ambilight das andere. Einstellbar unter „Was Ambilight auswertet“ und per `/ambilight_source` (`auto`, `fenster`, `hintergrund`). Wer bisher „Nur das Fenster auswerten“ angehakt hatte, behält das
- **YouTube-Playlists** im Fenster: Links mit `list=` (Playlist-Seite, Video aus einer Playlist, Teilen-Link) spielen die ganze Liste nacheinander ab, mit „Wiederholen“ von vorn. Neu dazu die Knöpfe Vorheriges, Pause, Weiter und Nächstes, auch per `/video?value=next|previous|pause|play`
- `/status` meldet `ambilight_source`
- Solange das Fenster zu sehen ist, hält es den Bildschirm wach. Gegen „Schalten Sie Ihr Gerät aus“ nach längerer Zeit ohne Tastendruck hilft das nicht, weil Android Befehle übers Netz nicht als Tastendruck zählt und Apps das nicht zurücksetzen dürfen. Die Diagnose zeigt jetzt, nach wie vielen Minuten der Stick abschaltet, und nennt den adb-Befehl zum Abstellen

## 1.10.2

- Handy-App: „Im WLAN suchen“ nahm manchmal eine falsche Adresse des Handys (etwa 10.x statt 192.168.x) und suchte dann im falschen Netz. Jetzt durchsucht sie alle WLAN-Netze des Handys, 192.168.x zuerst, und ignoriert Mobilfunk und VPN
- Handy-App: Ist das Handy in einem anderen WLAN als der Stick (etwa 192.168.1.x statt 192.168.178.x), sagt die Suche das deutlich. Unter dem Knopf stehen zur Fehlersuche alle Netze des Handys
- Handy-App: Befehle an die Adresse im WLAN gehen direkt übers WLAN, damit Tailscale sie nicht umleitet; sonst wie bisher über Tailscale
- Die App auf dem Stick ist unverändert

## 1.10.1

- Handy-App: Nicht ausgewählte Knöpfe waren auf manchen Handys weiß mit weißer Schrift und damit unlesbar. Alle Knöpfe haben jetzt eine eigene dunkle Fläche, ausgewählte sind blau
- Handy-App: „Im WLAN suchen“ geht direkt übers WLAN, auch wenn Tailscale gerade den Verkehr umleitet, zeigt unter dem Knopf, welches Netz durchsucht wurde, und speichert den Fund gleich
- Die App auf dem Stick ist unverändert

## 1.10.0

- Neu: **Fernbedienung fürs Handy** (eigene App `spotlight-handy-X.Y.Z.apk` im Release). Sie bedient Modus, Quelle, Link, Wiederholen, Größe, Ecke, Ambilight und Favoriten und zeigt den aktuellen Zustand
- Links aus YouTube, dem Browser und anderen Apps per **Teilen → An Spotlight senden** direkt ins Fenster
- Die Handy-App findet den Stick im WLAN von selbst und wechselt unterwegs auf die Tailscale-Adresse
- Die App auf dem Stick ist unverändert. Wer Obtainium nutzt: Filter `bildfenster-` setzen, weil das Release jetzt zwei APKs hat

## 1.9.0

- Ambilight-Stil wählbar: **ruhig** (Filme), **normal** oder **dynamisch** (Musik, Sport). Er wirkt sofort, auch per `/ambilight_style`. Die höchste Helligkeit lässt sich ebenfalls ohne Neustart ändern (`/ambilight_brightness`)
- Lampen nach Bildhälften: Lampen links folgen der linken, Lampen rechts der rechten Bildhälfte
- **Favoriten**: Größe, Ecke, Quelle und Modus unter einem Namen merken und per Knopf oder `/favorite` zurückholen
- **Kameras aus Home Assistant** als Quelle (`Klingel = camera.klingel`) oder per `/url?value=camera.klingel`, etwa für die Türklingel
- **Wiederholen**: Knopf auf der Einrichtungsseite und `/repeat` lassen Videos im Fenster in Schleife laufen, YouTube-Links ebenso wie Videos auf Seiten wie Jellyfin
- `/status` meldet zusätzlich `repeat`, `ambilight_style`, `ambilight_brightness` und `favorites`

## 1.8.1

- Ambilight reagiert schneller: Das Bild wird fünfmal pro Sekunde ausgewertet statt zweimal, eine neue Farbe geht frühestens nach 0,4 statt 0,8 Sekunden raus, und das Licht blendet in 0,3 statt 0,5 Sekunden über. Antwortet Home Assistant langsamer, wartet die App wie bisher auf die Antwort, damit sich keine Befehle stauen

## 1.8.0

- Die App heißt jetzt **Spotlight** (früher Bildfenster): auf dem Stick, in der Benachrichtigung, auf der Einrichtungsseite und in der README. Paket-ID, Steuerbefehle und Dateinamen bleiben gleich, das Update installiert sich also über die alte App, und Home Assistant muss nichts ändern

## 1.7.5

- Ambilight: Aus „Bildfenster mitzählen“ wird **Nur das Bildfenster auswerten**. Mit dem Haken bestimmt nur das Video im Bildfenster die Farbe. Bisher zählte auch alles dahinter mit, und eine große einfarbige Fläche (etwa die Startseite des Sticks) überstimmte das Video
- Drei Modi, umschaltbar auf der Einrichtungsseite, in der App und per `/mode`: **Bild im Bild**, **Vollbild** (das Fenster über das ganze Bild, die Fernbedienung bedient es, „Zurück“ führt wieder ins Bild im Bild) und **Aus** (Stick ganz normal)
- Größere Größenstufen mit dem Seitenverhältnis des Bildes (16:9 bei 1920x1080): klein 30 %, mittel 40 %, groß 50 %, sehr groß 65 %. Dazu Knöpfe „kleiner“ und „größer“ (`/size?value=größer`)
- `/status` meldet `mode` und `ambilight_window_only`, neuer Befehl `/ambilight_window`

## 1.7.4

- Einrichtungsseite: Feld **Im Bildfenster öffnen** für eine Adresse oder einen YouTube-Link. YouTube-Links (Teilen-Link, Watch-, Shorts- und Live-Seiten) werden beim Öffnen – auch mit `url?value=…` – zum eingebetteten Player, der gleich abspielt. So läuft ein Video im Bildfenster, obwohl das Fenster keine Eingaben annimmt, und Ambilight kann ihm folgen
- YouTube im Bildfenster: Der eingebettete Player meldete „Fehler 153“, weil YouTube eingebettete Videos nur mit Angabe der einbettenden Seite abspielt. Die App lädt den Player jetzt in einer eigenen kleinen Seite, die diese Angabe mitschickt

## 1.7.3

- Ambilight: Ein fast schwarzes Bild mit nur ein paar hellen Punkten (etwa der Rand des Bildfensters neben einem kopiergeschützten oder am System vorbei abgespielten Video) zählt jetzt als schwarz. Bisher wechselte das Licht dann grundlos zwischen Weiß und Lila. Um das Bildfenster herum bleibt außerdem ein Punkt Abstand
- Ambilight: Die Einrichtungsseite zeigt ein grobes Abbild dessen, was Ambilight vom Fernsehbild sieht, und zählt ausgewertete und schwarze Bilder. Die Diagnose nennt sie als `ambilight_frames`. So sieht man, ob ein Video überhaupt ankommt
- Ambilight: Neuer Schalter „Bildfenster mitzählen“ auf der Einrichtungsseite. Die YouTube-App des Fernsehers gibt ihr Bild nicht heraus (Android sieht dort nur Schwarz), YouTube oder Jellyfin im Bildfenster dagegen schon. Mit dem Haken folgt das Licht dem Video im Bildfenster
- Nach einem Update der App (Obtainium, `adb install -r`) startet die Steuerung von selbst wieder. Bisher blieb Port 8765 zu, bis die App von Hand geöffnet wurde. War Ambilight an, läuft es danach auch wieder
- Beendet Android die App direkt nach `show?seconds=…`, kommt das Fenster nach dem Neustart nicht mehr ohne Ablaufzeit wieder: Sichtbarkeit und Ausblendzeit werden sofort gespeichert

## 1.7.2

- Ambilight lebendiger: Das Licht nimmt jetzt die vorherrschende kräftige Farbe im Bild statt des Mittelwerts, der bei bunten Bildern fast immer blass oder weißlich war. Blasse Farben werden etwas kräftiger gemacht, weil Lampen Farben schwächer zeigen als der Fernseher. Hat das Bild kaum Farbe, bleibt das Licht neutral
- Ambilight schneller: Das Bild wird zweimal pro Sekunde ausgewertet, und die App wartet nicht mehr, bis Home Assistant den Befehl an die Lampen fertig hat (bei Matter dauerte das mehrere Sekunden, deshalb kam nur etwa alle fünf Sekunden eine neue Farbe). Gesendet wird immer die neueste Farbe, höchstens etwa einmal pro Sekunde, mit einer halben Sekunde Übergang
- Diagnose: `ambilight_response_ms` zeigt, wie lange Home Assistant zuletzt für eine Farbe gebraucht hat

## 1.7.1

- Behoben: Speichern und alle Knöpfe auf der Einrichtungsseite brachen in Chrome und vielen Handy-Browsern mit „Die Eingabe kam nicht von dieser Seite und wurde verworfen“ ab. Die Seite verbot dem Browser, ihre Adresse mitzuschicken; Chrome meldete deshalb die Herkunft „null“. Jetzt nennt der Browser die eigene Adresse, an fremde Seiten gibt er sie weiterhin nicht weiter. Gilt für die App und für Bildfenster im Browser

## 1.7.0

- Neu: Ambilight. Bildfenster liest das Fernsehbild stark verkleinert mit (64 Punkte breit, einmal pro Sekunde) und färbt ein Licht in Home Assistant passend dazu. Einrichten auf der Einrichtungsseite im Abschnitt „Ambilight“: Adresse von Home Assistant, langlebiges Zugangstoken und Licht-Entität, dazu die höchste Helligkeit. Schalten dort per Knopf oder mit `ambilight?value=on|off|toggle`
- Beim Einschalten hält Home Assistant den Zustand der Lichter in der Szene `scene.bildfenster_vorher` fest, beim Ausschalten kommt er zurück. Bei Lichtgruppen werden die einzelnen Lampen festgehalten
- Das Bildfenster selbst zählt nicht mit. Ist das Bild ganz schwarz – so liefert Android kopiergeschützte Videos wie Waipu oder Netflix –, bleibt das Licht, wie es ist
- Android fragt beim Start „Aufnahme starten?“. Die Installationsskripte erlauben das jetzt dauerhaft (`appops set … PROJECT_MEDIA allow`), dann kommt die Frage nicht mehr, auch nicht nach einem Neustart
- `status` nennt `ambilight` und `ambilight_running`, die Diagnose Zustand, gesendete Farben und den letzten Fehler
- Ambilight braucht Android 10 oder neuer
- Jellyfin über Tailscale: Die Diagnose zeigt, ob auf dem Stick ein VPN wie Tailscale läuft. Lädt eine Tailscale-Adresse (100.64.0.0/10 oder `*.ts.net`) nicht, während Tailscale aus ist, steht das beim letzten Ladefehler dabei
- README: Bei geteilten Rechnern geht nur der volle MagicDNS-Name (`…ts.net`) oder die 100.x-Adresse, nicht der kurze Name; Hinweise, wenn das Fenster schwarz bleibt

## 1.6.0

- Diagnose für die Fehlersuche: Android-Version, Gerät, Arbeitsspeicher, Browser-Baustein, Overlay-Recht und Zähler für Dienststarts, unerwartete Neustarts, neu aufgebaute Webseiten-Prozesse und Ladefehler samt letztem Fehler. Unten auf der Einrichtungsseite und als JSON unter `/diagnose`
- Installationsskripte `tools/installieren.sh` (macOS, Linux) und `tools/installieren.ps1` (Windows): verbinden, installieren, Overlay-Recht geben, App öffnen, Diagnose anzeigen
- README: Tabelle, welche Geräte gehen (Fire TV mit Vega OS nicht), Hinweise zu Sticks, deren Oberfläche die App nicht anzeigt
- Browser-Fassung: Vorlage für Unraid (`browser/unraid-vorlage.xml`), außen Port 8766

## 1.5.0

- Neu: Bildfenster im Browser als Docker-Container (`browser/`). Eine Webseite mit großem Bild und kleinem Fenster darüber, für PC, Tablet, Wandpanel oder den Browser im Beamer. Dieselben Befehle und dieselbe Einrichtungsseite wie die App, dazu `main` für das große Bild. Abbild: `ghcr.io/uekala/bildfenster-browser`
- Die Browser-Fassung zeigt nur Seiten, die das Einbetten erlauben; „Quellen prüfen“ auf der Einrichtungsseite sagt, welche gehen
- An der App ändert sich in dieser Version nichts

## 1.4.0

- Einrichten und Bedienen im Browser: `http://IP-des-Sticks:8765/` am Handy oder PC öffnen. Dort lassen sich das Fenster zeigen und ausblenden, Quelle und Größe wechseln und Quellen, Ecke, Größe, Deckkraft, Autostart und Token mit der Tastatur eintragen. Die Adresse steht oben in der App
- Die Seite ist abgesichert: Mit Token fragt sie danach, sie antwortet nur unter der IP-Adresse oder einem Namen aus dem Heimnetz, und Eingaben von fremden Webseiten verwirft sie
- Automatisch ausblenden: `show`, `toggle`, `source`, `next` und `url` nehmen `seconds` (z. B. `seconds=30`). Die Zeit läuft in der App und übersteht einen Neustart von Home Assistant; `status` nennt die Restzeit als `hides_in`
- Ein geändertes Token gilt sofort, ohne die Steuerung neu zu starten

## 1.3.0

- Sicherheit: Das Fenster lädt nur noch Adressen mit `http://` oder `https://`. Über den Befehl `url` ließ sich bisher auch `javascript:…` schicken – damit hätte jedes Gerät im Heimnetz Skripte in der angemeldeten Seite (z. B. Home Assistant) ausführen können. Dateien und Inhalte anderer Apps sind im Fenster jetzt ausdrücklich gesperrt
- Die Steuerung sagt, ob ein Befehl geklappt hat: bei unbekannter Quelle, fehlender Overlay-Berechtigung oder falschem Wert kommt Status 400 mit dem Grund statt immer `{"ok":true}`
- Neue Befehle `size` (`klein` bis `sehr groß` oder `40x45`) und `opacity`
- `status` nennt zusätzlich Adresse, Größe, Deckkraft, alle Quellen und die Version; Sonderzeichen in Quellennamen machen die Antwort nicht mehr kaputt. Beispiel für Sensor und Schalter in Home Assistant im README
- Token auch als Kopfzeile `Authorization: Bearer …`
- Deckkraft über 80 % wirkt jetzt auch auf Android 12 und neuer (Google TV). Dort zeigte das System das Fenster bisher höchstens mit 80 %, egal was eingestellt war
- Bilder im README, aufgenommen mit der echten App im Emulator (`tools/bilder/aufnehmen.sh`, Workflow „App-Bilder“)
- Ausgeblendet halten Video und Ton an und laufen beim Einblenden weiter. Bisher lief der Ton unsichtbar weiter
- Ist die Seite nicht erreichbar (WLAN nach dem Einschalten noch nicht da, Home Assistant startet gerade), lädt das Fenster alle 15 Sekunden neu, statt auf der Fehlerseite stehen zu bleiben
- Stürzt der Webseiten-Prozess ab oder beendet Android ihn wegen Speichermangel, baut sich das Fenster neu auf. Bisher beendete das die ganze App
- Startet Android den Dienst nach einem Abbruch neu, kommt das Fenster von selbst wieder
- Die Steuerung ist schon nach dem ersten Öffnen der App erreichbar, nicht erst nach „Fenster zeigen“ oder einem Neustart des Sticks
- Ist der Port belegt (z. B. weil die Testversion daneben läuft), steht das oben in der App
- Quellen: Eine Zeile nur mit Adresse genügt, `http://` darf fehlen. „Quelle“ in den Einstellungen blendet das Fenster nicht mehr ungefragt ein. Von Home Assistant geänderte Größe und Deckkraft werden beim nächsten „Fenster zeigen“ nicht mehr überschrieben
- Intern: Tests für Quellenliste, Adressprüfung und Steuerbefehle; Probelauf der App im Emulator bei jedem Pull Request
- „Speichern“ meldet sich: kurze Meldung „Gespeichert“. War ein Wert leer oder außerhalb des erlaubten Bereichs, steht danach der tatsächlich gespeicherte Wert im Feld, und die Meldung sagt das. Bisher passierte sichtbar nichts, und das Feld zeigte weiter die eigene Eingabe
- Port für die Steuerung nur noch von 1024 bis 65535; ein anderer Wert hätte die Steuerung aus Home Assistant lahmgelegt

## 1.2.0

- Dauerhafter Signaturschlüssel: Releases installieren sich ab jetzt als Update über die vorhandene App. Einmalig muss die bisherige App deinstalliert werden, weil sie mit wechselnden Debug-Schlüsseln gebaut war
- Releases gezielt per Tag `vX.Y.Z` mit signierter APK als Anhang, Updates am einfachsten über Obtainium
- Die Testversion aus jedem Build heißt „Bildfenster Test“ (`de.uekala.bildfenster.test`) und überschreibt die echte App nie
- Einstellungen für die Fernbedienung: Wichtiges oben, Größe und Deckkraft per Knopf, Erweitert unten
