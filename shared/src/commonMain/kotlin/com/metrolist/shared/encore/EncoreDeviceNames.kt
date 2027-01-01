/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.deviceconnect.DeviceConnectManager
import com.metrolist.shared.deviceconnect.sanitizeDeviceName
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Names the listener gave other devices. They are kept here only; each device still sends its own name. */
object EncoreDeviceNames {
    private val format = MapSerializer(String.serializer(), String.serializer())
    private val names =
        MutableStateFlow(
            Settings.shared.encoreDeviceNames
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { Json.decodeFromString(format, it) }.getOrNull() }
                .orEmpty(),
        )
    val given: StateFlow<Map<String, String>> = names

    /** An empty [name] brings back the device's own. */
    fun give(
        peer: DeviceConnectManager.PeerDevice,
        name: String,
    ) = give(peer.id, peer.name, peer.model, name)

    fun give(
        id: String,
        ownName: String,
        model: String,
        name: String,
    ) {
        val clean = sanitizeDeviceName(name).takeIf { it.isNotBlank() && it != ownName }
        // The play log knows the same device under another id, and older versions call it by the bare model.
        val inLog =
            EncoreStore.devices.value
                .filter { it.name == ownName || (it.name.isNotBlank() && model.endsWith(" ${it.name}")) }
                .map { it.id }
        val ids = inLog + id
        names.value = if (clean == null) names.value - ids.toSet() else names.value + ids.associateWith { clean }
        Settings.shared.encoreDeviceNames = Json.encodeToString(format, names.value)
    }
}
