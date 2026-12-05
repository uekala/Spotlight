package de.uekala.spotlight

import android.app.Activity
import android.os.Bundle

/** Unsichtbare Kachel: blendet das Fenster ein/aus und verschwindet sofort wieder. */
class ToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OverlayService.senden(this, "toggle")
        finish()
    }
}
