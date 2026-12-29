/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.android.encore

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import com.metrolist.android.update.AppUpdateManager
import com.metrolist.android.update.AppUpdateState
import com.metrolist.android.update.GitHubRelease
import com.metrolist.shared.BuildConfig
import com.metrolist.shared.encore.EncoreUpdate
import com.metrolist.shared.encore.UpdateNote
import com.metrolist.shared.encore.copyVerified
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.File

/** Finds a new version in the folder shared with the PC and hands it to Android's installer. Nothing is downloaded. */
internal object AndroidUpdate {
    private const val NOTE = "encore-update.json"
    private const val EVERY_MS = 2 * 60_000L

    fun start(
        context: Context,
        scope: CoroutineScope,
    ) {
        scope.launch(Dispatchers.IO) {
            delay(4_000)
            while (true) {
                runCatching { look(context, scope) }.onFailure { Logger.w("AndroidUpdate", "Looking for a new version failed: ${it::class.simpleName}") }
                delay(EVERY_MS)
            }
        }
        // Android answers later, through the installer's own state.
        scope.launch {
            AppUpdateManager.state.drop(1).collect { state ->
                when (state) {
                    is AppUpdateState.Error -> EncoreUpdate.failed("Android did not install it. ${state.errorMessage.orEmpty()}".trim())
                    is AppUpdateState.Downloaded -> if (!state.installing) EncoreUpdate.failed(null)
                    is AppUpdateState.Available -> EncoreUpdate.failed("This version is not signed by you, so it was not installed.")
                    else -> Unit
                }
            }
        }
    }

    private fun look(
        context: Context,
        scope: CoroutineScope,
    ) {
        val folder = AndroidPlays.folder() ?: return
        val names = folder.names()
        val note = if (NOTE in names) UpdateNote.read(folder.read(NOTE)) else null
        // Syncthing may bring the note before the app itself.
        if (note == null || note.build <= BuildConfig.ENCORE_BUILD || note.file !in names || folder.size(note.file) != note.size) {
            EncoreUpdate.gone()
            return
        }
        EncoreUpdate.ready(note) { scope.launch(Dispatchers.IO) { install(context, note) } }
    }

    private suspend fun install(
        context: Context,
        note: UpdateNote,
    ) {
        if (!AppUpdateManager.canInstallPackages(context)) {
            EncoreUpdate.failed("Turn on \"Allow from this source\" for Encore, come back and press Update now again. Android asks this once.")
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        EncoreUpdate.working()
        try {
            val target = File(File(context.cacheDir, "updates").apply { mkdirs() }, "Encore.apk")
            val folder = checkNotNull(AndroidPlays.folder())
            folder.names()
            if (!folder.open(note.file).use { note.copyVerified(it, target) }) {
                EncoreUpdate.failed("The new version is still arriving. Try again in a minute.")
                return
            }
            val release = GitHubRelease(tagName = "encore-${note.build}", htmlUrl = "")
            if (!AppUpdateManager.install(context, AppUpdateState.Downloaded(release, target))) EncoreUpdate.failed("The new version could not be installed.")
        } catch (error: Exception) {
            Logger.w("AndroidUpdate", "Installing failed: ${error::class.simpleName}")
            EncoreUpdate.failed("The new version could not be read. Try again in a minute.")
        }
    }
}
