package hu.sugogep

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

class PanelActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(Intent(this, OverlayService::class.java).setAction("TOGGLE_PANEL"))
        } else {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }
}
