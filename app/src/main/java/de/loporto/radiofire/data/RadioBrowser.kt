package de.loporto.radiofire.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException

/**
 * Offenes Senderverzeichnis radio-browser.info (~50.000 Sender weltweit).
 * Mehrere Spiegel-Server, der zuletzt funktionierende wird bevorzugt.
 */
object RadioBrowser {
    private val servers = listOf("de1", "de2", "fi1", "nl1", "at1")
        .map { "https://$it.api.radio-browser.info" }

    @Volatile
    private var preferred = 0
    private const val BASE = "hidebroken=true&order=votes&reverse=true"

    suspend fun top(countryCode: String?, limit: Int = 90) =
        stations("/json/stations/search?$BASE&limit=$limit" + (countryCode?.let { "&countrycode=${Http.enc(it)}" } ?: ""))

    suspend fun byTag(tag: String, limit: Int = 90) =
        stations("/json/stations/search?$BASE&limit=$limit&tag=${Http.enc(tag)}")

    suspend fun search(name: String, limit: Int = 90) =
        stations("/json/stations/search?$BASE&limit=$limit&name=${Http.enc(name)}")

    /** Zählt einen Abruf (gute Sitte gegenüber dem Verzeichnis). */
    suspend fun reportClick(id: String) {
        runCatching { request("/json/url/${Http.enc(id)}") }
    }

    private suspend fun request(path: String): String {
        var last: Exception? = null
        for (i in servers.indices) {
            val idx = (preferred + i) % servers.size
            try {
                val body = Http.get(servers[idx] + path)
                preferred = idx
                return body
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("Kein Server erreichbar")
    }

    private suspend fun stations(path: String): List<Station> {
        val body = request(path)
        return withContext(Dispatchers.Default) {
            val arr = JSONArray(body)
            val seen = HashSet<String>()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
                    val name = o.optString("name").replace(Regex("\\s+"), " ").trim()
                    if (url.isBlank() || name.isBlank()) continue
                    val cc = o.optString("countrycode")
                    if (!seen.add(name.lowercase() + "|" + cc)) continue
                    add(
                        Station(
                            id = o.optString("stationuuid"),
                            name = name,
                            streamUrl = url,
                            logo = o.optString("favicon").trim(),
                            homepage = o.optString("homepage"),
                            tags = o.optString("tags"),
                            country = o.optString("country"),
                            countryCode = cc,
                            codec = o.optString("codec"),
                            bitrate = o.optInt("bitrate"),
                            hls = o.optInt("hls") == 1,
                        )
                    )
                }
            }
        }
    }
}
