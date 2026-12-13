package de.loporto.radiofire.data

import org.json.JSONArray
import org.json.JSONObject

data class Station(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logo: String = "",
    val homepage: String = "",
    val tags: String = "",
    val country: String = "",
    val countryCode: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Boolean = false,
) {
    val tagList: List<String>
        get() = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { t -> t.replaceFirstChar { it.uppercase() } }

    val subtitle: String
        get() = listOfNotNull(
            tagList.take(2).joinToString(", ").ifBlank { null },
            country.ifBlank { null },
            if (bitrate > 0) "$bitrate kbps" else null,
        ).joinToString("  ·  ")

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("url", streamUrl).put("logo", logo)
        .put("homepage", homepage).put("tags", tags).put("country", country)
        .put("cc", countryCode).put("codec", codec).put("bitrate", bitrate).put("hls", hls)

    companion object {
        fun fromJson(o: JSONObject) = Station(
            id = o.optString("id"),
            name = o.optString("name"),
            streamUrl = o.optString("url"),
            logo = o.optString("logo"),
            homepage = o.optString("homepage"),
            tags = o.optString("tags"),
            country = o.optString("country"),
            countryCode = o.optString("cc"),
            codec = o.optString("codec"),
            bitrate = o.optInt("bitrate"),
            hls = o.optBoolean("hls"),
        )
    }
}

data class FavoriteList(val id: String, val name: String, val stations: List<Station>) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name)
        .put("stations", JSONArray(stations.map { it.toJson() }))

    companion object {
        fun fromJson(o: JSONObject): FavoriteList {
            val arr = o.optJSONArray("stations") ?: JSONArray()
            return FavoriteList(
                id = o.optString("id"),
                name = o.optString("name"),
                stations = List(arr.length()) { Station.fromJson(arr.getJSONObject(it)) },
            )
        }
    }
}

data class Podcast(
    val id: Long,
    val title: String,
    val author: String,
    val artwork: String,
    val feedUrl: String,
)

data class Episode(
    val title: String,
    val audioUrl: String,
    val date: String,
    val durationSec: Long,
    val image: String,
    val podcastTitle: String,
)
