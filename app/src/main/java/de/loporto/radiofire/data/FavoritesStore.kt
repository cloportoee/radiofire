package de.loporto.radiofire.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.util.UUID

/** Benannte Favoritenlisten, lokal gespeichert. */
class FavoritesStore(context: Context) {
    private val prefs = context.getSharedPreferences("radiofire", Context.MODE_PRIVATE)
    private val _lists = MutableStateFlow(load())
    val lists: StateFlow<List<FavoriteList>> = _lists.asStateFlow()

    var lastListId: String?
        get() = prefs.getString("lastList", null)
        set(value) = prefs.edit().putString("lastList", value).apply()

    private fun defaultList() = FavoriteList(newId(), "Meine Sender", emptyList())

    private fun load(): List<FavoriteList> {
        val parsed = runCatching {
            val arr = JSONArray(prefs.getString("lists", null)!!)
            List(arr.length()) { FavoriteList.fromJson(arr.getJSONObject(it)) }
        }.getOrNull()
        return if (parsed.isNullOrEmpty()) listOf(defaultList()) else parsed
    }

    private fun commit(newLists: List<FavoriteList>) {
        val l = newLists.ifEmpty { listOf(defaultList()) }
        _lists.value = l
        prefs.edit().putString("lists", JSONArray(l.map { it.toJson() }).toString()).apply()
    }

    private fun edit(listId: String, f: (FavoriteList) -> FavoriteList) =
        commit(_lists.value.map { if (it.id == listId) f(it) else it })

    fun createList(name: String): FavoriteList {
        val l = FavoriteList(newId(), name.trim().ifBlank { "Neue Liste" }, emptyList())
        commit(_lists.value + l)
        return l
    }

    fun rename(listId: String, name: String) = edit(listId) { it.copy(name = name.trim().ifBlank { it.name }) }

    fun delete(listId: String) = commit(_lists.value.filterNot { it.id == listId })

    fun add(listId: String, station: Station) = edit(listId) { l ->
        if (l.stations.any { it.id == station.id }) l else l.copy(stations = l.stations + station)
    }

    fun remove(listId: String, stationId: String) = edit(listId) { l ->
        l.copy(stations = l.stations.filterNot { it.id == stationId })
    }

    fun toggle(listId: String, station: Station) {
        val l = _lists.value.firstOrNull { it.id == listId } ?: return
        if (l.stations.any { it.id == station.id }) remove(listId, station.id) else add(listId, station)
    }

    fun move(listId: String, stationId: String, delta: Int) = edit(listId) { l ->
        val i = l.stations.indexOfFirst { it.id == stationId }
        val j = i + delta
        if (i < 0 || j !in l.stations.indices) l
        else l.copy(stations = l.stations.toMutableList().apply { add(j, removeAt(i)) })
    }

    fun containsAnywhere(stationId: String) = _lists.value.any { l -> l.stations.any { it.id == stationId } }

    private fun newId() = UUID.randomUUID().toString()
}
