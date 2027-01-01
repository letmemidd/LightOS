package com.letmemidd.lightos

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast

/**
 * Transparent trampoline activity (v1.2.59) that summons the floating
 * AI panel without opening the launcher UI. Targets:
 *  - the static app shortcut "Panel AI" (long-press the LightOS icon,
 *    and the slot XOS offers to GT Trigger's custom-app shortcut),
 *  - the exported intent action [ACTION_OPEN_PANEL] for third-party
 *    launchers/automation that launch activities by action.
 *
 * v1.2.73: without the overlay permission this activity used to open
 * MainActivity, which (being the HOME/launcher activity) dumped the
 * user back on the homescreen. It now opens the system "display over
 * other apps" screen for LightOS directly, and stays alive briefly
 * so the foreground service can start and post the overlay panel
 * before the trampoline finishes.
 */
class AiPanelActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FloatingAi.canShow(this)) {
            if (!FloatingAi.showPanel(this)) {
                Toast.makeText(
                    this,
                    "Panel AI tidak bisa dimulai. Coba lagi dari Bola AI atau Pengaturan > Agen > Panel AI (uji sekarang).",
                    Toast.LENGTH_LONG
                ).show()
            }
            Handler(Looper.getMainLooper()).postDelayed({ finish() }, 700)
        } else {
            Toast.makeText(
                this,
                "Izinkan LightOS tampil di atas aplikasi lain, lalu aktifkan Bola AI di Pengaturan LightOS > Agen.",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(overlayPermissionIntent(this))
            } catch (e: Exception) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (ignored: Exception) {
                }
            }
            finish()
        }
    }

    companion object {
        const val ACTION_OPEN_PANEL = "com.letmemidd.lightos.action.OPEN_AI_PANEL"

        fun overlayPermissionIntent(ctx: Context): Intent =
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
