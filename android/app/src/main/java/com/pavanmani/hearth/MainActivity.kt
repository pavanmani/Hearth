package com.pavanmani.hearth

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pavanmani.hearth.ui.HearthTheme
import com.pavanmani.hearth.ui.HearthUi

/** The window Android opens when the icon is tapped. Compose draws everything inside it. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openPlace(intent)
        // Draw behind the status and navigation bars, with dark icons because our background is light.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            HearthTheme {
                HearthUi(application as HearthApp)
            }
        }
    }

    /** The app was already open when a reminder or the widget was tapped. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openPlace(intent)
    }

    private fun openPlace(intent: Intent) {
        placeIn(intent)?.let { (application as HearthApp).place.value = it }
    }
}
