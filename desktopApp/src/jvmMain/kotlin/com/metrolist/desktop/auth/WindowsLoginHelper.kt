package com.metrolist.desktop.auth

import com.metrolist.shared.auth.PageSignIn
import com.metrolist.shared.utils.signInProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import com.metrolist.shared.youtube.logging.YtLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** metro-wv2-helper could not create a WebView2 environment, so the runtime is missing or blocked by policy. */
internal class WebView2UnavailableException : IllegalStateException("WebView2 is unavailable")

internal suspend fun readWindowsLoginHelperOutput(builder: ProcessBuilder): String =
    withContext(Dispatchers.IO) {
        val process = builder.redirectErrorStream(false).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        try {
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { process.destroyForcibly() }
                try {
                    val bytes = process.inputStream.use { it.readNBytes(MAX_HELPER_OUTPUT_BYTES + 1) }
                    check(bytes.size <= MAX_HELPER_OUTPUT_BYTES) { "Login helper output exceeded the size limit" }
                    val exitCode = process.waitFor()
                    if (exitCode != 0) YtLogger.w(TAG, "Windows login helper exited with code $exitCode")
                    if (exitCode == WEBVIEW2_UNAVAILABLE_EXIT_CODE) throw WebView2UnavailableException()
                    continuation.resume(if (exitCode == 0) bytes.decodeToString() else "")
                } catch (error: Exception) {
                    continuation.resumeWithException(error)
                }
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

private const val TAG = "WindowsLoginHelper"
private const val MAX_HELPER_OUTPUT_BYTES = 1024 * 1024

// Keep in sync with WebView2UnavailableExitCode in metro-wv2-helper/Program.cs.
private const val WEBVIEW2_UNAVAILABLE_EXIT_CODE = 3

internal fun windowsLoginHelper(): File {
    val name = "metro-wv2-helper.exe"
    val resources = System.getProperty("compose.application.resources.dir")
    return if (resources != null) {
        File(resources, "windows/$name").takeIf { it.exists() } ?: File(resources, name)
    } else {
        File("desktopApp/src/desktopMain/resources/windows/$name").takeIf { it.exists() } ?: File("src/desktopMain/resources/windows/$name")
    }
}

/** Opens YouTube Music out of sight in the profile the user signed in with. */
internal suspend fun renewWindowsSignIn(): PageSignIn? {
    val profile = signInProfile()
    val helper = windowsLoginHelper()
    if (!profile.isDirectory || !helper.exists()) return null
    val output = readWindowsLoginHelperOutput(ProcessBuilder(helper.absolutePath, "--renew", "--profile", profile.absolutePath))
    if (output.isBlank()) return null
    val json = Json.parseToJsonElement(output).jsonObject
    val cookie = json["cookie"]?.jsonPrimitive?.contentOrNull ?: return null
    return PageSignIn(cookie, json["visitorData"]?.jsonPrimitive?.contentOrNull.orEmpty())
}
