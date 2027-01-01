package com.letmemidd.lightos

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Transparent trampoline activity (v1.2.59) that summons the floating
 * AI panel without opening the launcher UI. Targets:
 *  - the static app shortcut "Panel AI" (long-press the LightOS icon,
 *    and the slot XOS offers to GT Trigger's custom-app shortcut),
 *  - the exported intent action [ACTION_OPEN_PANEL] for third-party
 *    launchers/automation that launch activities by action.
 * The overlay ("display over other apps") permission is required, the
 * same as for the floating bubble; without it the user is sent to
 * LightOS settings where the Bola AI toggle lives.
 */
class AiPanelActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FloatingAi.canShow(this)) {
            FloatingAi.showPanel(this)
        } else {
            Toast.makeText(
                this,
                "Panel AI butuh Bola AI aktif. Aktifkan dulu di Pengaturan LightOS > Asisten.",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(SettingsOpenRequest.EXTRA_OPEN_SETTINGS, true)
            }
            try {
                startActivity(intent)
            } catch (e: Exception) {
            }
        }
        finish()
    }

    companion object {
        const val ACTION_OPEN_PANEL = "com.letmemidd.lightos.action.OPEN_AI_PANEL"
    }
}
