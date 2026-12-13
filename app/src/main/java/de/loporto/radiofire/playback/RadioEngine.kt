package de.loporto.radiofire.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import de.loporto.radiofire.data.Episode
import de.loporto.radiofire.data.Http
import de.loporto.radiofire.data.RadioBrowser
import de.loporto.radiofire.data.SongArtwork
import de.loporto.radiofire.data.Station
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlaybackState(
    val station: Station? = null,
    val episode: Episode? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val error: String? = null,
    // vom Sender gesendete Titeldaten
    val artist: String = "",
    val title: String = "",
    val rawTitle: String = "",
    val history: List<String> = emptyList(),
    val cover: String = "",
    val album: String = "",
    val year: String = "",
    // Stream-Header & technische Daten
    val icyName: String = "",
    val icyGenre: String = "",
    val icyUrl: String = "",
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val sampleRate: Int = 0,
    val channels: Int = 0,
) {
    val hasMedia get() = station != null || episode != null
    val isLive get() = episode == null && station != null
    val liveStationId get() = if (episode == null) station?.id else null
}

/** Ein Player für die ganze App; wird von UI und MediaSession-Service gemeinsam genutzt. */
class RadioEngine private constructor(private val app: Context) {
    companion object {
        @Volatile
        private var instance: RadioEngine? = null

        fun get(context: Context): RadioEngine = instance ?: synchronized(this) {
            instance ?: RadioEngine(context.applicationContext).also { instance = it }
        }
    }

    val spectrum = SpectrumAnalyzer()
    private val scope = MainScope()
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var retries = 0
    private var id3Artist = ""
    private var id3Title = ""

    private inline fun mutate(f: PlaybackState.() -> PlaybackState) {
        _state.value = _state.value.f()
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = mutate { copy(isPlaying = isPlaying) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            mutate { copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_READY) {
                retries = 0
                mutate { copy(error = null) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (_state.value.hasMedia && retries < 3) {
                retries++
                mutate { copy(isBuffering = true) }
                scope.launch {
                    delay(1500L * retries)
                    if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) player.seekToDefaultPosition()
                    player.prepare()
                    player.play()
                }
            } else {
                mutate { copy(error = errorText(error), isBuffering = false) }
            }
        }

        override fun onMetadata(metadata: Metadata) = handleMetadata(metadata)

        override fun onTracksChanged(tracks: Tracks) {
            for (g in tracks.groups) {
                if (g.type != C.TRACK_TYPE_AUDIO || g.length == 0) continue
                val f = g.getTrackFormat(0)
                f.metadata?.let { md -> for (i in 0 until md.length()) (md.get(i) as? IcyHeaders)?.let(::applyIcyHeaders) }
                mutate {
                    copy(
                        codec = codecName(f),
                        sampleRate = f.sampleRate.coerceAtLeast(0),
                        channels = f.channelCount.coerceAtLeast(0),
                        bitrateKbps = if (f.bitrate > 0) f.bitrate / 1000 else bitrateKbps,
                    )
                }
                break
            }
        }
    }

    val player: ExoPlayer = run {
        val renderers = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(spectrum)))
                .build()
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Http.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
        ExoPlayer.Builder(app, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(app, http)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { it.addListener(listener) }
    }

    fun playStation(s: Station) {
        resetFor(PlaybackState(station = s, isBuffering = true))
        val md = MediaMetadata.Builder()
            .setTitle(s.name)
            .setStation(s.name)
            .setArtworkUri(s.logo.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build()
        val item = MediaItem.Builder()
            .setUri(s.streamUrl)
            .setMediaId(s.id)
            .setMediaMetadata(md)
            .apply { if (s.hls || s.streamUrl.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        start(item)
        scope.launch { RadioBrowser.reportClick(s.id) }
    }

    fun playEpisode(ep: Episode, source: Station?) {
        resetFor(
            PlaybackState(
                station = source, episode = ep, isBuffering = true,
                title = ep.title, artist = ep.podcastTitle, cover = ep.image,
            )
        )
        val md = MediaMetadata.Builder()
            .setTitle(ep.title)
            .setArtist(ep.podcastTitle)
            .setArtworkUri(ep.image.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build()
        start(MediaItem.Builder().setUri(ep.audioUrl).setMediaId(ep.audioUrl).setMediaMetadata(md).build())
    }

    private fun resetFor(s: PlaybackState) {
        retries = 0
        id3Artist = ""
        id3Title = ""
        spectrum.reset()
        _state.value = s
    }

    private fun start(item: MediaItem) {
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }

    /** Live-Streams werden beim Pausieren getrennt und beim Fortsetzen frisch verbunden (kein veralteter Puffer). */
    fun togglePause() {
        val s = _state.value
        if (!s.hasMedia) return
        if (player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)) {
            if (s.isLive) player.stop() else player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) {
                if (s.isLive) player.seekToDefaultPosition()
                player.prepare()
            }
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun seekBy(ms: Long) {
        if (_state.value.episode == null) return
        val dur = player.duration
        val target = (player.currentPosition + ms).coerceAtLeast(0)
        player.seekTo(if (dur > 0) target.coerceAtMost(dur - 1000) else target)
    }

    private fun handleMetadata(m: Metadata) {
        var id3Changed = false
        for (i in 0 until m.length()) {
            when (val e = m.get(i)) {
                is IcyInfo -> applyStreamTitle(e.title)
                is IcyHeaders -> applyIcyHeaders(e)
                is TextInformationFrame -> {
                    val v = e.values.firstOrNull().orEmpty().trim()
                    when (e.id) {
                        "TIT2" -> { id3Title = v; id3Changed = true }
                        "TPE1" -> { id3Artist = v; id3Changed = true }
                    }
                }
            }
        }
        if (id3Changed && id3Title.isNotBlank()) {
            applyStreamTitle(if (id3Artist.isNotBlank()) "$id3Artist - $id3Title" else id3Title)
        }
    }

    private fun applyIcyHeaders(h: IcyHeaders) = mutate {
        copy(
            icyName = h.name.orEmpty().trim(),
            icyGenre = h.genre.orEmpty().trim(),
            icyUrl = h.url.orEmpty().trim(),
            bitrateKbps = if (h.bitrate > 0) h.bitrate / 1000 else bitrateKbps,
        )
    }

    private fun applyStreamTitle(raw: String?) {
        val t = raw?.trim().orEmpty()
        val s = _state.value
        if (t.isEmpty() || t == s.rawTitle || s.episode != null) return
        val idx = t.indexOf(" - ")
        val (artist, title) = if (idx > 0) t.substring(0, idx).trim() to t.substring(idx + 3).trim() else "" to t
        val history = if (s.rawTitle.isNotBlank()) (listOf(s.rawTitle) + s.history).distinct().take(12) else s.history
        mutate { copy(rawTitle = t, artist = artist, title = title, cover = "", album = "", year = "", history = history) }
        if (artist.isNotBlank() && title.isNotBlank()) {
            scope.launch {
                val info = SongArtwork.find(artist, title) ?: return@launch
                if (_state.value.rawTitle == t) mutate { copy(cover = info.artwork, album = info.album, year = info.year) }
            }
        }
    }

    private fun codecName(f: Format): String {
        val mime = f.sampleMimeType ?: f.containerMimeType ?: return ""
        return when (mime) {
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_AAC -> if (f.codecs?.contains("mp4a.40.5") == true || f.codecs?.contains("mp4a.40.29") == true) "HE-AAC" else "AAC"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_VORBIS -> "Vorbis"
            MimeTypes.AUDIO_FLAC -> "FLAC"
            MimeTypes.AUDIO_AC3 -> "AC-3"
            else -> mime.substringAfter('/').uppercase()
        }
    }

    private fun errorText(e: PlaybackException) = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Keine Verbindung zum Sender"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "Stream derzeit nicht verfügbar"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> "Stream-Format wird nicht unterstützt"
        else -> "Wiedergabe fehlgeschlagen"
    }
}
