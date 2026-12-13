package de.loporto.radiofire.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import de.loporto.radiofire.data.FavoriteList
import de.loporto.radiofire.data.Station
import de.loporto.radiofire.playback.PlaybackState

@Composable
fun DiscoverScreen(vm: MainViewModel, lists: List<FavoriteList>, state: PlaybackState) {
    val favIds = remember(lists) { lists.flatMap { l -> l.stations.map { it.id } }.toSet() }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FocusSurface(
                onClick = { vm.promptSearch() },
                container = RF.Panel,
                contentColor = if (vm.activeSearch != null) RF.Text else RF.Dim,
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 9.dp).width(200.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(G.Search, 15.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        vm.activeSearch?.let { "„$it“" } ?: "Sender suchen …",
                        fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp)) {
                items(vm.categories, key = { it.label }) { c ->
                    Pill(c.label, onClick = { vm.loadCategory(c) }, selected = vm.activeSearch == null && vm.category == c)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.stationsLoading -> CenterNote("Lade Sender …")
                vm.stationsError != null -> CenterNote(vm.stationsError!!)
                vm.stations.isEmpty() -> CenterNote("Keine Sender gefunden.")
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    contentPadding = PaddingValues(6.dp),
                ) {
                    items(vm.stations, key = { it.id }) { s ->
                        StationRow(
                            station = s,
                            vm = vm,
                            playing = state.liveStationId == s.id,
                        isPlaying = state.isPlaying,
                            favored = s.id in favIds,
                            onPlay = { vm.play(s) },
                            onAdd = { vm.dialog = DialogState.AddToList(s) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationRow(
    station: Station,
    vm: MainViewModel,
    playing: Boolean,
    isPlaying: Boolean,
    favored: Boolean,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FocusSurface(
            onClick = onPlay,
            onLongClick = onAdd,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            container = RF.Panel.copy(alpha = 0.7f),
            focusedContainer = RF.PanelHi,
            focusedContentColor = RF.Text,
            focusedScale = 1.03f,
            ring = true,
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                StationLogo(station, Modifier.size(52.dp), corner = 13.dp, textSize = 14.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(station.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(station.subtitle, fontSize = 12.sp, color = RF.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (playing) {
                    Spacer(Modifier.width(10.dp))
                    MiniBars(vm.engine, active = isPlaying)
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        RoundButton(
            glyph = if (favored) G.Check else G.Plus,
            onClick = onAdd,
            size = 40.dp,
            tint = if (favored) RF.Accent else RF.Dim,
        )
    }
}
