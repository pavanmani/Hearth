package com.pavanmani.hearth

import android.app.Application
import android.util.Log
import com.pavanmani.hearth.data.HearthDatabase
import com.pavanmani.hearth.data.HearthStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Lives as long as the app does, longer than any screen. It owns the one connection to the data. */
class HearthApp : Application() {
    val store by lazy { HearthStore(HearthDatabase.open(this)) }

    /** False until the first-run setup has finished. */
    val ready = MutableStateFlow(false)

    /** A problem to show at the top of the screen, or null. */
    val error = MutableStateFlow<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        change {
            store.setUpIfNew()
            ready.value = true
        }
    }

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
                error.value = "Couldn't save: ${e.message}"
            }
        }
    }
}
