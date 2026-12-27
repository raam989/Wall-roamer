package io.github.raam989.wallpaperchanger

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Compares versions such as "1.0", "v1.2" and "1.10.1" by their numbers. */
fun isNewer(found: String, installed: String): Boolean {
    val a = versionNumbers(found) ?: return false
    val b = versionNumbers(installed) ?: return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

private fun versionNumbers(version: String): List<Int>? =
    version.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }

/** Asks GitHub whether a newer public release exists. Nothing about the user is sent. */
object Updates {
    const val PAGE = "https://github.com/raam989/Wall-Roamer/releases/latest"
    private const val API = "https://api.github.com/repos/raam989/Wall-Roamer/releases/latest"
    private const val PAUSE = 6 * 60 * 60 * 1000L
    private const val TIMEOUT = 10_000

    /** Looks for a new version, at most every few hours. Stays quiet without a connection. */
    suspend fun check() {
        val now = System.currentTimeMillis()
        if (now - Settings.lastUpdateCheck in 0 until PAUSE) return
        val answer = withContext(Dispatchers.IO) { runCatching { latest() } }
        answer.onFailure { Log.i(TAG, "No update information: $it") }
        if (answer.isFailure) return
        Settings.lastUpdateCheck = now
        answer.getOrNull()?.let(Settings::setLatestVersion)
    }

    private fun latest(): String? {
        val connection = URL(API).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "Wall-Roamer/${BuildConfig.VERSION_NAME}")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            // "latest" already skips drafts and pre-releases.
            return release.optString("tag_name").ifEmpty { null }
        } finally {
            connection.disconnect()
        }
    }
}
