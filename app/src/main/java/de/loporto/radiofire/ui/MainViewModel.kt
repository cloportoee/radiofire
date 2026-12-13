package de.loporto.radiofire.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.loporto.radiofire.data.Episode
import de.loporto.radiofire.data.FavoriteList
import de.loporto.radiofire.data.FavoritesStore
import de.loporto.radiofire.data.Mediathek
import de.loporto.radiofire.data.Podcast
import de.loporto.radiofire.data.RadioBrowser
import de.loporto.radiofire.data.Station
import de.loporto.radiofire.data.UpdateInfo
import de.loporto.radiofire.data.Updater
import de.loporto.radiofire.playback.RadioEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class Tab(val label: String) { Favorites("Favoriten"), Discover("Entdecken"), Mediathek("Mediathek") }

data class Category(val label: String, val tag: String? = null, val countryCode: String? = null)

sealed interface DialogState {
    data class AddToList(val station: Station) : DialogState
    data class StationOptions(val listId: String, val station: Station) : DialogState
    data class ListOptions(val list: FavoriteList) : DialogState
    data class Update(val info: UpdateInfo?, val message: String? = null, val checking: Boolean = false) : DialogState
    data class TextInput(val title: String, val initial: String, val confirm: String, val onDone: (String) -> Unit) : DialogState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val engine = RadioEngine.get(app)
    val favorites = FavoritesStore(app)
    val updater = Updater(app)

    private val countryCode = Locale.getDefault().country.takeIf { it.length == 2 } ?: "DE"
    private val countryName = Locale("", countryCode).getDisplayCountry(Locale.GERMAN).ifBlank { countryCode }

    val categories = listOf(
        Category("Top $countryName", countryCode = countryCode),
        Category("Weltweit"),
        Category("Pop", "pop"), Category("Rock", "rock"), Category("News", "news"),
        Category("Jazz", "jazz"), Category("Klassik", "classical"), Category("Electronic", "electronic"),
        Category("Hip-Hop", "hip hop"), Category("Chillout", "chillout"), Category("80er", "80s"),
        Category("Schlager", "schlager"), Category("Talk", "talk"),
    )

    var tab by mutableStateOf(Tab.Favorites)
    var nowPlayingVisible by mutableStateOf(false)
    var dialog by mutableStateOf<DialogState?>(null)
    var selectedListId by mutableStateOf(favorites.lastListId ?: favorites.lists.value.first().id)
        private set
    var lastInput = SystemClock.elapsedRealtime()
        private set
    private var playContextListId: String? = null

    // Entdecken
    var category by mutableStateOf(categories.first()); private set
    var activeSearch by mutableStateOf<String?>(null); private set
    var stations by mutableStateOf<List<Station>>(emptyList()); private set
    var stationsLoading by mutableStateOf(false); private set
    var stationsError by mutableStateOf<String?>(null); private set
    private var discoverJob: Job? = null

    // Mediathek
    var mediathekStation by mutableStateOf<Station?>(null); private set
    var podcasts by mutableStateOf<List<Podcast>>(emptyList()); private set
    var podcastsLoading by mutableStateOf(false); private set
    var podcastsError by mutableStateOf(false); private set
    var selectedPodcast by mutableStateOf<Podcast?>(null); private set
    var episodes by mutableStateOf<List<Episode>>(emptyList()); private set
    var episodesLoading by mutableStateOf(false); private set
    private val podcastCache = HashMap<String, List<Podcast>>()
    private var mediathekJob: Job? = null
    private var episodesJob: Job? = null

    // Updates
    var availableUpdate by mutableStateOf<UpdateInfo?>(null); private set
    var updateProgress by mutableStateOf<Float?>(null); private set
    private var updateJob: Job? = null

    init {
        loadCategory(categories.first())
        if (updater.autoCheckDue()) checkForUpdates(manual = false)
    }

    // ---------- Updates ----------

    fun checkForUpdates(manual: Boolean) {
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            if (manual) dialog = DialogState.Update(null, checking = true)
            val info = try {
                updater.check()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (manual) dialog = DialogState.Update(null, "GitHub ist gerade nicht erreichbar.")
                return@launch
            }
            availableUpdate = info
            when {
                info != null && (manual || info.version != updater.skippedVersion) -> dialog = DialogState.Update(info)
                manual -> dialog = DialogState.Update(null, "Du hast die neueste Version.")
            }
        }
    }

    fun startUpdate(info: UpdateInfo) {
        if (updateJob?.isActive == true) return
        if (!updater.canInstall()) {
            dialog = DialogState.Update(
                info,
                "Bitte erlaube RadioFire einmalig, Apps zu installieren. Danach erneut „Jetzt aktualisieren“ wählen.",
            )
            updater.openInstallPermissionSettings()
            return
        }
        updateJob = viewModelScope.launch {
            updateProgress = 0f
            try {
                val apk = updater.download(info) { p -> updateProgress = p }
                updateProgress = null
                dialog = null
                updater.install(apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateProgress = null
                dialog = DialogState.Update(info, "Download fehlgeschlagen. Bitte später erneut versuchen.")
            }
        }
    }

    fun skipUpdate(info: UpdateInfo) {
        updater.skippedVersion = info.version
        availableUpdate = null
        dialog = null
    }

    fun onUserInput() { lastInput = SystemClock.elapsedRealtime() }

    fun selectTab(t: Tab) {
        tab = t
        if (t == Tab.Mediathek) ensureMediathekStation()
    }

    fun selectList(id: String) {
        selectedListId = id
        favorites.lastListId = id
    }

    // ---------- Wiedergabe ----------

    fun play(s: Station, fromListId: String? = null) {
        val st = engine.state.value
        if (st.liveStationId == s.id && (st.isPlaying || st.isBuffering)) {
            nowPlayingVisible = true
            return
        }
        if (fromListId != null) playContextListId = fromListId
        engine.playStation(s)
    }

    fun playEpisode(ep: Episode) {
        engine.playEpisode(ep, mediathekStation)
        nowPlayingVisible = true
    }

    fun next() = step(1)
    fun previous() = step(-1)

    /** Live: nächster Sender der aktuellen Liste. Mediathek: ±30 s. */
    private fun step(d: Int) {
        val st = engine.state.value
        if (st.episode != null) { engine.seekBy(d * 30_000L); return }
        val cur = st.station ?: return
        val lists = favorites.lists.value
        val list = lists.firstOrNull { it.id == playContextListId && it.stations.any { s -> s.id == cur.id } }
            ?: lists.firstOrNull { it.id == selectedListId && it.stations.any { s -> s.id == cur.id } }
            ?: lists.firstOrNull { it.stations.any { s -> s.id == cur.id } }
            ?: return
        if (list.stations.size < 2) return
        val i = list.stations.indexOfFirst { it.id == cur.id }
        playContextListId = list.id
        engine.playStation(list.stations[(i + d + list.stations.size) % list.stations.size])
    }

    // ---------- Entdecken ----------

    fun loadCategory(c: Category) {
        category = c
        activeSearch = null
        loadStations { if (c.tag != null) RadioBrowser.byTag(c.tag) else RadioBrowser.top(c.countryCode) }
    }

    fun search(q: String) {
        val t = q.trim()
        if (t.isEmpty()) { loadCategory(category); return }
        activeSearch = t
        loadStations { RadioBrowser.search(t) }
    }

    private fun loadStations(block: suspend () -> List<Station>) {
        discoverJob?.cancel()
        discoverJob = viewModelScope.launch {
            stationsLoading = true
            stationsError = null
            try {
                stations = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stations = emptyList()
                stationsError = "Senderverzeichnis gerade nicht erreichbar."
            } finally {
                if (isActive) stationsLoading = false
            }
        }
    }

    // ---------- Dialoge ----------

    fun promptSearch() {
        dialog = DialogState.TextInput("Sender suchen", activeSearch.orEmpty(), "Suchen") { search(it) }
    }

    fun promptNewList(addStation: Station? = null) {
        dialog = DialogState.TextInput("Neue Favoritenliste", "", "Anlegen") { name ->
            val l = favorites.createList(name)
            addStation?.let { favorites.add(l.id, it) }
            selectList(l.id)
        }
    }

    fun promptRename(l: FavoriteList) {
        dialog = DialogState.TextInput("Liste umbenennen", l.name, "Speichern") { favorites.rename(l.id, it) }
    }

    fun deleteList(l: FavoriteList) {
        favorites.delete(l.id)
        if (selectedListId == l.id) selectList(favorites.lists.value.first().id)
    }

    // ---------- Mediathek ----------

    fun ensureMediathekStation() {
        if (mediathekStation != null) return
        val s = engine.state.value.station
            ?: favorites.lists.value.firstOrNull { it.id == selectedListId }?.stations?.firstOrNull()
            ?: favorites.lists.value.firstNotNullOfOrNull { it.stations.firstOrNull() }
            ?: return
        selectMediathekStation(s)
    }

    fun openMediathek(s: Station) {
        nowPlayingVisible = false
        dialog = null
        tab = Tab.Mediathek
        selectMediathekStation(s)
    }

    fun selectMediathekStation(s: Station, force: Boolean = false) {
        if (!force && s.id == mediathekStation?.id && (podcasts.isNotEmpty() || podcastsLoading)) return
        mediathekStation = s
        selectedPodcast = null
        episodes = emptyList()
        podcasts = emptyList()
        podcastsError = false
        mediathekJob?.cancel()
        episodesJob?.cancel()
        mediathekJob = viewModelScope.launch {
            podcastsLoading = true
            val list = podcastCache[s.id] ?: try {
                Mediathek.podcastsFor(s, countryCode).also { podcastCache[s.id] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                podcastsError = true
                emptyList()
            }
            podcasts = list
            podcastsLoading = false
            list.firstOrNull()?.let { selectPodcast(it) }
        }
    }

    fun selectPodcast(p: Podcast) {
        if (selectedPodcast == p && (episodes.isNotEmpty() || episodesLoading)) return
        selectedPodcast = p
        episodes = emptyList()
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            episodesLoading = true
            episodes = try {
                Mediathek.episodes(p)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            episodesLoading = false
        }
    }
}
