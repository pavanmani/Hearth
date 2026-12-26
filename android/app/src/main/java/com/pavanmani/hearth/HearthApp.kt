package com.pavanmani.hearth

import android.app.Application
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import com.pavanmani.hearth.data.BackupException
import com.pavanmani.hearth.data.HearthDatabase
import com.pavanmani.hearth.data.HearthStore
import com.pavanmani.hearth.reminders.Reminders
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LAST_EXPORT = "last_export"

/** Lives as long as the app does, longer than any screen. It owns the one connection to the data. */
class HearthApp : Application() {
    val store by lazy { HearthStore(HearthDatabase.open(this)) }

    val reminders by lazy { Reminders(this) }

    /** False until the first-run setup has finished. */
    val ready = MutableStateFlow(false)

    /** A problem to show at the top of the screen, or null. */
    val error = MutableStateFlow<String?>(null)

    /** When this phone last exported a backup. Kept beside the database, because it isn't part of your data. */
    val lastExport by lazy { MutableStateFlow(readLastExport()) }

    /** Goes up by one after each restore, so open screens know to start again. */
    val restores = MutableStateFlow(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        change {
            store.setUpIfNew()
            ready.value = true
        }
        // Runs now and again after every change to a note, so the alarm always matches the notes.
        change { store.notes.collect { reminders.check() } }
    }

    /** Writes a backup to the place you picked, which may be the phone's storage or an app like Drive. */
    fun exportTo(file: Uri) = change {
        val text = store.exportBackup()
        withContext(Dispatchers.IO) {
            val stream = contentResolver.openOutputStream(file, "wt") ?: throw IOException("the file can't be opened")
            stream.use { it.write(text.toByteArray()) }
        }
        val today = LocalDate.now()
        preferences().edit { putString(LAST_EXPORT, today.toString()) }
        lastExport.value = today
        Toast.makeText(this, "Backup saved", Toast.LENGTH_SHORT).show()
    }

    /** Replaces everything in the app with the backup in [file]. */
    fun restoreFrom(file: Uri) = change {
        val text = withContext(Dispatchers.IO) {
            val stream = contentResolver.openInputStream(file) ?: throw BackupException("That file can't be opened.")
            stream.use { it.readBytes().decodeToString() }
        }
        store.restoreBackup(text)
        restores.value++
        Toast.makeText(this, "Everything was restored", Toast.LENGTH_SHORT).show()
    }

    private fun preferences() = getSharedPreferences("backup", MODE_PRIVATE)
    private fun readLastExport(): LocalDate? = preferences().getString(LAST_EXPORT, null)?.let(LocalDate::parse)

    /**
     * Saves something in the background. Because it runs here and not in a screen,
     * the save still finishes if you leave the screen straight away.
     */
    fun change(work: suspend () -> Unit) {
        scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HearthApp", "Could not save", e)
                error.value = if (e is BackupException) e.message else "Couldn't save: ${e.message}"
            }
        }
    }
}
