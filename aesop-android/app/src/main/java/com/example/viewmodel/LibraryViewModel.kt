package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.NanoAvailability
import com.example.ai.NanoDiagnostics
import com.example.ai.PhotoDescriber
import com.example.config.ModelConfig
import com.example.config.ModelConfigStore
import com.example.config.PromptLoader
import com.example.data.FirestoreStoryRepository
import com.example.data.LocalStoryStore
import com.example.data.StorySyncCoordinator
import com.example.model.LocalStoryEntry
import com.example.model.SessionMode
import com.example.model.StorySettings
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val localStore = LocalStoryStore(application)
    private val firestoreRepo = FirestoreStoryRepository(application)
    private val syncCoordinator = StorySyncCoordinator(application, localStore, firestoreRepo)
    private val photoDescriber = PhotoDescriber(application)
    private val modelConfigStore = ModelConfigStore(application)
    private val promptLoader = PromptLoader(application)

    private val _sessionFlow = MutableStateFlow<SessionMode>(SessionMode.Unauthenticated)

    val storiesState: StateFlow<UiState<List<LocalStoryEntry>>> = _sessionFlow
        .flatMapLatest { session ->
            syncCoordinator.observeLibrary(session)
                .map<List<LocalStoryEntry>, UiState<List<LocalStoryEntry>>> { list ->
                    UiState.Success(list)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(
                        UiState.Error(
                            firestoreError?.localizedMessage
                                ?: error.localizedMessage
                                ?: "Unable to load saved stories."
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    private val _nanoAvailability = MutableStateFlow<NanoAvailability>(NanoAvailability.Unavailable("Checking Gemini Nano..."))
    val nanoAvailability: StateFlow<NanoAvailability> = _nanoAvailability.asStateFlow()

    private val _isDownloadingNano = MutableStateFlow(false)
    val isDownloadingNano: StateFlow<Boolean> = _isDownloadingNano.asStateFlow()

    private val _nanoDiagnostics = MutableStateFlow<NanoDiagnostics?>(null)
    val nanoDiagnostics: StateFlow<NanoDiagnostics?> = _nanoDiagnostics.asStateFlow()

    private val _selfTestOutput = MutableStateFlow<String?>(null)
    val selfTestOutput: StateFlow<String?> = _selfTestOutput.asStateFlow()

    private val _isRunningSelfTest = MutableStateFlow(false)
    val isRunningSelfTest: StateFlow<Boolean> = _isRunningSelfTest.asStateFlow()

    private val _settings = MutableStateFlow(StorySettings())
    val settings: StateFlow<StorySettings> = _settings.asStateFlow()

    val modelConfig: StateFlow<ModelConfig> = modelConfigStore.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ModelConfig()
    )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    init {
        refreshNanoStatus()
    }

    fun setSession(session: SessionMode) {
        if (_sessionFlow.value != session) {
            _sessionFlow.value = session
            viewModelScope.launch {
                _settings.value = syncCoordinator.loadSettings(session)
            }
        }
    }

    fun refreshNanoStatus() {
        viewModelScope.launch {
            _nanoAvailability.value = photoDescriber.checkAvailability()
            _nanoDiagnostics.value = photoDescriber.collectDiagnostics()
        }
    }

    fun refreshDiagnostics() {
        refreshNanoStatus()
    }

    fun runNanoSelfTest() {
        if (_isRunningSelfTest.value) return
        _isRunningSelfTest.value = true
        _selfTestOutput.value = "Running on-device text self-test..."
        viewModelScope.launch {
            try {
                _selfTestOutput.value = photoDescriber.runTextSelfTest()
                _nanoAvailability.value = photoDescriber.checkAvailability()
                _nanoDiagnostics.value = photoDescriber.collectDiagnostics()
            } finally {
                _isRunningSelfTest.value = false
            }
        }
    }

    fun downloadNanoModel() {
        if (_isDownloadingNano.value) return
        _isDownloadingNano.value = true
        viewModelScope.launch {
            try {
                photoDescriber.downloadModel().collect { status ->
                    _nanoAvailability.value = status
                }
            } finally {
                _isDownloadingNano.value = false
                _nanoDiagnostics.value = photoDescriber.collectDiagnostics()
            }
        }
    }

    fun deleteStory(storyId: String) {
        val session = _sessionFlow.value
        viewModelScope.launch {
            val result = syncCoordinator.deleteStory(storyId, session)
            if (result.isFailure) {
                _actionMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not delete story from cloud. Please try again."
            } else {
                _actionMessage.value = "Story deleted."
            }
        }
    }

    fun retryNarration(storyId: String) {
        viewModelScope.launch {
            syncCoordinator.retryNarration(storyId)
            _actionMessage.value = "Narration queued in the background."
        }
    }

    fun saveSettings(updated: StorySettings) {
        _settings.value = updated
        viewModelScope.launch {
            syncCoordinator.saveSettings(updated, _sessionFlow.value)
        }
    }

    fun saveDebugOverrides(
        cloudStoryModel: String?,
        ttsModel: String?,
        mapsGroundingEnabled: Boolean?
    ) {
        viewModelScope.launch {
            modelConfigStore.setDebugOverrides(cloudStoryModel, ttsModel, mapsGroundingEnabled)
        }
    }

    fun resetDebugOverrides() {
        viewModelScope.launch {
            modelConfigStore.resetDebugOverrides()
        }
    }

    fun loadPromptTemplate(fileName: String): String = promptLoader.loadTemplate(fileName)

    fun savePromptOverride(fileName: String, content: String) {
        promptLoader.saveDebugOverride(fileName, content)
    }

    fun resetPromptOverride(fileName: String) {
        promptLoader.clearDebugOverride(fileName)
    }

    fun hasPromptOverride(fileName: String): Boolean = promptLoader.hasDebugOverride(fileName)

    fun clearActionMessage() {
        _actionMessage.value = null
    }
}
