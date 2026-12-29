/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.android.encore

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import com.metrolist.android.deviceconnect.AndroidDeviceConnect
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.encore.EncoreLog
import com.metrolist.shared.encore.EncoreRemote
import com.metrolist.shared.encore.RemoteSelection
import com.metrolist.shared.encore.PlayFolder
import com.metrolist.shared.encore.PlayRecorder
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.io.IOException

/** The phone's play log, traded with the PC through a folder the user picks inside their Syncthing share. */
internal object AndroidPlays {
    private const val FOLDER = "folder"
    private lateinit var context: Context
    private val preferences by lazy { context.getSharedPreferences("encore", Context.MODE_PRIVATE) }

    private val log by lazy {
        EncoreLog(
            directory = File(context.filesDir, "plays"),
            deviceName = Build.MODEL ?: "Phone",
            platform = "android",
            folder = { chosen()?.let { TreePlayFolder(context, it) } },
            folderName = { chosen()?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':').ifEmpty { "Phone storage" } } },
        )
    }

    val recorder: PlayRecorder get() = log.recorder

    fun start(context: Context) {
        this.context = context.applicationContext
        log.start()
    }

    /** Opens the library database, so it has to wait until setup is over. */
    fun followYouTube(
        scope: CoroutineScope,
        database: () -> MusicDatabase,
    ) {
        log.followYouTube(scope, database)
        RemoteSelection.listener = recorder::hint
        EncoreRemote.start(scope, AndroidDeviceConnect.manager)
    }

    /** Opens Android's picker on the PC's folder: `Share` is what the Syncthing share is called on the phone. */
    val suggested: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Share/Encore")

    private fun chosen(): Uri? = preferences.getString(FOLDER, null)?.toUri()

    /** The synced folder as it is now, for reading a new version of the app. */
    fun folder(): TreePlayFolder? = chosen()?.let { TreePlayFolder(context, it) }

    fun choose(tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        preferences.edit { putString(FOLDER, tree.toString()) }
        log.syncSoon()
    }
}

/** A folder reached through Android's document picker, which needs no storage permission. */
internal class TreePlayFolder(
    private val context: Context,
    private val tree: Uri,
) : PlayFolder {
    private class Entry(
        val uri: Uri,
        val size: Long,
    )

    /** Null until the folder has been read. */
    private var entries: Map<String, Entry>? = null

    /** The chosen folder, or the Encore folder inside it when the user picked the whole share. */
    private val root: String by lazy {
        val top = DocumentsContract.getTreeDocumentId(tree)
        if (top.substringAfterLast('/').substringAfterLast(':') == "Encore") {
            top
        } else {
            list(top).firstOrNull { it.name == "Encore" && it.folder }?.id ?: top
        }
    }

    private class Child(
        val id: String,
        val name: String,
        val size: Long,
        val folder: Boolean,
    )

    private fun list(parent: String): List<Child> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val columns =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        val found = mutableListOf<Child>()
        val cursor = context.contentResolver.query(children, columns, null, null, null) ?: throw IOException("Folder is not available")
        cursor.use {
            while (it.moveToNext()) {
                found += Child(it.getString(0), it.getString(1) ?: continue, it.getLong(2), it.getString(3) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return found
    }

    override fun names(): List<String> {
        val found = list(root).filter { !it.folder }.associate { it.name to Entry(DocumentsContract.buildDocumentUriUsingTree(tree, it.id), it.size) }
        entries = found
        return found.keys.toList()
    }

    override fun size(name: String): Long = entries?.get(name)?.size ?: 0L

    override fun read(name: String): String = open(name).use { it.readBytes().decodeToString() }

    fun open(name: String): InputStream {
        val entry = entries?.get(name) ?: throw IOException("File is gone")
        return context.contentResolver.openInputStream(entry.uri) ?: throw IOException("File cannot be opened")
    }

    // Written in place: a reader ignores a copy shorter than the one it has, and a line that is cut off.
    override fun put(
        name: String,
        source: File,
    ) {
        // Creating a file that exists makes "name (1)", so the folder has to be read before the first write.
        if (entries == null) names()
        val target =
            entries?.get(name)?.uri
                ?: DocumentsContract.createDocument(
                    context.contentResolver,
                    DocumentsContract.buildDocumentUriUsingTree(tree, root),
                    "application/octet-stream",
                    name,
                )
                ?: throw IOException("File cannot be created")
        val stream = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("File cannot be written")
        stream.use { output -> source.inputStream().use { it.copyTo(output) } }
    }
}
