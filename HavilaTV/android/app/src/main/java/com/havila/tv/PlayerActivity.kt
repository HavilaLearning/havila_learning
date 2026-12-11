package com.havila.tv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import android.util.Log
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/** Full-screen TV player. Stream errors are contained and never close the application. */
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var playerListener: Player.Listener? = null
    private var channelIndex = -1
    private var liveChannels: List<Channel> = emptyList()
    private var resolveJob: Job? = null
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playbackFailed = false
    private var changingChannel = false
    private var currentChannelName = "Canal"
    private var currentStreamUrl: String? = null
    private var hasStartedOnce = false
    private var activityStarted = false
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enterImmersiveTvMode()
        liveChannels = ChannelRepository.channels.filter(::hasPlayableSource)
        openRequestedChannel(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (isFinishing || isDestroyed) return
        setIntent(intent)
        openRequestedChannel(intent)
    }

    private fun openRequestedChannel(request: Intent) {
        val channelId = request.getStringExtra("channelId")?.trim()
        val initialUrl = request.getStringExtra("streamUrl")?.trim()
        val initialName = request.getStringExtra("channelName")?.trim().takeUnless { it.isNullOrBlank() } ?: "Canal"
        val index = channelId?.let { id -> liveChannels.indexOfFirst { it.id == id } } ?: -1

        when {
            index >= 0 -> {
                channelIndex = index
                resolveAndPlay(liveChannels[index])
            }
            !initialUrl.isNullOrBlank() && PlaylistResolver.isDirectMediaUrl(initialUrl) -> {
                channelIndex = -1
                currentChannelName = initialName
                currentStreamUrl = initialUrl
                resolveJob?.cancel()
                buildPlayer(initialUrl, initialName)
            }
            else -> {
                channelIndex = -1
                resolveJob?.cancel()
                showUnavailable(initialName, "Canal não encontrado.")
            }
        }
    }

    private fun resolveAndPlay(channel: Channel) {
        if (isFinishing || isDestroyed) return
        playbackFailed = false
        changingChannel = true
        currentChannelName = channel.name
        currentStreamUrl = null
        showLoading(channel.name)
        resolveJob?.cancel()
        resolveJob = playerScope.launch {
            try {
                val direct = PlaylistResolver.resolve(channel)
                if (!activityStarted || isFinishing || isDestroyed) return@launch
                if (direct != null && PlaylistResolver.isDirectMediaUrl(direct)) {
                    currentStreamUrl = direct
                    buildPlayer(direct, channel.name)
                } else {
                    showUnavailable(channel.name, "Não foi encontrada uma transmissão disponível para este canal.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                if (activityStarted && !isFinishing && !isDestroyed) {
                    showUnavailable(channel.name, "Não foi possível preparar este canal.")
                }
            } finally {
                if (resolveJob === coroutineContext[Job]) {
                    changingChannel = false
                    resolveJob = null
                }
            }
        }
    }

    private fun buildPlayer(url: String, name: String) {
        val safeUrl = url.trim()
        if (!PlaylistResolver.isDirectMediaUrl(safeUrl) || isFinishing || isDestroyed) {
            showUnavailable(name, "O endereço da transmissão não é válido.")
            return
        }
        try {
            playbackFailed = false
            changingChannel = false
            releasePlayerOnly()
            val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
                .setUserAgent("HavilaTV/1.0 AndroidTV")
            val uri = Uri.parse(safeUrl)
            val mediaItem = MediaItem.Builder().setUri(uri).apply {
                when (detectMimeType(safeUrl)) {
                    MimeTypes.APPLICATION_M3U8 -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    MimeTypes.APPLICATION_MPD -> setMimeType(MimeTypes.APPLICATION_MPD)
                }
            }.build()
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(5_000, 20_000, 1_000, 2_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val newPlayer = ExoPlayer.Builder(this)
                .setLoadControl(loadControl)
                .build()            
                 newPlayer.trackSelectionParameters = newPlayer.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(1280, 720)
                .build()
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (player === newPlayer && playbackState == Player.STATE_READY) {
                        playbackFailed = false
                    }
                }
                override fun onPlayerError(error: PlaybackException) {
                    if (player === newPlayer && !playbackFailed && !isFinishing && !isDestroyed) {
                        val diagnostic = describePlaybackError(error)
                        Log.e("HavilaTVPlayer", "Playback failed | channel=$name | $diagnostic", error)
                        showPlaybackError(name, diagnostic)
                    }
                }
            }
            newPlayer.addListener(listener)
            newPlayer.setMediaSource(createMediaSource(mediaItem, dataSourceFactory))
            newPlayer.playWhenReady = true

            val newPlayerView = PlayerView(this).apply {
                useController = false
                keepScreenOn = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                isFocusable = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                player = newPlayer
            }
            val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
            root.addView(newPlayerView, FrameLayout.LayoutParams(-1, -1))
            player = newPlayer
            playerView = newPlayerView
            playerListener = listener
            setContentView(root)
            enterImmersiveTvMode()
            newPlayer.prepare()
        } catch (_: Throwable) {
            releasePlayerOnly()
            if (!isFinishing && !isDestroyed) showPlaybackError(name)
        }
    }

    private fun detectMimeType(url: String): String? {
        val clean = url.lowercase().substringBefore('?').substringBefore('#')
        return when {
            clean.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            clean.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    private fun createMediaSource(item: MediaItem, factory: DataSource.Factory): MediaSource {
        return when (item.localConfiguration?.mimeType) {
            MimeTypes.APPLICATION_M3U8 -> HlsMediaSource.Factory(factory).createMediaSource(item)
            MimeTypes.APPLICATION_MPD -> DashMediaSource.Factory(factory).createMediaSource(item)
            else -> androidx.media3.exoplayer.source.DefaultMediaSourceFactory(factory).createMediaSource(item)
        }
    }

    private fun showLoading(name: String) {
        releasePlayerOnly()
        showMessage("HAVILA TV\n\n$name\n\nA procurar a transmissão...", false)
    }

    private fun showUnavailable(name: String, reason: String) {
        changingChannel = false
        playbackFailed = true
        showMessage("HAVILA TV\n\n$name\n\n$reason\n\nOK  Tentar novamente\nBACK  Voltar", true)
    }

    private fun describePlaybackError(error: PlaybackException): String {
        var current: Throwable? = error
        var httpCode: Int? = null
        val causes = mutableListOf<String>()
        var depth = 0
        while (current != null && depth < 6) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                httpCode = current.responseCode
            }
            val detail = current.message?.takeIf { it.isNotBlank() }
            causes += current.javaClass.simpleName + (detail?.let { ": $it" } ?: "")
            current = current.cause
            depth++
        }
        val http = httpCode?.let { " | HTTP $it" } ?: ""
        val causeText = causes.take(3).joinToString(" <- ").take(240)
        return "ExoPlayer: ${error.errorCodeName}$http" +
            if (causeText.isNotBlank()) "\nDetalhe: $causeText" else ""
    }

    private fun showPlaybackError(name: String, diagnostic: String? = null) {
        releasePlayerOnly()
        changingChannel = false
        playbackFailed = true
        val detail = diagnostic?.let { "\n\nDiagnóstico: $it" } ?: ""
        showMessage("HAVILA TV\n\n$name\n\nNão foi possível reproduzir este canal.$detail\n\nOK  Tentar novamente\nBACK  Voltar", true)
    }

    private fun showMessage(text: String, focusable: Boolean) {
        val message = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            isFocusable = focusable
            isFocusableInTouchMode = focusable
            if (focusable) post { requestFocus() }
        }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(message, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        enterImmersiveTvMode()
    }

    private fun releasePlayerOnly() {
        val oldPlayer = player
        playerView?.player = null
        playerListener?.let { listener -> oldPlayer?.removeListener(listener) }
        playerListener = null
        playerView = null
        player = null
        oldPlayer?.release()
    }

    private fun enterImmersiveTvMode() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> { finish(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (!changingChannel && !playbackFailed) switchChannel(-1) else if (playbackFailed) finish()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (!changingChannel && !playbackFailed) switchChannel(1) else if (playbackFailed) finish()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (playbackFailed && channelIndex in liveChannels.indices) resolveAndPlay(liveChannels[channelIndex])
                else if (!changingChannel) player?.play()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun switchChannel(direction: Int) {
        if (liveChannels.isEmpty() || changingChannel) return
        var next = if (channelIndex < 0) 0 else channelIndex + direction
        if (next < 0) next = liveChannels.lastIndex
        if (next > liveChannels.lastIndex) next = 0
        channelIndex = next
        resolveAndPlay(liveChannels[next])
    }

    private fun hasPlayableSource(channel: Channel): Boolean =
        channel.streamUrl?.let(PlaylistResolver::isDirectMediaUrl) == true || channel.playlistUrls.isNotEmpty()

    override fun onStart() {
        super.onStart()
        activityStarted = true

        // The first onStart follows the initial channel load started in onCreate.
        // Only subsequent starts need a fresh resolution/player for live playback.
        if (!hasStartedOnce) {
            hasStartedOnce = true
            return
        }
        if (playbackFailed) return

        val index = channelIndex
        if (index in liveChannels.indices) {
            resolveAndPlay(liveChannels[index])
        } else {
            val directUrl = currentStreamUrl
            if (!directUrl.isNullOrBlank() && PlaylistResolver.isDirectMediaUrl(directUrl)) {
                buildPlayer(directUrl, currentChannelName)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        activityStarted = false

        // A live stream should be resolved and opened again when the activity returns.
        resolveJob?.cancel()
        resolveJob = null
        changingChannel = false
        releasePlayerOnly()
    }

    override fun onDestroy() {
        resolveJob?.cancel()
        playerScope.cancel()
        releasePlayerOnly()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroy()
    }
}
