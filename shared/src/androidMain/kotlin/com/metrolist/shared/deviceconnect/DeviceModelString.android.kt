/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.deviceconnect

import android.os.Build
import android.provider.Settings
import com.metrolist.shared.youtube.playback.AndroidContextProvider

actual fun getDeviceModelString(): String = "${Build.MANUFACTURER} ${Build.MODEL}"

/** The name in Android's own settings, which reads better than a model number. */
internal actual fun getDefaultDeviceName(): String =
    runCatching { Settings.Global.getString(AndroidContextProvider.applicationContext.contentResolver, "device_name") }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: getDeviceModelString()
