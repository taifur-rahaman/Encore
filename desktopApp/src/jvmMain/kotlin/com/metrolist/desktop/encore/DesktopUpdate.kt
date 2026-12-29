/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.desktop.encore

import com.metrolist.shared.BuildConfig
import com.metrolist.shared.encore.EncoreUpdate
import com.metrolist.shared.encore.UpdateNote
import com.metrolist.shared.encore.isComplete
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files

/**
 * Finds a new version prepared beside this one (`Encore.update` next to `Encore`) and swaps it in. A running program
 * cannot replace its own files, so a small script waits for Encore to close, swaps the folders and starts it again.
 */
internal object DesktopUpdate {
    private const val EVERY_MS = 2 * 60_000L

    /** The folder this copy runs from, so a second copy never touches the installed one. */
    private val root: File? =
        ProcessHandle
            .current()
            .info()
            .command()
            .orElse(null)
            ?.let(::File)
            ?.takeIf { it.name.equals("Encore.exe", ignoreCase = true) }
            ?.parentFile

    /** Closes Encore the normal way, which writes the play in progress first. */
    var quit: (() -> Unit)? = null

    fun start(scope: CoroutineScope) {
        val root = root ?: return
        val staged = File(root.parentFile, "${root.name}.update")
        scope.launch(Dispatchers.IO) {
            delay(4_000)
            while (true) {
                runCatching { look(root, staged) }.onFailure { Logger.w("DesktopUpdate", "Looking for a new version failed: ${it::class.simpleName}") }
                delay(EVERY_MS)
            }
        }
    }

    private fun look(
        root: File,
        staged: File,
    ) {
        val note = File(staged, "encore-update.json").takeIf { it.isFile }?.let { UpdateNote.read(it.readText()) }
        val fresh = File(staged, "Encore")
        if (note == null || note.build <= BuildConfig.ENCORE_BUILD) return EncoreUpdate.gone()
        if (EncoreUpdate.offer.value?.note == note) return
        if (note.isComplete(fresh)) EncoreUpdate.ready(note) { install(root, staged) }
    }

    private fun install(
        root: File,
        staged: File,
    ) {
        val close = quit ?: return
        EncoreUpdate.working()
        runCatching {
            // Outside both folders, because a folder in use cannot be renamed.
            val place = Files.createTempDirectory("encore-update").toFile()
            val script = File(place, "swap.ps1")
            checkNotNull(javaClass.getResourceAsStream("/encore/swap.ps1")).use { input -> script.outputStream().use(input::copyTo) }
            ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
                "-File", script.path, "-Root", root.path, "-Staged", staged.path,
            ).directory(place)
                .redirectErrorStream(true)
                .redirectOutput(File(root.parentFile, "${root.name}.update.log"))
                .start()
        }.onSuccess { close() }
            .onFailure {
                Logger.w("DesktopUpdate", "The swap could not start: ${it::class.simpleName}")
                EncoreUpdate.failed("The update could not start. Encore was not changed.")
            }
    }
}
