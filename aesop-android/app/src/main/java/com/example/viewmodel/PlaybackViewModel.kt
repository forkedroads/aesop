package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirestoreStoryRepository
import com.example.data.LocalStoryStore
import com.example.data.StorySyncCoordinator
import com.example.model.LocalStoryEntry
import com.example.model.PlaybackSpeed
import com.example.model.RoutingStage
import com.example.model.SessionMode
import com.example.model.StoryStatus
import com.example.playback.AudioPlaybackState
import com.example.playback.LocalAudioPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlaybackViewModel(application: Application) : AndroidViewModel(application) {

    private val localStore = LocalStoryStore(application)
    private val firestoreRepo = FirestoreStoryRepository(application)
    private val syncCoordinator = StorySyncCoordinator(application, localStore, firestoreRepo)
    private val audioPlayer = LocalAudioPlayer(viewModelScope)

    private val _storyEntry = MutableStateFlow<LocalStoryEntry?>(null)
    val storyEntry: StateFlow<LocalStoryEntry?> = _storyEntry.asStateFlow()

    val audioState: StateFlow<AudioPlaybackState> = audioPlayer.state

    private val _routingStage = MutableStateFlow(RoutingStage.STORY_SAVED)
    val routingStage: StateFlow<RoutingStage> = _routingStage.asStateFlow()

    private val _isDeleted = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = _isDeleted.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var watchJob: Job? = null
    private var currentStoryId: String? = null

    init {
        viewModelScope.launch {
            audioPlayer.state.collect { audio ->
                val entry = _storyEntry.value
                _routingStage.value = when {
                    audio.isPlaying -> RoutingStage.PLAYING_LOCAL
                    entry?.hasLocalAudio == true -> RoutingStage.NARRATION_READY
                    entry?.record?.status == StoryStatus.TEXT_READY.wireValue -> RoutingStage.NARRATING
                    else -> RoutingStage.STORY_SAVED
                }
            }
        }
    }

    fun loadStory(storyId: String) {
        if (currentStoryId == storyId && watchJob?.isActive == true) {
            if (localStore.hasValidAudio(storyId) && !audioPlayer.state.value.isReady) {
                viewModelScope.launch {
                    val savedSpeed = localStore.currentLocalSettings().playbackSpeed
                    val entry = localStore.readStory(storyId)
                    _storyEntry.value = entry
                    if (entry != null && entry.hasLocalAudio) {
                        audioPlayer.loadFile(localStore.audioFile(storyId), savedSpeed)
                        if (!audioPlayer.state.value.isPlaying) {
                            _routingStage.value = RoutingStage.NARRATION_READY
                        }
                    }
                }
            }
            return
        }
        currentStoryId = storyId
        _isDeleted.value = false
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            val savedSpeed = localStore.currentLocalSettings().playbackSpeed
            localStore.localVersion.collect {
                val entry = localStore.readStory(storyId)
                _storyEntry.value = entry
                if (entry != null && entry.hasLocalAudio) {
                    val file = localStore.audioFile(storyId)
                    audioPlayer.loadFile(file, savedSpeed)
                    if (!audioPlayer.state.value.isPlaying) {
                        _routingStage.value = RoutingStage.NARRATION_READY
                    }
                } else if (entry != null) {
                    _routingStage.value = if (entry.record.status == StoryStatus.TEXT_READY.wireValue) {
                        RoutingStage.NARRATING
                    } else {
                        RoutingStage.STORY_SAVED
                    }
                }
            }
        }
    }

    fun togglePlayPause() = audioPlayer.togglePlayPause()

    fun replay() = audioPlayer.replayFromStart()

    fun stop() = audioPlayer.stop()

    fun seekTo(positionMs: Int) = audioPlayer.seekTo(positionMs)

    fun skipBy(deltaMs: Int) = audioPlayer.skipBy(deltaMs)

    fun setSpeed(speed: PlaybackSpeed, session: SessionMode) {
        audioPlayer.setSpeed(speed)
        viewModelScope.launch {
            val current = localStore.currentLocalSettings()
            syncCoordinator.saveSettings(current.copy(playbackSpeed = speed), session)
        }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        audioPlayer.setSleepTimerMinutes(minutes)
    }

    fun narrateAgain() {
        val storyId = currentStoryId ?: return
        viewModelScope.launch {
            audioPlayer.reset()
            syncCoordinator.retryNarration(storyId)
            _statusMessage.value = "Re-narrating story in the background..."
        }
    }

    fun deleteStory(session: SessionMode) {
        val storyId = currentStoryId ?: return
        viewModelScope.launch {
            audioPlayer.stop()
            val result = syncCoordinator.deleteStory(storyId, session)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not delete story from cloud. Please try again."
            } else {
                _isDeleted.value = true
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        audioPlayer.release()
        super.onCleared()
    }
}
