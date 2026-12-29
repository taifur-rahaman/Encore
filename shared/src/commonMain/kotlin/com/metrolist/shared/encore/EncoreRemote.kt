/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.shared.encore

import com.metrolist.shared.deviceconnect.DcPlaybackAction
import com.metrolist.shared.deviceconnect.DcPlaybackCommand
import com.metrolist.shared.deviceconnect.DeviceConnectManager
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** One device controlling the other, on top of Metrolist's Device Connect. */
object EncoreRemote {
    /** The music shown here plays on [name]. */
    data class Link(
        val id: String,
        val name: String,
    )

    /** A device on this network that has not been paired yet. [refused] when it uses another YouTube account. */
    data class Nearby(
        val id: String,
        val name: String,
        val refused: Boolean,
        val connecting: Boolean,
    )

    val link = MutableStateFlow<Link?>(null)
    val nearby = MutableStateFlow<Nearby?>(null)
    private val dismissed = MutableStateFlow(Settings.shared.encorePairingDismissed)
    /** Newer Android versions ask before an app may see the home network. */
    val needsPermission = MutableStateFlow(false)
    var askPermission: (() -> Unit)? = null
    private var manager: DeviceConnectManager? = null
    private var scope: CoroutineScope? = null

    fun start(
        scope: CoroutineScope,
        manager: DeviceConnectManager,
    ) {
        if (this.manager != null) return
        this.manager = manager
        this.scope = scope
        scope.launch {
            combine(manager.state, manager.remote.state, dismissed) { state, remote, no ->
                needsPermission.value = state.requiresPermission
                val target = remote.targetId?.takeIf { remote.sessionId != null && it != state.localDeviceId }
                link.value =
                    target?.let { id ->
                        Link(id, state.peers.firstOrNull { it.id == id }?.name ?: state.pairedDevices.firstOrNull { it.deviceId == id }?.deviceName ?: "your other device")
                    }
                val paired = state.pairedDevices.mapTo(hashSetOf()) { it.deviceId }
                nearby.value =
                    state.peers
                        .firstOrNull { it.id !in paired && it.id !in no.split(',') && it.state in OFFERED }
                        ?.takeIf { state.pairingRequests.isEmpty() }
                        ?.let { Nearby(it.id, it.name, it.state in REFUSED, it.state in CONNECTING) }
            }.collect {}
        }
    }

    /** The other device's volume right after it was changed from here, so a small label can show it. */
    val volumeShown = MutableStateFlow<Float?>(null)
    private var hideVolume: Job? = null

    /** The volume of the device being controlled. */
    fun volume(): Float? = manager?.remote?.takeIf { it.isFollowing }?.sessionVolume

    fun setVolume(volume: Float) {
        val remote = manager?.remote?.takeIf { it.isFollowing } ?: return
        val wanted = volume.coerceIn(0f, 1f)
        remote.intercept(DcPlaybackCommand(DcPlaybackAction.VOLUME, volume = wanted))
        volumeShown.value = wanted
        hideVolume?.cancel()
        hideVolume =
            scope?.launch {
                delay(2_000)
                volumeShown.value = null
            }
    }

    /** One press of a volume button. False when the music plays on this device. */
    fun stepVolume(up: Boolean): Boolean {
        val now = volume() ?: return false
        setVolume((volumeShown.value ?: now) + if (up) 0.05f else -0.05f)
        return true
    }

    fun pair(id: String) = manager?.pair(id) ?: Unit

    fun notNow(id: String) {
        dismissed.value = "${dismissed.value},$id"
        Settings.shared.encorePairingDismissed = dismissed.value
    }

    /** Controls what the other device is playing, without touching its queue. */
    fun control(id: String) = manager?.remote?.control(id) ?: Unit

    /** Stops controlling. The other device plays on. */
    fun leave() = manager?.remote?.leave() ?: Unit

    private val CONNECTING = setOf(DeviceConnectManager.PeerState.CONNECTING, DeviceConnectManager.PeerState.HANDSHAKING)
    private val REFUSED = setOf(DeviceConnectManager.PeerState.ACCOUNT_MISMATCH, DeviceConnectManager.PeerState.ACCOUNT_UNRESOLVED)

    // A pairing that was rejected or ran out of time ends as DISCONNECTED or ERROR, and can be tried again.
    private val OFFERED =
        REFUSED + CONNECTING +
            setOf(
                DeviceConnectManager.PeerState.DISCOVERED,
                DeviceConnectManager.PeerState.DISCONNECTED,
                DeviceConnectManager.PeerState.ERROR,
            )
}
