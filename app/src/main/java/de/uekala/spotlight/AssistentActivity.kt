package de.uekala.spotlight

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Einrichtungs-Assistent für neue Installationen: vier kurze Schritte, alles mit der Fernbedienung
 * machbar. Tippen ist mit dem Steuerkreuz mühsam, deshalb gibt es Vorlagen für Quellen und am
 * Ende einen QR-Code, mit dem man am Handy weitermacht.
 *
 * Schritte: 0 Willkommen + Overlay-Recht, 1 Quellen, 2 Funktionen, 3 Steuerung schützen, 4 Fertig.
 */
class AssistentActivity : Activity() {

    private lateinit var prefs: Prefs
    private var schritt = 0
    private var quellen = ""
    private lateinit var quellenFeld: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        schritt = savedInstanceState?.getInt("schritt") ?: 0
        // Neue Installationen haben noch keine eigenen Quellen; dann mit leerer Liste beginnen.
        quellen = savedInstanceState?.getString("quellen")
            ?: if (prefs.quellenText == Prefs.STANDARD_QUELLEN && prefs.assistentNoetig) "" else prefs.quellenText
        zeigen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::quellenFeld.isInitialized && schritt == 1) quellen = quellenFeld.text.toString()
        outState.putInt("schritt", schritt)
        outState.putString("quellen", quellen)
    }

    override fun onResume() {
        super.onResume()
        // Nach dem Erlaubnis-Dialog zurück: Seite neu zeichnen, damit der Hinweis verschwindet.
        if (schritt == 0) zeigen()
    }

    @Deprecated("Activity.onBackPressed")
    override fun onBackPressed() {
        if (schritt > 0) {
            weiter(schritt - 1)
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun weiter(neu: Int) {
        if (schritt == 1) quellen = quellenFeld.text.toString()
        schritt = neu
        zeigen()
    }

    private fun zeigen() {
        val pad = (24 * resources.displayMetrics.density).toInt()
        val liste = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad * 3, pad, pad * 3, pad)
        }

        fun text(t: String, groesse: Float = 18f) = TextView(this).apply {
            text = t; textSize = groesse; setPadding(0, pad / 2, 0, 4)
        }.also { liste.addView(it) }

        fun titel(t: String) {
            text("Schritt ${schritt + 1} von 5", 14f)
            text(t, 28f).setTypeface(null, Typeface.BOLD)
        }

        fun knopf(t: String, ziel: LinearLayout = liste, aktion: (View) -> Unit) = Button(this).apply {
            text = t; setOnClickListener(aktion)
        }.also { ziel.addView(it) }

        var fokus: View? = null

        when (schritt) {
            0 -> {
                titel("Willkommen bei Spotlight")
                text("Spotlight zeigt eine Webseite als Bild im Bild über dem Fernsehbild: YouTube, Home Assistant, " +
                    "Jellyfin oder jede andere Seite. Du steuerst es mit der Fernbedienung, am Handy oder aus Home Assistant.")
                text("Die Einrichtung dauert eine Minute. Mit „Zurück“ auf der Fernbedienung kommst du jederzeit einen Schritt zurück.", 16f)
                if (!Settings.canDrawOverlays(this)) {
                    text("Zuerst braucht Spotlight die Erlaubnis, sich über andere Apps zu legen. Such in der Liste Spotlight und schalte es ein.")
                    fokus = knopf("Erlaubnis erteilen") { berechtigungAnfragen() }
                    knopf("Später") { weiter(1) }
                } else {
                    fokus = knopf("Los geht's") { weiter(1) }
                }
                knopf("Assistent überspringen") { fertig(zeigen = false) }
            }
            1 -> {
                titel("Was willst du sehen?")
                text("Wähl eine oder mehrere Quellen. Später wechselst du mit einem Knopf zwischen ihnen.", 16f)
                val reihe = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }.also { liste.addView(it) }
                val knoepfe = Assistent.VORLAGEN.map { v -> v to knopf("", reihe) {} }
                quellenFeld = EditText(this).apply {
                    setText(quellen); minLines = 3; isSingleLine = false
                }
                fun beschriften() {
                    val jetzt = quellenFeld.text.toString()
                    for ((v, b) in knoepfe) b.text = (if (Assistent.gewaehlt(jetzt, v)) "✓ " else "") + v.name
                }
                for ((v, b) in knoepfe) b.setOnClickListener {
                    quellenFeld.setText(Assistent.umschalten(quellenFeld.text.toString(), v))
                    beschriften()
                }
                text("Eine Quelle pro Zeile, Name = Adresse. Passe die Adressen an, etwa die IP deines Jellyfin-Servers:", 14f)
                liste.addView(quellenFeld)
                text("Tippen geht am Handy leichter: Im letzten Schritt zeigt Spotlight einen QR-Code dafür.", 14f)
                beschriften()
                fokus = knoepfe.first().second
                knopf("Weiter") {
                    val jetzt = quellenFeld.text.toString()
                    if (Assistent.beispielOffen(jetzt)) {
                        Toast.makeText(this, "Eine Adresse ist noch ein Beispiel. Bitte anpassen oder am Handy nachtragen.", Toast.LENGTH_LONG).show()
                    }
                    weiter(2)
                }
            }
            2 -> {
                titel("Was soll Spotlight noch können?")
                text("Alles hier ist freiwillig. Du kannst es später in den Einstellungen ändern.", 16f)
                for (f in Funktionen.ALLE) {
                    val b = knopf("") {}
                    fun beschriften() { b.text = (if (prefs.an(f.name)) "✓ " else "✗ ") + f.titel }
                    b.setOnClickListener { prefs.setzen(f.name, !prefs.an(f.name)); beschriften() }
                    beschriften()
                    if (fokus == null) fokus = b
                    text(f.beschreibung, 14f)
                }
                knopf("Weiter") { weiter(3) }
            }
            3 -> {
                titel("Steuerung schützen")
                text("Spotlight lässt sich im Heimnetz steuern: vom Handy, vom PC und aus Home Assistant. " +
                    "Mit einem Token darf das nur, wer es kennt. Empfohlen, sobald noch andere in deinem WLAN sind.", 16f)
                if (prefs.token.isEmpty()) {
                    fokus = knopf("Token erzeugen (empfohlen)") { tokenSetzen(Assistent.zufallsToken()) }
                    knopf("Ohne Token weiter") { weiter(4) }
                } else {
                    text("Dein Token: ${prefs.token}", 24f)
                    text("Das Handy übernimmt es im nächsten Schritt per QR-Code. Für Home Assistant: Kopfzeile " +
                        "„Authorization: Bearer ${prefs.token}“ oder ?token=${prefs.token} an die Adresse hängen.", 14f)
                    fokus = knopf("Weiter") { weiter(4) }
                    knopf("Neues Token") { tokenSetzen(Assistent.zufallsToken()) }
                    knopf("Token entfernen") { tokenSetzen("") }
                }
            }
            else -> {
                titel("Fertig")
                val ip = MainActivity.ip()
                if (ip != MainActivity.KEINE_IP && OverlayService.steuerungFehler == null) {
                    text("Scann den Code mit dem Handy: Dort trägst du Quellen bequem ein, und die Handy-App " +
                        "verbindet sich mit einem Tipp – Adresse und Token sind schon drin.", 16f)
                    val inhalt = "http://$ip:${prefs.port}" + Einrichtung.adresse(prefs.token)
                    ImageView(this).apply {
                        contentDescription = "QR-Code: Einrichtungsseite am Handy öffnen"
                        try { setImageBitmap(MainActivity.qrBild(inhalt, 400)) } catch (e: Exception) { }
                    }.also { liste.addView(it, LinearLayout.LayoutParams(pad * 8, pad * 8)) }
                    text(inhalt, 14f)
                } else {
                    text("Der Stick ist gerade in keinem Netz. Sobald er im WLAN ist, zeigt Spotlight die Adresse und einen QR-Code in den Einstellungen.", 16f)
                }
                text("Tipp: Spotlight lässt sich auch auf eine Taste der Fernbedienung legen (App-Kachel „Spotlight ein/aus“).", 14f)
                fokus = knopf("Fenster zeigen") { fertig(zeigen = true) }
                knopf("Zu den Einstellungen") { fertig(zeigen = false) }
            }
        }

        setContentView(ScrollView(this).apply { addView(liste) })
        fokus?.requestFocus()
    }

    private fun tokenSetzen(neu: String) {
        prefs.token = neu
        // Der Steuer-Server liest das Token beim Start.
        if (OverlayService.laeuft) OverlayService.neuStarten(this)
        zeigen()
    }

    private fun fertig(zeigen: Boolean) {
        if (schritt == 1) quellen = quellenFeld.text.toString()
        val gewaehlt = quellen.lines().filter { it.isNotBlank() }.joinToString("\n")
        if (gewaehlt.isNotEmpty()) {
            prefs.quellenText = gewaehlt
            prefs.aktiveQuelle = 0
        }
        prefs.assistentNoetig = false
        if (zeigen) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Ohne Overlay-Erlaubnis kann Spotlight kein Fenster zeigen.", Toast.LENGTH_LONG).show()
                schritt = 0; zeigen(); return
            }
            OverlayService.senden(this, "reload")
            OverlayService.senden(this, "mode", Logik.BILD_IM_BILD)
            // Zurück zur TV-App, das Fenster bleibt.
            moveTaskToBack(true)
            finish()
        } else {
            finish()
        }
    }

    private fun berechtigungAnfragen() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Dieses Gerät hat keinen Dialog dafür. Per ADB: adb shell appops set $packageName SYSTEM_ALERT_WINDOW allow", Toast.LENGTH_LONG).show()
        }
    }
}
