package de.loporto.radiofire.data

import org.json.JSONObject

data class SongInfo(val artwork: String, val album: String, val year: String)

/** Sucht zum laufenden Titel Cover, Album und Jahr (iTunes-Suche). */
object SongArtwork {
    private val cache = object : LinkedHashMap<String, SongInfo?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongInfo?>?) = size > 200
    }

    suspend fun find(artist: String, title: String): SongInfo? {
        val key = "$artist|$title".lowercase()
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val info = runCatching { lookup(artist, title) }.getOrNull()
        synchronized(cache) { cache[key] = info }
        return info
    }

    private suspend fun lookup(artist: String, title: String): SongInfo? {
        val term = "$artist $title"
            .replace(Regex("\\(.*?\\)|\\[.*?]"), " ")
            .replace(Regex("(?i)\\s(feat\\.?|ft\\.?|vs\\.?|x)\\s"), " ")
            .replace("&", " ")
            .replace(Regex("\\s+"), " ").trim()
        val json = JSONObject(Http.get("https://itunes.apple.com/search?media=music&entity=song&limit=5&term=${Http.enc(term)}"))
        val arr = json.optJSONArray("results") ?: return null
        val a = Mediathek.norm(artist).take(6)
        if (a.isEmpty()) return null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ra = Mediathek.norm(o.optString("artistName"))
            if (ra.isEmpty() || !(ra.contains(a) || a.contains(ra.take(6)))) continue
            val art = o.optString("artworkUrl100").replace("100x100bb", "600x600bb")
            if (art.isBlank()) continue
            return SongInfo(art, o.optString("collectionName"), o.optString("releaseDate").take(4))
        }
        return null
    }
}
