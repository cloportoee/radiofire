package de.loporto.radiofire.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Mediathek eines Senders = dessen Sendungen/Podcasts.
 * Gefunden über das Apple-Podcast-Verzeichnis (Herausgeber = Sender), Folgen über den RSS-Feed.
 */
object Mediathek {

    fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    fun coreName(name: String): String {
        var n = name
        for (sep in listOf(" - ", " | ", " – ", " — ", "(", "[", ":")) n = n.substringBefore(sep)
        n = n.replace(Regex("(?i)\\b(live|stream|webradio|hd|mp3|aac|\\d+\\s?k(bps)?)\\b"), " ")
        return n.replace(Regex("\\s+"), " ").trim()
    }

    suspend fun podcastsFor(station: Station, fallbackCountry: String): List<Podcast> {
        val core = coreName(station.name)
        val key = norm(core)
        if (key.length < 3) return emptyList()
        val country = station.countryCode.ifBlank { fallbackCountry }.lowercase()
        val json = JSONObject(
            Http.get(
                "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=100" +
                    "&country=$country&term=${Http.enc(core)}", 12_000
            )
        )
        val arr = json.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Podcast>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val feed = o.optString("feedUrl")
            if (feed.isBlank()) continue
            val author = o.optString("artistName")
            val title = o.optString("collectionName")
            if (!norm(author).contains(key) && !norm(title).startsWith(key)) continue
            out += Podcast(
                id = o.optLong("collectionId"),
                title = title,
                author = author,
                artwork = o.optString("artworkUrl600").ifBlank { o.optString("artworkUrl100") },
                feedUrl = feed,
            )
        }
        return out.distinctBy { it.feedUrl }
    }

    suspend fun episodes(p: Podcast, max: Int = 150): List<Episode> {
        val bytes = Http.bytes(p.feedUrl, 15_000)
        return withContext(Dispatchers.Default) { parseFeed(bytes, p, max) }
    }

    private fun parseFeed(bytes: ByteArray, p: Podcast, max: Int): List<Episode> {
        val out = ArrayList<Episode>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), null)
        var inItem = false
        var title = ""; var url = ""; var date = ""; var dur = 0L; var img = ""
        try {
            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT && out.size < max) {
                if (ev == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "item", "entry" -> { inItem = true; title = ""; url = ""; date = ""; dur = 0; img = "" }
                        "title" -> if (inItem) title = parser.nextText().trim()
                        "enclosure" -> if (inItem) {
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            if (url.isBlank() && (type.isBlank() || type.startsWith("audio"))) {
                                url = parser.getAttributeValue(null, "url").orEmpty()
                            }
                        }
                        "pubDate" -> if (inItem) date = formatDate(parser.nextText())
                        "itunes:duration" -> if (inItem) dur = parseDuration(parser.nextText())
                        "itunes:image" -> if (inItem) img = parser.getAttributeValue(null, "href").orEmpty()
                    }
                } else if (ev == XmlPullParser.END_TAG && (parser.name == "item" || parser.name == "entry")) {
                    if (inItem && url.isNotBlank()) {
                        out += Episode(title.ifBlank { p.title }, url, date, dur, img.ifBlank { p.artwork }, p.title)
                    }
                    inItem = false
                }
                ev = parser.next()
            }
        } catch (_: Exception) {
            // Kaputte Feeds: was bis hierhin gelesen wurde, wird angezeigt.
        }
        return out
    }

    private val inFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm Z",
    )

    private fun formatDate(raw: String): String {
        val s = raw.trim()
        for (f in inFormats) {
            val d = runCatching { SimpleDateFormat(f, Locale.US).parse(s) }.getOrNull()
            if (d != null) return SimpleDateFormat("d. MMM yyyy", Locale.GERMAN).format(d)
        }
        return s.take(16)
    }

    private fun parseDuration(raw: String): Long {
        val parts = raw.trim().split(':').map { it.trim().toLongOrNull() ?: return 0 }
        return parts.fold(0L) { acc, v -> acc * 60 + v }
    }
}
