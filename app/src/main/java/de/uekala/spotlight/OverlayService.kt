package de.uekala.spotlight

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    @Volatile private var angezeigt = false
    private var geladeneUrl: String? = null
    private var ladefehler = false
    private var server: ControlServer? = null
    private var gestartetUm = 0L
    private var ambilight: Ambilight? = null
    /** Wann zuletzt nach der Erlaubnis zum Mitlesen gefragt wurde (elapsedRealtime), 0 = gerade nicht. */
    private var ambiAngefragtUm = 0L
    /** Warum Ambilight nicht läuft (abgelehnt, nicht eingerichtet …), mit Uhrzeit. */
    private var ambiGrund: String? = null

    /** Lädt die Seite noch einmal, wenn sie beim letzten Versuch nicht erreichbar war. */
    private val neuVersuch = Runnable { if (ladefehler && angezeigt) geladeneUrl?.let { laden(it) } }

    /** App, die gerade vorne läuft (aus der Nutzungsstatistik), null = unbekannt. */
    private var vorneApp: String? = null
    /** Bis hierhin (System.currentTimeMillis) ist die Nutzungsstatistik schon gelesen. */
    private var vorneGelesenBis = 0L
    /** Bis wann (elapsedRealtime) das dezente Fenster kurz normal zu sehen ist, 0 = nicht. */
    private var aufblendenBis = 0L

    /** Schaut alle 2 Sekunden, welche App vorne läuft, solange das Fenster zu sehen ist. */
    private val vorneBeobachten = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            val dezentPruefen = angezeigt && prefs.dezentAuto
            if (!dezentPruefen && !prefs.ambiAuto) return
            val vorher = istDezent()
            vorneLesen()
            if (angezeigt && istDezent() != vorher) layoutAktualisieren()
            kinoPruefen()
            main.postDelayed(this, VORNE_ABSTAND_MS)
        }
    }

    // ---------- Kino: Ambilight mit Film-App ----------

    /** Zuletzt lief eine Film-App vorne (eigene Fenster wie die Ambilight-Abfrage zählen nicht). */
    private var kinoFilmVorne = false
    /** Ambilight hat der Kino-Automat angeschaltet (nicht von Hand): nur dann schaltet er es auch aus. */
    private var kinoGestartet = false

    /** Film-App ist eine Weile nicht mehr vorne: Ambilight aus, Licht zurück, Home Assistant Bescheid. */
    private val kinoEnde = Runnable {
        if (kinoFilmVorne) return@Runnable
        if (kinoGestartet && prefs.ambilight) ambiSchalten("off")
        kinoGestartet = false
        haEreignis("spotlight_kino", "{\"active\":false}")
    }

    /**
     * Startet Ambilight, sobald eine Film-App (die Apps unter „Dezent“, etwa Jellyfin) nach vorne kommt,
     * und schaltet es wieder aus, wenn sie [KINO_NACHLAUF_MS] lang weg ist. Kurz andere Apps (Einstellungen,
     * Spotlights eigene Abfrage) beenden das Kino also nicht. Meldet Home Assistant spotlight_kino.
     */
    private fun kinoPruefen() {
        if (!prefs.ambiAuto) return
        val vorne = vorneApp ?: return
        if (vorne == packageName) return
        val film = Logik.filmApp(vorne, prefs.dezentApps)
        if (film == kinoFilmVorne) return
        kinoFilmVorne = film
        main.removeCallbacks(kinoEnde)
        if (!film) {
            main.postDelayed(kinoEnde, KINO_NACHLAUF_MS)
            return
        }
        if (!prefs.ambilight && prefs.an(Funktionen.AMBILIGHT)) {
            val grund = ambiSchalten("on")
            kinoGestartet = prefs.ambilight
            if (grund != null && grund != ControlServer.LAEUFT_NOCH) ambiGrund = jetzt() + " Kino: " + grund
        }
        haEreignis("spotlight_kino", "{\"active\":true,\"app\":${Logik.json(vorne)}}")
    }

    /** Nach dem kurzen Aufblenden wieder dezent. */
    private val aufblendenEnde = Runnable {
        aufblendenBis = 0
        layoutAktualisieren()
    }

    /** Blendet das Fenster aus, wenn die mit „seconds“ gewünschte Zeit um ist. */
    private val autoAus = Runnable { ausblenden() }

    /**
     * Brücke zum Steuer-Server. Der läuft in einem eigenen Thread; Fenster, WebView und
     * Einstellungen gehören dem Haupt-Thread.
     */
    private val steuerung = object : Steuerung {
        override fun token(): String = prefs.token

        override fun befehl(cmd: String, wert: String?, sekunden: Int?): String? =
            aufHauptThread(ControlServer.LAEUFT_NOCH) { ausfuehren(cmd, wert, sekunden) }

        override fun status(): String =
            aufHauptThread("""{"ok":false,"fehler":"keine antwort"}""") { statusJson() }

        override fun diagnose(): String =
            aufHauptThread("""{"ok":false,"fehler":"keine antwort"}""") { Logik.jsonObjekt(messwerte().map { it.name to it.wert }) }

        override fun einstellungen(): Einstellungen? = aufHauptThread(null) { einstellungenLesen() }

        override fun speichern(felder: Map<String, String>): String? =
            aufHauptThread("keine antwort") { einstellungenSpeichern(felder) }

        override fun ambilightSpeichern(felder: Map<String, String>): String? =
            aufHauptThread("keine antwort") { ambiEinstellungenSpeichern(felder) }

        override fun handyApk(version: String?): Pair<File?, String?> = handyApkHolen(version)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        gestartetUm = SystemClock.elapsedRealtime()
        prefs.zaehlen("starts")
        startForegroundCompat()
        steuerungFehler = null
        server = ControlServer(
            port = prefs.port,
            app = steuerung,
            beiFehler = { steuerungFehler = it },
        ).also { it.start() }
        laeuft = true
        registerReceiver(bildschirmAn, IntentFilter(Intent.ACTION_SCREEN_ON))
        main.post(vorneBeobachten) // Kino-Automat, auch wenn das Fenster aus ist
        main.postDelayed(updatePruefen, UPDATE_ERSTE_MS)
        // Ambilight lief, als die App beendet wurde (Update, Neustart, Speichermangel): nicht von selbst
        // wieder anwerfen, das entscheidet Home Assistant. Aber das Licht zurückstellen, wie es vorher war –
        // sonst bliebe die letzte Farbe stehen und würde beim nächsten Start als „vorher“ gemerkt.
        if (prefs.ambilight) {
            prefs.ambilight = false
            ambiGrund = jetzt() + " nach Neustart der App aus, Licht zurückgestellt"
            lichtZurueckstellen()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val cmd = intent?.action
        if (intent != null && cmd == ACTION_AMBI_ERLAUBT) {
            ambiErlaubt(intent)
            return START_STICKY
        }
        if (intent != null && cmd == ACTION_AMBI_ABGELEHNT) {
            ambiAngefragtUm = 0
            prefs.ambilight = false
            ambiGrund = jetzt() + " " + (intent.getStringExtra(EXTRA_WERT) ?: "abgelehnt")
            return START_STICKY
        }
        if (cmd != null) {
            ausfuehren(cmd, intent.getStringExtra(EXTRA_WERT))
        } else {
            // Android hat den Dienst nach einem Abbruch neu gestartet (meist: Speichermangel).
            prefs.zaehlen("neustarts")
        }
        if (cmd == null && prefs.sichtbar) {
            // Fenster wiederherstellen –
            // außer die Zeit fürs automatische Ausblenden ist inzwischen um.
            val rest = prefs.ausblendenUm - System.currentTimeMillis()
            if (prefs.ausblendenUm == 0L) {
                zeigen()
            } else if (rest > 0 && zeigen() == null) {
                main.postDelayed(autoAus, rest)
            } else {
                prefs.sichtbar = false
                prefs.ausblendenUm = 0
            }
        }
        return START_STICKY
    }

    /**
     * Führt [block] im Haupt-Thread aus und wartet auf das Ergebnis; dauert es zu lange, gilt [ersatz].
     * Das erste Einblenden braucht auf einem Stick einige Sekunden, weil Android dabei den Browser lädt.
     */
    private fun <T> aufHauptThread(ersatz: T, block: () -> T): T {
        val aufgabe = FutureTask(Callable { block() })
        main.post(aufgabe)
        return try {
            aufgabe.get(WARTEN_S, TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "Befehl nicht ausgeführt", e)
            ersatz
        }
    }

    /** Gibt null zurück, wenn der Befehl geklappt hat, sonst den Grund. */
    private fun ausfuehren(cmd: String, wert: String?, sekunden: Int? = null): String? {
        if (sekunden == -1) return "seconds 1 bis ${Logik.MAX_SEKUNDEN}"
        if (cmd == "notify") return hinweis(wert, sekunden)
        if (cmd == "peek") return aufblenden(sekunden ?: AUFBLENDEN_S)
        val dezentVorher = angezeigt && istDezent()
        val grund = ausfuehrenOhneZeit(cmd, wert)
        // Neues im dezenten Fenster (etwa die Kamera, wenn es klingelt): kurz deutlich zeigen.
        if (grund == null && dezentVorher && cmd in NEUER_INHALT) aufblenden(AUFBLENDEN_S)
        // Jedes neue Einblenden setzt die Zeit neu: mit „seconds“ läuft sie ab jetzt, ohne bleibt das Fenster.
        if (grund == null && cmd in MIT_ZEIT && angezeigt) {
            main.removeCallbacks(autoAus)
            if (sekunden != null) {
                prefs.ausblendenUm = System.currentTimeMillis() + sekunden * 1000L
                main.postDelayed(autoAus, sekunden * 1000L)
            } else {
                prefs.ausblendenUm = 0
            }
        }
        return grund
    }

    private fun ausfuehrenOhneZeit(cmd: String, wert: String?): String? {
        when (cmd) {
            "show" -> return zeigen()
            "hide" -> ausblenden()
            "toggle" -> if (angezeigt) ausblenden() else return zeigen()
            "reload" -> { geladeneUrl = null; if (angezeigt) laden() }
            "next" -> { prefs.naechsteQuelle(); geladeneUrl = null; return zeigen() }
            "source" -> {
                if (wert == null || !prefs.waehleQuelle(wert)) return "quelle unbekannt"
                geladeneUrl = null
                return zeigen()
            }
            "url" -> {
                val ziel = Logik.zumAbspielen(wert) ?: return "nur http- und https-adressen"
                zeigen(laden = false)?.let { return it }
                laden(ziel)
            }
            "corner" -> {
                if (wert == null || wert !in Prefs.ECKEN) return "ecke unbekannt"
                prefs.ecke = wert
                layoutAktualisieren()
            }
            "size" -> {
                val schritt = Logik.groessenSchritt(wert)
                val (b, h) = if (schritt != null) {
                    Logik.naechsteGroesse(prefs.breiteProzent, prefs.hoeheProzent, schritt)
                } else {
                    Logik.groesse(wert) ?: return "größe unbekannt"
                }
                prefs.breiteProzent = b; prefs.hoeheProzent = h
                // Eine Größe wählen heißt: wieder klein in der Ecke, und zwar so groß wie gewählt.
                prefs.vollbild = false
                prefs.dezent = false
                layoutAktualisieren()
            }
            "mode" -> {
                val ziel = if (wert.isNullOrBlank() || wert.trim().lowercase() == "toggle") {
                    Logik.MODI[(Logik.MODI.indexOf(modus()) + 1) % Logik.MODI.size]
                } else {
                    Logik.modus(wert) ?: return "modus unbekannt (bild im bild, dezent, vollbild, aus)"
                }
                return modusSetzen(ziel)
            }
            "opacity" -> {
                val d = wert?.trim()?.removeSuffix("%")?.trim()?.toIntOrNull()
                if (d == null || d !in 20..100) return "deckkraft 20 bis 100"
                prefs.deckkraft = d
                layoutAktualisieren()
            }
            "subtle" -> {
                val an = Logik.schalter(wert, modus() == Logik.DEZENT) ?: return "on, off oder toggle"
                return modusSetzen(if (an) Logik.DEZENT else if (prefs.vollbild) Logik.VOLLBILD else Logik.BILD_IM_BILD)
            }
            "subtle_auto" -> {
                prefs.dezentAuto = Logik.schalter(wert, prefs.dezentAuto) ?: return "on, off oder toggle"
                if (!prefs.dezentAuto) vorneApp = null
                main.post(vorneBeobachten)
                layoutAktualisieren()
            }
            "ambilight_auto" -> {
                prefs.ambiAuto = Logik.schalter(wert, prefs.ambiAuto) ?: return "on, off oder toggle"
                if (!prefs.ambiAuto) { main.removeCallbacks(kinoEnde); kinoFilmVorne = false; kinoGestartet = false }
                main.post(vorneBeobachten)
            }
            "layout" -> layoutAktualisieren()
            "ambilight" -> return ambiSchalten(wert)
            "feature" -> return funktionSchalten(wert)
            "click" -> {
                val text = wert?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 } ?: return "text des knopfs, z. b. jetzt fernsehen"
                val wv = webView ?: return "fenster nicht geladen"
                wv.evaluateJavascript(Logik.klickJs(text), null)
            }
            "video" -> {
                val befehl = Logik.videoBefehl(wert) ?: return "next, previous, pause, play, forward oder rewind"
                val wv = webView ?: return "fenster nicht geladen"
                val ziel = geladeneUrl
                val spulen = when (befehl) { "forward" -> Logik.SPULEN_S; "rewind" -> -Logik.SPULEN_S; else -> 0 }
                val youtube = ziel != null && Logik.youtube(ziel) != null
                if (spulen != 0) {
                    wv.evaluateJavascript(if (youtube) Logik.youtubeSpulenJs(spulen) else Logik.spulenJs(spulen), null)
                } else if (youtube) {
                    wv.evaluateJavascript(Logik.youtubeBefehlJs(befehl + "Video"), null)
                } else when (befehl) {
                    "pause", "play" -> wv.evaluateJavascript(Logik.medienJs(befehl == "play"), null)
                    else -> return "nächstes und vorheriges nur bei youtube-links"
                }
            }
            "key" -> {
                val taste = Logik.taste(wert) ?: return "hoch, runter, links, rechts, ok, zurück oder löschen"
                val wv = webView ?: return "fenster nicht geladen"
                if (taste == "zurück") {
                    zurueck(wv)
                } else {
                    val code = when (taste) {
                        "hoch" -> KeyEvent.KEYCODE_DPAD_UP
                        "runter" -> KeyEvent.KEYCODE_DPAD_DOWN
                        "links" -> KeyEvent.KEYCODE_DPAD_LEFT
                        "rechts" -> KeyEvent.KEYCODE_DPAD_RIGHT
                        "löschen" -> KeyEvent.KEYCODE_DEL
                        else -> KeyEvent.KEYCODE_DPAD_CENTER
                    }
                    wv.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                    wv.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                }
            }
            "type" -> {
                val text = wert?.takeIf { it.isNotEmpty() && it.length <= Logik.MAX_TIPPEN } ?: return "text 1 bis ${Logik.MAX_TIPPEN} zeichen"
                val wv = webView ?: return "fenster nicht geladen"
                wv.evaluateJavascript(Logik.tippenJs(text), null)
            }
            "volume" -> {
                val richtung = Logik.lautstaerke(wert) ?: return "lauter, leiser oder stumm"
                val am = getSystemService(AudioManager::class.java) ?: return "lautstärke nicht erreichbar"
                val schritt = when (richtung) {
                    "lauter" -> AudioManager.ADJUST_RAISE
                    "leiser" -> AudioManager.ADJUST_LOWER
                    else -> AudioManager.ADJUST_TOGGLE_MUTE
                }
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, schritt, AudioManager.FLAG_SHOW_UI)
            }
            "repeat" -> {
                prefs.wiederholen = when (wert?.trim()?.lowercase()) {
                    null, "", "toggle" -> !prefs.wiederholen
                    "on", "an", "ein", "true", "1" -> true
                    "off", "aus", "false", "0" -> false
                    else -> return "on, off oder toggle"
                }
                val ziel = geladeneUrl
                // Der YouTube-Player nimmt die Schleife nur beim Laden an; andere Seiten sofort.
                if (ziel != null && Logik.youtube(ziel) != null) laden(ziel)
                else webView?.evaluateJavascript(Logik.wiederholenJs(prefs.wiederholen), null)
            }
            "favorite" -> {
                val f = Logik.favoriten(prefs.favoritenText).firstOrNull { it.name.equals(wert?.trim(), ignoreCase = true) }
                    ?: return "favorit unbekannt"
                prefs.breiteProzent = f.breite; prefs.hoeheProzent = f.hoehe; prefs.ecke = f.ecke
                if (f.quelle.isNotEmpty() && prefs.aktuelleQuelle()?.name != f.quelle && prefs.waehleQuelle(f.quelle)) geladeneUrl = null
                return modusSetzen(if (f.vollbild) Logik.VOLLBILD else Logik.BILD_IM_BILD)
            }
            "favorite_save" -> {
                val name = Logik.favoritName(wert) ?: return "name 1 bis 30 zeichen, ohne |"
                val neu = Favorit(name, prefs.breiteProzent, prefs.hoeheProzent, prefs.ecke, prefs.aktuelleQuelle()?.name.orEmpty(), prefs.vollbild)
                val liste = Logik.favoritMerken(Logik.favoriten(prefs.favoritenText), neu)
                    ?: return "höchstens ${Logik.MAX_FAVORITEN} favoriten"
                prefs.favoritenText = Logik.favoritenText(liste)
            }
            "source_save" -> {
                val adresse = webView?.url ?: geladeneUrl ?: return "keine seite geladen"
                if (!adresse.startsWith("http://") && !adresse.startsWith("https://")) return "diese seite lässt sich nicht als quelle merken"
                if (Logik.rechnerVon(adresse) == Logik.rechnerVon(Logik.YOUTUBE_HERKUNFT)) return "eingebettete videos lassen sich nicht als quelle merken"
                val text = Logik.quelleSetzen(prefs.quellenText, wert, adresse) ?: return "name 1 bis 40 zeichen, ohne ="
                prefs.quellenText = text
                prefs.waehleQuelle(wert!!.trim())
                geladeneUrl = adresse
            }
            "favorite_delete" -> {
                val alt = Logik.favoriten(prefs.favoritenText)
                val neu = alt.filterNot { it.name.equals(wert?.trim(), ignoreCase = true) }
                if (neu.size == alt.size) return "favorit unbekannt"
                prefs.favoritenText = Logik.favoritenText(neu)
            }
            "ambilight_style" -> {
                prefs.ambiStil = (AmbiLogik.stil(wert) ?: return "stil: ruhig, normal oder dynamisch").name
            }
            "ambilight_brightness" -> {
                val n = wert?.trim()?.removeSuffix("%")?.trim()?.toIntOrNull()
                if (n == null || n !in 5..100) return "helligkeit 5 bis 100"
                prefs.ambiHelligkeit = n // wirkt beim nächsten Bild
            }
            "ambilight_source" -> {
                prefs.ambiQuelle = AmbiLogik.quelle(wert) ?: return "auto, fenster oder hintergrund"
            }
            "ambilight_window" -> {
                prefs.ambiNurFenster = when (wert?.trim()?.lowercase()) {
                    null, "", "toggle" -> !prefs.ambiNurFenster
                    "on", "an", "ein", "true", "1" -> true
                    "off", "aus", "false", "0" -> false
                    else -> return "on, off oder toggle"
                }
            }
            "start_mode" -> {
                prefs.startModus = Logik.startModus(wert) ?: return "aus, bild im bild, vollbild oder zuletzt"
            }
            "zoom" -> {
                val wv = webView ?: return "fenster nicht geladen"
                val rechner = Logik.rechnerVon(wv.url ?: geladeneUrl) ?: return "keine seite geladen"
                val alt = Logik.zooms(prefs.zoomText)
                val neu = Logik.zoom(wert, alt[rechner] ?: 100) ?: return "kleiner, größer, normal, anpassen oder 25 bis 200"
                prefs.zoomText = Logik.zoomText(alt + (rechner to neu))
                seiteSkalieren(wv)
            }
            "update" -> return update(wert)
            "sleep" -> {
                val min = Logik.schlafMinuten(wert) ?: return "minuten 1 bis ${Logik.MAX_SCHLAF_MIN}, oder aus"
                main.removeCallbacks(schlafen)
                main.removeCallbacks(schlafWarnung)
                schlafUm = 0
                if (min > 0) {
                    schlafUm = System.currentTimeMillis() + min * 60_000L
                    main.postDelayed(schlafen, min * 60_000L)
                    if (min > 1) main.postDelayed(schlafWarnung, (min - 1) * 60_000L)
                }
            }
            ACTION_START -> Unit // nur Dienst + HTTP-Server starten
            ACTION_EINSCHALTEN -> eingeschaltet(nachNeustart = true)
        }
        return null
    }

    /**
     * Der Stick wurde eingeschaltet (Neustart oder Aufwachen aus dem Standby): Fenster so zeigen, wie
     * unter „Beim Einschalten“ gewählt. Kurz warten, damit der Startbildschirm des Sticks zuerst da ist.
     */
    private fun eingeschaltet(nachNeustart: Boolean) {
        if (prefs.quellen().any { Logik.tailscaleAdresse(it.url) }) tailscaleAnstossen()
        main.removeCallbacks(startModusAnwenden)
        main.removeCallbacks(updatePruefen)
        startNachNeustart = nachNeustart
        main.postDelayed(startModusAnwenden, EINSCHALTEN_WARTEN_MS)
    }

    private var startNachNeustart = false

    private val startModusAnwenden = Runnable {
        when (val m = prefs.startModus) {
            Logik.AUS -> Unit
            // Aus dem Standby steht das Fenster noch wie vorher; nur nach einem Neustart wiederherstellen.
            Logik.ZULETZT -> if (startNachNeustart && prefs.sichtbar) {
                modusSetzen(if (prefs.vollbild) Logik.VOLLBILD else if (prefs.dezent) Logik.DEZENT else Logik.BILD_IM_BILD)
            }
            else -> modusSetzen(m)
        }
    }

    /** Meldet das Aufwachen aus dem Standby; ein Neustart kommt über den BootReceiver. */
    private val bildschirmAn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON) eingeschaltet(nachNeustart = false)
        }
    }

    private val updater by lazy { Updater(this) { prefs.githubToken } }
    /** Version auf GitHub, wenn sie neuer ist als die installierte. */
    @Volatile private var updateNeu: String? = null
    private var updateZustand = ""
    /** Neuerungen der gefundenen Version, aus dem Text des GitHub-Release. */
    @Volatile private var updateNeuerungen = ""
    @Volatile private var updateLaeuft = false

    /** /update?value=check sucht nur, install (oder leer) installiert auch. */
    private fun update(wert: String?): String? {
        if (!prefs.an(Funktionen.UPDATES)) return "updates sind ausgeschaltet: unter funktionen einschalten"
        val installieren = when (wert?.trim()?.lowercase()) {
            null, "", "install", "installieren", "jetzt" -> true
            "check", "suchen", "prüfen", "pruefen" -> false
            else -> return "check oder install"
        }
        if (!updateLaeuft) updateStarten(installieren)
        return ControlServer.LAEUFT_NOCH
    }

    private fun updateStarten(installieren: Boolean) {
        updateLaeuft = true
        updateZustand = "Suche läuft"
        val installiert = version()
        Thread {
            val text = try {
                val a = updater.neueste()
                when {
                    a == null -> "Im neuesten Release ist keine APK für den Stick"
                    !Logik.neuer(installiert, a.version) -> { updateNeu = null; updateNeuerungen = ""; "Spotlight ist aktuell" }
                    !installieren -> { updateNeu = a.version; updateNeuerungen = a.neuerungen; "Version ${a.version} ist da" }
                    else -> {
                        updateNeu = a.version
                        updateNeuerungen = a.neuerungen
                        main.post { updateZustand = "Lädt ${a.version}" }
                        prefs.updateMeldung = ""
                        val apk = updater.laden(a)
                        // Das Update beendet die App gleich: Anmeldungen vorher sichern.
                        CookieManager.getInstance().flush()
                        updater.installieren(apk)
                        "Version ${a.version} an Android übergeben"
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Update", e)
                "Fehler: " + (e.message ?: e.javaClass.simpleName)
            }
            main.post { updateZustand = "$text (${jetzt()})"; updateLaeuft = false }
        }.start()
    }

    /**
     * Sucht regelmäßig nach Updates. Installiert selbst, wenn das Fenster gerade nicht zu sehen ist
     * und Android nicht nachfragen muss (Spotlight hat sich schon einmal selbst installiert).
     */
    private val updatePruefen: Runnable = object : Runnable {
        override fun run() {
            main.removeCallbacks(this)
            main.postDelayed(this, UPDATE_ABSTAND_MS)
            if (!prefs.an(Funktionen.UPDATES) || updateLaeuft) return
            // Ohne „von selbst installieren“ nur suchen, damit Handy-App und Einrichtungsseite die neue Version zeigen.
            updateStarten(installieren = prefs.updateAuto && !angezeigt && ohneRueckfrage())
        }
    }

    /** Ab Android 12 installiert Spotlight Updates ohne Rückfrage, sobald es selbst der Installierer ist. */
    private fun ohneRueckfrage(): Boolean = Build.VERSION.SDK_INT >= 31 && try {
        packageManager.getInstallSourceInfo(packageName).installingPackageName == packageName
    } catch (e: Exception) { false }

    // ---------- Handy-App für das Handy bereithalten ----------

    @Volatile private var handyLaedt = false
    @Volatile private var handyFehler: String? = null

    private fun handyDateien(): List<File> =
        cacheDir.listFiles()?.filter { Logik.handyDateiVersion(it.name) != null }.orEmpty()

    /**
     * Das Handy fragt nach der Handy-App. Liegt eine passende im Zwischenspeicher, kommt sie gleich;
     * sonst holt der Stick sie mit seinem GitHub-Token im Hintergrund, und das Handy fragt wieder nach.
     * Läuft im Server-Thread.
     */
    private fun handyApkHolen(gewuenscht: String?): Pair<File?, String?> {
        val vorhanden = handyDateien().maxWithOrNull(Comparator { a, b ->
            when {
                Logik.neuer(Logik.handyDateiVersion(a.name), Logik.handyDateiVersion(b.name)) -> -1
                Logik.neuer(Logik.handyDateiVersion(b.name), Logik.handyDateiVersion(a.name)) -> 1
                else -> 0
            }
        })
        val version = vorhanden?.let { Logik.handyDateiVersion(it.name) }
        if (vorhanden != null && (gewuenscht == null || !Logik.neuer(version, gewuenscht))) return vorhanden to null
        synchronized(this) {
            handyFehler?.let { handyFehler = null; return null to it }
            if (!handyLaedt) {
                handyLaedt = true
                Thread { handyApkLaden(gewuenscht) }.start()
            }
        }
        return null to ControlServer.LAEUFT_NOCH
    }

    private fun handyApkLaden(gewuenscht: String?) {
        try {
            val a = updater.neuesteHandy() ?: throw IOException("im neuesten release ist keine handy-app")
            val zwischen = File(cacheDir, "handy-laden.tmp")
            updater.laden(a, zwischen)
            handyDateien().forEach { it.delete() }
            if (!zwischen.renameTo(File(cacheDir, "handy-${a.version}.apk"))) throw IOException("speichern fehlgeschlagen")
            if (gewuenscht != null && Logik.neuer(a.version, gewuenscht)) {
                handyFehler = "neueste handy-app auf github ist ${a.version}"
            }
        } catch (e: Exception) {
            Log.w(TAG, "Handy-App laden", e)
            handyFehler = e.message ?: e.javaClass.simpleName
        } finally {
            handyLaedt = false
        }
    }

    // ---------- Hinweis-Banner ----------

    private var hinweisAnsicht: TextView? = null
    /** Banner sanft ausblenden statt hart wegnehmen. */
    private val hinweisWeg = Runnable {
        val ansicht = hinweisAnsicht
        if (ansicht == null) return@Runnable
        ansicht.animate().alpha(0f).setDuration(EINBLENDEN_MS).withEndAction {
            if (hinweisAnsicht === ansicht) hinweisEntfernen()
        }.start()
    }

    /**
     * Zeigt [wert] als Banner oben in der Mitte, über der TV-App und dem Fenster, auch wenn das Fenster
     * aus ist. Nach [sekunden] (Standard 10) verschwindet es. Leerer Text nimmt den Hinweis weg.
     */
    private fun hinweis(wert: String?, sekunden: Int?): String? {
        if (wert.isNullOrBlank()) {
            hinweisEntfernen()
            return null
        }
        val text = Logik.hinweisText(wert) ?: return "hinweis 1 bis ${Logik.MAX_HINWEIS} zeichen"
        if (!Settings.canDrawOverlays(this)) return "overlay-berechtigung fehlt"
        val (bildB, bildH) = bildschirm()
        val ansicht = hinweisAnsicht ?: TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, bildH / 30f)
            val rand = bildH / 40
            setPadding(rand * 2, rand, rand * 2, rand)
            gravity = Gravity.CENTER
            maxWidth = bildB * 7 / 10
            maxLines = 5
            background = GradientDrawable().apply {
                setColor(0xE6141022.toInt())
                cornerRadius = bildH / 50f
                setStroke(maxOf(2, bildH / 360), 0xFF41BDF5.toInt())
            }
        }.also { neu ->
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = bildH / 20
            }
            try {
                wm.addView(neu, lp)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Hinweis", e)
                return "hinweis ging nicht: ${e.message}"
            }
            hinweisAnsicht = neu
            neu.alpha = 0f
        }
        ansicht.text = text
        // Kommt ein neuer Hinweis, während der alte gerade verblasst: wieder voll zeigen.
        ansicht.animate().cancel()
        if (ansicht.alpha < 1f) ansicht.animate().alpha(1f).setDuration(EINBLENDEN_MS).start()
        main.removeCallbacks(hinweisWeg)
        main.postDelayed(hinweisWeg, (sekunden ?: HINWEIS_S) * 1000L)
        return null
    }

    private fun hinweisEntfernen() {
        main.removeCallbacks(hinweisWeg)
        val ansicht = hinweisAnsicht ?: return
        hinweisAnsicht = null
        try { wm.removeView(ansicht) } catch (e: RuntimeException) { Log.w(TAG, "Hinweis war schon weg", e) }
    }

    /** Bild im Bild, dezent, Vollbild oder aus – wie das Fenster gerade steht (dezent: von Hand gewählt). */
    private fun modus(): String = when {
        !angezeigt -> Logik.AUS
        prefs.vollbild -> Logik.VOLLBILD
        prefs.dezent -> Logik.DEZENT
        else -> Logik.BILD_IM_BILD
    }

    /** Ob das Fenster gerade dezent aussieht: von Hand gewählt oder weil eine Film-App vorne läuft. */
    private fun istDezent(): Boolean = Logik.dezent(
        manuell = prefs.dezent,
        auto = prefs.dezentAuto,
        vorne = vorneApp,
        apps = Logik.apps(prefs.dezentApps).orEmpty(),
        vollbild = prefs.vollbild,
        aufgeblendet = SystemClock.elapsedRealtime() < aufblendenBis,
    )

    /** Breite und Höhe des Fensters in % des Bildes, so wie es gerade zu sehen ist (nicht im Vollbild). */
    private fun fensterProzent(): Pair<Int, Int> =
        if (istDezent()) prefs.dezentGroesse to prefs.dezentGroesse else prefs.breiteProzent to prefs.hoeheProzent

    /** Zeigt das dezente Fenster [sekunden] lang normal; ist es aus, kommt es so lange als Bild im Bild. */
    private fun aufblenden(sekunden: Int): String? {
        if (!angezeigt) {
            zeigen()?.let { return it }
            main.removeCallbacks(autoAus)
            prefs.ausblendenUm = System.currentTimeMillis() + sekunden * 1000L
            main.postDelayed(autoAus, sekunden * 1000L)
        }
        aufblendenBis = SystemClock.elapsedRealtime() + sekunden * 1000L
        main.removeCallbacks(aufblendenEnde)
        main.postDelayed(aufblendenEnde, sekunden * 1000L)
        layoutAktualisieren()
        return null
    }

    /** Ob Spotlight sehen darf, welche App vorne läuft (Nutzungszugriff, einmal per adb erlauben). */
    private fun nutzungErlaubt(): Boolean = try {
        val ops = getSystemService(AppOpsManager::class.java)
        val modus = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        }
        modus == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    /** Liest aus der Nutzungsstatistik, welche App zuletzt nach vorne kam. */
    private fun vorneLesen() {
        if (!nutzungErlaubt()) { vorneApp = null; return }
        try {
            val usm = getSystemService(UsageStatsManager::class.java) ?: return
            val jetzt = System.currentTimeMillis()
            val ereignisse = usm.queryEvents(maxOf(vorneGelesenBis, jetzt - VORNE_RUECKBLICK_MS), jetzt)
            val e = UsageEvents.Event()
            while (ereignisse.hasNextEvent()) {
                ereignisse.getNextEvent(e)
                // 1 = MOVE_TO_FOREGROUND, ab Android 10 ACTIVITY_RESUMED
                if (e.eventType == 1) vorneApp = e.packageName
            }
            vorneGelesenBis = jetzt
        } catch (e: Exception) {
            Log.w(TAG, "Nutzungsstatistik", e)
        }
    }

    private fun modusSetzen(ziel: String): String? {
        if (ziel == Logik.AUS) {
            ausblenden()
            return null
        }
        prefs.vollbild = ziel == Logik.VOLLBILD
        prefs.dezent = ziel == Logik.DEZENT
        // Bewusst „Bild im Bild“ gewählt: auch das kurze Aufblenden endet hier nicht von selbst in dezent.
        if (ziel == Logik.DEZENT) { aufblendenBis = 0; main.removeCallbacks(aufblendenEnde) }
        zeigen()?.let { return it }
        layoutAktualisieren()
        return null
    }

    private fun zeigen(laden: Boolean = true): String? {
        if (!Settings.canDrawOverlays(this)) return "overlay-berechtigung fehlt"
        if (laden && geladeneUrl == null && prefs.aktuelleQuelle() == null) return "keine quelle eingetragen"
        val wv = webView ?: erstelleWebView().also { webView = it }
        if (!angezeigt) {
            try {
                wm.addView(wv, parameter())
            } catch (e: RuntimeException) {
                Log.e(TAG, "Fenster lässt sich nicht einblenden", e)
                return "fenster nicht einblendbar"
            }
            angezeigt = true
            prefs.sichtbar = true
            fokusSetzen(wv)
            abdunkeln(wv)
            eckenRunden(wv)
            // Sanft einblenden statt plötzlich ins Bild springen.
            wv.alpha = 0f
            wv.animate().alpha(1f).setDuration(EINBLENDEN_MS).start()
            main.post(vorneBeobachten)
            wv.onResume()
            wv.evaluateJavascript(JS_WEITER, null)
        }
        if (laden && (geladeneUrl == null || ladefehler)) laden(geladeneUrl)
        return null
    }

    private fun ausblenden() {
        main.removeCallbacks(autoAus)
        prefs.ausblendenUm = 0
        prefs.sichtbar = false
        entfernen(pausieren = true)
        CookieManager.getInstance().flush()
    }

    /** Nimmt das Fenster vom Bildschirm. Die Seite bleibt geladen, Ton und Video halten an. */
    private fun entfernen(pausieren: Boolean) {
        if (!angezeigt) return
        webView?.let { wv ->
            if (pausieren) {
                wv.evaluateJavascript(JS_PAUSE, null)
                wv.onPause()
            }
            try { wm.removeView(wv) } catch (e: RuntimeException) { Log.w(TAG, "Fenster war schon weg", e) }
        }
        angezeigt = false
    }

    private fun laden(url: String? = null) {
        val ziel = url ?: prefs.aktuelleQuelle()?.url ?: return
        main.removeCallbacks(neuVersuch)
        ladefehler = false
        geladeneUrl = ziel
        val video = Logik.youtube(ziel)
        val kamera = Logik.kamera(ziel)
        if (Logik.tailscaleAdresse(ziel)) tailscaleAnstossen()
        if (kamera != null && !prefs.an(Funktionen.HOME_ASSISTANT)) {
            prefs.letzterFehler = jetzt() + " Kamera: Funktion Home Assistant ist aus"
            webView?.loadDataWithBaseURL(null, Logik.hinweisSeite("Für Kameras unter Funktionen „Home Assistant“ einschalten."), "text/html", "utf-8", null)
            return
        } else if (kamera != null) {
            // Livebild aus Home Assistant; das Token geht nur im Kopf dieser einen Anfrage mit.
            if (prefs.haAdresse.isBlank() || prefs.haToken.isBlank()) {
                prefs.letzterFehler = jetzt() + " Kamera: Adresse und Token von Home Assistant fehlen (unter Ambilight eintragen)"
                webView?.loadDataWithBaseURL(null, Logik.hinweisSeite("Für Kameras unter Ambilight Adresse und Token von Home Assistant eintragen."), "text/html", "utf-8", null)
                return
            }
            webView?.loadUrl(Logik.kameraAdresse(prefs.haAdresse, kamera), mapOf("Authorization" to "Bearer ${prefs.haToken}"))
        } else if (video != null) {
            // Eingebettete YouTube-Videos brauchen eine Seite, von der sie kommen (sonst Fehler 153).
            webView?.loadDataWithBaseURL(Logik.YOUTUBE_HERKUNFT, Logik.youtubeSeite(video, prefs.wiederholen), "text/html", "utf-8", null)
        } else {
            // Waipu lässt seinen Web-Player nur PC-Browser öffnen: dort als Chrome unter Windows auftreten.
            webView?.settings?.userAgentString = if (seitenAnpassen(ziel)) Logik.pcKennung(WebSettings.getDefaultUserAgent(this)) else null
            webView?.loadUrl(ziel)
        }
    }

    private fun layoutAktualisieren() {
        val wv = webView ?: return
        if (angezeigt) {
            wm.updateViewLayout(wv, parameter())
            fokusSetzen(wv)
            abdunkeln(wv)
            eckenRunden(wv)
        }
    }

    /**
     * Im Bild im Bild (und dezent) bekommt das Fenster runde Ecken, wie ein eigenes Bild über dem
     * Fernsehbild statt eines harten Rechtecks. Im Vollbild bleibt es eckig und füllt alles.
     */
    private fun eckenRunden(wv: WebView) {
        if (prefs.vollbild) {
            wv.clipToOutline = false
            wv.outlineProvider = ViewOutlineProvider.BACKGROUND
            return
        }
        val radius = bildschirm().second / ECKEN_TEILER
        wv.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        wv.clipToOutline = true
        wv.invalidateOutline()
    }

    /** Zurück: erst eine offene Auswahlliste (siehe Logik.AUSWAHL_JS) schließen, sonst eine Seite zurück, auf der ersten ins Bild im Bild. */
    private fun zurueck(wv: WebView) {
        wv.evaluateJavascript("!!(window.spotlightMenuZu&&window.spotlightMenuZu())") { war ->
            if (war == "true") return@evaluateJavascript
            if (wv.canGoBack()) wv.goBack() else if (prefs.vollbild) modusSetzen(Logik.BILD_IM_BILD)
        }
    }

    /** Lautstärke des Sticks in Prozent, -1 = unbekannt. */
    private fun lautstaerkeProzent(): Int = try {
        val am = getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (am.isStreamMute(AudioManager.STREAM_MUSIC)) 0 else if (max > 0) am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max else -1
    } catch (e: RuntimeException) { -1 }

    /** Legt im dezenten Fenster eine halbdurchsichtige schwarze Schicht über die Seite. */
    private fun abdunkeln(wv: WebView) {
        val stufe = if (istDezent()) prefs.dezentAbdunkeln else 0
        wv.foreground = if (stufe == 0) null else ColorDrawable(Color.argb(stufe * 255 / 100, 0, 0, 0))
    }

    /**
     * Im Vollbild bedient die Fernbedienung das Fenster (Jellyfin mit den Pfeiltasten), sonst
     * bekommt sie die App darunter. Zurück geht im Vollbild eine Seite zurück, auf der ersten
     * Seite wieder ins Bild im Bild.
     */
    private fun fokusSetzen(wv: WebView) {
        val voll = prefs.vollbild
        wv.isFocusable = voll
        wv.isFocusableInTouchMode = voll
        if (voll) wv.requestFocus() else wv.clearFocus()
    }

    /** Seitengröße, die für die Seite im Fenster gemerkt ist (100 = wie die Seite es will). */
    private fun seitenZoom(): Int = Logik.zoomFuer(prefs.zoomText, webView?.url ?: geladeneUrl)

    /** Stellt die Seite auf die gemerkte Seitengröße, passend zur aktuellen Breite des Fensters. */
    private fun seiteSkalieren(wv: WebView, url: String? = wv.url ?: geladeneUrl) {
        val breiteCss = Math.round(wv.width / resources.displayMetrics.density)
        if (breiteCss <= 0) return
        val zoom = Logik.zoomFuer(prefs.zoomText, url)
        val js = if (zoom == Logik.ANPASSEN) {
            Logik.anpassenJs(breiteCss, Math.round(bildschirm().first / resources.displayMetrics.density))
        } else {
            Logik.zoomJs(breiteCss, zoom)
        }
        wv.evaluateJavascript(js, null)
        // Im kleinen Fenster lässt sich nicht scrollen: Nach dem Umrechnen immer den Anfang der Seite zeigen,
        // sonst bleibt beim Wechsel der Größe ein Stück oben abgeschnitten.
        if (zoom == Logik.ANPASSEN && !prefs.vollbild) wv.evaluateJavascript(SEITENANFANG_JS, null)
    }

    @SuppressLint("ClickableViewAccessibility") // das Fenster ist nur Anzeige und nimmt keine Eingaben an
    private fun erstelleWebView() = WebView(this).apply {
        setBackgroundColor(Color.BLACK)
        isFocusable = false
        setOnKeyListener { v, code, ereignis ->
            if (code != KeyEvent.KEYCODE_BACK || !prefs.vollbild) return@setOnKeyListener false
            if (ereignis.action == KeyEvent.ACTION_UP) zurueck(v as WebView)
            true
        }
        // Berührungen und Mausrad verwerfen, falls das Fenster sie bekommt (siehe parameter())
        setOnTouchListener { _, _ -> true }
        setOnGenericMotionListener { _, _ -> true }
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        // Anmeldungen behalten: Cookies an, auch die von Anmeldediensten anderer Adressen (Waipu, Google).
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.mediaPlaybackRequiresUserGesture = false // Jellyfin-Videos spielen ohne Klick
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        // Das Fenster zeigt nur Webseiten, nie Dateien oder Inhalte anderer Apps.
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        // Bild im Bild ↔ Vollbild: die Seitengröße hängt an der Breite, also neu rechnen.
        addOnLayoutChangeListener { v, l, _, r, _, altL, _, altR, _ ->
            if (r - l != altR - altL) seiteSkalieren(v as WebView)
        }
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                seiteSkalieren(view, url)
                view.evaluateJavascript(Logik.AUSWAHL_JS, null)
                view.evaluateJavascript(Logik.NAVI_JS, null)
                // Anmeldungen (Cookies) gleich auf Platte schreiben: Ein Update oder Neustart beendet
                // die App ohne Vorwarnung, und frische Cookies gingen sonst verloren.
                CookieManager.getInstance().flush()
                if (prefs.wiederholen) view.evaluateJavascript(Logik.wiederholenJs(true), null)
                if (seitenAnpassen(url)) view.evaluateJavascript(Logik.klickJs(Logik.WAIPU_WILLKOMMEN, sekunden = 60), null)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    spaeterNeuVersuchen("${error.description} (${request.url.host ?: "?"})")
                    fehlerZeigen(view, request.url.host.orEmpty(), error.description?.toString().orEmpty())
                }
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                // 502/503: Home Assistant oder der Proxy davor startet gerade
                if (request.isForMainFrame && response.statusCode >= 500) {
                    spaeterNeuVersuchen("HTTP ${response.statusCode} (${request.url.host ?: "?"})")
                    fehlerZeigen(view, request.url.host.orEmpty(), "HTTP ${response.statusCode}")
                }
            }

            // Ohne das beendet Android die ganze App, wenn der Webseiten-Prozess abstürzt oder
            // wegen Speichermangel beendet wird.
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w(TAG, "Webseiten-Prozess beendet (Absturz: ${detail.didCrash()}), Fenster wird neu aufgebaut")
                prefs.zaehlen("webseite_neu")
                main.post { webViewErneuern(view) }
                return true
            }
        }
        webChromeClient = object : WebChromeClient() {
            // Widevine-DRM (Waipu.tv) zulassen; Kamera/Mikrofon bleiben gesperrt
            override fun onPermissionRequest(request: PermissionRequest) {
                val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                if (drm in request.resources) request.grant(arrayOf(drm)) else request.deny()
            }
        }
    }

    // ---------- Schlaf-Timer ----------

    /** Wann der Schlaf-Timer abläuft (Millisekunden), 0 = keiner. */
    private var schlafUm = 0L
    private val schlafWarnung = Runnable { hinweis("Spotlight schaltet in 1 Minute ab", 30) }

    /** Schlaf-Timer um: Ambilight aus (Licht zurück), Fenster aus und Home Assistant Bescheid geben. */
    private val schlafen = Runnable {
        schlafUm = 0
        if (prefs.ambilight) ambiSchalten("off")
        ausblenden()
        haEreignis("spotlight_sleep")
    }

    /**
     * Löst in Home Assistant ein Ereignis aus (Adresse und Token wie bei Ambilight), auf das eigene
     * Automationen hören können, z. B. Beamer aus bei spotlight_sleep.
     */
    private fun haEreignis(name: String, inhalt: String = "{}") {
        if (!prefs.an(Funktionen.HOME_ASSISTANT)) return
        val adresse = Logik.adresse(prefs.haAdresse) ?: return
        val token = prefs.haToken
        if (token.isBlank()) return
        Thread {
            try {
                HomeAssistant(adresse, token).ereignis(name, inhalt)
            } catch (e: Exception) {
                Log.w(TAG, "Ereignis $name", e)
            }
        }.start()
    }

    /** Seite nicht erreichbar (WLAN nach dem Einschalten noch nicht da, Server startet): später noch einmal. */
    private fun spaeterNeuVersuchen(grund: String) {
        prefs.zaehlen("ladefehler")
        // Häufigster Grund bei Jellyfin über Tailscale: die Tailscale-App auf dem Stick ist aus.
        val hinweis = if (Logik.tailscaleAdresse(geladeneUrl) && !vpnAktiv()) " – Tailscale auf dem Stick ist aus" else ""
        prefs.letzterFehler = jetzt() + " " + grund + hinweis
        // Nur beim ersten Fehlschlag melden, nicht bei jedem Neuversuch.
        if (!ladefehler) haEreignis("spotlight_load_error", "{\"error\":${Logik.json(grund + hinweis)},\"url\":${Logik.json(geladeneUrl ?: "")}}")
        ladefehler = true
        main.removeCallbacks(neuVersuch)
        main.postDelayed(neuVersuch, NEUVERSUCH_MS)
    }

    /**
     * Statt der grellen weißen Fehlerseite von Chrome eine ruhige dunkle Seite im Fenster: wer nicht
     * antwortet, was zu tun ist (Tailscale aus?) und dass Spotlight es weiter versucht.
     */
    private fun fehlerZeigen(view: WebView, rechner: String, grund: String) {
        val hinweis = if (Logik.tailscaleAdresse(geladeneUrl) && !vpnAktiv()) "Tailscale auf dem Stick ist aus" else ""
        view.loadDataWithBaseURL(null, Logik.fehlerSeite(rechner, grund, hinweis, (NEUVERSUCH_MS / 1000).toInt()), "text/html", "utf-8", null)
    }

    /**
     * Startet die Tailscale-App, wenn eine Quelle über Tailscale läuft und das VPN aus ist (etwa nach
     * einem Neustart des Sticks). Tailscale nimmt dafür die Nachricht CONNECT_VPN an, wie für Tasker.
     */
    private fun tailscaleAnstossen() {
        if (!prefs.an(Funktionen.VPN) || vpnAktiv()) return
        try {
            sendBroadcast(Intent(TAILSCALE_VERBINDEN).setClassName(TAILSCALE_PAKET, "$TAILSCALE_PAKET.IPNReceiver"))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Tailscale ließ sich nicht starten", e)
        }
    }

    /** Ob gerade ein VPN wie Tailscale läuft. Tailscale meldet sich bei Android als VPN an. */
    private fun vpnAktiv(): Boolean = try {
        val cm = getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    } catch (e: RuntimeException) {
        false
    }

    private fun webViewErneuern(alt: WebView) {
        if (webView !== alt) return
        val war = angezeigt
        entfernen(pausieren = false)
        alt.destroy()
        webView = null
        geladeneUrl = null
        ladefehler = false
        if (war) zeigen()
    }

    /** Seiten-Anpassungen (PC-Browser, Begrüßung wegklicken) für diese Adresse, wenn die Funktion an ist. */
    private fun seitenAnpassen(url: String?): Boolean = prefs.an(Funktionen.SEITEN) && Logik.alsPc(url)

    /** /feature?value=ambilight:on – eine der Funktionen ein- oder ausschalten (ohne an/aus: umschalten). */
    private fun funktionSchalten(wert: String?): String? {
        val (name, an) = Funktionen.befehl(wert, prefs::an)
            ?: return "z. b. ambilight:on; funktionen: " + Funktionen.ALLE.joinToString(", ") { it.name }
        prefs.setzen(name, an)
        if (name == Funktionen.AMBILIGHT && !an && prefs.ambilight) ambiSchalten("off")
        if (name == Funktionen.UPDATES) {
            main.removeCallbacks(updatePruefen)
            if (an) main.postDelayed(updatePruefen, UPDATE_ERSTE_MS)
        }
        // Die Seite im Fenster braucht vielleicht eine andere Browser-Kennung.
        if (name == Funktionen.SEITEN && angezeigt) { geladeneUrl = null; laden() }
        return null
    }

    /** Ambilight an, aus oder umschalten. Ohne Wert: umschalten. */
    private fun ambiSchalten(wert: String?): String? {
        val an = when (wert?.trim()?.lowercase()) {
            "on", "an", "ein", "1", "true" -> true
            "off", "aus", "0", "false" -> false
            null, "", "toggle" -> !prefs.ambilight
            else -> return "ambilight on, off oder toggle"
        }
        if (!an) {
            prefs.ambilight = false
            ambiBeenden()
            return null
        }
        if (!prefs.an(Funktionen.AMBILIGHT)) return "ambilight ist ausgeschaltet: unter funktionen einschalten"
        ambiEinrichtung()?.let { return it }
        prefs.ambilight = true
        ambiGrund = null
        if (ambilight != null) return null
        return ambiAnfragen()
    }

    /** Was für Ambilight noch fehlt, oder null. */
    /** Lampen fürs ganze Bild, für links, für rechts und langsame; leere Angaben fallen weg. */
    private fun ambiZonen(): List<Zone> = AmbiLogik.zonen(
        AmbiLogik.lichter(prefs.ambiLichter).orEmpty(),
        AmbiLogik.lichter(prefs.ambiLinks).orEmpty(),
        AmbiLogik.lichter(prefs.ambiRechts).orEmpty(),
        AmbiLogik.lichter(prefs.ambiLangsam).orEmpty(),
    )

    private fun ambiEinrichtung(): String? = when {
        Logik.adresse(prefs.haAdresse) == null -> "ambilight: adresse von home assistant fehlt"
        prefs.haToken.isEmpty() -> "ambilight: token von home assistant fehlt"
        ambiZonen().isEmpty() -> "ambilight: licht fehlt"
        else -> null
    }

    /** Fragt nach der Erlaubnis, das Bild mitzulesen; die Antwort kommt als ACTION_AMBI_ERLAUBT. */
    private fun ambiAnfragen(): String? {
        if (Build.VERSION.SDK_INT < 29) return "ambilight braucht android 10"
        val nun = SystemClock.elapsedRealtime()
        if (ambiAngefragtUm != 0L && nun - ambiAngefragtUm < 30_000) return ControlServer.LAEUFT_NOCH
        ambiAngefragtUm = nun
        return try {
            // Darf die App über anderen Apps zeigen, darf sie auch aus dem Hintergrund eine Activity öffnen.
            startActivity(
                Intent(this, AmbilightActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            )
            ControlServer.LAEUFT_NOCH
        } catch (e: RuntimeException) {
            Log.w(TAG, "Ambilight: Rückfrage nicht startbar", e)
            ambiAngefragtUm = 0
            ambiGrund = jetzt() + " Rückfrage nicht startbar"
            "ambilight: rückfrage nicht startbar"
        }
    }

    private fun ambiErlaubt(intent: Intent) {
        ambiAngefragtUm = 0
        val daten: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_DATEN, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_DATEN)
        }
        val adresse = Logik.adresse(prefs.haAdresse)
        val zonen = ambiZonen()
        if (!prefs.ambilight || ambilight != null || daten == null || adresse == null || zonen.isEmpty() || Build.VERSION.SDK_INT < 29) return
        try {
            // Ab Android 14 muss der Dienst vor dem Mitlesen als „Bildschirmaufnahme“ laufen.
            startForegroundCompat(aufnahme = true)
            val projektion = getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(intent.getIntExtra(EXTRA_CODE, 0), daten)
                ?: throw IllegalStateException("keine Aufnahme erhalten")
            val (b, h) = bildschirm()
            val neu = Ambilight(
                projektion = projektion,
                ha = HomeAssistant(adresse, prefs.haToken),
                zonen = zonen,
                maxHelligkeit = { prefs.ambiHelligkeit },
                stil = { AmbiLogik.stil(prefs.ambiStil) ?: AmbiLogik.NORMAL },
                bildB = b,
                bildH = h,
                auswahl = { w, hh ->
                    // Im Vollbild ist alles Fenster: das ganze Bild zählt.
                    val (fb, fh) = fensterProzent()
                    val fenster = if (angezeigt && !prefs.vollbild) AmbiLogik.fensterBereich(prefs.ecke, fb, fh, w, hh) else null
                    AmbiLogik.auswahl(prefs.ambiQuelle, fenster, fb * fh / 10_000.0)
                },
                beiEnde = { alt ->
                    main.post {
                        if (ambilight === alt) {
                            ambilight = null
                            prefs.ambilight = false
                            ambiGrund = jetzt() + " Android hat das Mitlesen beendet"
                            startForegroundCompat()
                        }
                    }
                },
            )
            ambilight = neu
            neu.starten()
            ambiGrund = null
        } catch (e: RuntimeException) {
            Log.e(TAG, "Ambilight lässt sich nicht starten", e)
            ambiGrund = jetzt() + " Start fehlgeschlagen: " + (e.message ?: e.javaClass.simpleName)
            prefs.ambilight = false
            ambiBeenden()
            startForegroundCompat()
        }
    }

    /** Stellt die Lichter wie vor dem letzten Ambilight-Start wieder her (Szene in Home Assistant). */
    private fun lichtZurueckstellen() {
        val adresse = prefs.haAdresse
        val token = prefs.haToken
        if (adresse.isBlank() || token.isBlank()) return
        Thread {
            try {
                HomeAssistant(adresse, token).dienst("scene", "turn_on", AmbiLogik.zurueckJson(), 10_000, ohneAntwortOk = true)
            } catch (e: Exception) {
                Log.w(TAG, "Licht ließ sich nicht zurückstellen", e)
            }
        }.start()
    }

    private fun ambiBeenden() {
        ambilight?.beenden()
        val lief = ambilight != null
        ambilight = null
        if (lief) startForegroundCompat()
    }

    /** Übernimmt den Abschnitt „Ambilight“ der Einrichtungsseite. Läuft es, startet es mit den neuen Werten neu. */
    private fun ambiEinstellungenSpeichern(f: Map<String, String>): String? {
        val adresseText = f["ha_adresse"]?.trim().orEmpty()
        val adresse = if (adresseText.isEmpty()) "" else Logik.adresse(adresseText) ?: return "adresse von home assistant: nur http oder https"
        val lichterText = f["lichter"]?.trim() ?: prefs.ambiLichter
        val lichter = if (lichterText.isEmpty()) "" else AmbiLogik.lichter(lichterText)?.joinToString(", ") ?: return "licht: z. b. light.wohnzimmer"
        fun lampen(name: String): String? {
            // Fehlt das Feld (Ambilight ausgeschaltet, nur Home Assistant zu sehen), bleibt der alte Wert.
            val text = f[name]?.trim() ?: when (name) { "links" -> prefs.ambiLinks; "rechts" -> prefs.ambiRechts; else -> prefs.ambiLangsam }
            return if (text.isEmpty()) "" else AmbiLogik.lichter(text)?.joinToString(", ")
        }
        val links = lampen("links") ?: return "lampen links: z. b. light.wohnzimmer_1, light.wohnzimmer_2"
        val rechts = lampen("rechts") ?: return "lampen rechts: z. b. light.wohnzimmer_5, light.wohnzimmer_6"
        // Fehlt das Feld (ältere Handy-App), bleibt der alte Wert.
        val langsam = if (f.containsKey("langsam")) lampen("langsam") ?: return "langsame lampen: z. b. light.kueche_streifen" else prefs.ambiLangsam
        val stil = f["stil"]?.let { AmbiLogik.stil(it) ?: return "stil: ruhig, normal oder dynamisch" }
        val hell = f["helligkeit"]?.trim().orEmpty().let { if (it.isEmpty()) prefs.ambiHelligkeit else it.toIntOrNull()?.takeIf { n -> n in 5..100 } }
            ?: return "helligkeit 5 bis 100"
        val token = f["ha_token_neu"]?.trim().orEmpty()
        if (token.any { it.isWhitespace() || it.isISOControl() }) return "token ohne leerzeichen"
        prefs.haAdresse = adresse
        prefs.ambiLichter = lichter
        prefs.ambiLinks = links
        prefs.ambiRechts = rechts
        prefs.ambiLangsam = langsam
        if (stil != null) prefs.ambiStil = stil.name
        prefs.ambiHelligkeit = hell
        // Wirkt sofort beim nächsten Bild, ohne Neustart.
        f["quelle"]?.let { prefs.ambiQuelle = AmbiLogik.quelle(it) ?: return "auswerten: auto, fenster oder hintergrund" }
        if (token.isNotEmpty()) prefs.haToken = token
        if (ambilight != null) {
            ambiBeenden()
            // Erst wiederherstellen lassen, dann neu festhalten.
            main.postDelayed({ if (prefs.ambilight && ambilight == null) ambiAnfragen() }, 3000)
        }
        return null
    }

    private fun jetzt() = SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY).format(Date())

    private fun parameter(): WindowManager.LayoutParams {
        val (bildB, bildH) = bildschirm()
        if (prefs.vollbild) {
            // Ganzes Bild, voll deckend, und das Fenster nimmt die Fernbedienung an.
            return WindowManager.LayoutParams(
                bildB,
                bildH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.OPAQUE,
            ).apply { gravity = Gravity.TOP or Gravity.START }
        }
        val rand = (bildB * 0.02).toInt()
        val gravity = when (prefs.ecke) {
            "oben links" -> Gravity.TOP or Gravity.START
            "unten links" -> Gravity.BOTTOM or Gravity.START
            "unten rechts" -> Gravity.BOTTOM or Gravity.END
            else -> Gravity.TOP or Gravity.END
        }
        // Ab Android 12 zeigt das System ein Overlay, das Berührungen durchlässt, höchstens mit 80 %
        // Deckkraft. Für mehr muss das Fenster Berührungen selbst annehmen – es verwirft sie dann
        // (siehe erstelleWebView). Die Fernbedienung betrifft das nicht: Tasten gehen weiter an die TV-App.
        val dezent = istDezent()
        val deckkraft = if (dezent) prefs.dezentDeckkraft else prefs.deckkraft
        val (breite, hoehe) = fensterProzent()
        val durchlassen = Build.VERSION.SDK_INT < 31 || deckkraft <= 80
        return WindowManager.LayoutParams(
            bildB * breite / 100,
            bildH * hoehe / 100,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Fenster nimmt keine Eingaben an: die Fernbedienung bedient weiter die TV-App
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                (if (durchlassen) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0) or
                // Solange das Fenster zu sehen ist, geht der Bildschirm nicht in den Ruhezustand.
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            x = rand
            y = rand
            alpha = deckkraft / 100f
        }
    }

    /**
     * Android TV schaltet nach einer Zeit ohne Tastendruck ab („Schalten Sie Ihr Gerät aus“), auch wenn
     * ein Video läuft und das Fenster den Bildschirm wach hält. Befehle übers Netz zählen dabei nicht als
     * Tastendruck, und eine App darf das nicht selbst zurücksetzen. Abschalten geht per adb:
     * `settings put secure attentive_timeout -1`. Liefert null, wenn der Wert nicht lesbar ist, und 0 für „nie“.
     */
    private fun abschaltungMinuten(): Long? = try {
        val ms = Settings.Secure.getLong(contentResolver, "attentive_timeout", Long.MIN_VALUE)
        when {
            ms == Long.MIN_VALUE -> null
            ms <= 0 -> 0
            else -> ms / 60000
        }
    } catch (e: Exception) { null }

    private fun bildschirm(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }

    private fun version(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    private fun einstellungenLesen() = Einstellungen(
        quellenText = prefs.quellenText,
        quellen = prefs.quellen(),
        aktiv = prefs.aktiveQuelle,
        sichtbar = angezeigt,
        modus = modus(),
        favoriten = Logik.favoriten(prefs.favoritenText).map { it.name },
        wiederholen = prefs.wiederholen,
        zoom = seitenZoom(),
        schlafIn = Logik.restMinuten(schlafUm, System.currentTimeMillis()),
        ecke = prefs.ecke,
        breite = prefs.breiteProzent,
        hoehe = prefs.hoeheProzent,
        deckkraft = prefs.deckkraft,
        autostart = prefs.autostart,
        startModus = prefs.startModus,
        funktionen = Funktionen.ALLE.associate { it.name to prefs.an(it.name) },
        update = UpdateStand(
            neu = updateNeu,
            zustand = listOf(updateZustand, prefs.updateMeldung).filter { it.isNotEmpty() }.joinToString(" · "),
            auto = prefs.updateAuto,
            tokenGesetzt = prefs.githubToken.isNotEmpty(),
            laeuft = updateLaeuft,
            neuerungen = if (updateNeu != null) updateNeuerungen else "",
        ),
        token = prefs.token,
        version = version(),
        diagnose = messwerte(),
        dezent = DezentStand(
            aktiv = angezeigt && istDezent(),
            groesse = prefs.dezentGroesse,
            deckkraft = prefs.dezentDeckkraft,
            abdunkeln = prefs.dezentAbdunkeln,
            auto = prefs.dezentAuto,
            apps = prefs.dezentApps,
            vorne = vorneApp,
            erlaubt = nutzungErlaubt(),
            ambiAuto = prefs.ambiAuto,
        ),
        ambi = AmbiStand(
            gewuenscht = prefs.ambilight,
            zustand = ambiZustand(),
            farbe = ambilight?.farbe,
            vorschau = ambilight?.vorschau,
            vorschauBreite = ambilight?.vorschauBreite ?: 0,
            bilder = ambiBilder(),
            fehler = ambiGrund ?: ambilight?.fehler,
            haAdresse = prefs.haAdresse,
            haTokenGesetzt = prefs.haToken.isNotEmpty(),
            lichter = prefs.ambiLichter,
            links = prefs.ambiLinks,
            rechts = prefs.ambiRechts,
            langsam = prefs.ambiLangsam,
            stil = (AmbiLogik.stil(prefs.ambiStil) ?: AmbiLogik.NORMAL).name,
            helligkeit = prefs.ambiHelligkeit,
            nurFenster = prefs.ambiNurFenster,
            quelle = prefs.ambiQuelle,
        ),
    )

    /** „120 / 3 / 0“: ausgewertete Bilder, davon schwarz, Sekunden seit dem letzten; null ohne Ambilight. */
    private fun ambiBilder(): String? {
        val a = ambilight ?: return null
        val alter = if (a.letztesBildUm == 0L) "–" else ((SystemClock.elapsedRealtime() - a.letztesBildUm) / 1000).toString()
        return "${a.bilder} / ${a.schwarzeBilder} / $alter"
    }

    private fun ambiZustand(): String = ambilight?.zustand ?: when {
        ambiAngefragtUm != 0L -> "wartet auf Erlaubnis am Fernseher"
        prefs.ambilight -> "startet"
        else -> "aus"
    }

    /** Was man für die Fehlersuche auf einem neuen Gerät wissen will. */
    private fun messwerte(): List<Messwert> {
        val speicher = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val mb = 1024L * 1024L
        val (b, h) = bildschirm()
        val browser = try {
            WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" }
        } catch (e: Exception) { null }
        return listOf(
            Messwert("version", "Spotlight", version()),
            Messwert("android", "Android", Build.VERSION.RELEASE),
            Messwert("sdk", "Android-Stufe (API)", Build.VERSION.SDK_INT),
            Messwert("device", "Gerät", "${Build.MANUFACTURER} ${Build.MODEL}"),
            Messwert("screen", "Bildschirm", "$b x $h"),
            Messwert("ram_total_mb", "Arbeitsspeicher gesamt (MB)", speicher.totalMem / mb),
            Messwert("ram_free_mb", "Arbeitsspeicher frei (MB)", speicher.availMem / mb),
            Messwert("ram_low", "Android meldet Speichermangel", speicher.lowMemory),
            Messwert("webview", "Browser-Baustein", browser),
            Messwert("overlay", "Darf über anderen Apps zeigen", Settings.canDrawOverlays(this)),
            Messwert("vpn", "VPN aktiv (z. B. Tailscale)", vpnAktiv()),
            Messwert("visible", "Fenster zu sehen", angezeigt),
            Messwert("usage_access", "Darf sehen, welche App vorne läuft", nutzungErlaubt()),
            Messwert("foreground_app", "App vorne", vorneApp),
            Messwert("subtle", "Fenster gerade dezent", angezeigt && istDezent()),
            Messwert("inactivity_off_min", "Schaltet aus ohne Tastendruck nach (Minuten)", abschaltungMinuten()),
            Messwert("uptime_s", "Dienst läuft seit (Sekunden)", (SystemClock.elapsedRealtime() - gestartetUm) / 1000),
            Messwert("starts", "Dienst gestartet", prefs.zaehler("starts")),
            Messwert("restarts", "Dienst unerwartet neu gestartet", prefs.zaehler("neustarts")),
            Messwert("page_restarts", "Webseiten-Prozess neu aufgebaut", prefs.zaehler("webseite_neu")),
            Messwert("load_errors", "Ladefehler", prefs.zaehler("ladefehler")),
            Messwert("last_error", "Letzter Ladefehler", prefs.letzterFehler.ifEmpty { null }),
            Messwert("ambilight", "Ambilight", ambiZustand()),
            Messwert("ambilight_sent", "Ambilight: Farben gesendet", ambilight?.gesendet ?: 0),
            Messwert("ambilight_frames", "Ambilight: Bilder ausgewertet / davon schwarz / letztes vor (s)", ambiBilder()),
            Messwert("ambilight_response_ms", "Ambilight: Antwortzeit von Home Assistant (ms)", ambilight?.antwortMs),
            Messwert("ambilight_error", "Ambilight: letzter Fehler", ambiGrund ?: ambilight?.fehler),
        )
    }

    /** Übernimmt die Felder der Einrichtungsseite. Erst alles prüfen, dann speichern. */
    private fun einstellungenSpeichern(f: Map<String, String>): String? {
        val quellenText = (f["quellen"] ?: return "quellen fehlen").replace("\r\n", "\n").trim()
        if (Logik.quellen(quellenText).isEmpty()) return "keine brauchbare Quelle – eine pro Zeile: Name = Adresse"
        val ecke = f["ecke"] ?: prefs.ecke
        if (ecke !in Prefs.ECKEN) return "ecke unbekannt"
        fun zahl(name: String, bereich: IntRange, alt: Int): Int? {
            val text = f[name]?.trim().orEmpty()
            if (text.isEmpty()) return alt
            return text.toIntOrNull()?.takeIf { it in bereich }
        }
        val breite = zahl("breite", 10..90, prefs.breiteProzent) ?: return "breite 10 bis 90"
        val hoehe = zahl("hoehe", 10..90, prefs.hoeheProzent) ?: return "höhe 10 bis 90"
        val deckkraft = zahl("deckkraft", 20..100, prefs.deckkraft) ?: return "deckkraft 20 bis 100"
        val dezentGroesse = zahl("dezent_groesse", 10..50, prefs.dezentGroesse) ?: return "dezent: größe 10 bis 50"
        val dezentDeckkraft = zahl("dezent_deckkraft", 20..100, prefs.dezentDeckkraft) ?: return "dezent: deckkraft 20 bis 100"
        val dezentAbdunkeln = zahl("dezent_abdunkeln", 0..90, prefs.dezentAbdunkeln) ?: return "dezent: abdunkeln 0 bis 90"
        val dezentApps = f["dezent_apps"]?.let { text ->
            Logik.apps(text)?.joinToString(", ") ?: return "dezent: apps als paketnamen, z. b. org.jellyfin.androidtv"
        }
        val token = (f["token_neu"] ?: prefs.token).trim()
        if (token.any { it.isWhitespace() || it.isISOControl() }) return "token ohne leerzeichen"

        val alteAdresse = prefs.aktuelleQuelle()?.url
        prefs.quellenText = quellenText
        prefs.aktiveQuelle = prefs.aktiveQuelle.coerceIn(0, prefs.quellen().size - 1)
        prefs.ecke = ecke
        prefs.breiteProzent = breite
        prefs.hoeheProzent = hoehe
        prefs.deckkraft = deckkraft
        prefs.dezentGroesse = dezentGroesse
        prefs.dezentDeckkraft = dezentDeckkraft
        prefs.dezentAbdunkeln = dezentAbdunkeln
        if (dezentApps != null) prefs.dezentApps = dezentApps
        // Ältere Formulare (ohne Dezent-Felder) lassen die Automatik, wie sie ist.
        if (f.containsKey("dezent_apps")) prefs.dezentAuto = f["dezent_auto"] != null
        // Der Haken steht nur da, solange Ambilight eingeschaltet ist; sonst bleibt der Wert.
        if (f.containsKey("ambi_auto_feld")) prefs.ambiAuto = f["ambi_auto"] != null
        main.post(vorneBeobachten)
        prefs.autostart = f["autostart"] != null
        val githubToken = f["github_token_neu"]?.trim().orEmpty()
        if (githubToken.any { it.isWhitespace() || it.isISOControl() }) return "github-token ohne leerzeichen"
        if (githubToken.isNotEmpty()) prefs.githubToken = githubToken
        if (f.containsKey("github_token_loeschen")) prefs.githubToken = ""
        // Ohne die Update-Felder (Funktion Updates aus) bleibt die Einstellung, wie sie ist.
        if (f.containsKey("updates_felder") || f.containsKey("github_token_neu")) prefs.updateAuto = f["update_auto"] != null
        f["start_modus"]?.let { prefs.startModus = Logik.startModus(it) ?: return "beim einschalten: aus, bild im bild, vollbild oder zuletzt" }
        prefs.token = token
        layoutAktualisieren()
        // Hat sich die Adresse der gezeigten Quelle geändert, lädt das Fenster sie neu.
        if (prefs.aktuelleQuelle()?.url != alteAdresse) {
            geladeneUrl = null
            if (angezeigt) laden()
        }
        return null
    }

    private fun statusJson(): String {
        val quellen = prefs.quellen()
        val aktuell = prefs.aktuelleQuelle()
        val rest = prefs.ausblendenUm.let { if (it == 0L || !angezeigt) 0L else maxOf(0L, (it - System.currentTimeMillis() + 999) / 1000) }
        return "{" +
            "\"visible\":$angezeigt," +
            "\"mode\":${Logik.json(if (modus() == Logik.BILD_IM_BILD && istDezent()) Logik.DEZENT else modus())}," +
            "\"source\":${Logik.json(aktuell?.name ?: "")}," +
            "\"url\":${Logik.json(geladeneUrl ?: aktuell?.url ?: "")}," +
            "\"corner\":${Logik.json(prefs.ecke)}," +
            "\"width\":${prefs.breiteProzent}," +
            "\"height\":${prefs.hoeheProzent}," +
            "\"opacity\":${prefs.deckkraft}," +
            "\"subtle\":${angezeigt && istDezent()}," +
            "\"subtle_auto\":${prefs.dezentAuto}," +
            "\"ambilight_auto\":${prefs.ambiAuto}," +
            "\"volume\":${lautstaerkeProzent()}," +
            "\"subtle_size\":${prefs.dezentGroesse}," +
            "\"subtle_opacity\":${prefs.dezentDeckkraft}," +
            "\"subtle_dim\":${prefs.dezentAbdunkeln}," +
            "\"foreground_app\":${vorneApp?.let { Logik.json(it) } ?: "null"}," +
            "\"sources\":[${quellen.joinToString(",") { Logik.json(it.name) }}]," +
            "\"hides_in\":$rest," +
            "\"ambilight\":${prefs.ambilight}," +
            "\"ambilight_running\":${ambilight != null}," +
            "\"ambilight_window_only\":${prefs.ambiNurFenster}," +
            "\"ambilight_source\":${Logik.json(prefs.ambiQuelle)}," +
            "\"repeat\":${prefs.wiederholen}," +
            "\"zoom\":${seitenZoom()}," +
            "\"sleep_in\":${Logik.restMinuten(schlafUm, System.currentTimeMillis())}," +
            "\"load_error\":${if (ladefehler && angezeigt) Logik.json(prefs.letzterFehler) else "null"}," +
            "\"vpn\":${vpnAktiv()}," +
            "\"start_mode\":${Logik.json(prefs.startModus)}," +
            "\"update_available\":${updateNeu?.let { Logik.json(it) } ?: "null"}," +
            "\"update_notes\":${Logik.json(if (updateNeu != null) updateNeuerungen else "")}," +
            "\"update_state\":${Logik.json(listOf(updateZustand, prefs.updateMeldung).filter { it.isNotEmpty() }.joinToString(" · "))}," +
            "\"ambilight_style\":${Logik.json((AmbiLogik.stil(prefs.ambiStil) ?: AmbiLogik.NORMAL).name)}," +
            "\"ambilight_brightness\":${prefs.ambiHelligkeit}," +
            "\"features\":${Funktionen.json(prefs::an)}," +
            "\"favorites\":[${Logik.favoriten(prefs.favoritenText).joinToString(",") { Logik.json(it.name) }}]," +
            "\"version\":${Logik.json(version())}" +
            "}"
    }

    /** [aufnahme]: Der Dienst liest gerade das Bild mit (Ambilight). */
    private fun startForegroundCompat(aufnahme: Boolean = false) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(KANAL, "Spotlight", NotificationManager.IMPORTANCE_MIN)
        )
        nm.deleteNotificationChannel(ALTER_KANAL)
        val n = Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Spotlight aktiv")
            .setContentText("Steuerung über Port ${prefs.port}")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            val typ = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                (if (aufnahme) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)
            startForeground(1, n, typ)
        } else if (Build.VERSION.SDK_INT >= 29 && aufnahme) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        try { unregisterReceiver(bildschirmAn) } catch (e: IllegalArgumentException) { }
        main.removeCallbacks(startModusAnwenden)
        main.removeCallbacks(neuVersuch)
        main.removeCallbacks(autoAus)
        main.removeCallbacks(schlafen)
        main.removeCallbacks(schlafWarnung)
        main.removeCallbacks(vorneBeobachten)
        main.removeCallbacks(kinoEnde)
        main.removeCallbacks(aufblendenEnde)
        hinweisEntfernen()
        entfernen(pausieren = false)
        ambilight?.beenden()
        ambilight = null
        server?.beenden()
        webView?.destroy()
        webView = null
        laeuft = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "start"
        const val ACTION_EINSCHALTEN = "eingeschaltet"
        private const val EINSCHALTEN_WARTEN_MS = 3_000L
        private const val TAILSCALE_PAKET = "com.tailscale.ipn"
        private const val TAILSCALE_VERBINDEN = "com.tailscale.ipn.CONNECT_VPN"
        private const val UPDATE_ERSTE_MS = 2 * 60_000L
        private const val UPDATE_ABSTAND_MS = 6 * 60 * 60_000L
        const val EXTRA_WERT = "wert"
        const val ACTION_AMBI_ERLAUBT = "ambilight_erlaubt"
        const val ACTION_AMBI_ABGELEHNT = "ambilight_abgelehnt"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATEN = "daten"
        private const val TAG = "Spotlight"
        private const val KANAL = "spotlight"
        /** Kanal der Benachrichtigung bis 1.25 (hieß noch Bildfenster). */
        private const val ALTER_KANAL = "bildfenster"
        private const val NEUVERSUCH_MS = 15_000L
        /** Dauer fürs sanfte Ein- und Ausblenden von Fenster und Hinweis. */
        private const val EINBLENDEN_MS = 250L
        /** Eckenradius im Bild im Bild: Bildhöhe / ECKEN_TEILER (1080 Pixel → 20). */
        private const val ECKEN_TEILER = 54f
        /** Befehle, die das Fenster einblenden und deshalb „seconds“ annehmen. */
        private val MIT_ZEIT = setOf("show", "toggle", "source", "next", "url", "mode", "favorite", "subtle")
        /** Befehle, die Neues ins Fenster bringen: Ist es dezent, wird es dabei kurz normal gezeigt. */
        private const val SEITENANFANG_JS = "setTimeout(function(){window.scrollTo(0,0)},400)"
        private val NEUER_INHALT = setOf("url", "source", "next")
        /** So lange zeigt „peek“ (und neuer Inhalt) das dezente Fenster normal. */
        private const val AUFBLENDEN_S = 10
        private const val VORNE_ABSTAND_MS = 2_000L
        /** So lange darf die Film-App weg sein, bevor das Kino endet (kurz in die Einstellungen o. ä.). */
        private const val KINO_NACHLAUF_MS = 20_000L
        private const val VORNE_RUECKBLICK_MS = 6 * 60 * 60_000L
        /** Unter den 10 Sekunden, nach denen ein rest_command in Home Assistant aufgibt. */
        private const val WARTEN_S = 7L
        /** So lange bleibt ein Hinweis ohne „seconds“ stehen. */
        private const val HINWEIS_S = 10

        /** Hält laufende Videos und Töne an und merkt sie sich fürs Wiedereinblenden. */
        private const val JS_PAUSE =
            "document.querySelectorAll('video,audio').forEach(function(m){" +
                "if(!m.paused){m.dataset.spotlightPause='1';m.pause();}});"
        private const val JS_WEITER =
            "document.querySelectorAll('video,audio').forEach(function(m){" +
                "if(m.dataset.spotlightPause){delete m.dataset.spotlightPause;m.play();}});"

        @Volatile var laeuft = false

        /** Grund, falls die Steuerung nicht erreichbar ist (meist: Port belegt), sonst null. */
        @Volatile var steuerungFehler: String? = null

        fun senden(context: Context, cmd: String, wert: String? = null) {
            val i = Intent(context, OverlayService::class.java).setAction(cmd)
            if (wert != null) i.putExtra(EXTRA_WERT, wert)
            context.startForegroundService(i)
        }

        fun neuStarten(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
            senden(context, ACTION_START)
        }
    }
}
