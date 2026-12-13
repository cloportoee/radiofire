package de.loporto.radiofire.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import de.loporto.radiofire.playback.PlaybackState
import kotlinx.coroutines.delay

@Composable
fun RootScreen(vm: MainViewModel) {
    val state by vm.engine.state.collectAsStateWithLifecycle()
    val lists by vm.favorites.lists.collectAsStateWithLifecycle()
    val ambient = rememberAmbientColor(state.cover.ifBlank { state.station?.logo ?: state.episode?.image })
    val tabFocus = remember { FocusRequester() }

    // Bildschirm bleibt an, solange Musik läuft – die Now-Playing-Ansicht dient dann als Bildschirmschoner.
    val view = LocalView.current
    DisposableEffect(state.isPlaying) {
        view.keepScreenOn = state.isPlaying
        onDispose { }
    }
    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            delay(5_000)
            val idle = SystemClock.elapsedRealtime() - vm.lastInput > 45_000
            if (idle && vm.dialog == null && !vm.nowPlayingVisible) vm.nowPlayingVisible = true
        }
    }
    LaunchedEffect(vm.nowPlayingVisible) {
        if (!vm.nowPlayingVisible) {
            delay(80)
            runCatching { tabFocus.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(RF.Bg)) {
        AmbientGlow(ambient, alpha = if (state.hasMedia) 0.16f else 0.08f)
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp)) {
            TopBar(vm, state, tabFocus)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (vm.tab) {
                    Tab.Favorites -> FavoritesScreen(vm, lists, state)
                    Tab.Discover -> DiscoverScreen(vm, lists, state)
                    Tab.Mediathek -> MediathekScreen(vm, lists, state)
                }
            }
            AboutLine(vm)
        }
        AnimatedVisibility(
            visible = vm.nowPlayingVisible && state.hasMedia,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(250)),
        ) {
            NowPlayingScreen(vm, state, ambient)
        }
        vm.dialog?.let { DialogHost(vm, it, lists) }
    }

    BackHandler(enabled = vm.nowPlayingVisible) { vm.nowPlayingVisible = false }
    BackHandler(enabled = !vm.nowPlayingVisible && vm.tab != Tab.Favorites) { vm.selectTab(Tab.Favorites) }
}

@Composable
private fun TopBar(vm: MainViewModel, state: PlaybackState, tabFocus: FocusRequester) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("radio", fontSize = 24.sp, fontWeight = FontWeight.Light, color = RF.Text)
        Text("fire", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = RF.Accent)
        Spacer(Modifier.width(36.dp))
        Tab.entries.forEach { t ->
            Pill(
                text = t.label,
                onClick = { vm.selectTab(t) },
                selected = vm.tab == t,
                modifier = if (vm.tab == t) Modifier.focusRequester(tabFocus) else Modifier,
            )
            Spacer(Modifier.width(4.dp))
        }
        Spacer(Modifier.weight(1f))
        if (state.hasMedia) MiniPlayer(vm, state)
    }
}

@Composable
private fun AboutLine(vm: MainViewModel) {
    val update = vm.availableUpdate
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Spacer(Modifier.weight(1f))
        FocusSurface(
            onClick = { if (update != null) vm.dialog = DialogState.Update(update) else vm.checkForUpdates(manual = true) },
            container = androidx.compose.ui.graphics.Color.Transparent,
            focusedContainer = RF.PanelHi,
            contentColor = if (update != null) RF.Accent else RF.Faint,
            focusedContentColor = RF.Text,
            focusedScale = 1.03f,
        ) {
            Text(
                if (update != null) "Update auf v${update.version} verfügbar  ·  v${vm.updater.currentVersion}"
                else "v${vm.updater.currentVersion}  ·  Carmelo Lo Porto & his buddy Claude",
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun MiniPlayer(vm: MainViewModel, state: PlaybackState) {
    FocusSurface(
        onClick = { vm.nowPlayingVisible = true },
        onLongClick = { vm.engine.togglePause() },
        shape = RoundedCornerShape(16.dp),
        container = RF.Panel,
        focusedContainer = RF.PanelHi,
        focusedContentColor = RF.Text,
        focusedScale = 1.04f,
        ring = true,
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            StationLogo(state.station, Modifier.size(38.dp), corner = 10.dp, textSize = 11.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.widthIn(max = 250.dp)) {
                Text(
                    state.episode?.podcastTitle ?: state.station?.name.orEmpty(),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val line = when {
                    state.error != null -> state.error
                    state.isBuffering -> "Verbinde …"
                    state.episode != null -> state.episode.title
                    state.rawTitle.isNotBlank() -> state.rawTitle
                    else -> if (state.isPlaying) "Live" else "Pausiert"
                }
                Text(line, fontSize = 12.sp, color = RF.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            MiniBars(vm.engine, state.isPlaying)
            Spacer(Modifier.width(6.dp))
        }
    }
}
