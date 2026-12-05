package de.uekala.spotlight.handy

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import java.io.File

/**
 * Legt eine neue Handy-App, die vom Stick kam, in „Downloads“ ab und öffnet die Downloads.
 * Installiert wird mit einem Tipp auf die Datei, von Android selbst.
 *
 * Bewusst ohne die Berechtigung, selbst Apps zu installieren: Google Play Protect hat die
 * Handy-App mit ihr als „schädliche App“ gesperrt (1.14/1.15, 04.12.2026).
 */
object Installieren {

    /** Gibt einen Satz für den Nutzer zurück, oder null, wenn es nur über den Browser geht. */
    fun ablegen(context: Context, apk: File, version: String): String? {
        if (Build.VERSION.SDK_INT < 29) return null // Downloads ohne Speicher-Berechtigung erst ab Android 10
        val name = "spotlight-handy-$version.apk"
        val werte = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val aufloeser = context.contentResolver
        val uri = aufloeser.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, werte)
            ?: throw IllegalStateException("Downloads nicht beschreibbar")
        try {
            aufloeser.openOutputStream(uri)!!.use { aus -> apk.inputStream().use { it.copyTo(aus) } }
            aufloeser.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            aufloeser.delete(uri, null, null)
            throw e
        }
        apk.delete()
        try {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
        return "„$name“ liegt in Downloads. Antippen und installieren."
    }
}
