package com.pavanmani.hearth.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Profile
import com.pavanmani.hearth.reminders.NotificationPrompt
import com.pavanmani.hearth.rules.DEFAULT_MONEY_REMINDER_TIME
import com.pavanmani.hearth.ui.CheckLine
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.EggText
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.TimeInput
import com.pavanmani.hearth.ui.WeekdayButtons
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.inputColors
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun SettingsScreen(app: HearthApp, onBack: () -> Unit) {
    val loaded by app.store.profile.collectAsStateWithLifecycle(initialValue = null)
    val restores by app.restores.collectAsStateWithLifecycle()
    val profile = loaded ?: return
    fun save(change: (Profile) -> Profile) = app.change { app.store.updateProfile(change) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Settings", onBack = onBack)
        // A restore changes the key, which makes the number boxes start again with the restored values.
        key(restores) { LunchSettings(profile, ::save) }
        MoneyReminder(app)
        BackupSection(app)
    }
}

@Composable
private fun LunchSettings(profile: Profile, save: ((Profile) -> Profile) -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle("Lunch")
        Panel {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(20.dp)) {
                NumberSetting(
                    "Protein goal for lunch (g)", "Side suggestions top lunch up to this.",
                    profile.proteinTargetG, max = 200, onChange = { grams -> save { it.copy(proteinTargetG = grams) } },
                )
                NumberSetting(
                    "Don't repeat a dish within (days)", "Suggestions skip dishes planned this close to the day.",
                    profile.noRepeatDays, max = 60, onChange = { days -> save { it.copy(noRepeatDays = days) } },
                )
                Field(
                    "Egg days by default",
                    hint = "Days you pick start as egg days. The switch on any day still overrides this.",
                ) {
                    WeekdayButtons(profile.eggWeekdays, Yolk, EggText, onChange = { days ->
                        save { it.copy(eggWeekdays = days) }
                    })
                }
            }
        }
    }
}

/** Saves as you type, as long as the number is allowed. */
@Composable
private fun NumberSetting(label: String, hint: String, value: Int, max: Int, onChange: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(value.toString()) }
    val number = text.toIntOrNull()?.takeIf { it <= max }
    Field(label, hint = if (number == null) "Enter a number from 0 to $max." else hint) {
        OutlinedTextField(
            text,
            { typed ->
                text = typed.filter { it.isDigit() }.take(3)
                text.toIntOrNull()?.takeIf { it <= max }?.let(onChange)
            },
            Modifier.fillMaxWidth(),
            isError = number == null,
            singleLine = true, shape = InputShape, colors = inputColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

@Composable
private fun MoneyReminder(app: HearthApp) {
    val time by app.reminders.moneyTime.collectAsStateWithLifecycle()
    fun save(new: LocalTime?) = app.change { app.reminders.setMoneyTime(new) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        SectionTitle("Money reminder")
        Panel {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                CheckLine(
                    "Remind me every night to log the day's money", time != null,
                    onChange = { save(if (it) DEFAULT_MONEY_REMINDER_TIME else null) },
                    hint = "It starts once you have added an account.",
                )
                if (time != null) Field("At") { TimeInput(time, enabled = true, onChange = ::save) }
            }
        }
    }
    NotificationPrompt(needed = time != null)
}

@Composable
private fun BackupSection(app: HearthApp) {
    val lastExport by app.lastExport.collectAsStateWithLifecycle()
    var fileToRestore by rememberSaveable { mutableStateOf<Uri?>(null) }

    // These open Android's own file screens. We only get access to the one file you choose there.
    val createFile = rememberLauncherForActivityResult(CreateDocument("application/json")) { file ->
        if (file != null) app.exportTo(file)
    }
    val pickFile = rememberLauncherForActivityResult(OpenDocument()) { file -> fileToRestore = file }

    val fileName = "${stringResource(R.string.app_name).lowercase()}-backup-${LocalDate.now()}.json"
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        SectionTitle("Backup")
        Panel {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Text("Your data is only on this phone. Keep a backup somewhere else, such as Google Drive.", color = Ink)
                Text(
                    lastExport?.let { "Last backup: ${it.format("d MMMM yyyy")}" } ?: "No backup made yet.",
                    color = Muted,
                )
                PrimaryButton("Export a backup", { createFile.launch(fileName) }, Modifier.fillMaxWidth())
                TextButton({ pickFile.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Restore from a backup") }
            }
        }
    }

    fileToRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { fileToRestore = null },
            title = { Text("Replace everything?") },
            text = { Text("Everything in the app now will be replaced by what is in the backup.", color = Ink) },
            confirmButton = {
                TextButton({ fileToRestore = null; app.restoreFrom(file) }) { Text("Replace", color = Chili) }
            },
            dismissButton = { TextButton({ fileToRestore = null }) { Text("Cancel") } },
        )
    }
}
