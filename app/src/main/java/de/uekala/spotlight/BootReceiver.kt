package de.uekala.spotlight

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Startet Dienst und Steuerung nach dem Einschalten und nach einem Update der App (Obtainium,
 * adb install -r). Android beendet die App beim Update; ohne das bliebe Port 8765 zu, bis jemand
 * die App von Hand öffnet. Lief Ambilight, bleibt es aus und das Licht wird zurückgestellt.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in AKTIONEN && Prefs(context).autostart) {
            // Nach dem Einschalten zeigt sich das Fenster wie unter „Beim Einschalten“ eingestellt,
            // nach einem Update startet nur die Steuerung.
            val aktion = if (intent.action == Intent.ACTION_BOOT_COMPLETED) OverlayService.ACTION_EINSCHALTEN else OverlayService.ACTION_START
            OverlayService.senden(context, aktion)
        }
    }

    private companion object {
        val AKTIONEN = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
