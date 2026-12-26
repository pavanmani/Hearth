package com.pavanmani.hearth.reminders

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Panel
import kotlinx.coroutines.launch

/** Offers to turn on notifications, but only when they are off and there is something to show. */
@Composable
fun NotificationPrompt(needed: Boolean) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = canNotify(context) // you may be coming back from the phone's settings
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) {
        allowed = canNotify(context)
        if (!allowed) {
            // Android stops asking after you refuse twice, so open the setting itself.
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    if (allowed || !needed) return
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notifications are off, so reminders can't alert you.", Modifier.weight(1f).padding(vertical = 12.dp), color = Ink)
            TextButton({ ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Turn on") }
        }
    }
}
