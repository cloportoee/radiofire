package de.loporto.radiofire.ui

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import de.loporto.radiofire.playback.PlaybackState
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(vm: MainViewModel, state: PlaybackState, ambient: Color) {
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { playFocus.requestFocus() }
    }
    val station = state.station
    val episode = state.episode
    val songKnown = state.title.isNotBlank() && !state.title.equals(station?.name, ignoreCase = true)
    val title = when {
        episode != null -> episode.title
        songKnown -> state.title
        else -> station?.name.orEmpty()
    }
    val subtitle = when {
        episode != null -> episode.podcastTitle
        songKnown -> state.artist
        else -> station?.tagList?.take(3)?.joinToString(" · ").orEmpty()
    }

    Box(Modifier.fillMaxSize().background(RF.Bg)) {
        if (state.cover.isNotBlank()) {
            AsyncImage(
                model = state.cover, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .alpha(if (Build.VERSION.SDK_INT >= 31) 0.35f else 0.12f)
                    .blur(70.dp),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(RF.Bg.copy(alpha = 0.5f), RF.Bg.copy(alpha = 0.94f)))))
        AmbientGlow(ambient, 0.30f)

        Column(Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 44.dp, bottom = 20.dp)) {
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Cover bzw. großes Senderlogo
                Crossfade(targetState = state.cover, animationSpec = tween(700), label = "cover") { cover ->
                    val mod = Modifier.size(240.dp).clip(RoundedCornerShape(26.dp))
                    if (cover.isNotBlank()) {
                        AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = mod.background(RF.Panel))
                    } else {
                        StationLogo(station, mod, corner = 26.dp, textSize = 56.sp)
                    }
                }
                Spacer(Modifier.width(48.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.cover.isNotBlank() || episode != null) {
                            StationLogo(station, Modifier.size(26.dp), corner = 7.dp, textSize = 9.sp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(station?.name ?: episode?.podcastTitle.orEmpty(), fontSize = 14.sp, color = RF.Dim, maxLines = 1)
                        Spacer(Modifier.width(12.dp))
                        Badge(episode == null, state)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, lineHeight = 40.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(subtitle, fontSize = 20.sp, color = RF.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val albumLine = listOf(state.album, state.year).filter { it.isNotBlank() }.joinToString("  ·  ")
                    if (albumLine.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(albumLine, fontSize = 14.sp, color = RF.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(18.dp))
                    TechLine(state)
                    if (episode != null) {
                        Spacer(Modifier.height(18.dp))
                        EpisodeProgress(vm, ambient)
                    }
                    Spacer(Modifier.height(26.dp))
                    Controls(vm, state, playFocus)
                }
                if (state.history.isNotEmpty() && episode == null) {
                    Spacer(Modifier.width(32.dp))
                    Column(Modifier.width(210.dp)) {
                        Text("ZUVOR GESPIELT", fontSize = 11.sp, color = RF.Faint, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(10.dp))
                        state.history.take(7).forEach {
                            Text(it, fontSize = 13.sp, color = RF.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(7.dp))
                        }
                    }
                }
            }
            SpectrumView(vm.engine, state.isPlaying, ambient, Modifier.fillMaxWidth().height(120.dp))
        }
    }
}

@Composable
private fun Badge(live: Boolean, state: PlaybackState) {
    val (text, color) = when {
        state.error != null -> "OFFLINE" to RF.Faint
        state.isBuffering -> "VERBINDE" to RF.Faint
        live -> "LIVE" to RF.Live
        else -> "MEDIATHEK" to RF.Accent
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color, letterSpacing = 1.2.sp)
    }
}

/** Alles, was der Stream technisch mitsendet. */
@Composable
private fun TechLine(state: PlaybackState) {
    val chips = buildList {
        if (state.codec.isNotBlank()) add(state.codec)
        val br = if (state.bitrateKbps > 0) state.bitrateKbps else state.station?.bitrate ?: 0
        if (br > 0) add("$br kbps")
        if (state.sampleRate > 0) {
            add(
                if (state.sampleRate % 1000 == 0) "${state.sampleRate / 1000} kHz"
                else "%.1f kHz".format(java.util.Locale.GERMAN, state.sampleRate / 1000f)
            )
        }
        when (state.channels) { 1 -> add("Mono"); 2 -> add("Stereo"); in 3..8 -> add("${state.channels} Kanäle") }
        if (state.icyGenre.isNotBlank()) add(state.icyGenre)
        state.station?.country?.takeIf { it.isNotBlank() && state.episode == null }?.let(::add)
    }
    Column {
        if (state.error != null) {
            Text(state.error, fontSize = 14.sp, color = RF.Accent)
            Spacer(Modifier.height(6.dp))
        }
        if (chips.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach {
                    Text(
                        it, fontSize = 12.sp, color = RF.Dim,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(RF.Text.copy(alpha = 0.07f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        val streamName = state.icyName.takeIf { it.isNotBlank() && !it.equals(state.station?.name, true) }
        val extra = listOfNotNull(streamName, state.icyUrl.ifBlank { null }?.removePrefix("https://")?.removePrefix("http://"))
        if (extra.isNotEmpty() && state.episode == null) {
            Spacer(Modifier.height(8.dp))
            Text(extra.joinToString("  ·  "), fontSize = 12.sp, color = RF.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EpisodeProgress(vm: MainViewModel, color: Color) {
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            pos = vm.engine.player.currentPosition
            dur = vm.engine.player.duration.coerceAtLeast(0)
            delay(500)
        }
    }
    val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Column(Modifier.width(460.dp)) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(RF.Text.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(color))
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Text(clock(pos), fontSize = 12.sp, color = RF.Dim)
            Spacer(Modifier.weight(1f))
            Text(if (dur > 0) "-" + clock(dur - pos) else "", fontSize = 12.sp, color = RF.Dim)
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
private fun Controls(vm: MainViewModel, state: PlaybackState, playFocus: FocusRequester) {
    val lists by vm.favorites.lists.collectAsState()
    val station = state.station
    val isFav = station != null && lists.any { l -> l.stations.any { it.id == station.id } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val live = state.episode == null
        RoundButton(if (live) G.Prev else G.Back30, onClick = { vm.previous() })
        Spacer(Modifier.width(10.dp))
        RoundButton(
            if (state.isPlaying || state.isBuffering) G.Pause else G.Play,
            onClick = { vm.engine.togglePause() },
            size = 68.dp,
            primary = true,
            modifier = Modifier.focusRequester(playFocus),
        )
        Spacer(Modifier.width(10.dp))
        RoundButton(if (live) G.Next else G.Fwd30, onClick = { vm.next() })
        Spacer(Modifier.width(28.dp))
        if (station != null) {
            if (live) {
                Pill(
                    if (isFav) "In Favoriten" else "Favorit",
                    onClick = { vm.dialog = DialogState.AddToList(station) },
                    glyph = if (isFav) G.Check else G.Heart,
                    selected = isFav,
                )
                Spacer(Modifier.width(6.dp))
            }
            Pill("Mediathek", onClick = { vm.openMediathek(station) }, glyph = G.List)
            if (!live) {
                Spacer(Modifier.width(6.dp))
                Pill("Live hören", onClick = { vm.play(station) }, glyph = G.Play)
            }
        }
    }
}
