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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import de.loporto.radiofire.data.FavoriteList
import de.loporto.radiofire.data.Station
import de.loporto.radiofire.playback.PlaybackState

@Composable
fun FavoritesScreen(vm: MainViewModel, lists: List<FavoriteList>, state: PlaybackState) {
    val current = lists.firstOrNull { it.id == vm.selectedListId } ?: lists.first()
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp),
        ) {
            items(lists, key = { it.id }) { l ->
                Pill(
                    text = l.name,
                    onClick = { vm.selectList(l.id) },
                    onLongClick = { vm.dialog = DialogState.ListOptions(l) },
                    selected = l.id == current.id,
                    glyph = G.List,
                )
            }
            item { Pill("Neue Liste", onClick = { vm.promptNewList() }, glyph = G.Plus) }
        }
        Spacer(Modifier.height(10.dp))
        if (current.stations.isEmpty()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                EmptyState(
                    title = "„${current.name}“ ist noch leer",
                    text = "Unter Entdecken findest du Sender aus aller Welt. Mit + legst du sie hier ab.",
                ) { Pill("Sender entdecken", onClick = { vm.selectTab(Tab.Discover) }, glyph = G.Search, selected = true) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(132.dp),
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp, start = 4.dp, end = 4.dp),
            ) {
                items(current.stations, key = { it.id }) { s ->
                    FavoriteIcon(
                        station = s,
                        vm = vm,
                        playing = state.liveStationId == s.id,
                        isPlaying = state.isPlaying,
                        onClick = { vm.play(s, current.id) },
                        onLongClick = { vm.dialog = DialogState.StationOptions(current.id, s) },
                    )
                }
            }
            Text(
                "OK  Abspielen     ·     Lange drücken  Optionen     ·     ⏩ ⏪  Sender wechseln",
                fontSize = 11.sp, color = RF.Faint, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FavoriteIcon(
    station: Station,
    vm: MainViewModel,
    playing: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        FocusSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.size(100.dp).onFocusChanged { focused = it.hasFocus },
            shape = RoundedCornerShape(24.dp),
            container = Color.Transparent,
            focusedContainer = Color.Transparent,
            focusedScale = 1.14f,
            ring = true,
        ) {
            StationLogo(station, Modifier.fillMaxSize(), corner = 24.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(124.dp), horizontalArrangement = Arrangement.Center) {
            if (playing) {
                MiniBars(vm.engine, active = isPlaying)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                station.name,
                fontSize = 13.sp,
                fontWeight = if (focused || playing) FontWeight.SemiBold else FontWeight.Normal,
                color = if (focused) RF.Text else if (playing) RF.Accent else RF.Dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
