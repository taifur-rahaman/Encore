/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateFilesTest {
    private val place: File = Files.createTempDirectory("update-test").toFile()
    private val bytes = ByteArray(200_000) { it.toByte() }
    private val note =
        UpdateNote(3, "Encore.apk", MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, size = bytes.size.toLong())

    @AfterTest fun clean() {
        place.deleteRecursively()
        EncoreUpdate.offer.value = null
    }

    @Test fun onlyAnExactCopyIsKept() {
        val target = File(place, "copy")
        assertTrue(note.copyVerified(bytes.inputStream(), target))
        assertEquals(bytes.size.toLong(), target.length())
        assertFalse(note.copyVerified(bytes.copyOf(100_000).inputStream(), target))
        assertFalse(target.exists())
        assertFalse(note.copyVerified(bytes.copyOf().also { it[5] = 0x55 }.inputStream(), target))
    }

    @Test fun aFolderMissingAFileIsNotReady() {
        File(place, "app").mkdirs()
        File(place, "Encore.exe").writeText("12345")
        val folder = UpdateNote(3, files = 2, size = 8)
        assertFalse(folder.isComplete(place))
        File(place, "app/a.jar").writeText("123")
        assertTrue(folder.isComplete(place))
    }

    @Test fun aHalfWrittenNoteIsIgnored() {
        assertNull(UpdateNote.read("{\"build\": 3, \"si"))
        assertEquals(3, UpdateNote.read("{\"build\":3,\"size\":1,\"later\":true}")?.build)
    }

    @Test fun laterHidesThisVersionButNotTheNext() {
        EncoreUpdate.ready(note) {}
        EncoreUpdate.later()
        EncoreUpdate.ready(note) {}
        assertNull(EncoreUpdate.offer.value)
        EncoreUpdate.ready(note.copy(build = 4)) {}
        assertEquals(4, EncoreUpdate.offer.value?.note?.build)
    }
}
