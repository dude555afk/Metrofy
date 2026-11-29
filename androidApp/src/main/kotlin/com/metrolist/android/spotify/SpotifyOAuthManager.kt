package com.metrolist.android.spotify

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import com.metrolist.android.BuildConfig
import com.metrolist.spotify.Spotify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

class SpotifyOAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("spotify_oauth", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val clientId get() = BuildConfig.SPOTIFY_CLIENT_ID
    private val redirectUri = "metrofy://spotify/callback"

    fun isConnected(): Boolean = !Spotify.accessToken.isNullOrBlank()

    fun beginLogin(context: Context): Boolean {
        if (clientId.isBlank()) return false
        val verifierBytes = ByteArray(64).also(SecureRandom()::nextBytes)
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        val stateBytes = ByteArray(24).also(SecureRandom()::nextBytes)
        val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        prefs.edit().putString("code_verifier", verifier).putString("oauth_state", state).apply()
        val uri = Uri.Builder()
            .scheme("https")
            .authority("accounts.spotify.com")
            .appendPath("authorize")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("scope", "user-read-private user-top-read user-library-read playlist-read-private")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .build()
        CustomTabsIntent.Builder().build().launchUrl(context, uri)
        return true
    }

    suspend fun handleCallback(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (uri.scheme != "metrofy" || uri.host != "spotify" || uri.path != "/callback") return@withContext false
        val error = uri.getQueryParameter("error")
        if (error != null) {
            clearPending()
            throw IllegalStateException("Spotify authorization failed: $error")
        }
        val state = uri.getQueryParameter("state")
        val expectedState = prefs.getString("oauth_state", null)
        val verifier = prefs.getString("code_verifier", null)
        val code = uri.getQueryParameter("code")
        if (state.isNullOrBlank() || state != expectedState || verifier.isNullOrBlank() || code.isNullOrBlank()) {
            clearPending()
            throw IllegalArgumentException("Spotify callback was invalid or expired")
        }
        val response = postForm(
            "https://accounts.spotify.com/api/token",
            mapOf(
                "client_id" to clientId,
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to redirectUri,
                "code_verifier" to verifier,
            ),
        )
        val body = json.parseToJsonElement(response).jsonObject
        val accessToken = body["access_token"]?.jsonPrimitive?.content
            ?: throw IllegalStateException("Spotify did not return an access token")
        val expiresIn = body["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
        val refreshToken = body["refresh_token"]?.jsonPrimitive?.content
        Spotify.accessToken = accessToken
        prefs.edit()
            .putString("access_token", accessToken)
            .putString("refresh_token", refreshToken)
            .putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L)
            .apply()
        clearPending()
        true
    }

    suspend fun restoreSession() = withContext(Dispatchers.IO) {
        val token = prefs.getString("access_token", null)
        val expiry = prefs.getLong("expires_at", 0L)
        if (!token.isNullOrBlank() && expiry > System.currentTimeMillis() + 60_000L) {
            Spotify.accessToken = token
            return@withContext
        }
        val refreshToken = prefs.getString("refresh_token", null)
        if (refreshToken.isNullOrBlank() || clientId.isBlank()) {
            Spotify.accessToken = null
            return@withContext
        }
        runCatching {
            val body = json.parseToJsonElement(
                postForm(
                    "https://accounts.spotify.com/api/token",
                    mapOf("client_id" to clientId, "grant_type" to "refresh_token", "refresh_token" to refreshToken),
                ),
            ).jsonObject
            val refreshedToken = body["access_token"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("Spotify did not return a refreshed access token")
            val expiresIn = body["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
            val nextRefreshToken = body["refresh_token"]?.jsonPrimitive?.content ?: refreshToken
            Spotify.accessToken = refreshedToken
            prefs.edit()
                .putString("access_token", refreshedToken)
                .putString("refresh_token", nextRefreshToken)
                .putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L)
                .apply()
        }.onFailure {
            Spotify.accessToken = null
        }
    }

    fun disconnect() {
        Spotify.accessToken = null
        prefs.edit().clear().apply()
    }

    private fun clearPending() {
        prefs.edit().remove("code_verifier").remove("oauth_state").apply()
    }

    private fun postForm(url: String, values: Map<String, String>): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = values.entries.joinToString("&") { (key, value) ->
                "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Spotify token exchange failed (HTTP ${connection.responseCode})")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
