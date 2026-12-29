/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.desktop.encore

import com.metrolist.desktop.deviceconnect.DesktopDeviceConnect
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.encore.DirectoryPlayFolder
import com.metrolist.shared.encore.EncoreLog
import com.metrolist.shared.encore.EncoreRemote
import com.metrolist.shared.encore.RemoteSelection
import com.metrolist.shared.utils.XdgUtils
import kotlinx.coroutines.CoroutineScope
import org.koin.core.context.GlobalContext
import java.io.File
import java.net.InetAddress

/** The PC's play log, traded with the phone through the Syncthing folder. */
internal object EncorePlays {
    /** `ENCORE_SYNC_DIR`, or the Encore folder inside the user's Syncthing share when that share exists. */
    private val shared: File? =
        System.getenv("ENCORE_SYNC_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(System.getProperty("user.home"), "Share").takeIf { it.isDirectory }?.let { File(it, "Encore") }

    private val directory = File(XdgUtils.getXdgDataHome(), "plays")

    private val log =
        EncoreLog(
            directory = directory,
            deviceName = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC"),
            platform = "windows",
            folder = { shared?.let(::DirectoryPlayFolder) },
            folderName = { shared?.path },
        )

    private val writer = LyricsWriter(directory, log::addLyrics)

    val recorder get() = log.recorder

    fun start(scope: CoroutineScope) {
        log.start()
        writer.start(scope)
        DesktopUpdate.start(scope)
        RemoteSelection.listener = recorder::hint
        EncoreRemote.start(scope, DesktopDeviceConnect.manager)
        log.followYouTube(scope) { GlobalContext.get().get<MusicDatabase>() }
    }

    fun close() {
        writer.stop()
        log.close()
    }
}
