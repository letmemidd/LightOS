package com.letmemidd.lightos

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
        setContent {
            LightOSTheme {
                LightOSScreen()
            }
        }
    }
}
