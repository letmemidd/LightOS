package com.letmemidd.lightos

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.letmemidd.lightos.ui.LightOSScreen
import com.letmemidd.lightos.ui.theme.LightOSTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(AiPanelRequest.EXTRA_OPEN_AI, false) == true) {
            AiPanelRequest.request()
        }
        if (intent?.getBooleanExtra(SettingsOpenRequest.EXTRA_OPEN_SETTINGS, false) == true) {
            SettingsOpenRequest.request()
        }
        setContent {
            LightOSTheme {
                LightOSScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AiPanelRequest.EXTRA_OPEN_AI, false)) {
            AiPanelRequest.request()
        }
        if (intent.getBooleanExtra(SettingsOpenRequest.EXTRA_OPEN_SETTINGS, false)) {
            SettingsOpenRequest.request()
        }
    }
}
