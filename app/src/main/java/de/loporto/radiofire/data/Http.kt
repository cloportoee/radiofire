package de.loporto.radiofire.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Http {
    const val USER_AGENT = "RadioFire/1.0 (FireTV)"

    /** GET mit Redirects (auch http↔https), liefert die rohen Bytes. */
    suspend fun bytes(url: String, timeoutMs: Int = 10_000): ByteArray = withContext(Dispatchers.IO) {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw IOException("Weiterleitung ohne Ziel")
                    current = URL(URL(current), location).toString()
                    return@repeat
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                return@withContext conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Zu viele Weiterleitungen")
    }

    suspend fun get(url: String, timeoutMs: Int = 10_000): String = bytes(url, timeoutMs).toString(Charsets.UTF_8)

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
