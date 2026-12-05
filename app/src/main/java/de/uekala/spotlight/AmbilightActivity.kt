package de.uekala.spotlight

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.util.Log

/**
 * Unsichtbar: holt die Erlaubnis, das Bild mitzulesen („Aufnahme starten?“), und gibt sie an den
 * Dienst weiter. Mit `adb shell appops set <Paket> PROJECT_MEDIA allow` fragt Android nicht mehr.
 */
class AmbilightActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // läuft schon, die Antwort kommt in onActivityResult
        val mpm = getSystemService(MediaProjectionManager::class.java)
        try {
            @Suppress("DEPRECATION") // startActivityForResult reicht hier, ohne AndroidX
            startActivityForResult(mpm.createScreenCaptureIntent(), ANFRAGE)
        } catch (e: ActivityNotFoundException) {
            Log.w("Spotlight", "Gerät kann den Bildschirm nicht freigeben", e)
            OverlayService.senden(this, OverlayService.ACTION_AMBI_ABGELEHNT, "Gerät erlaubt kein Mitlesen des Bildes")
            finish()
        }
    }

    @Deprecated("Activity-API ohne AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != ANFRAGE) return
        if (resultCode == RESULT_OK && data != null) {
            val i = Intent(this, OverlayService::class.java)
                .setAction(OverlayService.ACTION_AMBI_ERLAUBT)
                .putExtra(OverlayService.EXTRA_CODE, resultCode)
                .putExtra(OverlayService.EXTRA_DATEN, data)
            startForegroundService(i)
        } else {
            OverlayService.senden(this, OverlayService.ACTION_AMBI_ABGELEHNT, "Mitlesen des Bildes nicht erlaubt")
        }
        finish()
    }

    private companion object {
        const val ANFRAGE = 1
    }
}
