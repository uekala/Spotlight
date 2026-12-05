package de.uekala.spotlight

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Holt neue Versionen von Spotlight aus den GitHub-Releases und installiert sie.
 * Das erste Update bestätigt man am Fernseher einmal; danach ist Spotlight selbst der
 * Installierer und ab Android 12 gehen weitere Updates ohne Rückfrage.
 * Alles hier läuft auf einem Hintergrund-Thread.
 */
class Updater(private val context: Context, private val token: () -> String) {

    /** Eine APK im neuesten Release, mit den Neuerungen aus dem Release-Text. */
    data class Angebot(val version: String, val adresse: String, val name: String, val neuerungen: String = "")

    /** Neueste Version auf GitHub mit ihrer APK für den Stick; null, wenn das Release keine hat. */
    fun neueste(): Angebot? = ausRelease(Logik::istStickApk)

    /** Handy-App aus dem neuesten Release; null, wenn das Release keine hat. */
    fun neuesteHandy(): Angebot? = ausRelease(Logik::istHandyApk)

    private fun ausRelease(passt: (String?) -> Boolean): Angebot? {
        val text = holen(URL("$API/repos/${Logik.UPDATE_REPO}/releases/latest"), "application/vnd.github+json")
            .use { it.inputStream.bufferedReader().readText() }
        val j = JSONObject(text)
        val version = Logik.tagVersion(j.optString("tag_name")) ?: return null
        val assets = j.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (passt(name)) return Angebot(version, a.getString("url"), name, Logik.neuerungen(j.optString("body")))
        }
        return null
    }

    /** Lädt die APK in den Cache (oder nach [ziel]). */
    fun laden(a: Angebot, ziel: File = File(context.cacheDir, "update.apk")): File {
        // GitHub leitet auf einen Speicher-Server um, der das Token nicht sehen soll (und es ablehnt).
        val erste = holen(URL(a.adresse), "application/octet-stream", umleiten = false)
        val verbindung = if (erste.responseCode in 300..399) {
            val weiter = erste.getHeaderField("Location") ?: throw IOException("umleitung ohne ziel")
            erste.disconnect()
            (URL(weiter).openConnection() as HttpURLConnection).apply {
                connectTimeout = ZEIT_MS; readTimeout = ZEIT_MS
                if (responseCode !in 200..299) throw IOException("download: http $responseCode")
            }
        } else erste
        verbindung.use { v -> v.inputStream.use { ein -> ziel.outputStream().use { ein.copyTo(it) } } }
        if (ziel.length() < 100_000) throw IOException("download unvollständig")
        return ziel
    }

    /** Übergibt die APK an Android. Das Ergebnis kommt in [Ergebnis] an. */
    fun installieren(apk: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            throw IOException("installieren nicht erlaubt: einmal am pc „adb shell appops set ${context.packageName} REQUEST_INSTALL_PACKAGES allow“")
        }
        val pi = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("spotlight.apk", 0, apk.length()).use { aus ->
                apk.inputStream().use { it.copyTo(aus) }
                s.fsync(aus)
            }
            val antwort = Intent(context, Ergebnis::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(context, id, antwort, flags).intentSender)
        }
    }

    private fun holen(url: URL, annehmen: String, umleiten: Boolean = true): HttpURLConnection {
        val v = url.openConnection() as HttpURLConnection
        v.connectTimeout = ZEIT_MS
        v.readTimeout = ZEIT_MS
        v.instanceFollowRedirects = umleiten
        v.setRequestProperty("Accept", annehmen)
        v.setRequestProperty("User-Agent", "Spotlight-Updater")
        v.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        token().takeIf { it.isNotBlank() }?.let { v.setRequestProperty("Authorization", "Bearer $it") }
        val code = v.responseCode
        if (code in 300..399 && !umleiten) return v
        if (code == 404) throw IOException(if (token().isBlank()) "repo nicht gefunden: github-token eintragen" else "kein release gefunden oder token ohne zugriff")
        if (code == 401) throw IOException("github-token ungültig")
        if (code !in 200..299) throw IOException("github: http $code")
        return v
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try { block(this) } finally { disconnect() }

    /** Rückmeldung von Android zur Installation. */
    class Ergebnis : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                // Erstes Update: Android fragt am Fernseher nach. Spotlight darf über anderen Apps zeigen,
                // deshalb geht die Rückfrage auch aus dem Hintergrund auf.
                @Suppress("DEPRECATION")
                val frage = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                frage.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                Prefs(context).updateMeldung = "Bitte am Fernseher bestätigen"
                context.startActivity(frage)
                return
            }
            val text = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            Prefs(context).updateMeldung = if (status == PackageInstaller.STATUS_SUCCESS) "Installiert" else "Installation abgebrochen" + (text?.let { ": $it" } ?: "")
        }
    }

    companion object {
        private const val API = "https://api.github.com"
        private const val ZEIT_MS = 30_000
    }
}
