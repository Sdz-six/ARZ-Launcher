package com.monettv.launcher.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ArzMediaListenerService : NotificationListenerService() {

    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var lastHomeBounceMs = 0L
    private var receiverRegistered = false

    @Suppress("DEPRECATION")
    private val homeKeyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_CLOSE_SYSTEM_DIALOGS) return
            val reason = intent.getStringExtra("reason") ?: return
            if (reason == "homekey" || reason == "dream") {
                bringArzHomeToFront()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerHomeKeyGuard()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerHomeKeyGuard()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(homeKeyReceiver) }
            receiverRegistered = false
        }
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun registerHomeKeyGuard() {
        if (receiverRegistered) return
        runCatching {
            val filter = android.content.IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                homeKeyReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun bringArzHomeToFront() {
        val now = SystemClock.uptimeMillis()
        if (now - lastHomeBounceMs < 350L) return
        lastHomeBounceMs = now

        val launch = Runnable {
            val intent = Intent(this, com.monettv.launcher.MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            runCatching { startActivity(intent) }
        }
        // Launch immediately and re-assert briefly after in case stock launcher launches right after homekey
        mainHandler.removeCallbacksAndMessages(null)
        launch.run()
        mainHandler.postDelayed(launch, 160L)
        mainHandler.postDelayed(launch, 380L)
    }
}

data class NowPlayingState(
    val hasPermission: Boolean = false,
    val isActive: Boolean = false,
    val isSystemMusicPlaying: Boolean = false,
    val isPlaying: Boolean = false,
    val canSeek: Boolean = true,
    val title: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val packageName: String = ""
)

class NowPlayingTracker(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    private val componentName = ComponentName(context, ArzMediaListenerService::class.java)
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var activeController: MediaController? = null
    private var tickJob: Job? = null
    private var refreshJob: Job? = null
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            updateFromController()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            updateFromController()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers ?: emptyList())
    }

    fun start() {
        refresh()
        runCatching {
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, componentName)
        }
        tickJob?.cancel()
        tickJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val before = _state.value
                delay(if (before.isPlaying) 1_000L else 5_000L)
                val current = _state.value
                val musicNow = isSystemMusicActive()
                val grantedNow = hasNotificationAccess()

                if (!current.hasPermission && grantedNow) {
                    runCatching {
                        mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, componentName)
                    }
                    refresh()
                    continue
                }

                if (current.hasPermission && current.isActive && current.isPlaying && current.durationMs > 0L) {
                    val controller = activeController
                    val pb = controller?.playbackState
                    if (pb != null) {
                        val elapsed = SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime
                        val livePos = (pb.position + (elapsed * pb.playbackSpeed).toLong())
                            .coerceIn(0L, current.durationMs)
                        _state.value = current.copy(positionMs = livePos, isSystemMusicPlaying = musicNow)
                    }
                } else if (current.isSystemMusicPlaying != musicNow) {
                    _state.value = current.copy(isSystemMusicPlaying = musicNow)
                }
            }
        }
    }

    private fun scaleAlbumArt(src: Bitmap?): Bitmap? {
        if (src == null || src.isRecycled) return null
        val maxSide = 160
        if (src.width <= maxSide && src.height <= maxSide) return src
        val scale = minOf(maxSide.toFloat() / src.width, maxSide.toFloat() / src.height)
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(src, w, h, true) }.getOrDefault(src)
    }

    private fun isSystemMusicActive(): Boolean =
        runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)

    fun stop() {
        refreshJob?.cancel()
        refreshJob = null
        tickJob?.cancel()
        tickJob = null
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch(Dispatchers.IO) {
            val granted = hasNotificationAccess()
            val musicNow = isSystemMusicActive()
            if (!granted) {
                _state.value = NowPlayingState(
                    hasPermission = false,
                    isSystemMusicPlaying = musicNow
                )
                return@launch
            }
            val controllers = runCatching {
                mediaSessionManager?.getActiveSessions(componentName)
            }.getOrNull() ?: emptyList()
            bindBestController(controllers)
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        val chosen = controllers.firstOrNull {
            val st = it.playbackState?.state
            st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PAUSED
        } ?: controllers.firstOrNull {
            it.metadata != null
        } ?: controllers.firstOrNull()

        activeController = chosen
        if (chosen != null) {
            runCatching { chosen.registerCallback(controllerCallback, mainHandler) }
        }
        updateFromController()
    }

    private fun resolveActiveController(): MediaController? {
        if (hasNotificationAccess()) {
            val controllers = runCatching {
                mediaSessionManager?.getActiveSessions(componentName)
            }.getOrNull().orEmpty()
            if (controllers.isNotEmpty()) {
                val best = controllers.firstOrNull {
                    val st = it.playbackState?.state
                    st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                } ?: controllers.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PAUSED
                } ?: controllers.firstOrNull()
                if (best != null && best.sessionToken != activeController?.sessionToken) {
                    bindBestController(controllers)
                }
            }
        }
        return activeController
    }

    private fun updateFromController() {
        val granted = hasNotificationAccess()
        val musicNow = isSystemMusicActive()
        val ctrl = activeController
        if (!granted || ctrl == null) {
            _state.value = NowPlayingState(
                hasPermission = granted,
                isSystemMusicPlaying = musicNow
            )
            return
        }
        val meta = runCatching { ctrl.metadata }.getOrNull()
        val pb = runCatching { ctrl.playbackState }.getOrNull()
        val title = meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val art = scaleAlbumArt(rawArt)
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = pb?.position?.coerceAtLeast(0L) ?: 0L
        val pbState = pb?.state ?: PlaybackState.STATE_NONE
        val playing = pbState == PlaybackState.STATE_PLAYING || pbState == PlaybackState.STATE_BUFFERING
        val activeSession = pbState == PlaybackState.STATE_PLAYING ||
            pbState == PlaybackState.STATE_BUFFERING ||
            pbState == PlaybackState.STATE_PAUSED ||
            (title.isNotBlank() && pbState != PlaybackState.STATE_STOPPED && pbState != PlaybackState.STATE_ERROR)
        val actions = pb?.actions ?: 0L
        val canSeek = actions == 0L || (actions and PlaybackState.ACTION_SEEK_TO) != 0L

        _state.value = NowPlayingState(
            hasPermission = true,
            isActive = activeSession,
            isSystemMusicPlaying = musicNow,
            isPlaying = playing,
            canSeek = canSeek,
            title = title.ifBlank { "Media Diputar" },
            artist = artist,
            albumArt = art,
            positionMs = if (duration > 0L) pos.coerceAtMost(duration) else pos,
            durationMs = duration.coerceAtLeast(0L),
            packageName = ctrl.packageName
        )
    }

    fun playPause() {
        val ctrl = resolveActiveController()
        if (ctrl != null) {
            val pbState = ctrl.playbackState?.state ?: PlaybackState.STATE_NONE
            val playing = pbState == PlaybackState.STATE_PLAYING || pbState == PlaybackState.STATE_BUFFERING
            val actions = ctrl.playbackState?.actions ?: 0L
            val supportsPlayPause = actions == 0L ||
                (actions and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE)) != 0L
            if (supportsPlayPause) {
                runCatching {
                    if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
                }
            } else {
                sendMediaButton(ctrl, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            }
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        scope.launch(Dispatchers.Main) {
            delay(220L)
            updateFromController()
        }
    }

    fun next() {
        val ctrl = resolveActiveController()
        if (ctrl != null) {
            val actions = ctrl.playbackState?.actions ?: 0L
            if (actions == 0L || (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L) {
                runCatching { ctrl.transportControls.skipToNext() }
            } else {
                sendMediaButton(ctrl, KeyEvent.KEYCODE_MEDIA_NEXT)
            }
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
        scope.launch(Dispatchers.Main) {
            delay(250L)
            updateFromController()
        }
    }

    fun previous() {
        val ctrl = resolveActiveController()
        if (ctrl != null) {
            val actions = ctrl.playbackState?.actions ?: 0L
            if (actions == 0L || (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L) {
                runCatching { ctrl.transportControls.skipToPrevious() }
            } else {
                sendMediaButton(ctrl, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        scope.launch(Dispatchers.Main) {
            delay(250L)
            updateFromController()
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = resolveActiveController() ?: return
        val dur = _state.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        ctrl.transportControls.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    private fun sendMediaButton(ctrl: MediaController, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        val handled = runCatching {
            ctrl.dispatchMediaButtonEvent(down) && ctrl.dispatchMediaButtonEvent(up)
        }.getOrDefault(false)
        if (!handled) {
            dispatchMediaKey(keyCode)
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        audioManager?.dispatchMediaKeyEvent(down)
        audioManager?.dispatchMediaKeyEvent(up)
    }

    fun hasNotificationAccess(): Boolean = runCatching {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return@runCatching false
        flat.contains(context.packageName)
    }.getOrDefault(false)

    fun openNotificationAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
