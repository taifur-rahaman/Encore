/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Travels beside a new version and is written last, so a version without one is still on its way. */
@Serializable
data class UpdateNote(
    val build: Int,
    /** The package's name and hash. The PC gets a whole folder instead, checked by [files] and [size]. */
    val file: String = "",
    val sha256: String = "",
    val files: Int = 0,
    val size: Long,
    val notes: List<String> = emptyList(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Null for anything unreadable, such as a note that is only half there. */
        fun read(text: String): UpdateNote? = runCatching { json.decodeFromString<UpdateNote>(text) }.getOrNull()
    }
}

/** A newer version of Encore that is ready on this device. Each app looks for it in its own place and installs it its own way. */
object EncoreUpdate {
    data class Offer(
        val note: UpdateNote,
        val working: Boolean = false,
        val problem: String? = null,
        val install: () -> Unit,
    )

    val offer = MutableStateFlow<Offer?>(null)

    private var laterBuild = 0

    fun ready(
        note: UpdateNote,
        install: () -> Unit,
    ) {
        if (note.build != laterBuild && offer.value?.note != note) offer.value = Offer(note, install = install)
    }

    /** Takes back an offer whose files are gone, but never one being installed. */
    fun gone() {
        if (offer.value?.working == false) offer.value = null
    }

    fun working() {
        offer.value = offer.value?.copy(working = true, problem = null)
    }

    fun failed(problem: String?) {
        offer.value = offer.value?.copy(working = false, problem = problem)
    }

    /** Quiet until Encore starts again or a newer version arrives. */
    fun later() {
        laterBuild = offer.value?.note?.build ?: 0
        offer.value = null
    }
}
