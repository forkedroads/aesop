package com.example.playback

import android.media.MediaPlayer
import android.media.PlaybackParams
import com.example.model.PlaybackSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlaybackState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val sleepTimerMinutesRemaining: Int? = null,
    val errorMessage: String? = null
)

class LocalAudioPlayer(private val scope: CoroutineScope) {

    private var mediaPlayer: MediaPlayer? = null
    private var loadedPath: String? = null
    private var loadedFileLength: Long = -1L
    private var loadedLastModified: Long = -1L
    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun loadFile(file: File, initialSpeed: PlaybackSpeed) {
        if (!file.exists() || file.length() <= 44L) {
            releasePlayerOnly()
            _state.value = AudioPlaybackState(
                isReady = false,
                speed = initialSpeed,
                errorMessage = "Audio file is not saved on this phone yet."
            )
            return
        }
        val length = file.length()
        val modified = file.lastModified()
        if (loadedPath == file.absolutePath &&
            loadedFileLength == length &&
            loadedLastModified == modified &&
            mediaPlayer != null
        ) {
            return
        }

        releasePlayerOnly()
        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    stopTicker()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = duration.coerceAtLeast(0)
                    )
                }
            }
            mediaPlayer = player
            loadedPath = file.absolutePath
            loadedFileLength = length
            loadedLastModified = modified
            applySpeed(player, initialSpeed)
            _state.value = _state.value.copy(
                isReady = true,
                isPlaying = false,
                positionMs = 0,
                durationMs = player.duration.coerceAtLeast(0),
                speed = initialSpeed,
                errorMessage = null
            )
        } catch (e: Exception) {
            releasePlayerOnly()
            _state.value = AudioPlaybackState(
                isReady = false,
                speed = initialSpeed,
                errorMessage = e.localizedMessage ?: "Could not open local audio file."
            )
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.pause()
            stopTicker()
            _state.value = _state.value.copy(
                isPlaying = false,
                positionMs = player.currentPosition.coerceAtLeast(0)
            )
        } else {
            if (player.currentPosition >= player.duration - 250) {
                player.seekTo(0)
            }
            applySpeed(player, _state.value.speed)
            player.start()
            _state.value = _state.value.copy(isPlaying = true)
            startTicker()
        }
    }

    fun replayFromStart() {
        val player = mediaPlayer ?: return
        player.seekTo(0)
        applySpeed(player, _state.value.speed)
        player.start()
        _state.value = _state.value.copy(isPlaying = true, positionMs = 0)
        startTicker()
    }

    fun stop() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        }
        player.seekTo(0)
        stopTicker()
        _state.value = _state.value.copy(isPlaying = false, positionMs = 0)
    }

    fun seekTo(positionMs: Int) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0, player.duration.coerceAtLeast(0))
        player.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun skipBy(deltaMs: Int) {
        val player = mediaPlayer ?: return
        seekTo(player.currentPosition + deltaMs)
    }

    fun setSpeed(speed: PlaybackSpeed) {
        _state.value = _state.value.copy(speed = speed)
        mediaPlayer?.let { applySpeed(it, speed) }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerMinutesRemaining = null)
            return
        }
        _state.value = _state.value.copy(sleepTimerMinutesRemaining = minutes)
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0 && isActive) {
                delay(60_000L)
                remaining--
                _state.value = _state.value.copy(sleepTimerMinutesRemaining = if (remaining > 0) remaining else null)
            }
            if (isActive) {
                mediaPlayer?.let {
                    if (it.isPlaying) {
                        it.pause()
                        stopTicker()
                        _state.value = _state.value.copy(isPlaying = false, sleepTimerMinutesRemaining = null)
                    }
                }
            }
        }
    }

    private fun applySpeed(player: MediaPlayer, speed: PlaybackSpeed) {
        try {
            val wasPlaying = player.isPlaying
            val params = PlaybackParams().setSpeed(speed.rate)
            player.playbackParams = params
            if (!wasPlaying && player.isPlaying) {
                player.pause()
            }
        } catch (_: Exception) {
            // Some devices only allow PlaybackParams when playing
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0),
                        durationMs = player.duration.coerceAtLeast(0)
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun reset() {
        sleepTimerJob?.cancel()
        releasePlayerOnly()
        _state.value = AudioPlaybackState(speed = _state.value.speed)
    }

    private fun releasePlayerOnly() {
        stopTicker()
        mediaPlayer?.release()
        mediaPlayer = null
        loadedPath = null
        loadedFileLength = -1L
        loadedLastModified = -1L
    }

    fun release() {
        sleepTimerJob?.cancel()
        releasePlayerOnly()
    }
}
