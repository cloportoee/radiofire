package de.loporto.radiofire.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import de.loporto.radiofire.data.Episode
import de.loporto.radiofire.data.FavoriteList
import de.loporto.radiofire.data.Podcast
import de.loporto.radiofire.playback.PlaybackState

@Composable
fun MediathekScreen(vm: MainViewModel, lists: List<FavoriteList>, state: PlaybackState) {
    val candidates = remember(lists, state.station) {
        (listOfNotNull(state.station) + lists.flatMap { it.stations }).distinctBy { it.id }
    }
    if (candidates.isEmpty()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            EmptyState(
                "Noch kein Sender",
                "Spiele einen Sender oder lege Favoriten an – hier erscheinen dann Sendungen und Podcasts zum Nachhören.",
            )
        }
        return
    }
    val station = vm.mediathekStation
    Column(Modifier.fillMaxSize()) {
        // Senderauswahl
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(6.dp)) {
            items(candidates, key = { it.id }) { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FocusSurface(
                        onClick = { vm.selectMediathekStation(s) },
                        modifier = Modifier.size(54.dp),
                        shape = RoundedCornerShape(14.dp),
                        focusedContainer = Color.Transparent,
                        focusedScale = 1.12f,
                        ring = true,
                    ) { StationLogo(s, Modifier.fillMaxSize(), corner = 14.dp, textSize = 13.sp) }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.size(5.dp).clip(CircleShape)
                            .background(if (s.id == station?.id) RF.Accent else Color.Transparent)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (station == null) {
            CenterNote("Wähle oben einen Sender.")
            return@Column
        }
        Text(station.name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text("Sendungen & Podcasts zum Nachhören", fontSize = 13.sp, color = RF.Dim)
        Spacer(Modifier.height(14.dp))
        when {
            vm.podcastsLoading -> CenterNote("Suche Sendungen von ${station.name} …")
            vm.podcastsError -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                CenterNote("Mediathek gerade nicht erreichbar.", Modifier.height(80.dp))
                Pill("Erneut versuchen", onClick = { vm.selectMediathekStation(station, force = true) }, selected = true)
            }
            vm.podcasts.isEmpty() -> CenterNote("Für ${station.name} ist keine Mediathek verfügbar.")
            else -> Row(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.width(300.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(4.dp),
                ) {
                    items(vm.podcasts, key = { it.feedUrl }) { p ->
                        PodcastRow(p, selected = p == vm.selectedPodcast) { vm.selectPodcast(p) }
                    }
                }
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        vm.selectedPodcast == null -> CenterNote("Wähle eine Sendung.")
                        vm.episodesLoading -> CenterNote("Lade Folgen …")
                        vm.episodes.isEmpty() -> CenterNote("Keine Folgen gefunden.")
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(4.dp),
                        ) {
                            items(vm.episodes, key = { it.audioUrl }) { ep ->
                                EpisodeRow(ep, playing = state.episode?.audioUrl == ep.audioUrl) { vm.playEpisode(ep) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PodcastRow(p: Podcast, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        container = if (selected) RF.PanelHi else Color.Transparent,
        focusedContainer = RF.Text,
        focusedScale = 1.02f,
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = p.artwork, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(RF.Panel),
            )
            Spacer(Modifier.width(12.dp))
            Text(p.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, playing: Boolean, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        container = if (playing) RF.PanelHi else Color.Transparent,
        focusedContainer = RF.PanelHi,
        focusedContentColor = RF.Text,
        focusedScale = 1.02f,
        ring = true,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    ep.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (playing) RF.Accent else RF.Text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(ep.date.ifBlank { null }, formatDuration(ep.durationSec)).joinToString("  ·  "),
                    fontSize = 12.sp, color = RF.Dim,
                )
            }
            Spacer(Modifier.width(12.dp))
            Glyph(G.Play, 14.dp, if (playing) RF.Accent else RF.Faint)
        }
    }
}

fun formatDuration(sec: Long): String? {
    if (sec <= 0) return null
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "$h Std. $m Min." else "$m Min."
}
