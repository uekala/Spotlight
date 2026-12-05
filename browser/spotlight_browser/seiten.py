"""Die HTML-Seiten: Anzeige (das eigentliche Bild-in-Bild) und Einrichtung."""
from __future__ import annotations

import json
from html import escape as h
from urllib.parse import quote

from . import logik

_STIL = """
:root{color-scheme:dark}
body{margin:0 auto;max-width:40rem;padding:1rem;background:#111827;color:#f3f4f6;font:1rem/1.5 system-ui,sans-serif}
h1{font-size:1.6rem;margin:.5rem 0}h1 small{font-size:.9rem;color:#9ca3af;font-weight:400}
h2{font-size:1.2rem;margin:1.8rem 0 .6rem;border-top:1px solid #374151;padding-top:1.2rem}
h3{font-size:1rem;margin:1rem 0 .4rem;color:#d1d5db}
a{color:#93c5fd}
.reihe{display:flex;flex-wrap:wrap;gap:.5rem}
.felder{display:grid;grid-template-columns:repeat(auto-fit,minmax(8rem,1fr));gap:.75rem}
label{display:block;margin:1rem 0 .3rem;color:#d1d5db}.felder label{margin-top:.6rem}
input,select,textarea,button,a.knopf{font:inherit;color:inherit;border-radius:.5rem;border:1px solid #4b5563;background:#1f2937;padding:.6rem .8rem;box-sizing:border-box}
input,select,textarea{width:100%}
textarea{font-family:ui-monospace,monospace;font-size:.9rem;white-space:pre;overflow-x:auto}
button,a.knopf{min-height:2.75rem;cursor:pointer;background:#374151;text-decoration:none;display:inline-flex;align-items:center}
button.haupt,a.haupt{background:#2563eb;border-color:#2563eb;font-weight:600;color:#fff}
button.an{border-color:#4ade80;color:#4ade80}
form.gross>button.haupt{margin-top:1.2rem;width:100%;justify-content:center}
:focus-visible{outline:3px solid #93c5fd;outline-offset:2px}
.ok,.fehler,.warnung{padding:.7rem .9rem;border-radius:.5rem}
.ok{background:#064e3b}.fehler{background:#7f1d1d}.warnung{background:#713f12}
.klein{color:#9ca3af;font-size:.9rem}
table{border-collapse:collapse;width:100%}td{padding:.35rem .5rem .35rem 0;vertical-align:top}
td.ja{color:#4ade80}td.nein{color:#fca5a5}
"""


def _kopf(titel: str) -> str:
    return (
        '<!doctype html>\n<html lang="de"><head><meta charset="utf-8">\n'
        '<meta name="viewport" content="width=device-width, initial-scale=1">\n'
        '<meta name="referrer" content="same-origin">\n'
        f"<title>{h(titel)}</title>\n<style>{_STIL}</style></head><body>"
    )


def adresse(pfad: str, token: str, **weitere: str | None) -> str:
    teile = []
    if token:
        teile.append("token=" + quote(token, safe=""))
    teile += [f"{name}={quote(wert, safe='')}" for name, wert in weitere.items() if wert]
    return pfad + ("?" + "&".join(teile) if teile else "")


def hinweis(text: str) -> str:
    return _kopf("Spotlight") + f'\n<h1>Spotlight</h1>\n<p class="fehler" role="alert">{h(text)}</p>\n</body></html>'


def anmeldung(pfad: str, falsch: bool) -> str:
    return _kopf("Spotlight – Token") + f"""
<h1>Spotlight</h1>
{'<p class="fehler" role="alert">Das Token stimmt nicht.</p>' if falsch else ''}
<form class="gross" method="get" action="{h(pfad)}">
<label for="token">Token</label>
<input id="token" name="token" type="password" autocomplete="current-password" autofocus>
<button class="haupt">Weiter</button>
</form>
</body></html>"""


def einrichtung(z, pruefung: dict[str, str] | None, meldung: str | None = None, fehler: str | None = None) -> str:
    """Seite zum Bedienen und Einrichten. `z` ist der Zustand."""
    geheim = f'<input type="hidden" name="token" value="{h(z.token)}">'

    def knopf(text: str, aktion: str, wert: str = "", klasse: str = "") -> str:
        return (
            f'<form method="post" action="/einrichtung">{geheim}<input type="hidden" name="aktion" value="{h(aktion)}">'
            f'<input type="hidden" name="wert" value="{h(wert)}"><button class="{klasse}">{h(text)}</button></form>'
        )

    quellen = z.quellen()
    aktuell = z.aktuelle_quelle()
    quellen_knoepfe = "".join(
        knopf(name, "source", str(i + 1), "an" if z.sichtbar and not z.url_einmalig and (name, url) == aktuell else "")
        for i, (name, url) in enumerate(quellen)
    )
    groessen = "".join(knopf(name, "size", f"{b}x{hh}", "an" if (b, hh) == (z.breite, z.hoehe) else "") for name, b, hh in logik.GROESSEN)
    ecken = "".join(f'<option{" selected" if e == z.ecke else ""}>{h(e)}</option>' for e in logik.ECKEN)

    if z.anzeigen:
        anzeigen = f'<p class="ok">{z.anzeigen} Anzeige{"n" if z.anzeigen != 1 else ""} verbunden.</p>'
    else:
        anzeigen = '<p class="warnung">Noch keine Anzeige verbunden. Öffne „Anzeige“ auf dem Bildschirm, der das Bild zeigen soll.</p>'

    tabelle = ""
    if pruefung is not None:
        zeilen = "".join(
            f'<tr><td>{h(name)}</td><td class="{"ja" if erg == "ja" else "nein"}">{h(erg)}</td></tr>' for name, erg in pruefung.items()
        )
        tabelle = f"<h3>Lässt sich einbetten?</h3>\n<table>{zeilen}</table>"

    return _kopf("Spotlight") + f"""
<h1>Spotlight im Browser <small>{h(z.version)}</small></h1>
{f'<p class="ok" role="status">{h(meldung)}</p>' if meldung else ''}
{f'<p class="fehler" role="alert">{h(fehler)}</p>' if fehler else ''}
{anzeigen}
<p>Das Fenster ist gerade <b>{'zu sehen' if z.sichtbar else 'ausgeblendet'}</b>{f', Quelle: <b>{h(aktuell[0])}</b>' if aktuell else ''}.</p>
<div class="reihe"><a class="knopf haupt" href="{h(adresse('/anzeige', z.token))}" target="_blank" rel="noopener">Anzeige öffnen</a></div>

<h2>Bedienen</h2>
<div class="reihe">
{knopf("Zeigen", "show", klasse="haupt")}{knopf("Ausblenden", "hide")}{knopf("Neu laden", "reload")}
</div>
<h3>Quelle</h3>
<div class="reihe">{quellen_knoepfe}</div>
<h3>Größe</h3>
<div class="reihe">{groessen}</div>

<h2>Einrichten</h2>
<form class="gross" method="post" action="/einrichtung">
{geheim}<input type="hidden" name="aktion" value="speichern">
<label for="hauptbild">Großes Bild – Adresse einer Seite (leer = nur das Fenster auf schwarzem Grund)</label>
<input id="hauptbild" name="hauptbild" value="{h(z.hauptbild)}" inputmode="url" autocapitalize="off" spellcheck="false">
<label for="quellen">Quellen fürs kleine Fenster – eine pro Zeile: Name = Adresse</label>
<textarea id="quellen" name="quellen" rows="6" spellcheck="false" autocapitalize="off">{h(z.quellen_text)}</textarea>
<div class="felder">
<div><label for="ecke">Ecke</label><select id="ecke" name="ecke">{ecken}</select></div>
<div><label for="breite">Breite in %</label><input id="breite" name="breite" type="number" min="10" max="90" value="{z.breite}"></div>
<div><label for="hoehe">Höhe in %</label><input id="hoehe" name="hoehe" type="number" min="10" max="90" value="{z.hoehe}"></div>
<div><label for="deckkraft">Deckkraft in %</label><input id="deckkraft" name="deckkraft" type="number" min="20" max="100" value="{z.deckkraft}"></div>
</div>
<label for="token_neu">Token (optional). Schützt Steuerung, Anzeige und diese Seite.</label>
<input id="token_neu" name="token_neu" value="{h(z.token)}" autocomplete="off" autocapitalize="off" spellcheck="false">
<button class="haupt">Speichern</button>
</form>

<h2>Quellen prüfen</h2>
<p class="klein">Viele Seiten verbieten, in einer anderen Seite angezeigt zu werden. Die Prüfung ruft jede Adresse einmal ab und sieht nach.</p>
<div class="reihe">{knopf("Jetzt prüfen", "pruefen")}</div>
{tabelle}
</body></html>"""


def anzeige(token: str) -> str:
    """Die Seite für den Bildschirm: großes Bild, darüber das kleine Fenster. Sie folgt dem Zustand per Ereignisstrom."""
    return """<!doctype html>
<html lang="de"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="same-origin">
<title>Spotlight</title>
<style>
html,body{margin:0;height:100%;background:#000;overflow:hidden;font:1rem/1.5 system-ui,sans-serif;color:#9ca3af}
iframe{border:0;position:fixed;background:#000}
#haupt{inset:0;width:100vw;height:100vh}
#fenster{box-shadow:0 0 0 1px rgba(255,255,255,.12),0 .6vw 2vw rgba(0,0,0,.6)}
#leer{position:fixed;inset:0;display:flex;align-items:center;justify-content:center;text-align:center;padding:2rem}
#leiste{position:fixed;left:1rem;bottom:1rem;display:flex;gap:.5rem;align-items:center;transition:opacity .3s}
#leiste.aus{opacity:0;pointer-events:none}
#leiste button{font:inherit;color:#f3f4f6;background:rgba(31,41,55,.9);border:1px solid #4b5563;border-radius:.5rem;padding:.5rem .8rem;min-height:2.75rem;cursor:pointer}
#leiste span{background:rgba(31,41,55,.9);border-radius:.5rem;padding:.4rem .7rem}
#leiste span:empty{display:none}
[hidden]{display:none!important}
</style></head><body>
<iframe id="haupt" title="Großes Bild" allow="autoplay; fullscreen; encrypted-media; picture-in-picture" allowfullscreen hidden></iframe>
<div id="leer"><p>Spotlight ist bereit.<br>Großes Bild und Quellen trägst du unter <b>/einrichtung</b> ein.</p></div>
<iframe id="fenster" title="Kleines Fenster" allow="autoplay; fullscreen; encrypted-media" allowfullscreen hidden></iframe>
<div id="leiste"><button id="voll" type="button">Vollbild</button><span id="lage" role="status"></span></div>
<script>
const TOKEN = __TOKEN__;
// Das Token nicht in der Adresszeile stehen lassen
if (location.search) history.replaceState(null, "", location.pathname);
const haupt = document.getElementById("haupt"), fenster = document.getElementById("fenster");
const leer = document.getElementById("leer"), leiste = document.getElementById("leiste"), lage = document.getElementById("lage");
let alt = {};

function anwenden(s) {
  if (s.main !== alt.main) { haupt.src = s.main || "about:blank"; haupt.hidden = !s.main; }
  leer.hidden = !!s.main || s.visible;
  const rand = "2vw";
  fenster.style.width = s.width + "vw";
  fenster.style.height = s.height + "vh";
  fenster.style.opacity = s.opacity / 100;
  fenster.style.top = s.corner.startsWith("oben") ? rand : "auto";
  fenster.style.bottom = s.corner.startsWith("unten") ? rand : "auto";
  fenster.style.left = s.corner.endsWith("links") ? rand : "auto";
  fenster.style.right = s.corner.endsWith("rechts") ? rand : "auto";
  if (!s.visible) {
    // Ausgeblendet: Seite entladen, damit kein Ton weiterläuft
    if (alt.visible !== false) fenster.src = "about:blank";
    fenster.hidden = true;
  } else {
    if (!alt.visible || s.url !== alt.url || s.reload !== alt.reload) fenster.src = s.url;
    fenster.hidden = false;
  }
  alt = s;
}

function verbinden() {
  const strom = new EventSource("/ereignisse" + (TOKEN ? "?token=" + encodeURIComponent(TOKEN) : ""));
  strom.onmessage = (e) => { lage.textContent = ""; anwenden(JSON.parse(e.data)); };
  strom.onerror = () => { lage.textContent = "Verbindung getrennt – neuer Versuch …"; zeigeLeiste(); };
}

let uhr;
function zeigeLeiste() {
  leiste.classList.remove("aus");
  clearTimeout(uhr);
  uhr = setTimeout(() => { if (!lage.textContent) leiste.classList.add("aus"); }, 4000);
}
document.addEventListener("mousemove", zeigeLeiste);
document.addEventListener("keydown", zeigeLeiste);
document.getElementById("voll").addEventListener("click", () => {
  if (document.fullscreenElement) document.exitFullscreen(); else document.documentElement.requestFullscreen().catch(() => {});
});
zeigeLeiste();
verbinden();
</script>
</body></html>""".replace("__TOKEN__", json.dumps(token).replace("<", "\\u003c"))
