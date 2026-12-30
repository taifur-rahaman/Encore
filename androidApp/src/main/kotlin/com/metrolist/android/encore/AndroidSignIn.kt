package com.metrolist.android.encore

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.metrolist.shared.auth.PageSignIn
import com.metrolist.shared.auth.SignInRenewal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Renews the YouTube sign-in with the cookies the sign-in screen left in the phone's own web view. */
internal object AndroidSignIn {
    private const val MUSIC = "https://music.youtube.com"

    fun start(context: Context) {
        val app = context.applicationContext
        SignInRenewal.page = { read(app) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun read(context: Context): PageSignIn? =
        withContext(Dispatchers.Main) {
            val jar = CookieManager.getInstance()
            if (jar.getCookie(MUSIC)?.contains("SAPISID=") != true) return@withContext null
            val view = WebView(context)
            try {
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.settings.userAgentString = WebSettings.getDefaultUserAgent(context)
                view.webViewClient = WebViewClient()
                // Passes through Google, which hands out fresh cookies and comes straight back.
                view.loadUrl("https://accounts.google.com/ServiceLogin?passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                val visitor =
                    withTimeoutOrNull(40_000) {
                        var found: String? = null
                        while (found == null) {
                            delay(500)
                            if (view.url?.startsWith("$MUSIC/") == true) found = view.visitor()
                        }
                        found
                    } ?: return@withContext null
                delay(3_000)
                jar.flush()
                jar.getCookie(MUSIC)?.let { PageSignIn(it, visitor) }
            } finally {
                view.stopLoading()
                view.destroy()
            }
        }

    /** Null until the page is ready and signed in. */
    private suspend fun WebView.visitor(): String? {
        val answer = CompletableDeferred<String?>()
        evaluateJavascript("(() => { const c = window.yt?.config_; return location.origin === '$MUSIC' && c?.LOGGED_IN ? c.VISITOR_DATA : null })()") {
            answer.complete(runCatching { (Json.parseToJsonElement(it) as? JsonPrimitive)?.contentOrNull }.getOrNull())
        }
        return withTimeoutOrNull(5_000) { answer.await() }
    }
}
