package de.uekala.spotlight.handy

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.view.HapticFeedbackConstants
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fernbedienung für Spotlight auf dem Stick: Modus, Quelle, Link öffnen, Größe, Ecke, Ambilight,
 * Favoriten. Die Oberfläche entsteht im Code (kein Layout-XML), wie die Einrichtungsseite der App.
 */
class MainActivity : Activity() {

    private lateinit var prefs: HandyPrefs
    private lateinit var verbindung: Verbindung
    private val arbeit = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val fragtGerade = AtomicBoolean(false)
    private var sichtbar = false
    private var ziehtGerade = false

    private lateinit var scroll: ScrollView
    private lateinit var zustand: TextView
    private lateinit var quellenReihe: LinearLayout
    private lateinit var favoritenReihe: LinearLayout
    private lateinit var linkFeld: EditText
    private lateinit var helligkeit: SeekBar
    private lateinit var helligkeitText: TextView
    private lateinit var suchErgebnis: TextView
    private lateinit var updateText: TextView
    private lateinit var stickUpdateKnopf: Button
    private lateinit var handyUpdateKnopf: Button
    private val modusKnoepfe = mutableMapOf<String, Button>()
    private val groessenKnoepfe = mutableMapOf<Int, Button>()
    private val eckenKnoepfe = mutableMapOf<String, Button>()
    private val stilKnoepfe = mutableMapOf<String, Button>()
    private val quellenKnoepfe = mutableMapOf<String, Button>()
    private lateinit var wiederholenKnopf: Button
    private lateinit var ambiAn: Button
    /** Abschnitte, die der Stick per Funktionsschalter abschalten kann (ab 1.25.0). */
    private lateinit var ambiBox: LinearLayout
    private lateinit var updateBox: LinearLayout
    private lateinit var ambiAus: Button
    private val ambiQuelleKnoepfe = mutableMapOf<String, Button>()
    private val startKnoepfe = mutableMapOf<String, Button>()
    private val ambiKnoepfe = mutableMapOf<Boolean, Button>()
    private val zoomKnoepfe = mutableMapOf<String, Button>()
    /** Zu welcher Gruppe ein Knopf gehört: Beim Tippen leuchtet er gleich auf, die anderen der Gruppe nicht. */
    private val gruppen = HashMap<Button, Map<*, Button>>()
    private val seiten = mutableListOf<LinearLayout>()
    private val reiter = mutableListOf<Button>()
    private lateinit var ambiMehrBox: LinearLayout
    private lateinit var kinoKnopf: Button
    private lateinit var dezentAutoKnopf: Button
    private lateinit var lautstaerkeText: TextView
    private lateinit var zuHauseFeld: EditText
    private lateinit var unterwegsFeld: EditText
    private lateinit var tokenFeld: EditText
    private lateinit var neuerungenText: TextView
    private lateinit var schlafText: TextView
    private var laedtHandy = false
    private var stand: Stand? = null
    private var quellenListe: List<String>? = null
    private var favoritenListe: List<String>? = null

    private val abfrage = object : Runnable {
        override fun run() {
            zustandHolen()
            main.postDelayed(this, 4000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = HandyPrefs(this)
        verbindung = Verbindung(prefs)
        setContentView(aufbauen())
        verknuepfungenSetzen(emptyList())
        if (linkUebernehmen(intent)) {
            // Schon verbunden, kein Suchen nötig.
        } else if (!prefs.eingerichtet) {
            // Erster Start: gleich die Einrichtung zeigen und den Stick im WLAN suchen.
            zustand.text = "Noch nicht eingerichtet. Ich suche den Stick im WLAN …"
            reiterZeigen(REITER.size - 1)
            suchen(zuHauseFeld, unterwegsFeld, tokenFeld)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkUebernehmen(intent)
    }

    /** „Handy-App verbinden“ auf der Einrichtungsseite des Sticks: Adresse und Token übernehmen. */
    private fun linkUebernehmen(intent: Intent?): Boolean {
        val (adresse, token) = HandyLogik.verbindenLink(intent?.dataString) ?: return false
        zuHauseFeld.setText(adresse)
        tokenFeld.setText(token)
        speichern(zuHauseFeld, unterwegsFeld, tokenFeld)
        kurz("Mit Spotlight unter $adresse verbunden.")
        reiterZeigen(0)
        return true
    }

    override fun onResume() {
        super.onResume()
        sichtbar = true
        main.post(abfrage)
    }

    override fun onPause() {
        sichtbar = false
        main.removeCallbacks(abfrage)
        super.onPause()
    }

    override fun onDestroy() {
        arbeit.shutdownNow()
        super.onDestroy()
    }

    // ---------- Aufbau ----------

    private fun aufbauen(): View {
        val wurzel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val kopf = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(4))
        }
        wurzel.addView(kopf)
        kopf.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.logo)
                contentDescription = null
            }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
            addView(TextView(this@MainActivity).apply {
                text = "Spotlight"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                setTypeface(typeface, Typeface.BOLD)
            })
        })
        zustand = TextView(this).apply {
            text = "Verbinde …"
            setPadding(0, dp(4), 0, dp(8))
        }
        kopf.addView(zustand)
        // Reiter: das Wichtigste ohne Scrollen, Seltenes und Einrichtung dahinter.
        reihe(kopf, REITER.mapIndexed { i, name -> knopf(name) { reiterZeigen(i) }.also { reiter.add(it) } })

        val seitenHalter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(32))
        }
        scroll = ScrollView(this).apply { addView(seitenHalter) }
        wurzel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val steuern = seite(seitenHalter)
        val mehr = seite(seitenHalter)
        val einrichtung = seite(seitenHalter)

        // ---------- Steuern ----------
        ueberschrift(steuern, "Fenster")
        reihe(steuern, listOf(
            merken(modusKnoepfe, HandyLogik.BILD_IM_BILD, knopf("Bild im Bild") { befehl("mode", HandyLogik.BILD_IM_BILD) }),
            merken(modusKnoepfe, HandyLogik.DEZENT, knopf("Dezent") { befehl("mode", HandyLogik.DEZENT) }),
        ))
        reihe(steuern, listOf(
            merken(modusKnoepfe, HandyLogik.VOLLBILD, knopf("Vollbild") { befehl("mode", HandyLogik.VOLLBILD) }),
            merken(modusKnoepfe, HandyLogik.AUS, knopf("Aus") { befehl("mode", HandyLogik.AUS) }),
            knopf("Kurz zeigen") { befehl("peek") },
        ))
        wiederholenKnopf = knopf("Wiederholen") { befehl("repeat", if (stand?.wiederholen == true) "off" else "on") }
        reihe(steuern, listOf(knopf("Neu laden") { befehl("reload") }, wiederholenKnopf))

        ueberschrift(steuern, "Quelle")
        quellenReihe = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        steuern.addView(quellenReihe)
        hinweis(steuern, "Lange drücken: die Seite, die gerade im Fenster ist, fest als diese Quelle merken.")

        ambiBox = box(steuern)
        ueberschrift(ambiBox, "Ambilight")
        ambiAn = merken(ambiKnoepfe, true, knopf("An") { befehl("ambilight", "on") })
        ambiAus = merken(ambiKnoepfe, false, knopf("Aus") { befehl("ambilight", "off") })
        reihe(ambiBox, listOf(ambiAn, ambiAus))
        kinoKnopf = knopf("Kino-Automatik") { befehl("ambilight_auto", if (stand?.ambiAuto == true) "off" else "on") }
        reihe(ambiBox, listOf(kinoKnopf))
        hinweis(ambiBox, "Kino-Automatik: Ambilight startet von selbst, sobald Jellyfin läuft, und geht danach wieder aus.")

        ueberschrift(steuern, "Fernbedienung fürs Fenster")
        val leer = { View(this) }
        // Knöpfe, die nur ein Zeichen zeigen, bekommen für die Sprachausgabe einen Namen.
        reihe(steuern, listOf(leer(), knopf("▲", "Nach oben") { taste("hoch") }, leer()))
        reihe(steuern, listOf(knopf("◀", "Nach links") { taste("links") }, knopf("OK") { taste("ok") }, knopf("▶", "Nach rechts") { taste("rechts") }))
        reihe(steuern, listOf(knopf("↩ Zurück", "Zurück") { taste("zurück") }, knopf("▼", "Nach unten") { taste("runter") }, knopf("⌫", "Zeichen löschen") { taste("löschen") }))
        val tippFeld = EditText(this).apply {
            hint = "Text ins Fenster tippen, z. B. Benutzername"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, _, _ -> tippen(this); true }
        }
        steuern.addView(tippFeld)
        reihe(steuern, listOf(knopf("Tippen") { tippen(tippFeld) }))
        hinweis(steuern, "Am besten im Vollbild: mit den Pfeilen ins Feld, Text tippen, mit OK bestätigen.")

        ueberschrift(steuern, "Video im Fenster")
        reihe(steuern, HandyLogik.VIDEO.map { (wert, zeichen) -> knopf(zeichen, VORLESEN[wert]) { befehl("video", wert) } })
        reihe(steuern, HandyLogik.SPULEN.map { (wert, name) -> knopf(name, VORLESEN[wert]) { befehl("video", wert) } })
        hinweis(steuern, "Vorheriges und Nächstes gehen bei YouTube-Playlists, Pause, Weiter und Spulen auch bei Jellyfin im Fenster.")
        lautstaerkeText = TextView(this).apply { setPadding(0, dp(8), 0, 0) }
        steuern.addView(lautstaerkeText)
        reihe(steuern, HandyLogik.LAUTSTAERKE.map { (wert, name) -> knopf(name, VORLESEN[wert]) { befehl("volume", wert) } })

        ueberschrift(steuern, "Favoriten")
        favoritenReihe = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        steuern.addView(favoritenReihe)
        val favoritFeld = EditText(this).apply {
            hint = "Jetzigen Stand merken als …"
            setSingleLine()
        }
        steuern.addView(favoritFeld)
        reihe(steuern, listOf(knopf("Merken") {
            val name = favoritFeld.text.toString().trim()
            if (name.isEmpty()) {
                kurz("Erst einen Namen eintragen, z. B. Fußball.")
            } else {
                befehl("favorite_save", name) { favoritFeld.text.clear() }
            }
        }))

        // ---------- Mehr ----------
        ueberschrift(mehr, "Link im Fenster öffnen")
        linkFeld = EditText(this).apply {
            hint = "https://youtu.be/…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSingleLine()
            setOnEditorActionListener { _, _, _ -> linkOeffnen(); true }
        }
        mehr.addView(linkFeld)
        reihe(mehr, listOf(
            knopf("Einfügen") { einfuegen() },
            knopf("Öffnen") { linkOeffnen() },
        ))
        hinweis(mehr, "Schneller: In YouTube oder im Browser auf „Teilen“ tippen und „An Spotlight senden“ wählen.")

        ueberschrift(mehr, "Größe")
        val g = HandyLogik.GROESSEN.map { (name, breite) -> merken(groessenKnoepfe, breite, knopf(name) { befehl("size", name) }) }
        reihe(mehr, g.take(2))
        reihe(mehr, g.drop(2))
        reihe(mehr, listOf(knopf("− kleiner") { befehl("size", "kleiner") }, knopf("+ größer") { befehl("size", "größer") }))

        ueberschrift(mehr, "Ecke")
        val e = HandyLogik.ECKEN.map { ecke -> merken(eckenKnoepfe, ecke, knopf(ecke) { befehl("corner", ecke) }) }
        reihe(mehr, e.take(2))
        reihe(mehr, e.drop(2))

        ueberschrift(mehr, "Seitengröße")
        val z = HandyLogik.ZOOMS.map { (wert, name) -> knopf(name) { befehl("zoom", wert) }.also { zoomKnoepfe[wert] = it } }
        reihe(mehr, z.take(3))
        reihe(mehr, z.drop(3))
        hinweis(mehr, "Wie groß die Seite im Fenster erscheint, gemerkt je Seite. „An Fenster anpassen“ zeigt ein Dashboard wie ein kleines Vollbild.")
        dezentAutoKnopf = knopf("Von selbst dezent") { befehl("subtle_auto", if (stand?.dezentAuto == true) "off" else "on") }
        reihe(mehr, listOf(dezentAutoKnopf))
        hinweis(mehr, "Solange Jellyfin läuft, wird das Fenster von selbst dezent.")

        ambiMehrBox = box(mehr)
        ueberschrift(ambiMehrBox, "Ambilight-Feinheiten")
        reihe(ambiMehrBox, HandyLogik.STILE.map { stil -> merken(stilKnoepfe, stil, knopf(stil) { befehl("ambilight_style", stil) }) })
        helligkeitText = TextView(this).apply { setPadding(0, dp(8), 0, 0) }
        ambiMehrBox.addView(helligkeitText)
        helligkeit = SeekBar(this).apply {
            max = 95 // 5 bis 100 %
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, wert: Int, vomNutzer: Boolean) {
                    helligkeitText.text = "Höchste Helligkeit: ${wert + 5} %"
                }
                override fun onStartTrackingTouch(s: SeekBar) { ziehtGerade = true }
                override fun onStopTrackingTouch(s: SeekBar) {
                    ziehtGerade = false
                    befehl("ambilight_brightness", (s.progress + 5).toString())
                }
            })
        }
        ambiMehrBox.addView(helligkeit)
        hinweis(ambiMehrBox, "Welches Bild das Licht färbt:")
        reihe(ambiMehrBox, HandyLogik.AMBI_QUELLEN.map { (wert, name) -> merken(ambiQuelleKnoepfe, wert, knopf(name) { befehl("ambilight_source", wert) }) })

        ueberschrift(mehr, "Schlaf-Timer")
        schlafText = TextView(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        mehr.addView(schlafText)
        reihe(mehr, HandyLogik.SCHLAF.map { (wert, name) -> knopf(name) { befehl("sleep", wert) } })
        hinweis(mehr, "Schaltet danach Ambilight und Fenster aus. Home Assistant bekommt das Ereignis spotlight_sleep, damit kann es z. B. den Beamer ausschalten.")

        ueberschrift(mehr, "Knopf im Fenster drücken")
        val klickFeld = EditText(this).apply {
            hint = "Aufschrift, z. B. Jetzt fernsehen"
            setSingleLine()
        }
        mehr.addView(klickFeld)
        reihe(mehr, listOf(knopf("Drücken") {
            val text = klickFeld.text.toString().trim()
            if (text.isEmpty()) kurz("Erst die Aufschrift des Knopfs eintragen.") else befehl("click", text) { kurz("Gedrückt.") }
        }))
        hinweis(mehr, "Bei Waipu klappt so vielleicht auch der Senderwechsel: den Sendernamen eintragen, z. B. ZDF, während die Senderliste zu sehen ist.")

        ueberschrift(mehr, "Hinweis im Bild zeigen")
        val hinweisFeld = EditText(this).apply {
            hint = "z. B. Essen ist fertig"
            setSingleLine()
        }
        mehr.addView(hinweisFeld)
        reihe(mehr, listOf(knopf("Zeigen") {
            val text = hinweisFeld.text.toString().trim()
            if (text.isEmpty()) kurz("Erst einen Text eintragen.") else befehl("notify", text) { kurz("Steht 10 Sekunden oben im Bild."); hinweisFeld.text.clear() }
        }))

        // ---------- Einrichtung ----------
        ueberschrift(einrichtung, "Beim Einschalten zeigen")
        val start = HandyLogik.START_MODI.map { (wert, name) -> merken(startKnoepfe, wert, knopf(name) { befehl("start_mode", wert) }) }
        reihe(einrichtung, start.take(2))
        reihe(einrichtung, start.drop(2))
        hinweis(einrichtung, "Was nach dem Einschalten des Beamers erscheint.")

        updateBox = box(einrichtung)
        ueberschrift(updateBox, "Updates")
        updateText = TextView(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        updateBox.addView(updateText)
        neuerungenText = TextView(this).apply {
            setPadding(0, dp(4), 0, dp(4))
            visibility = View.GONE
        }
        updateBox.addView(neuerungenText)
        reihe(updateBox, listOf(knopf("Nach Updates suchen") { befehl("update", "check") { kurz("Suche nach Updates …") } }))
        stickUpdateKnopf = knopf("Stick aktualisieren") {
            befehl("update", "install") { kurz("Der Stick lädt das Update. Fragt der Fernseher nach, dort bestätigen.") }
        }.apply { visibility = View.GONE }
        handyUpdateKnopf = knopf("Handy-App aktualisieren") { handyLaden() }.apply { visibility = View.GONE }
        reihe(updateBox, listOf(stickUpdateKnopf))
        reihe(updateBox, listOf(handyUpdateKnopf))
        hinweis(updateBox, "Die neue Handy-App holt der Stick von GitHub, das Handy legt sie in Downloads ab. Dort antippen und installieren.")

        ueberschrift(einrichtung, "Verbindung")
        hinweis(einrichtung, "Zu Hause spricht die App den Stick im WLAN an, unterwegs über Tailscale. Sie nimmt von selbst die Adresse, die antwortet.")
        zuHauseFeld = feld(einrichtung, "Im WLAN, z. B. 192.168.178.50", prefs.zuHause)
        unterwegsFeld = feld(einrichtung, "Über Tailscale, z. B. 100.101.102.103", prefs.unterwegs)
        tokenFeld = feld(einrichtung, "Token (nur wenn auf dem Stick eins gesetzt ist)", prefs.token).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            typeface = Typeface.DEFAULT
        }
        reihe(einrichtung, listOf(
            knopf("Im WLAN suchen") { suchen(zuHauseFeld, unterwegsFeld, tokenFeld) },
            knopf("Speichern") { speichern(zuHauseFeld, unterwegsFeld, tokenFeld) },
        ))
        suchErgebnis = TextView(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        einrichtung.addView(suchErgebnis)
        hinweis(einrichtung, "Die Tailscale-Adresse (100.…) steht in der Tailscale-App beim Stick. Spotlight auf dem Stick: Port ${HandyLogik.PORT}.")
        hinweis(einrichtung, "Tipps: In den Schnelleinstellungen des Handys (oben herunterwischen, Stift) gibt es die Kachel „Bild im Bild“. " +
            "Lange aufs App-Symbol drücken bietet Bild im Bild, Vollbild, Aus und deine Favoriten direkt an.")
        hinweis(einrichtung, "Version ${versionText()}")
        reiterZeigen(0)
        return wurzel
    }

    /** Eine Reiterseite: nur eine ist zu sehen. */
    private fun seite(halter: LinearLayout): LinearLayout =
        LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { halter.addView(it); seiten.add(it) }

    /** Abschnitt, den der Stick per Funktionsschalter wegschalten kann. */
    private fun box(seite: LinearLayout): LinearLayout =
        LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { seite.addView(it) }

    private fun reiterZeigen(i: Int) {
        seiten.forEachIndexed { j, s -> s.visibility = if (i == j) View.VISIBLE else View.GONE }
        reiter.forEachIndexed { j, b -> markieren(b, i == j) }
        scroll.scrollTo(0, 0)
    }

    private fun taste(name: String) = befehl("key", name)

    private fun tippen(feld: EditText) {
        val text = feld.text.toString()
        if (text.isEmpty()) {
            kurz("Erst den Text eintragen.")
            return
        }
        befehl("type", text) { feld.text.clear() }
    }

    /**
     * Lange aufs App-Symbol drücken: Bild im Bild, Vollbild, Aus und die ersten Favoriten.
     * Android zeigt höchstens vier bis fünf davon.
     */
    private fun verknuepfungenSetzen(favoriten: List<String>) {
        val sm = getSystemService(ShortcutManager::class.java) ?: return
        val feste = listOf(
            Triple("pip", "Bild im Bild", "mode:${HandyLogik.BILD_IM_BILD}"),
            Triple("voll", "Vollbild", "mode:${HandyLogik.VOLLBILD}"),
            Triple("aus", "Fenster aus", "mode:${HandyLogik.AUS}"),
        )
        val platz = (sm.maxShortcutCountPerActivity - feste.size).coerceAtLeast(0)
        val alle = favoriten.take(platz).map { Triple("fav_$it", it, "favorite:$it") } + feste
        val liste = alle.mapIndexed { rang, (id, titel, befehl) ->
            ShortcutInfo.Builder(this, id)
                .setShortLabel(titel.take(25))
                .setIcon(Icon.createWithResource(this, R.drawable.kachel))
                .setRank(rang)
                .setIntent(Intent(this, VerknuepfungActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(VerknuepfungActivity.BEFEHL, befehl))
                .build()
        }
        // ShortcutManager will nicht auf dem Haupt-Thread gerufen werden.
        arbeit.execute {
            try {
                sm.setDynamicShortcuts(liste)
            } catch (e: RuntimeException) {
                // Manche Startbildschirme begrenzen Änderungen; dann eben beim nächsten Mal.
            }
        }
    }

    private fun ueberschrift(spalte: LinearLayout, text: String): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(4))
        spalte.addView(this)
    }

    private fun hinweis(spalte: LinearLayout, text: String) {
        spalte.addView(TextView(this).apply {
            this.text = text
            alpha = 0.7f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(4))
        })
    }

    private fun feld(spalte: LinearLayout, hinweis: String, wert: String): EditText = EditText(this).apply {
        hint = hinweis
        setText(wert)
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        spalte.addView(this)
    }

    private fun knopf(text: String, vorlesen: String? = null, aktion: () -> Unit): Button = Button(this).apply {
        this.text = text
        if (vorlesen != null) contentDescription = vorlesen
        isAllCaps = false
        // Eigener Hintergrund statt des Theme-Knopfs: der sah je nach Handy weiß aus, mit weißer Schrift.
        background = flaeche(KNOPF)
        backgroundTintList = null
        setTextColor(TEXT)
        minHeight = dp(48)
        setOnClickListener {
            // Gleich spürbar und sichtbar, nicht erst wenn der Stick geantwortet hat.
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            val gedrueckt = this
            gruppen[gedrueckt]?.values?.forEach { markieren(it, it === gedrueckt) }
            aktion()
        }
    }

    private fun flaeche(farbe: Int) = GradientDrawable().apply {
        setColor(farbe)
        cornerRadius = dp(8).toFloat()
    }

    private fun <K> merken(karte: MutableMap<K, Button>, schluessel: K, b: Button): Button {
        karte[schluessel] = b
        gruppen[b] = karte
        return b
    }

    /** Knöpfe nebeneinander, gleich breit. */
    private fun reihe(spalte: LinearLayout, knoepfe: List<View>) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (k in knoepfe) {
            r.addView(k, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
        }
        spalte.addView(r)
    }

    private fun markieren(b: Button, an: Boolean) {
        b.background = flaeche(if (an) AKZENT else KNOPF)
        b.setTextColor(if (an) Color.BLACK else TEXT)
    }

    // ---------- Anzeige ----------

    private fun anzeigen(s: Stand, weg: String) {
        stand = s
        val modusText = HandyLogik.modusText(s.modus)
        val quelle = if (s.quelle.isNotEmpty() && s.modus != HandyLogik.AUS) " · ${s.quelle}" else ""
        zustand.text = "Verbunden $weg · $modusText$quelle" + if (s.version.isNotEmpty()) "\nSpotlight ${s.version} auf dem Stick" else ""
        zustand.setTextColor(TEXT)
        if (s.ladefehler.isNotEmpty()) {
            zustand.append("\nFenster lädt nicht: ${s.ladefehler}")
            zustand.setTextColor(FEHLER)
        }
        schlafText.text = if (s.schlafIn > 0) "Schaltet in ${s.schlafIn} Min. ab." else "Aus."
        updatesAnzeigen(s)

        for ((m, b) in modusKnoepfe) markieren(b, m == s.modus)
        for ((breite, b) in groessenKnoepfe) markieren(b, s.modus == HandyLogik.BILD_IM_BILD && breite == s.breite)
        for ((ecke, b) in eckenKnoepfe) markieren(b, ecke == s.ecke)
        for ((stil, b) in stilKnoepfe) markieren(b, stil == s.ambiStil)
        markieren(wiederholenKnopf, s.wiederholen)
        wiederholenKnopf.text = if (s.wiederholen) "Wiederholen: an" else "Wiederholen: aus"
        ambiBox.visibility = if (s.an("ambilight")) View.VISIBLE else View.GONE
        ambiMehrBox.visibility = ambiBox.visibility
        markieren(kinoKnopf, s.ambiAuto)
        kinoKnopf.text = if (s.ambiAuto) "Kino-Automatik: an" else "Kino-Automatik: aus"
        markieren(dezentAutoKnopf, s.dezentAuto)
        dezentAutoKnopf.text = if (s.dezentAuto) "Von selbst dezent: an" else "Von selbst dezent: aus"
        for ((wert, b) in zoomKnoepfe) markieren(b, when (wert) { "anpassen" -> s.zoom == 0; "normal" -> s.zoom == 100; else -> false })
        lautstaerkeText.text = if (s.lautstaerke >= 0) "Lautstärke: ${s.lautstaerke} %" else "Lautstärke"

        updateBox.visibility = if (s.an("updates")) View.VISIBLE else View.GONE
        markieren(ambiAn, s.ambilight)
        markieren(ambiAus, !s.ambilight)
        ambiAn.text = if (s.ambilight && !s.ambiLaeuft) "An (startet …)" else "An"
        for ((wert, b) in ambiQuelleKnoepfe) markieren(b, wert == s.ambiQuelle)
        for ((wert, b) in startKnoepfe) markieren(b, wert == s.startModus)
        if (!ziehtGerade) {
            helligkeit.progress = (s.ambiHelligkeit - 5).coerceIn(0, 95)
            helligkeitText.text = "Höchste Helligkeit: ${s.ambiHelligkeit} %"
        }

        if (s.quellen != quellenListe) {
            quellenListe = s.quellen
            quellenReihe.removeAllViews()
            quellenKnoepfe.clear()
            val knoepfe = s.quellen.map { name -> merken(quellenKnoepfe, name, knopf(name) { befehl("source", name) }
                .apply { setOnLongClickListener { quelleMerken(name); true } }) } +
                knopf("Nächste ›") { befehl("next") }
            knoepfe.chunked(2).forEach { reihe(quellenReihe, it) }
        }
        for ((name, b) in quellenKnoepfe) markieren(b, s.modus != HandyLogik.AUS && name == s.quelle)

        if (s.favoriten != favoritenListe) {
            favoritenListe = s.favoriten
            verknuepfungenSetzen(s.favoriten)
            favoritenReihe.removeAllViews()
            if (s.favoriten.isEmpty()) {
                hinweis(favoritenReihe, "Noch keine. Stell Größe, Ecke, Quelle und Modus ein und merk sie dir unten unter einem Namen.")
            } else {
                s.favoriten.map { name ->
                    knopf(name) { befehl("favorite", name) }.apply {
                        setOnLongClickListener { favoritLoeschen(name); true }
                    }
                }.chunked(2).forEach { reihe(favoritenReihe, it) }
                hinweis(favoritenReihe, "Lange drücken zum Löschen.")
            }
        }
    }

    private fun updatesAnzeigen(s: Stand) {
        val eigene = versionText()
        val stick = HandyLogik.version(s.version) ?: "?"
        updateText.text = "Stick: $stick · Handy: $eigene" + if (s.updateZustand.isNotEmpty()) "\n${s.updateZustand}" else ""
        val stickNeu = s.updateNeu?.takeIf { HandyLogik.neuer(s.version, it) }
        stickUpdateKnopf.visibility = if (stickNeu != null) View.VISIBLE else View.GONE
        stickUpdateKnopf.text = "Stick auf $stickNeu aktualisieren"
        markieren(stickUpdateKnopf, stickNeu != null)
        val handyNeu = HandyLogik.handyUpdate(eigene, s)
        handyUpdateKnopf.visibility = if (handyNeu != null) View.VISIBLE else View.GONE
        if (!laedtHandy) handyUpdateKnopf.text = "Handy-App $handyNeu laden"
        handyUpdateKnopf.tag = handyNeu
        markieren(handyUpdateKnopf, handyNeu != null)
        val neu = s.updateNeuerungen.takeIf { it.isNotBlank() && (stickNeu != null || handyNeu != null) }
        neuerungenText.visibility = if (neu != null) View.VISIBLE else View.GONE
        neuerungenText.text = "Neu darin:\n$neu"
    }

    /**
     * Holt die neue Handy-App über den Stick: Der lädt sie mit seinem GitHub-Token, das Handy braucht
     * keine Anmeldung. Solange der Stick noch lädt, antwortet er 202; dann alle 2 Sekunden nachfragen.
     * Kennt der Stick das noch nicht (vor 1.14.0), geht es wie früher über den Browser.
     */
    private fun handyLaden() {
        val version = handyUpdateKnopf.tag as? String ?: return
        if (laedtHandy) return
        laedtHandy = true
        handyUpdateKnopf.text = "Lädt über den Stick …"
        val ziel = File(cacheDir, "spotlight-handy.apk")
        arbeit.execute {
            var a = verbindung.laden(HandyLogik.handyApkPfad(version), ziel, applicationContext)
            var versuche = 0
            while (a.code == 202 && versuche++ < 90 && !Thread.currentThread().isInterrupted) {
                try { Thread.sleep(2000) } catch (e: InterruptedException) { break }
                a = verbindung.laden(HandyLogik.handyApkPfad(version), ziel, applicationContext)
            }
            main.post {
                if (isDestroyed) return@post
                laedtHandy = false
                handyUpdateKnopf.text = "Handy-App $version laden"
                when {
                    a.code == 200 -> try {
                        Installieren.ablegen(this, ziel, version)?.let { kurz(it) } ?: imBrowser(version)
                    } catch (e: Exception) {
                        kurz("Ablegen ging nicht: ${e.message}")
                    }
                    a.code == 404 -> imBrowser(version)
                    a.code == 202 -> kurz("Der Stick lädt noch. Bitte gleich nochmal tippen.")
                    else -> kurz(a.problem() ?: "Laden ging nicht.")
                }
            }
        }
    }

    /** Download der Handy-App bei GitHub im Browser (Stick vor 1.14.0 oder Android vor 10). */
    private fun imBrowser(version: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(HandyLogik.handyApk(version))))
        } catch (e: ActivityNotFoundException) {
            kurz("Kein Browser gefunden.")
        }
    }

    private fun problemZeigen(text: String) {
        zustand.text = text
        zustand.setTextColor(FEHLER)
    }

    // ---------- Befehle ----------

    private fun zustandHolen() {
        if (!prefs.eingerichtet || !fragtGerade.compareAndSet(false, true)) return
        arbeit.execute {
            val a = verbindung.senden("/status", applicationContext)
            fragtGerade.set(false)
            val s = if (a.ok) HandyLogik.stand(a.text) else null
            main.post {
                if (isDestroyed) return@post
                when {
                    s != null -> anzeigen(s, verbindung.weg(a.ueber))
                    a.ok -> problemZeigen("Unter dieser Adresse antwortet etwas anderes als Spotlight.")
                    else -> problemZeigen(a.problem() ?: "")
                }
            }
        }
    }

    private fun befehl(cmd: String, wert: String? = null, danach: () -> Unit = {}) {
        if (!prefs.eingerichtet) {
            kurz("Erst unter „Einrichtung“ den Stick eintragen.")
            return
        }
        arbeit.execute {
            val a = verbindung.senden(HandyLogik.befehl(cmd, wert), applicationContext)
            main.post {
                if (isDestroyed) return@post
                val problem = if (cmd == "update" && a.code == 404) {
                    "Spotlight auf dem Stick ist zu alt für Updates per Knopf (erst ab 1.13.0). Einmal von Hand aktualisieren."
                } else if (a.code == 404) {
                    "Das kann Spotlight auf dem Stick noch nicht. Bitte den Stick aktualisieren."
                } else {
                    a.problem()
                }
                if (problem != null) {
                    kurz(problem)
                } else {
                    danach()
                    if (cmd == "update" && wert == "check") main.postDelayed({ if (sichtbar) zustandHolen() }, 3000)
                    if (cmd == "ambilight" && a.code == 202) kurz("Ambilight startet. Fragt der Fernseher nach der Aufnahme, dort bestätigen.")
                }
                if (sichtbar) zustandHolen()
            }
        }
    }

    private fun linkOeffnen() {
        val eingabe = linkFeld.text.toString().trim()
        val link = HandyLogik.linkAusText(eingabe) ?: eingabe.ifEmpty { null }
        if (link == null) {
            kurz("Erst einen Link eintragen oder einfügen.")
            return
        }
        befehl("url", link) { kurz("Im Fenster geöffnet.") }
    }

    private fun einfuegen() {
        val cm = getSystemService(ClipboardManager::class.java)
        val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        val link = HandyLogik.linkAusText(text)
        if (link == null) kurz("In der Zwischenablage ist kein Link.") else linkFeld.setText(link)
    }

    /** Lange auf eine Quelle drücken: Die Seite, die gerade im Fenster ist, wird ihre feste Adresse. */
    private fun quelleMerken(name: String) {
        val url = stand?.url.orEmpty()
        val was = if (url.isEmpty()) "die Seite, die gerade im Fenster ist," else "die Seite, die gerade im Fenster ist ($url),"
        AlertDialog.Builder(this)
            .setTitle("Als „$name“ merken?")
            .setMessage("Ab jetzt öffnet „$name“ direkt $was statt der bisherigen Adresse.")
            .setPositiveButton("Merken") { _, _ -> befehl("source_save", name) { kurz("„$name“ öffnet jetzt diese Seite.") } }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun favoritLoeschen(name: String) {
        AlertDialog.Builder(this)
            .setMessage("Favorit „$name“ löschen?")
            .setPositiveButton("Löschen") { _, _ -> befehl("favorite_delete", name) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun speichern(zuHause: EditText, unterwegs: EditText, token: EditText) {
        val a = zuHause.text.toString()
        val b = unterwegs.text.toString()
        for ((feld, text) in listOf(zuHause to a, unterwegs to b)) {
            if (text.isNotBlank() && HandyLogik.grundadresse(text) == null) {
                feld.error = "Bitte nur die IP-Adresse, z. B. 192.168.178.50"
                return
            }
        }
        if (a.isBlank() && b.isBlank()) {
            zuHause.error = "Mindestens eine Adresse eintragen"
            return
        }
        prefs.zuHause = a
        prefs.unterwegs = b
        prefs.token = token.text.toString()
        prefs.zuletzt = ""
        kurz("Gespeichert.")
        zustand.text = "Verbinde …"
        zustand.setTextColor(TEXT)
        zustandHolen()
    }

    private fun suchen(zuHause: EditText, unterwegs: EditText, token: EditText) {
        val t = token.text.toString().trim()
        val uebersicht = Verbindung.netzUebersicht(applicationContext).ifEmpty { "keine" }
        if (Verbindung.eigeneWlanAdresse(applicationContext) == null) {
            suchErgebnis.text = "Das Handy ist gerade nicht im WLAN. Zum Suchen bitte ins WLAN, in dem auch der Stick ist.\nNetze des Handys: $uebersicht"
            return
        }
        suchErgebnis.text = "Suche Spotlight im WLAN …\nNetze des Handys: $uebersicht"
        arbeit.execute {
            val ergebnis = Verbindung.suchen(applicationContext, t, zuHause.text.toString().ifBlank { prefs.zuHause })
            main.post {
                if (isDestroyed) return@post
                val ip = ergebnis.ip
                val durchsucht = ergebnis.netze.joinToString(", ")
                if (ip != null && ergebnis.ueberRouter) {
                    zuHause.setText(ip)
                    suchErgebnis.text = "Der Stick antwortet unter $ip. Er ist in einem anderen Netz als das Handy " +
                        "($durchsucht), dein Router verbindet beide. Alles in Ordnung.\nNetze des Handys: $uebersicht"
                    speichern(zuHause, unterwegs, token)
                } else if (ip != null) {
                    zuHause.setText(ip)
                    suchErgebnis.text = "Gefunden: $ip – gespeichert."
                    speichern(zuHause, unterwegs, token)
                } else {
                    val stickNetz = HandyLogik.netz24(HandyLogik.host(HandyLogik.grundadresse(prefs.zuHause)))
                    val anderes = stickNetz != null && ergebnis.netze.none { it == "$stickNetz.x" }
                    suchErgebnis.text = (if (anderes) {
                        "Das Handy ist in einem anderen WLAN ($durchsucht) als der Stick ($stickNetz.x). " +
                            "Bitte das Handy ins WLAN des Sticks bringen. Unterwegs-Adresse (Tailscale) geht trotzdem."
                    } else {
                        "In $durchsucht antwortet kein Spotlight. Läuft die App auf dem Stick? Sonst die Adresse von Hand eintragen."
                    }) + "\nNetze des Handys: $uebersicht"
                }
            }
        }
    }

    // ---------- Kleinkram ----------

    private var letzteMeldung: Toast? = null

    /** Kurze Rückmeldung. Eine neue ersetzt die vorige, damit sich bei schnellem Tippen nichts staut. */
    private fun kurz(text: String) {
        letzteMeldung?.cancel()
        val dauer = if (text.length > 40) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        letzteMeldung = Toast.makeText(this, text, dauer).also { it.show() }
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    private fun versionText(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    companion object {
        /** Namen für Knöpfe, deren Aufschrift nur ein Zeichen ist; Schlüssel ist der Wert des Befehls. */
        private val VORLESEN = mapOf(
            "previous" to "Vorheriges Video",
            "pause" to "Pause",
            "play" to "Weiter abspielen",
            "next" to "Nächstes Video",
            "rewind" to "10 Sekunden zurück",
            "forward" to "10 Sekunden vor",
            "leiser" to "Leiser",
            "stumm" to "Stumm schalten",
            "lauter" to "Lauter",
        )

        private val REITER = listOf("Steuern", "Mehr", "Einrichtung")
        private const val AKZENT = 0xFF41BDF5.toInt()
        private const val KNOPF = 0xFF4A4A50.toInt()
        private const val TEXT = 0xFFFFFFFF.toInt()
        private const val FEHLER = 0xFFFF8A80.toInt()
    }
}
