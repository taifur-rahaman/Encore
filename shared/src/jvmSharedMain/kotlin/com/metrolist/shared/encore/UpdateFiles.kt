/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Copies the package and says whether it is complete and unchanged. A wrong copy is deleted. */
fun UpdateNote.copyVerified(
    source: InputStream,
    target: File,
): Boolean {
    val digest = MessageDigest.getInstance("SHA-256")
    var copied = 0L
    target.outputStream().use { output ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            copied += count
        }
    }
    val right = copied == size && digest.digest().joinToString("") { "%02x".format(it) }.equals(sha256, ignoreCase = true)
    if (!right) target.delete()
    return right
}

/** Whether every file of a prepared folder is there. */
fun UpdateNote.isComplete(folder: File): Boolean {
    var count = 0
    var bytes = 0L
    folder.walkTopDown().filter { it.isFile }.forEach {
        count++
        bytes += it.length()
    }
    return files > 0 && count == files && bytes == size
}
