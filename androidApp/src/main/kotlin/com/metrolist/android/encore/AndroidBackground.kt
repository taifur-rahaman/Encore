/** Encore, based on Metrolist. Licensed under GPL-3.0. */

package com.metrolist.android.encore

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.metrolist.android.update.AppUpdateManager
import com.metrolist.shared.encore.EncoreStore

/** Asks once for what keeps music alive with the screen off. Some phones close apps that lack it. */
internal class AndroidBackground(
    private val activity: ComponentActivity,
) : DefaultLifecycleObserver {
    private val answers = activity.getSharedPreferences("encore", Context.MODE_PRIVATE)
    private val packageUri = "package:${activity.packageName}".toUri()

    /** Xiaomi, Redmi and POCO phones have a switch of their own that no app can read. */
    private val xiaomi = listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }

    override fun onResume(owner: LifecycleOwner) {
        refresh()
        // Android's own question about installing an update opens over this screen.
        AppUpdateManager.setForegroundActivity(activity, active = true)
    }

    override fun onPause(owner: LifecycleOwner) = AppUpdateManager.setForegroundActivity(activity, active = false)

    override fun onDestroy(owner: LifecycleOwner) {
        EncoreStore.backgroundStep.value = null
    }

    private fun refresh() {
        val free = activity.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(activity.packageName)
        EncoreStore.backgroundStep.value =
            when {
                !free && !answers.getBoolean(BATTERY, false) -> {
                    EncoreStore.BackgroundStep(
                        "Keep music playing in the background",
                        "Android may stop Encore when the screen is off. Allow it to keep running.",
                        "Allow",
                        ::askBattery,
                    ) { done(BATTERY) }
                }

                xiaomi && !answers.getBoolean(AUTOSTART, false) -> {
                    EncoreStore.BackgroundStep(
                        "One more step on this phone",
                        "Find Encore in the list that opens and turn on Autostart, so the phone does not close it.",
                        "Open list",
                        {
                            done(AUTOSTART)
                            openAutostart()
                        },
                    ) { done(AUTOSTART) }
                }

                else -> {
                    null
                }
            }
    }

    private fun done(step: String) {
        answers.edit { putBoolean(step, true) }
        refresh()
    }

    private fun open(vararg intents: Intent) {
        intents.firstOrNull { runCatching { activity.startActivity(it) }.isSuccess }
    }

    @SuppressLint("BatteryLife")
    private fun askBattery() =
        open(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )

    private fun openAutostart() =
        open(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )

    private companion object {
        const val BATTERY = "background_battery_answered"
        const val AUTOSTART = "background_autostart_answered"
    }
}
