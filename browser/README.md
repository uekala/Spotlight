# Spotlight im Browser

Dasselbe Bild-in-Bild wie die App auf dem Stick, aber als Webseite aus einem Docker-Container:
ein großes Bild, darüber ein kleines Fenster mit Dashboard, Kamera oder Video. Gedacht für alles,
was einen Browser hat – PC am Fernseher, Tablet, Wandpanel, der Browser im Beamer.

![Großes Bild mit kleinem Dashboard-Fenster oben rechts im Browser](../docs/bilder/browser-fassung.png)

*Aufgenommen im Browser mit erfundenen Beispielseiten (`tools/bilder/seiten/`).*

Gesteuert wird sie genau wie die App: dieselben Befehle über HTTP, dieselbe Einrichtungsseite.
Automationen in Home Assistant funktionieren für beide, nur die Adresse ist eine andere.

## Was geht und was nicht

Die Seite zeigt andere Webseiten in Rahmen an. Das geht nur mit Seiten, die das erlauben.

| Quelle | Im Browser |
|---|---|
| Eigene Dashboards, Kamerabilder, Grafana, Unraid | ja |
| Home Assistant | ja, nach einer Einstellung (siehe unten) |
| YouTube | ja, über die Einbett-Adresse `https://www.youtube.com/embed/VIDEO-ID` |
| Jellyfin | meist ja |
| Waipu.tv, Prime Video, Netflix | nein – diese Seiten verbieten das Einbetten |

Ob eine Adresse geht, zeigt **Quellen prüfen** auf der Einrichtungsseite.
Für Fernsehen aus den Apps bleibt die App auf dem Stick der Weg.

Home Assistant erlaubt das Einbetten mit dieser Zeile in der `configuration.yaml` (danach neu starten):

```yaml
http:
  use_x_frame_options: false
```

## Starten

```bash
docker run -d --name spotlight --restart unless-stopped \
  -p 8765:8765 -v /pfad/zu/daten:/data \
  ghcr.io/uekala/spotlight-browser:latest
```

Oder mit der [`compose.yaml`](compose.yaml): `docker compose up -d`.

Danach:

1. `http://ADRESSE-DES-SERVERS:8765/` öffnen – das ist die Einrichtung. Großes Bild und Quellen eintragen, am besten gleich ein Token setzen.
2. Auf dem Bildschirm, der das Bild zeigen soll, **Anzeige öffnen** (`/anzeige`) und auf **Vollbild** gehen.
3. Fenster zeigen, ausblenden, Quelle wechseln – auf der Einrichtungsseite oder aus Home Assistant.

Das Abbild liegt bei einem privaten Repository ebenfalls privat. Dann vorher einmal
`docker login ghcr.io` (GitHub-Name und ein Token mit `read:packages`) oder selbst bauen:

```bash
docker build -t spotlight-browser browser
```

### Unraid

Am schnellsten mit der Vorlage [`unraid-vorlage.xml`](unraid-vorlage.xml): Datei nach
`/boot/config/plugins/dockerMan/templates-user/my-spotlight-browser.xml` legen, dann
**Docker → Container hinzufügen** und unter „Vorlage“ **spotlight-browser** wählen.

Oder die Felder von Hand:

| Feld | Wert |
|---|---|
| Repository | `ghcr.io/uekala/spotlight-browser:latest` |
| Port | `8765` (Container) → `8766` (Host) |
| Pfad | `/data` (Container) → `/mnt/user/appdata/spotlight-browser` (Host) |
| WebUI | `http://[IP]:[PORT:8765]/` |

Die Vorlage nimmt außen Port **8766**, weil 8765 auf Heimservern oft schon belegt ist. Ist er bei dir
frei, kannst du auch 8765 nehmen. Die Adresse ist dann `http://ADRESSE-DES-SERVERS:8766/`.

Der Container übergibt den Datenordner selbst an `nobody:users` (99:100) und läuft dann als dieser Nutzer.

## Einstellungen des Containers

| Variable | Vorgabe | Bedeutung |
|---|---|---|
| `SPOTLIGHT_PORT` | `8765` | Port im Container |
| `SPOTLIGHT_TOKEN` | leer | Token für den allerersten Start; danach gilt, was auf der Einrichtungsseite steht |
| `PUID`, `PGID` | `99`, `100` | Nutzer und Gruppe, denen der Datenordner gehört |
| `SPOTLIGHT_PROTOKOLL` | leer | `1` schreibt jede Anfrage ins Protokoll |

Die Einstellungen liegen in `/data/spotlight.json`. Die Datei enthält das Token und ist nur für ihren Besitzer lesbar.

## Steuern aus Home Assistant

Wie bei der App, nur mit der Adresse des Servers:

```yaml
rest_command:
  spotlight_browser:
    url: "http://192.168.178.20:8765/{{ befehl }}?value={{ wert | default('') | urlencode }}&seconds={{ sekunden | default('') }}"
    headers:
      authorization: "Bearer DEIN_TOKEN"
```

Alle Befehle der App gelten (`show`, `hide`, `toggle`, `source`, `next`, `url`, `corner`, `size`,
`opacity`, `reload`, `status`, jeweils mit `seconds`, wo es einblendet). Dazu kommt:

| Befehl | Wert | Wirkung |
|---|---|---|
| `main` | Adresse oder leer | großes Bild wechseln oder entfernen |

`status` nennt zusätzlich `main` und `displays` – wie viele Anzeigen gerade verbunden sind.

## Gut zu wissen

- Mehrere Bildschirme können dieselbe Anzeige öffnen; alle zeigen dasselbe.
- Ausgeblendet wird die Seite im Fenster entladen, damit kein Ton weiterläuft. Beim Einblenden lädt sie neu.
- Anders als auf dem Stick lässt sich das kleine Fenster hier mit Maus oder Finger bedienen.
- Steht die Seite hinter einem Proxy mit `https://`, zeigt der Browser Quellen mit `http://` nicht an.
  Im Heimnetz am einfachsten direkt über `http://` und die Adresse des Servers aufrufen.
- Einrichtung und Anzeige antworten nur unter einer IP-Adresse oder einem Namen aus dem Heimnetz,
  und Eingaben von fremden Webseiten werden verworfen. Ohne Token kann trotzdem jedes Gerät im
  Heimnetz das Fenster steuern – also eines setzen.

## Entwicklung

Keine Abhängigkeiten außer Python ab 3.11.

```bash
cd browser
python3 -m unittest discover -s tests -t .
SPOTLIGHT_DATEN=./daten python3 -m spotlight_browser
```

In der CI (Workflow „Browser-Fassung“) laufen die Tests, das Abbild wird gebaut und der Container
einmal wirklich gestartet und gesteuert (`probelauf.sh`). Beim Release veröffentlicht der Workflow
„APK bauen“ das Abbild mit derselben Versionsnummer wie die App.
