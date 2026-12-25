package com.pavanmani.hearth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** The window Android opens when the icon is tapped. Compose draws everything inside it. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // draw behind the status and navigation bars
        setContent {
            MaterialTheme {
                BlankScreen()
            }
        }
    }
}

/** A @Composable function describes a piece of screen. This one is a placeholder. */
@Composable
fun BlankScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF2F4EF)), // the web app's "paper" colour
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall,
            color = Color(0xFF1F4D3A), // "leaf"
        )
        Text(
            text = stringResource(R.string.blank_app_message),
            color = Color(0xFF17211C), // "ink"
        )
    }
}

/** Shows the screen inside Android Studio without starting an emulator. */
@Preview(showSystemUi = true)
@Composable
private fun BlankScreenPreview() {
    MaterialTheme { BlankScreen() }
}
