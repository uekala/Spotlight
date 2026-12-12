package de.uekala.spotlight

import java.net.URLDecoder

data class Quelle(val name: String, val url: String)

/** Ein YouTube-Video, eine Playlist oder ein Video aus einer Playlist. */
data class YouTube(val video: String?, val liste: String?)

/** Ein gemerkter Stand des Fensters: Größe, Ecke, Quelle und ob Vollbild. */
data class Favorit(val name: String, val breite: Int, val hoehe: Int, val ecke: String, val quelle: String, val vollbild: Boolean)

/** Eine Anfrage an den Steuer-Server: Befehl aus dem Pfad, Werte aus der Adresszeile. */
data class Anfrage(val befehl: String, val parameter: Map<String, String>) {
    val wert: String? get() = parameter["value"]
}

/**
 * Alles, was ohne Android auskommt und sich deshalb mit einfachen Tests prüfen lässt:
 * Quellenliste lesen, Adressen prüfen, Anfragen zerlegen.
 */
object Logik {

    /**
     * Größenstufen: Name, Breite %, Höhe %. Breite und Höhe gleich, damit das Fenster dasselbe
     * Seitenverhältnis hat wie das Bild (16:9 bei 1920x1080) und Videos es ohne Ränder füllen.
     * Ganz groß ist der Modus „Vollbild“, keine Stufe.
     */
    val GROESSEN = listOf(
        Triple("klein", 30, 30), Triple("mittel", 40, 40),
        Triple("groß", 50, 50), Triple("sehr groß", 65, 65),
    )

    /** Was das Fenster gerade tut: klein über einer anderen App, über das ganze Bild, oder gar nicht. */
    const val BILD_IM_BILD = "bild im bild"
    const val VOLLBILD = "vollbild"
    const val AUS = "aus"
    /** Bild im Bild, aber klein, durchsichtig und abgedunkelt – zum Nebenbei-Schauen, während ein Film läuft. */
    const val DEZENT = "dezent"
    val MODI = listOf(BILD_IM_BILD, DEZENT, VOLLBILD, AUS)

    /** Modus aus einer Eingabe, auch englisch oder kurz („pip“, „full“, „off“); sonst null. */
    fun modus(wert: String?): String? = when (wert?.trim()?.lowercase()?.replace('-', ' ')?.replace('_', ' ')) {
        "bild im bild", "bildimbild", "bild", "pip", "fenster", "window" -> BILD_IM_BILD
        "vollbild", "voll", "full", "fullscreen", "ganz" -> VOLLBILD
        "dezent", "subtle", "leise", "mini", "film" -> DEZENT
        "aus", "off", "hide", "normal", "stick" -> AUS
        else -> null
    }

    /** Wie Spotlight nach dem Einschalten des Sticks erscheint: wie zuletzt oder ein fester Modus. */
    const val ZULETZT = "zuletzt"
    val START_MODI = listOf(AUS, BILD_IM_BILD, DEZENT, VOLLBILD, ZULETZT)

    /** Startmodus aus einer Eingabe („zuletzt“, „last“ oder ein Modus wie bei [modus]); sonst null. */
    fun startModus(wert: String?): String? = when (wert?.trim()?.lowercase()) {
        "zuletzt", "wie zuletzt", "last", "letzter" -> ZULETZT
        else -> modus(wert)
    }

    /**
     * Auswahlfelder (`<select>`) öffnen ihre Liste im Fenster nicht: Android zeigt sie als Dialog,
     * und den gibt es für ein Fenster aus einem Dienst nicht. Dieses Skript zeigt stattdessen eine
     * eigene Liste in der Seite, bedienbar mit Pfeiltasten, OK und Zurück
     * (`window.spotlightMenuZu()` schließt sie und meldet, ob eine offen war).
     */
    const val AUSWAHL_JS = """(function(){
if(window.spotlightAuswahl)return;window.spotlightAuswahl=true;
var offen=null;
function zu(){if(!offen)return false;var s=offen.s;offen.d.remove();offen=null;try{s.focus();}catch(e){}return true;}
window.spotlightMenuZu=zu;
function waehlen(s,i){zu();if(s.selectedIndex!==i){s.selectedIndex=i;s.dispatchEvent(new Event('input',{bubbles:true}));s.dispatchEvent(new Event('change',{bubbles:true}));}}
function auf(s){zu();var d=document.createElement('div');
d.style.cssText='position:fixed;inset:0;z-index:2147483647;background:rgba(0,0,0,.6);display:flex;align-items:center;justify-content:center';
var l=document.createElement('div');
l.style.cssText='background:#1c1b2e;color:#fff;border:2px solid #36d1ff;border-radius:12px;padding:8px;max-height:80vh;overflow:auto;min-width:40vw;max-width:90vw;font:18px sans-serif';
var knoepfe=[];
Array.prototype.forEach.call(s.options,function(o,i){if(o.disabled||o.hidden)return;
var b=document.createElement('button');b.type='button';b.textContent=o.textContent;
b.style.cssText='display:block;width:100%;text-align:left;padding:10px 14px;margin:2px 0;border:0;border-radius:8px;font:inherit;color:#fff;background:'+(i===s.selectedIndex?'#3a3870':'transparent');
b.onfocus=function(){b.style.outline='3px solid #ffb347';b.scrollIntoView({block:'nearest'});};
b.onblur=function(){b.style.outline='none';};
b.onclick=function(e){e.preventDefault();e.stopPropagation();waehlen(s,i);};
b.dataset.i=i;knoepfe.push(b);l.appendChild(b);});
d.appendChild(l);d.addEventListener('mousedown',function(e){if(e.target===d){e.preventDefault();zu();}});
document.body.appendChild(d);offen={s:s,d:d,k:knoepfe};
var start=knoepfe.filter(function(b){return +b.dataset.i===s.selectedIndex;})[0]||knoepfe[0];if(start)start.focus();}
function taste(e){var k=e.key;
if(offen){var kn=offen.k,i=kn.indexOf(document.activeElement);
if(k==='ArrowDown'||k==='ArrowUp'){var n=i<0?0:Math.max(0,Math.min(kn.length-1,i+(k==='ArrowDown'?1:-1)));if(kn[n])kn[n].focus();}
else if(k==='Enter'||e.keyCode===13||e.keyCode===23){if(i>=0)waehlen(offen.s,+kn[i].dataset.i);}
else if(k==='Escape'||k==='Backspace'||k==='GoBack'){zu();}
else return;
e.preventDefault();e.stopPropagation();e.stopImmediatePropagation();return;}
var t=e.target;if(t&&t.tagName==='SELECT'&&!t.disabled&&!t.multiple&&(k==='Enter'||e.keyCode===13||e.keyCode===23||k===' ')){
e.preventDefault();e.stopPropagation();e.stopImmediatePropagation();auf(t);}}
window.addEventListener('keydown',taste,true);
function maus(e){var t=e.target;if(t&&t.tagName==='SELECT'&&!t.disabled&&!t.multiple){e.preventDefault();e.stopPropagation();if(e.type==='mousedown')auf(t);}}
window.addEventListener('mousedown',maus,true);window.addEventListener('click',maus,true);
})()"""

    /**
     * Fernbedienung in Formularen: Android springt mit den Pfeiltasten nicht in Knöpfe, die in
     * Web-Komponenten stecken (etwa „Anmelden“ bei Home Assistant). Das Skript sucht dann in
     * Pfeilrichtung das nächste bedienbare Element, auch in Shadow-DOMs, und setzt den Fokus.
     * Seiten mit eigener Navigation (Jellyfin, Waipu) bleiben unberührt: Hat die Seite die Taste
     * schon behandelt oder den Fokus selbst bewegt, tut es nichts. Im Textfeld bewegen links und
     * rechts weiter den Cursor.
     */
    const val NAVI_JS = """(function(){
if(window.spotlightNavi)return;window.spotlightNavi=true;
var SEL='a[href],button,input:not([type=hidden]),select,textarea,[tabindex],[contenteditable=""],[contenteditable=true],[role=button],[role=link],[role=checkbox],[role=tab],[role=menuitem],[role=option]';
var RICHTUNG={ArrowUp:[0,-1],ArrowDown:[0,1],ArrowLeft:[-1,0],ArrowRight:[1,0]};
var CODES={19:'ArrowUp',20:'ArrowDown',21:'ArrowLeft',22:'ArrowRight'};
function aktiv(){var a=document.activeElement;while(a&&a.shadowRoot&&a.shadowRoot.activeElement)a=a.shadowRoot.activeElement;return a;}
function sammeln(wurzel,liste){var alle=wurzel.querySelectorAll('*');for(var i=0;i<alle.length;i++){var el=alle[i];
if(el.matches(SEL)&&!el.disabled&&el.getAttribute('tabindex')!=='-1'&&el.getAttribute('aria-hidden')!=='true')liste.push(el);
if(el.shadowRoot)sammeln(el.shadowRoot,liste);}return liste;}
function sichtbar(el){var r=el.getBoundingClientRect();if(r.width<2||r.height<2)return null;
if(r.bottom<0||r.right<0||r.top>innerHeight||r.left>innerWidth)return null;
var s=getComputedStyle(el);if(s.visibility==='hidden'||s.display==='none'||+s.opacity===0)return null;return r;}
function text(el){return el&&(el.tagName==='TEXTAREA'||(el.tagName==='INPUT'&&/^(text|search|email|password|url|tel|number|)$/i.test(el.type||'')))||(el&&el.isContentEditable);}
function weiter(k){var von=aktiv();var vr=von&&von!==document.body?von.getBoundingClientRect():null;
var d=RICHTUNG[k];var cx=vr?vr.left+vr.width/2:innerWidth/2,cy=vr?vr.top+vr.height/2:(d[1]>0?-1:innerHeight+1);
if(!vr&&d[0]!==0)cx=d[0]>0?-1:innerWidth+1;
var best=null,bw=Infinity,kand=sammeln(document,[]);
for(var i=0;i<kand.length;i++){var el=kand[i];if(el===von||(von&&(el.contains(von)||von.contains(el))))continue;
var r=sichtbar(el);if(!r)continue;var ex=r.left+r.width/2,ey=r.top+r.height/2;
var haupt=d[0]?(ex-cx)*d[0]:(ey-cy)*d[1];if(haupt<=1)continue;
if(vr){var vorne=d[0]?(d[0]>0?r.left>=vr.right-2:r.right<=vr.left+2):(d[1]>0?r.top>=vr.bottom-2:r.bottom<=vr.top+2);if(!vorne&&haupt<Math.min(vr.width,vr.height)/2)continue;}
var quer=d[0]?Math.abs(ey-cy):Math.abs(ex-cx);var w=haupt+quer*3;if(w<bw){bw=w;best=el;}}
if(!best)return false;best.focus({preventScroll:true});if(aktiv()!==best&&best.shadowRoot){var innen=sammeln(best.shadowRoot,[])[0];if(innen)innen.focus({preventScroll:true});}
try{best.scrollIntoView({block:'nearest',inline:'nearest'});}catch(e){}return true;}
var vorher=null;
window.addEventListener('keydown',function(e){vorher=aktiv();},true);
window.addEventListener('keydown',function(e){var k=RICHTUNG[e.key]?e.key:CODES[e.keyCode];if(!k||e.defaultPrevented||e.altKey||e.ctrlKey||e.metaKey)return;
var jetzt=aktiv();if(jetzt!==vorher)return;
if(text(jetzt)&&(k==='ArrowLeft'||k==='ArrowRight')){var v=jetzt.value;if(typeof v==='string'&&v.length&&((k==='ArrowLeft'&&jetzt.selectionStart>0)||(k==='ArrowRight'&&jetzt.selectionEnd<v.length)))return;}
if(weiter(k)){e.preventDefault();e.stopPropagation();}},false);
})()"""

    /** Stufen für die Seitengröße (Zoom der Webseite im Fenster) in Prozent, wie im Browser. */
    val ZOOM_STUFEN = listOf(33, 50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200)
    val ZOOM_BEREICH = 25..200
    /**
     * Seitengröße „an Fenster anpassen“: Die Seite rechnet immer mit dem ganzen Bildschirm und wird
     * auf die Fenstergröße verkleinert, im Bild im Bild und dezent wie ein kleines Vollbild.
     */
    const val ANPASSEN = 0

    /**
     * Neue Seitengröße aus [wert]: „kleiner“/„größer“ (eine Stufe), „normal“ (100) oder eine Zahl
     * 25 bis 200, auch mit %. Null, wenn der Wert nicht passt.
     */
    fun zoom(wert: String?, aktuell: Int): Int? {
        val w = wert?.trim()?.lowercase() ?: return null
        when (w) {
            "normal", "reset", "zurück", "standard" -> return 100
            "anpassen", "an fenster anpassen", "fit", "auto", "fenster" -> return ANPASSEN
        }
        groessenSchritt(w)?.let { schritt ->
            return if (schritt > 0) ZOOM_STUFEN.firstOrNull { it > aktuell } ?: aktuell
            else ZOOM_STUFEN.lastOrNull { it < aktuell } ?: aktuell
        }
        return w.removeSuffix("%").trim().toIntOrNull()?.takeIf { it in ZOOM_BEREICH }
    }

    /** Rechnername einer Adresse in Kleinbuchstaben, null ohne. */
    fun rechnerVon(url: String?): String? =
        try { java.net.URI(url?.trim() ?: return null).host?.lowercase()?.takeIf { it.isNotEmpty() } } catch (e: Exception) { null }

    /** Gemerkte Seitengrößen, eine pro Zeile: „rechner = prozent“. Kaputte Zeilen fallen weg. */
    fun zooms(text: String): Map<String, Int> = text.lines().mapNotNull { zeile ->
        val i = zeile.indexOf('=')
        if (i <= 0) return@mapNotNull null
        val rechner = zeile.substring(0, i).trim().lowercase()
        val wert = zeile.substring(i + 1).trim()
        val prozent = if (wert == "anpassen") ANPASSEN else wert.toIntOrNull()?.takeIf { it in ZOOM_BEREICH }
        if (rechner.isEmpty() || prozent == null) null else rechner to prozent
    }.toMap()

    /** Gegenstück zu [zooms]. 100 ist der Normalfall und wird nicht gemerkt. */
    fun zoomText(zooms: Map<String, Int>): String =
        zooms.filterValues { it != 100 }.entries.sortedBy { it.key }.joinToString("\n") { "${it.key} = ${if (it.value == ANPASSEN) "anpassen" else it.value}" }

    /** Seitengröße für die Seite unter [url]; 100, wenn für ihren Rechner nichts gemerkt ist. */
    fun zoomFuer(text: String, url: String?): Int = rechnerVon(url)?.let { zooms(text)[it] } ?: 100

    /**
     * Skript, das die Seite auf [prozent] verkleinert oder vergrößert. Es setzt den Viewport auf
     * [breiteCss] / Faktor und hält den Maßstab dort fest: Die Seite rechnet dann mit einem breiteren
     * Bildschirm (mehr passt drauf, Menüs ordnen sich wie am PC) und alles wird kleiner gezeichnet.
     * Bei 100 kommt der ursprüngliche Viewport der Seite zurück.
     */
    fun zoomJs(breiteCss: Int, prozent: Int): String =
        viewportJs(maxOf(1, Math.round(breiteCss * 100.0 / prozent).toInt()), prozent / 100.0, "$prozent==100")

    /**
     * Wie [zoomJs] für „an Fenster anpassen“: Die Seite bekommt die Breite des ganzen Bildschirms
     * ([bildCss]) und wird auf die Fensterbreite ([breiteCss]) verkleinert.
     */
    fun anpassenJs(breiteCss: Int, bildCss: Int): String {
        // Chrome verkleinert per Viewport nicht beliebig weit. Unter MIN_SKALA (sehr kleines Fenster,
        // etwa Dezent mit 20 %) rechnet die Seite deshalb mit einer etwas schmaleren Breite, statt
        // dass ein Teil der Seite aus dem Fenster fällt.
        val skala = maxOf(breiteCss.toDouble() / maxOf(1, bildCss), MIN_SKALA)
        val ziel = maxOf(1, Math.round(breiteCss / skala).toInt())
        return viewportJs(ziel, breiteCss.toDouble() / ziel, "false")
    }

    /** Kleinster Maßstab, den „an Fenster anpassen“ nutzt (Chrome geht per Viewport nicht tiefer). */
    const val MIN_SKALA = 0.25

    private fun viewportJs(breite: Int, skala: Double, normal: String): String {
        val faktor = String.format(java.util.Locale.US, "%.3f", skala)
        return "(function(){var m=document.querySelector('meta[name=viewport]');var normal=$normal;" +
            "if(!m){if(normal)return;m=document.createElement('meta');m.name='viewport';m.dataset.spotlightNeu='1';" +
            "(document.head||document.documentElement).appendChild(m);}" +
            "if(m.dataset.spotlightAlt===undefined)m.dataset.spotlightAlt=m.getAttribute('content')||'';" +
            "if(normal){if(m.dataset.spotlightNeu)m.remove();else{m.setAttribute('content',m.dataset.spotlightAlt);delete m.dataset.spotlightAlt;}return;}" +
            "m.setAttribute('content','width=$breite, initial-scale=$faktor, minimum-scale=$faktor, maximum-scale=$faktor');})()"
    }

    /** „größer“ gibt +1, „kleiner“ -1, alles andere null (dann ist es eine feste Größe). */
    fun groessenSchritt(wert: String?): Int? = when (wert?.trim()?.lowercase()) {
        "größer", "groesser", "grösser", "bigger", "+" -> 1
        "kleiner", "smaller", "-" -> -1
        else -> null
    }

    /** Nächste Größenstufe von [breite] x [hoehe] aus, [schritt] +1 größer, -1 kleiner; am Ende bleibt es. */
    fun naechsteGroesse(breite: Int, hoehe: Int, schritt: Int): Pair<Int, Int> {
        val flaeche = breite * hoehe
        val stufe = if (schritt > 0) {
            GROESSEN.firstOrNull { it.second * it.third > flaeche } ?: GROESSEN.last()
        } else {
            GROESSEN.lastOrNull { it.second * it.third < flaeche } ?: GROESSEN.first()
        }
        return stufe.second to stufe.third
    }

    val ECKEN = listOf("oben rechts", "unten rechts", "unten links", "oben links")

    /** Längste Zeit fürs automatische Ausblenden: ein Tag. */
    const val MAX_SEKUNDEN = 86_400

    private val ANDERES_SCHEMA = Regex("^[a-z][a-z0-9+.-]*:(?!\\d)")

    /**
     * Macht aus einer Eingabe eine Adresse fürs Fenster oder gibt null zurück.
     * Erlaubt sind nur http und https. „javascript:“, „file:“, „content:“ und Ähnliches könnten
     * im angemeldeten Fenster Daten auslesen und bleiben draußen.
     * Fehlt das Schema („homeassistant.local:8123“), wird http:// ergänzt.
     */
    fun adresse(roh: String?): String? {
        val text = roh?.trim().orEmpty()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val klein = text.lowercase()
        if (klein.startsWith("http://") || klein.startsWith("https://")) {
            return if (rechner(text).isEmpty()) null else text
        }
        if ("://" in text || ANDERES_SCHEMA.containsMatchIn(klein)) return null
        return "http://$text"
    }

    /**
     * Adresse fürs Fenster. Ein YouTube-Link (Teilen-Link, Watch-, Shorts- oder Live-Seite)
     * wird zum eingebetteten Player, der gleich abspielt: Das Fenster nimmt keine Eingaben an,
     * auf der normalen YouTube-Seite käme man nicht zum Video.
     */
    fun zumAbspielen(eingabe: String?): String? {
        // „Name = https://…“ oder „= https://…“ (aus der Quellenliste kopiert): nur die Adresse nehmen
        val roh = eingabe?.trim()?.replace(NAME_VOR_ADRESSE, "")
        kamera(roh)?.let { return it }
        val adresse = adresse(roh) ?: return null
        val yt = youtube(adresse) ?: return adresse
        val liste = yt.liste?.let { "&list=$it" } ?: ""
        return "https://www.youtube.com/embed/${yt.video ?: "videoseries"}?autoplay=1$liste"
    }

    private val YOUTUBE_LISTE = Regex("^[A-Za-z0-9_-]{10,64}$")

    /**
     * Video und Playlist aus einem YouTube-Link („watch?v=…&list=…“, „playlist?list=…“,
     * „embed/videoseries?list=…“, Teilen-Links); null, wenn es keins von beiden ist.
     */
    fun youtube(adresse: String?): YouTube? {
        val a = adresse(adresse) ?: return null
        val host = rechner(a).lowercase()
        val istYoutube = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
        if (!istYoutube) return null
        val frage = a.substringBefore('#').substringAfter('?', "")
        val liste = frage.split('&').firstOrNull { it.startsWith("list=") }?.removePrefix("list=")
            ?.takeIf { YOUTUBE_LISTE.matches(it) }
        val video = youtubeId(a)
        return if (video == null && liste == null) null else YouTube(video, liste)
    }

    private val KAMERA = Regex("^camera\\.[a-z0-9_]+$")

    /**
     * Eine Kamera aus Home Assistant („camera.klingel“) statt einer Adresse, sonst null.
     * Das Fenster holt ihr Bild dann mit dem Token von Ambilight bei Home Assistant.
     */
    fun kamera(roh: String?): String? = roh?.trim()?.lowercase()?.takeIf { KAMERA.matches(it) }

    /** Schlichte dunkle Seite mit einem Satz, fürs Fenster. */
    fun hinweisSeite(text: String): String =
        "<!doctype html><meta charset=\"utf-8\"><body style=\"margin:0;background:#000;color:#fff;font:6vw sans-serif;" +
            "display:flex;align-items:center;justify-content:center;text-align:center;height:100vh\">${html(text)}</body>"

    /**
     * Seite im Fenster, wenn [rechner] nicht antwortet: ruhig und dunkel statt der grellen Fehlerseite
     * von Chrome, in jeder Fenstergröße lesbar (Schrift in vw). [hinweis] sagt, was zu tun ist, etwa
     * dass Tailscale aus ist; leer lässt die Zeile weg.
     */
    fun fehlerSeite(rechner: String, grund: String, hinweis: String, sekunden: Int): String =
        "<!doctype html><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\">" +
            "<body style=\"margin:0;height:100vh;background:#100c1c;color:#fff;font-family:sans-serif;display:flex;" +
            "flex-direction:column;align-items:center;justify-content:center;text-align:center;padding:0 6vw;box-sizing:border-box\">" +
            "<div style=\"width:6vw;height:6vw;border-radius:50%;border:0.6vw solid #41bdf5;border-top-color:transparent;" +
            "animation:d 1.4s linear infinite;margin-bottom:3vw\"></div>" +
            "<style>@keyframes d{to{transform:rotate(360deg)}}</style>" +
            "<div style=\"font-size:5vw;font-weight:bold\">${html(rechner.ifEmpty { "Seite" })} antwortet gerade nicht</div>" +
            (if (hinweis.isNotEmpty()) "<div style=\"font-size:3.6vw;color:#41bdf5;margin-top:2vw\">${html(hinweis)}</div>" else "") +
            "<div style=\"font-size:2.6vw;opacity:.6;margin-top:2vw\">${html(grund)} · neuer Versuch alle $sekunden Sekunden</div></body>"

    /** Livebild einer Kamera bei Home Assistant (MJPEG, braucht das Token im Kopf der Anfrage). */
    fun kameraAdresse(haAdresse: String, kamera: String): String =
        haAdresse.trimEnd('/') + "/api/camera_proxy_stream/" + kamera

    /** Video-ID, wenn [adresse] ein YouTube-Video ist, sonst null. */
    fun youtubeId(adresse: String?): String? {
        val a = adresse(adresse) ?: return null
        val host = rechner(a).lowercase()
        val pfad = a.substringAfter("://").substringAfter('/', "").substringBefore('#')
        val id = when {
            host == "youtu.be" -> pfad.substringBefore('?').substringBefore('/')
            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com") -> {
                val ohneFrage = pfad.substringBefore('?')
                when {
                    ohneFrage == "watch" -> pfad.substringAfter('?', "").split('&')
                        .firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
                    ohneFrage == "embed/videoseries" -> null // Platzhalter für eine Playlist, kein Video
                    ohneFrage.startsWith("shorts/") || ohneFrage.startsWith("live/") || ohneFrage.startsWith("embed/") ->
                        ohneFrage.substringAfter('/').substringBefore('/')
                    else -> null
                }
            }
            else -> null
        }
        return id?.takeIf { YOUTUBE_ID.matches(it) }
    }

    /**
     * Seite, die das Video im eingebetteten Player zeigt. YouTube spielt eingebettete Videos nur ab,
     * wenn der Browser mitschickt, von welcher Seite sie kommen; eine direkt geöffnete Player-Adresse
     * hat keine solche Seite und endet mit „Fehler 153“. Die App lädt diese Seite deshalb unter
     * [YOUTUBE_HERKUNFT] (siehe loadDataWithBaseURL), dann schickt der Browser diese Adresse mit.
     */
    fun youtubeSeite(id: String, wiederholen: Boolean = false): String = youtubeSeite(YouTube(id, null), wiederholen)

    /**
     * Wie oben, auch für Playlists: Die laufen nacheinander durch, mit [wiederholen] von vorn.
     * Der Player nimmt Befehle von der Seite an (enablejsapi), damit „Nächstes“ geht.
     */
    fun youtubeSeite(yt: YouTube, wiederholen: Boolean = false): String {
        require(yt.video == null || YOUTUBE_ID.matches(yt.video))
        require(yt.liste == null || YOUTUBE_LISTE.matches(yt.liste))
        require(yt.video != null || yt.liste != null)
        val liste = yt.liste?.let { "&amp;list=$it" } ?: ""
        // Ein einzelnes Video wiederholt der Player nur mit sich selbst als Playlist.
        val schleife = when {
            !wiederholen -> ""
            yt.liste != null -> "&amp;loop=1"
            else -> "&amp;loop=1&amp;playlist=${yt.video}"
        }
        val id = yt.video ?: "videoseries"
        val herkunft = YOUTUBE_HERKUNFT.trimEnd('/')
        return "<!doctype html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">" +
            "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{border:0;width:100%;height:100%;display:block}</style>" +
            "</head><body><iframe id=\"spieler\" src=\"https://www.youtube.com/embed/$id?autoplay=1&amp;playsinline=1&amp;rel=0$liste$schleife" +
            "&amp;enablejsapi=1&amp;origin=$herkunft\" " +
            "allow=\"autoplay; encrypted-media; fullscreen; picture-in-picture\" allowfullscreen " +
            "referrerpolicy=\"strict-origin-when-cross-origin\"></iframe>" +
            // Der Player meldet seine Zeit, wenn man ihm „listening“ schickt: fürs Vor- und Zurückspulen.
            "<script>var f=document.getElementById('spieler');f.addEventListener('load',function(){" +
            "f.contentWindow.postMessage(JSON.stringify({event:'listening'}),'*');});" +
            "window.addEventListener('message',function(e){try{var d=JSON.parse(e.data);" +
            "if(d&&d.info&&typeof d.info.currentTime==='number')window.spotlightZeit=d.info.currentTime;}catch(x){}});</script>" +
            "</body></html>"
    }

    /**
     * Schaltet „Wiederholen“ für Videos und Töne auf der Seite. Seiten wie Jellyfin legen ihr
     * Video erst später an, deshalb prüft die Seite alle 2 Sekunden nach.
     */
    fun wiederholenJs(an: Boolean): String =
        "window.spotlightWiederholen=$an;" +
            "if(!window.spotlightSchleife){window.spotlightSchleife=setInterval(function(){" +
            "document.querySelectorAll('video,audio').forEach(function(m){m.loop=!!window.spotlightWiederholen;});},2000);}" +
            "document.querySelectorAll('video,audio').forEach(function(m){m.loop=$an;});"

    /**
     * Klickt den ersten sichtbaren Knopf oder Link, dessen Text [text] ist (ohne Groß-/Kleinschreibung).
     * Mit [sekunden] > 0 sucht die Seite so lange jede Sekunde danach, für Hinweise, die erst später kommen.
     */
    fun klickJs(text: String, sekunden: Int = 0): String {
        val ziel = json(text.trim().lowercase())
        // Zuerst echte Knöpfe nach Aufschrift; dann auch Kacheln ohne Text, die nur ein Bild mit alt-Text
        // oder ein aria-label/title tragen (etwa Senderlogos bei Waipu). Geklickt wird das nächste klickbare Element.
        return "(function(){var n=0;function name(e){var t=(e.innerText||e.value||'').trim();" +
            "if(!t)t=e.getAttribute('aria-label')||e.getAttribute('title')||e.getAttribute('alt')||((e.querySelector&&e.querySelector('img[alt]'))||{}).alt||'';" +
            "return t.trim().toLowerCase();}" +
            "function such(s){return [].slice.call(document.querySelectorAll(s)).find(function(e){return e.offsetParent!==null&&name(e)==$ziel;});}" +
            "function f(){var e=such('button,a,[role=button],input[type=button],input[type=submit]')||such('[role=link],[role=option],[role=listitem],[aria-label],[title],img[alt],li,[tabindex]');" +
            "if(e){var k=(e.closest&&e.closest('a,button,[role=button],[role=link],[role=option],li,[tabindex]'))||e;k.click();return true;}return false;}" +
            "if(f()||$sekunden<=0)return;var t=setInterval(function(){n++;if(f()||n>=$sekunden)clearInterval(t);},1000);})();"
    }

    /**
     * Minuten für den Schlaf-Timer: „30“, „30 min“ → 30; „aus“, „off“, „0“ oder leer → 0 (abbrechen).
     * Ungültig oder über [MAX_SCHLAF_MIN]: null.
     */
    fun schlafMinuten(wert: String?): Int? {
        val t = wert?.trim()?.lowercase()?.removeSuffix("min")?.removeSuffix("minuten")?.trim().orEmpty()
        if (t in setOf("", "aus", "off", "stop", "abbrechen")) return 0
        return t.toIntOrNull()?.takeIf { it in 0..MAX_SCHLAF_MIN }
    }

    const val MAX_SCHLAF_MIN = 600

    /** Restminuten bis [um] (Millisekunden), aufgerundet; 0, wenn kein Timer läuft oder er um ist. */
    fun restMinuten(um: Long, jetzt: Long): Int = if (um <= jetzt) 0 else ((um - jetzt + 59_999) / 60_000).toInt()

    /** Waipu begrüßt im Web-Player mit „Jetzt fernsehen“, das die Fernbedienung nicht erreicht: selbst wegklicken. */
    const val WAIPU_WILLKOMMEN = "Jetzt fernsehen"

    /** Befehl an den YouTube-Player auf der eigenen Seite (nextVideo, previousVideo, pauseVideo, playVideo). */
    fun youtubeBefehlJs(funktion: String): String {
        require(funktion.all { it.isLetter() })
        return "(function(){var f=document.getElementById('spieler');if(f)f.contentWindow.postMessage(" +
            "JSON.stringify({event:'command',func:'$funktion',args:[]}),'*');})();"
    }

    /** So weit springen Vor- und Zurückspulen. */
    const val SPULEN_S = 10

    /** Videos und Töne auf einer gewöhnlichen Seite (Jellyfin) um [sekunden] vor oder zurück. */
    fun spulenJs(sekunden: Int): String =
        "document.querySelectorAll('video,audio').forEach(function(m){m.currentTime=Math.max(0,m.currentTime+($sekunden));});"

    /**
     * YouTube-Player um [sekunden] vor oder zurück. Die Zeit meldet der Player selbst (siehe
     * youtubeSeite: window.spotlightZeit), seekTo braucht eine feste Stelle.
     */
    fun youtubeSpulenJs(sekunden: Int): String =
        "(function(){var f=document.getElementById('spieler');if(!f)return;var t=Math.max(0,(window.spotlightZeit||0)+($sekunden));" +
            "window.spotlightZeit=t;f.contentWindow.postMessage(JSON.stringify({event:'command',func:'seekTo',args:[t,true]}),'*');})();"

    /** Taste für /key: hoch, runter, links, rechts, ok, zurück, löschen (auch englisch); sonst null. */
    fun taste(wert: String?): String? = when (wert?.trim()?.lowercase()) {
        "hoch", "oben", "up" -> "hoch"
        "runter", "unten", "down" -> "runter"
        "links", "left" -> "links"
        "rechts", "right" -> "rechts"
        "ok", "enter", "select", "center" -> "ok"
        "zurück", "zurueck", "back" -> "zurück"
        "löschen", "loeschen", "backspace", "del" -> "löschen"
        else -> null
    }

    /** Höchstens so viele Zeichen tippt /type auf einmal. */
    const val MAX_TIPPEN = 200

    /**
     * Hängt [text] an das Eingabefeld, das gerade den Fokus hat, auch in Web-Komponenten (Shadow DOM,
     * etwa die Anmeldung von Home Assistant). Setzt den Wert so, dass auch React- und Lit-Seiten ihn
     * mitbekommen (input- und change-Ereignis).
     */
    fun tippenJs(text: String): String =
        "(function(t){var e=document.activeElement;" +
            "while(e&&e.shadowRoot&&e.shadowRoot.activeElement)e=e.shadowRoot.activeElement;" +
            "if(!e)return;" +
            "if(e.isContentEditable){document.execCommand('insertText',false,t);return;}" +
            "if(!('value' in e))return;" +
            "var d=Object.getOwnPropertyDescriptor(Object.getPrototypeOf(e),'value');var v=(e.value||'')+t;" +
            "if(d&&d.set)d.set.call(e,v);else e.value=v;" +
            "e.dispatchEvent(new Event('input',{bubbles:true,composed:true}));" +
            "e.dispatchEvent(new Event('change',{bubbles:true,composed:true}));})(${json(text)});"

    /** lauter, leiser, stumm (auch englisch); sonst null. */
    fun lautstaerke(wert: String?): String? = when (wert?.trim()?.lowercase()) {
        "lauter", "up", "+" -> "lauter"
        "leiser", "down", "-" -> "leiser"
        "stumm", "mute", "toggle" -> "stumm"
        else -> null
    }

    /** Videos und Töne auf einer gewöhnlichen Seite anhalten oder weiterspielen. */
    fun medienJs(spielen: Boolean): String =
        "document.querySelectorAll('video,audio').forEach(function(m){${if (spielen) "m.play()" else "m.pause()"};});"

    /** „next“, „previous“, „pause“, „play“ (auch deutsch); sonst null. */
    fun videoBefehl(wert: String?): String? = when (wert?.trim()?.lowercase()) {
        "next", "nächstes", "naechstes", "weiter" -> "next"
        "previous", "prev", "vorheriges", "zurück", "zurueck" -> "previous"
        "pause", "anhalten", "stop" -> "pause"
        "play", "abspielen", "start" -> "play"
        "forward", "vor", "vorspulen", "+10" -> "forward"
        "rewind", "back", "zurückspulen", "zurueckspulen", "-10" -> "rewind"
        else -> null
    }

    /** Herkunft, unter der die App die Seite mit dem YouTube-Player lädt. */
    const val YOUTUBE_HERKUNFT = "https://de.uekala.spotlight/"

    private val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{11}$")

    private fun rechner(adresse: String): String =
        adresse.substringAfter("://").substringBefore('/').substringBefore('?')
            .substringAfterLast('@').substringBefore(':')

    /**
     * Quellenliste, eine Quelle pro Zeile: „Name = Adresse“. Eine Zeile nur mit Adresse geht auch,
     * dann dient der Rechnername als Name. Zeilen ohne brauchbare Adresse fallen weg.
     */
    /**
     * Setzt die Adresse der Quelle [name] in der Quellenliste [text] auf [adresse] (z. B. die gerade
     * geöffnete Seite, samt Pfad). Gibt es die Quelle noch nicht, kommt sie unten dazu. Andere Zeilen
     * bleiben, wie sie sind. null, wenn Name oder Adresse unbrauchbar sind.
     */
    private val NAME_VOR_ADRESSE = Regex("^[^=:/]*=\\s*(?=(?i:https?)://)")

    fun quelleSetzen(text: String, name: String?, adresse: String?): String? {
        val n = name?.trim().orEmpty()
        if (n.isEmpty() || n.length > 40 || '=' in n || '\n' in n) return null
        val ziel = adresse(adresse) ?: return null
        val neu = "$n = $ziel"
        val zeilen = text.lines().toMutableList()
        val i = zeilen.indexOfFirst { quellen(it).firstOrNull()?.name.equals(n, ignoreCase = true) }
        if (i >= 0) zeilen[i] = quellen(zeilen[i]).first().name + " = " + ziel
        else { while (zeilen.isNotEmpty() && zeilen.last().isBlank()) zeilen.removeAt(zeilen.size - 1); zeilen += neu }
        return zeilen.joinToString("\n")
    }

    fun quellen(text: String): List<Quelle> = text.lines().mapNotNull { roh ->
        val zeile = roh.trim()
        val klein = zeile.lowercase()
        val i = zeile.indexOf('=')
        when {
            zeile.isEmpty() -> null
            kamera(zeile) != null -> Quelle(zeile, kamera(zeile)!!)
            i > 0 && kamera(zeile.substring(i + 1)) != null -> Quelle(zeile.substring(0, i).trim(), kamera(zeile.substring(i + 1))!!)
            // Adresse ohne Namen – auch wenn sie selbst ein „=“ enthält (…?kiosk=1)
            klein.startsWith("http://") || klein.startsWith("https://") ->
                adresse(zeile)?.let { Quelle(rechner(it), it) }
            // ohne „=“ nur, wenn es nach einer Adresse aussieht (tower.local, 192.168.1.5:8123)
            i < 0 -> if ('.' in zeile || ':' in zeile) adresse(zeile)?.let { Quelle(rechner(it), it) } else null
            i == 0 -> null
            else -> adresse(zeile.substring(i + 1))?.let { Quelle(zeile.substring(0, i).trim(), it) }
        }
    }

    /** Formulardaten („a=1&b=zwei+drei“) oder der Teil einer Adresse hinter dem Fragezeichen; null bei kaputter Kodierung. */
    fun formular(text: String): Map<String, String>? {
        val werte = mutableMapOf<String, String>()
        return try {
            text.split('&').filter { it.isNotEmpty() }.forEach { paar ->
                val name = URLDecoder.decode(paar.substringBefore('='), "UTF-8")
                werte.getOrPut(name) { URLDecoder.decode(paar.substringAfter('=', ""), "UTF-8") }
            }
            werte
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** An/aus aus einer Eingabe; leer oder „toggle“ dreht [alt] um; sonst null. */
    fun schalter(wert: String?, alt: Boolean): Boolean? = when (wert?.trim()?.lowercase()) {
        null, "", "toggle", "umschalten" -> !alt
        "on", "an", "ein", "true", "1" -> true
        "off", "aus", "false", "0" -> false
        else -> null
    }

    /** Apps, bei denen das Fenster von selbst dezent wird: Jellyfin für Android TV. */
    const val STANDARD_DEZENT_APPS = "org.jellyfin.androidtv"
    private val PAKETNAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /**
     * Paketnamen aus einer Liste (Komma, Leerzeichen oder Zeilen dazwischen). Null, wenn etwas kein
     * Paketname ist (etwa „Jellyfin“ statt „org.jellyfin.androidtv“).
     */
    fun apps(text: String?): List<String>? {
        val teile = text.orEmpty().split(',', ';', ' ', '\n', '\r', '\t').map { it.trim() }.filter { it.isNotEmpty() }
        if (teile.size > 20 || teile.any { it.length > 100 || !PAKETNAME.matches(it) }) return null
        return teile.distinct()
    }

    /** Ob [vorne] eine der Film-Apps aus [text] ist (Paketnamen wie unter „Dezent“). */
    fun filmApp(vorne: String?, text: String?): Boolean = vorne != null && vorne in apps(text).orEmpty()

    /**
     * Ob das Fenster gerade dezent zu sehen ist: nie im Vollbild und nie, solange es kurz aufgeblendet
     * ist; sonst wenn von Hand gewählt oder ([auto]) eine der [apps] vorne läuft.
     */
    fun dezent(manuell: Boolean, auto: Boolean, vorne: String?, apps: List<String>, vollbild: Boolean, aufgeblendet: Boolean): Boolean =
        !vollbild && !aufgeblendet && (manuell || (auto && vorne != null && vorne in apps))

    /** Sekunden bis zum automatischen Ausblenden: null = nicht angegeben, -1 = ungültig. */
    fun sekunden(wert: String?): Int? {
        val text = wert?.trim().orEmpty()
        if (text.isEmpty()) return null
        val n = text.toIntOrNull() ?: return -1
        return if (n in 1..MAX_SEKUNDEN) n else -1
    }

    private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    /**
     * Ob eine Adresse ins Tailnet zeigt: IP aus 100.64.0.0/10 (so vergibt Tailscale die Adressen)
     * oder ein MagicDNS-Name auf „.ts.net“. Kurze Namen ohne Punkt lassen sich nicht erkennen.
     */
    fun tailscaleAdresse(url: String?): Boolean {
        val name = rechner(url?.trim()?.lowercase().orEmpty()).trimEnd('.')
        if (name.endsWith(".ts.net")) return true
        if (!IPV4.matches(name)) return false
        val teile = name.split('.').map { it.toInt() }
        if (teile.any { it > 255 }) return false
        return teile[0] == 100 && teile[1] in 64..127
    }
    private val LOKALE_ENDUNGEN = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".localdomain", ".fritz.box")

    /**
     * Ob die Kopfzeile „Host“ nach dem eigenen Netz aussieht: IP-Adresse, Name ohne Punkt oder eine
     * übliche Endung fürs Heimnetz. Ein fremder Name aus dem Internet, der auf den Stick umgebogen
     * wurde (DNS-Rebinding), kommt so nicht an die Einrichtungsseite.
     */
    fun lokalerHost(host: String?): Boolean {
        val name = hostOhnePort(host?.trim()?.lowercase().orEmpty())
        if (name.isEmpty()) return false
        if (name.startsWith("[")) return name.endsWith("]") // IPv6-Adresse
        if (IPV4.matches(name)) return true
        if (name.any { !(it.isLetterOrDigit() || it == '-' || it == '.') }) return false
        return '.' !in name || LOKALE_ENDUNGEN.any { name.endsWith(it) }
    }

    private fun hostOhnePort(host: String): String =
        if (host.startsWith("[")) host.substringBefore(']', host) + (if (']' in host) "]" else "")
        else host.substringBefore(':')

    /**
     * Ob ein Formular von der eigenen Seite kommt. Browser schicken bei jedem Absenden von einer
     * fremden Seite die Kopfzeile „Origin“ mit; passt sie nicht zu „Host“, hat eine andere Webseite
     * das Formular abgeschickt. Fehlt sie (curl, Home Assistant), ist es kein Browser-Formular.
     */
    fun eigenerUrsprung(origin: String?, host: String?): Boolean {
        val o = origin?.trim()?.lowercase().orEmpty()
        if (o.isEmpty()) return true
        val h = host?.trim()?.lowercase().orEmpty()
        return h.isNotEmpty() && o.substringAfter("://", "") == h
    }

    /** Text für HTML maskieren (auch für Attributwerte in Anführungszeichen). */
    fun html(text: String): String = buildString {
        for (c in text) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }

    /** Erste Zeile einer HTTP-Anfrage („GET /source?value=Jellyfin HTTP/1.1“) zerlegen. */
    fun anfrage(zeile: String): Anfrage? {
        val ziel = zeile.trim().split(' ').getOrNull(1) ?: return null
        if (!ziel.startsWith("/")) return null
        val befehl = ziel.substringBefore('?').trim('/')
        val parameter = formular(ziel.substringAfter('?', "")) ?: return null
        return try {
            Anfrage(URLDecoder.decode(befehl, "UTF-8"), parameter)
        } catch (e: IllegalArgumentException) {
            null // kaputte %-Kodierung
        }
    }

    /** Token aus der Kopfzeile „Authorization: Bearer …“, sonst null. */
    fun bearer(kopfzeile: String): String? {
        val i = kopfzeile.indexOf(':')
        if (i < 0 || !kopfzeile.substring(0, i).trim().equals("authorization", ignoreCase = true)) return null
        val wert = kopfzeile.substring(i + 1).trim()
        return if (wert.startsWith("bearer ", ignoreCase = true)) wert.substring(7).trim() else null
    }

    /** Höchstens so viele Favoriten. */
    const val MAX_FAVORITEN = 12

    /** Name für einen Favoriten: 1 bis 30 Zeichen, ohne „|“ und Zeilenumbruch; sonst null. */
    fun favoritName(roh: String?): String? =
        roh?.trim()?.takeIf { it.length in 1..30 && '|' !in it && it.none { c -> c.isISOControl() } }

    /** Favoriten aus dem gespeicherten Text, eine Zeile je Favorit: „Name|50|50|unten links|Jellyfin|0“. */
    fun favoriten(text: String): List<Favorit> = text.lines().mapNotNull { zeile ->
        val t = zeile.split('|')
        if (t.size != 6) return@mapNotNull null
        val name = favoritName(t[0]) ?: return@mapNotNull null
        val b = t[1].toIntOrNull()?.takeIf { it in 10..90 } ?: return@mapNotNull null
        val h = t[2].toIntOrNull()?.takeIf { it in 10..90 } ?: return@mapNotNull null
        val ecke = t[3].takeIf { it in ECKEN } ?: return@mapNotNull null
        Favorit(name, b, h, ecke, t[4], t[5] == "1")
    }.distinctBy { it.name.lowercase() }

    fun favoritenText(liste: List<Favorit>): String = liste.joinToString("\n") {
        "${it.name}|${it.breite}|${it.hoehe}|${it.ecke}|${it.quelle.replace('|', ' ').replace('\n', ' ')}|${if (it.vollbild) 1 else 0}"
    }

    /** [neu] hinzufügen oder einen gleichnamigen ersetzen; null, wenn schon [MAX_FAVORITEN] da sind. */
    fun favoritMerken(liste: List<Favorit>, neu: Favorit): List<Favorit>? {
        val i = liste.indexOfFirst { it.name.equals(neu.name, ignoreCase = true) }
        if (i >= 0) return liste.toMutableList().also { it[i] = neu }
        return if (liste.size >= MAX_FAVORITEN) null else liste + neu
    }

    /** Größe als Stufe („groß“) oder als „Breite x Höhe“ in Prozent („40x45“), jeweils 10–90. */
    fun groesse(wert: String?): Pair<Int, Int>? {
        val text = wert?.trim()?.lowercase().orEmpty()
        GROESSEN.firstOrNull { it.first == text || it.first.replace("ß", "ss") == text }
            ?.let { return it.second to it.third }
        val teile = text.replace("%", "").split('x', '×').map { it.trim().toIntOrNull() }
        if (teile.size != 2) return null
        val (b, h) = teile
        return if (b != null && h != null && b in 10..90 && h in 10..90) b to h else null
    }

    /** JSON-Objekt aus Namen und Werten; Zahlen und Wahrheitswerte bleiben, alles andere wird Text. */
    fun jsonObjekt(felder: List<Pair<String, Any?>>): String = felder.joinToString(",", "{", "}") { (name, wert) ->
        json(name) + ":" + when (wert) {
            null -> "null"
            is Boolean, is Int, is Long -> wert.toString()
            else -> json(wert.toString())
        }
    }

    /** Text als JSON-Zeichenkette mit Anführungszeichen. */
    fun json(text: String): String = buildString {
        append('"')
        for (c in text) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c == '\n' -> append("\\n")
            c == '\r' -> append("\\r")
            c == '\t' -> append("\\t")
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
        append('"')
    }

    /** Seiten, die Android-Browser abweisen („nur für PCs, Macs oder Tablets“) und deshalb als PC-Browser auftreten. */
    private val NUR_PC = listOf("waipu.tv")

    /** Ob die Adresse den Browser als PC ausgeben muss. */
    fun alsPc(url: String?): Boolean {
        val host = try { java.net.URI(url?.trim() ?: return false).host?.lowercase() } catch (e: Exception) { null } ?: return false
        return NUR_PC.any { host == it || host.endsWith(".$it") }
    }

    /**
     * Kennung eines Chrome unter Windows mit derselben Chrome-Version wie der Browser-Baustein,
     * damit Seiten die passenden Funktionen erwarten. Ohne erkennbare Version eine feste.
     */
    fun pcKennung(standard: String?): String {
        val version = standard?.let { Regex("""Chrome/([0-9.]+)""").find(it)?.groupValues?.get(1) } ?: "131.0.0.0"
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }

    /** Woher Updates kommen (GitHub-Releases). */
    const val UPDATE_REPO = "uekala/spotlight"

    /**
     * „v1.12.1“ oder „mobile-v1.30.0“ → Versionsnummer; null, wenn es keine ist.
     * Ab 1.30.0 tragen die App-Releases das gemeinsame Schema `mobile-vX.Y.Z`.
     */
    fun tagVersion(tag: String?): String? =
        tag?.trim()?.removePrefix("mobile-")?.removePrefix("v")?.takeIf { Regex("""\d+(\.\d+){0,3}""").matches(it) }

    /** Ob [angeboten] neuer ist als [installiert] (Zahl für Zahl verglichen, „1.10.0“ > „1.9.2“). */
    fun neuer(installiert: String?, angeboten: String?): Boolean {
        val a = tagVersion(installiert)?.split('.')?.map { it.toInt() } ?: return angeboten != null && tagVersion(angeboten) != null
        val b = tagVersion(angeboten)?.split('.')?.map { it.toInt() } ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return y > x
        }
        return false
    }

    /**
     * Die APK für den Stick im Release (nicht die der Handy-App, nicht die Testversion): spotlight-1.27.0.apk.
     * Releases tragen eine Zeit lang zusätzlich bildfenster-….apk, weil Versionen bis 1.25 nur diesen Namen kennen.
     */
    fun istStickApk(name: String?): Boolean =
        name != null && name.endsWith(".apk") && "-test" !in name && !istHandyApk(name) &&
            (name.startsWith("spotlight-") || name.startsWith("bildfenster-"))

    /** Ob ein Datei-Name im Release die Handy-App ist (nicht die Testversion). */
    fun istHandyApk(name: String?): Boolean =
        name != null && name.startsWith("spotlight-handy-") && name.endsWith(".apk") && "-test" !in name

    /** Version aus dem Namen einer zwischengespeicherten Handy-App („handy-1.14.0.apk“ → „1.14.0“). */
    fun handyDateiVersion(name: String?): String? =
        name?.takeIf { it.startsWith("handy-") && it.endsWith(".apk") }?.removePrefix("handy-")?.removeSuffix(".apk")?.let { tagVersion(it) }

    const val MAX_HINWEIS = 200

    /** Text für das Hinweis-Banner: getrimmt, Zeilenumbrüche erlaubt, 1 bis [MAX_HINWEIS] Zeichen; sonst null. */
    fun hinweisText(wert: String?): String? =
        wert?.replace("\r", "")?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_HINWEIS }

    /**
     * Kurze Neuerungen aus dem Text eines GitHub-Release (Markdown aus dem CHANGELOG): nur die
     * Aufzählungspunkte, ohne Sternchen und Backticks, höchstens [max] Punkte. Nichts Brauchbares: "".
     */
    fun neuerungen(text: String?, max: Int = 5): String =
        text.orEmpty().lines().map { it.trim() }
            .filter { it.startsWith("- ") || it.startsWith("* ") }
            .map { it.drop(2).replace("**", "").replace("`", "").trim() }
            .filter { it.isNotEmpty() }
            .take(max)
            .joinToString("\n") { "• $it" }
}
