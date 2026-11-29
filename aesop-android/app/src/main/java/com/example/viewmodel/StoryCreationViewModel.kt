package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.OnDeviceDescribeResult
import com.example.ai.PhotoDescriber
import com.example.ai.StoryGenerator
import com.example.config.ModelConfigStore
import com.example.config.PromptLoader
import com.example.data.FirestoreStoryRepository
import com.example.data.LocalStoryStore
import com.example.data.StorySyncCoordinator
import com.example.model.DescriptionStatus
import com.example.model.PhotoDraft
import com.example.model.RoutingStage
import com.example.model.SessionMode
import com.example.model.StoryRecord
import com.example.model.StorySettings
import com.example.model.StoryStatus
import com.example.privacy.LocalExifReader
import com.example.privacy.LocalPiiScrubber
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class StoryCreationState(
    val photos: List<PhotoDraft> = emptyList(),
    val routingStage: RoutingStage = RoutingStage.IDLE,
    val isDescribing: Boolean = false,
    val currentDescribeIndex: Int = 0,
    val isGenerating: Boolean = false,
    val generationError: String? = null,
    val validationMessage: String? = null,
    val settings: StorySettings = StorySettings(),
    val createdStoryId: String? = null,
    val hasNavigatedToCreatedStory: Boolean = false
) {
    val allPhotosReadyForApproval: Boolean
        get() = photos.size in 3..5 &&
            photos.all {
                (it.status == DescriptionStatus.COMPLETED || it.status == DescriptionStatus.MANUAL) &&
                    it.what.isNotBlank()
            }
}

class StoryCreationViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application
    private val localStore = LocalStoryStore(application)
    private val firestoreRepo = FirestoreStoryRepository(application)
    private val syncCoordinator = StorySyncCoordinator(application, localStore, firestoreRepo)
    private val photoDescriber = PhotoDescriber(application)
    private val promptLoader = PromptLoader(application)
    private val modelConfigStore = ModelConfigStore(application)
    private val storyGenerator = StoryGenerator(application, promptLoader)

    private val _state = MutableStateFlow(StoryCreationState())
    val state: StateFlow<StoryCreationState> = _state.asStateFlow()

    private var describeJob: Job? = null
    private var generateJob: Job? = null

    fun loadInitialSettings(session: SessionMode) {
        viewModelScope.launch {
            val loaded = syncCoordinator.loadSettings(session)
            _state.value = _state.value.copy(settings = loaded)
        }
    }

    fun onPhotosPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val currentUris = _state.value.photos.map { it.localUri }
            val merged = (currentUris + uris)
                .distinctBy { it.toString() }
                .take(5)

            val note = if (currentUris.size + uris.size > 5) {
                "Maximum 5 photos per story. Kept the first 5."
            } else {
                null
            }

            val drafts = withContext(Dispatchers.IO) {
                merged.mapIndexed { idx, uri ->
                    val existing = _state.value.photos.firstOrNull { it.localUri == uri }
                    if (existing != null) {
                        existing.copy(pickedIndex = idx)
                    } else {
                        val exif = LocalExifReader.readOnDevice(context, uri)
                        PhotoDraft(
                            id = UUID.randomUUID().toString(),
                            localUri = uri,
                            pickedIndex = idx,
                            captureTimeMillis = exif.captureTimeMillis,
                            dayLevelDate = exif.dayLevelDate,
                            coarseLatLng = exif.coarseLatLng
                        )
                    }
                }.sortedWith(
                    compareBy<PhotoDraft>(
                        { it.captureTimeMillis == null },
                        { it.captureTimeMillis ?: Long.MAX_VALUE },
                        { it.pickedIndex }
                    )
                )
            }

            _state.value = _state.value.copy(
                photos = drafts,
                validationMessage = note,
                generationError = null
            )
        }
    }

    fun removePhoto(photoId: String) {
        val updated = _state.value.photos.filterNot { it.id == photoId }
        _state.value = _state.value.copy(
            photos = updated,
            validationMessage = null
        )
    }

    fun movePhoto(fromIndex: Int, toIndex: Int) {
        val list = _state.value.photos.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _state.value = _state.value.copy(photos = list)
    }

    fun validatePhotoCountForDescribe(): Boolean {
        val count = _state.value.photos.size
        return if (count < 3) {
            _state.value = _state.value.copy(
                validationMessage = "Pick at least 3 photos (up to 5) to build a story."
            )
            false
        } else {
            _state.value = _state.value.copy(validationMessage = null)
            true
        }
    }

    fun clearValidation() {
        _state.value = _state.value.copy(validationMessage = null)
    }

    fun startOnDeviceDescriptions(forceAll: Boolean = false) {
        describeJob?.cancel()
        describeJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isDescribing = true,
                routingStage = RoutingStage.DESCRIBING_ON_DEVICE,
                generationError = null
            )

            val snapshot = _state.value.photos
            for (index in snapshot.indices) {
                val photo = _state.value.photos.getOrNull(index) ?: continue
                if (!forceAll &&
                    (photo.status == DescriptionStatus.COMPLETED || photo.status == DescriptionStatus.MANUAL)
                ) {
                    continue
                }
                _state.value = _state.value.copy(currentDescribeIndex = index)
                updatePhoto(photo.id) {
                    it.copy(status = DescriptionStatus.DESCRIBING, errorDetail = null)
                }

                when (val result = photoDescriber.describeOne(photo.localUri)) {
                    is OnDeviceDescribeResult.Success -> {
                        updatePhoto(photo.id) {
                            it.copy(
                                what = result.what,
                                who = result.who,
                                setting = result.setting,
                                mood = result.mood,
                                visibleText = result.visibleText,
                                keywords = result.keywords,
                                piiScrubNotes = result.scrubNotes,
                                status = DescriptionStatus.COMPLETED,
                                errorDetail = null
                            )
                        }
                    }
                    is OnDeviceDescribeResult.Unavailable -> {
                        updatePhoto(photo.id) {
                            it.copy(
                                status = DescriptionStatus.UNAVAILABLE,
                                errorDetail = result.message
                            )
                        }
                    }
                    is OnDeviceDescribeResult.Refused -> {
                        updatePhoto(photo.id) {
                            it.copy(
                                status = DescriptionStatus.REFUSED,
                                errorDetail = result.message
                            )
                        }
                    }
                    is OnDeviceDescribeResult.Failed -> {
                        updatePhoto(photo.id) {
                            it.copy(
                                status = DescriptionStatus.UNAVAILABLE,
                                errorDetail = result.message
                            )
                        }
                    }
                }
            }

            val allDone = _state.value.allPhotosReadyForApproval
            _state.value = _state.value.copy(
                isDescribing = false,
                routingStage = if (allDone) RoutingStage.READY_FOR_REVIEW else RoutingStage.DESCRIBING_ON_DEVICE
            )
        }
    }

    fun retrySinglePhoto(photoId: String) {
        viewModelScope.launch {
            val photo = _state.value.photos.firstOrNull { it.id == photoId } ?: return@launch
            _state.value = _state.value.copy(
                isDescribing = true,
                routingStage = RoutingStage.DESCRIBING_ON_DEVICE
            )
            updatePhoto(photoId) { it.copy(status = DescriptionStatus.DESCRIBING, errorDetail = null) }

            when (val result = photoDescriber.describeOne(photo.localUri)) {
                is OnDeviceDescribeResult.Success -> {
                    updatePhoto(photoId) {
                        it.copy(
                            what = result.what,
                            who = result.who,
                            setting = result.setting,
                            mood = result.mood,
                            visibleText = result.visibleText,
                            keywords = result.keywords,
                            piiScrubNotes = result.scrubNotes,
                            status = DescriptionStatus.COMPLETED,
                            errorDetail = null
                        )
                    }
                }
                is OnDeviceDescribeResult.Unavailable -> {
                    updatePhoto(photoId) {
                        it.copy(status = DescriptionStatus.UNAVAILABLE, errorDetail = result.message)
                    }
                }
                is OnDeviceDescribeResult.Refused -> {
                    updatePhoto(photoId) {
                        it.copy(status = DescriptionStatus.REFUSED, errorDetail = result.message)
                    }
                }
                is OnDeviceDescribeResult.Failed -> {
                    updatePhoto(photoId) {
                        it.copy(status = DescriptionStatus.UNAVAILABLE, errorDetail = result.message)
                    }
                }
            }

            _state.value = _state.value.copy(
                isDescribing = false,
                routingStage = if (_state.value.allPhotosReadyForApproval) {
                    RoutingStage.READY_FOR_REVIEW
                } else {
                    RoutingStage.DESCRIBING_ON_DEVICE
                }
            )
        }
    }

    fun saveManualDescription(
        photoId: String,
        what: String,
        who: String,
        setting: String,
        mood: String,
        visibleText: String
    ) {
        val scrubWhat = LocalPiiScrubber.scrub(what)
        val scrubWho = LocalPiiScrubber.scrubGenericWho(who)
        val scrubSetting = LocalPiiScrubber.scrub(setting)
        val scrubMood = LocalPiiScrubber.scrub(mood)
        val scrubVisible = LocalPiiScrubber.scrub(visibleText)

        val allScrubbed = (
            scrubWhat.removedTags +
                scrubWho.removedTags +
                scrubSetting.removedTags +
                scrubMood.removedTags +
                scrubVisible.removedTags
            ).distinct()

        val keywords = buildList {
            scrubWhat.cleanedText.split(" ").filter { it.length > 3 }.take(2).forEach { add(it.trim(',', '.')) }
            scrubMood.cleanedText.takeIf { it.isNotBlank() }?.let { add(it) }
            scrubSetting.cleanedText.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct().take(4)

        updatePhoto(photoId) {
            it.copy(
                what = scrubWhat.cleanedText.ifBlank { "A cozy family moment" },
                who = scrubWho.cleanedText,
                setting = scrubSetting.cleanedText.ifBlank { "A warm everyday scene" },
                mood = scrubMood.cleanedText.ifBlank { "Warm" },
                visibleText = scrubVisible.cleanedText,
                keywords = keywords,
                piiScrubNotes = allScrubbed,
                status = DescriptionStatus.MANUAL,
                errorDetail = null
            )
        }
        if (_state.value.allPhotosReadyForApproval) {
            _state.value = _state.value.copy(routingStage = RoutingStage.READY_FOR_REVIEW)
        }
    }

    fun skipPhoto(photoId: String) {
        if (_state.value.photos.size <= 3) {
            _state.value = _state.value.copy(
                validationMessage = "At least 3 photos are needed for a story. Edit or retry instead."
            )
            return
        }
        val remaining = _state.value.photos.filterNot { it.id == photoId }
        _state.value = _state.value.copy(
            photos = remaining,
            validationMessage = null,
            routingStage = if (remaining.all {
                    it.status == DescriptionStatus.COMPLETED || it.status == DescriptionStatus.MANUAL
                }
            ) RoutingStage.READY_FOR_REVIEW else _state.value.routingStage
        )
    }

    fun updatePhotoReviewFields(
        photoId: String,
        what: String? = null,
        who: String? = null,
        setting: String? = null,
        mood: String? = null,
        visibleText: String? = null,
        placeName: String? = null,
        placeNote: String? = null
    ) {
        updatePhoto(photoId) { photo ->
            photo.copy(
                what = what ?: photo.what,
                who = who ?: photo.who,
                setting = setting ?: photo.setting,
                mood = mood ?: photo.mood,
                visibleText = visibleText ?: photo.visibleText,
                placeName = placeName ?: photo.placeName,
                placeNote = placeNote ?: photo.placeNote
            )
        }
    }

    fun togglePhotoExpanded(photoId: String) {
        updatePhoto(photoId) { it.copy(isExpanded = !it.isExpanded) }
    }

    fun setAllExpanded(expanded: Boolean) {
        _state.value = _state.value.copy(
            photos = _state.value.photos.map { it.copy(isExpanded = expanded) }
        )
    }

    fun updateSettings(updated: StorySettings, session: SessionMode) {
        _state.value = _state.value.copy(settings = updated)
        viewModelScope.launch {
            syncCoordinator.saveSettings(updated, session)
        }
    }

    fun markReadyForReview() {
        _state.value = _state.value.copy(routingStage = RoutingStage.READY_FOR_REVIEW)
    }

    // SOLE cloud story entry point: only invoked after parent taps "Make My Story" on ReviewScreen.
    fun approveAndGenerateStory(session: SessionMode) {
        val snapshot = _state.value
        if (!snapshot.allPhotosReadyForApproval) {
            _state.value = snapshot.copy(
                generationError = "Complete or edit all photo scenes (3–5 photos) before making your story."
            )
            return
        }
        generateJob?.cancel()
        generateJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isGenerating = true,
                generationError = null,
                routingStage = RoutingStage.WRITING_IN_CLOUD,
                hasNavigatedToCreatedStory = false
            )
            try {
                val config = modelConfigStore.currentConfig()
                val approvedPhotos = _state.value.photos
                val settings = _state.value.settings

                val generated = storyGenerator.generateStory(
                    approvedPhotos = approvedPhotos,
                    settings = settings,
                    config = config
                )

                val sentItems = buildList {
                    approvedPhotos.forEachIndexed { idx, p ->
                        add("Scene ${idx + 1}: ${p.what.trim()} (${p.setting.trim()})")
                        val cleanPlace = p.placeName.trim().ifBlank { "unknown" }
                        if (!cleanPlace.equals("unknown", ignoreCase = true)) {
                            add("Place name ${idx + 1}: $cleanPlace")
                        }
                        if (generated.mapsGroundingUsed && p.coarseLatLng != null) {
                            add("Coarse location (~110m): ${p.coarseLatLng.formatted()}")
                        }
                    }
                    if (settings.includeMonthYear) {
                        val months = approvedPhotos.mapNotNull { it.dayLevelDate }.distinct()
                        if (months.isNotEmpty()) {
                            add("Month/Year: ${months.joinToString(", ")}")
                        }
                    }
                    add("Story preferences: ${settings.ageBand.label}, ${settings.tone.label}, ${settings.length.label}")
                }

                val neverSentItems = listOf(
                    "Original photos or image bytes",
                    "Exact GPS latitude & longitude",
                    "Exact capture time or EXIF camera metadata",
                    "Redacted names, phone numbers, emails & license plates"
                )

                val storyId = UUID.randomUUID().toString()
                val record = StoryRecord(
                    id = storyId,
                    userId = (session as? SessionMode.GoogleSignedIn)?.uid.orEmpty(),
                    title = generated.title,
                    body = generated.body,
                    summary = generated.summary,
                    chapters = generated.chapters,
                    approvedDescriptions = approvedPhotos.map {
                        it.formattedApprovalText(settings.includeMonthYear)
                    },
                    placeNames = approvedPhotos.map {
                        it.placeName.trim().ifBlank { "unknown" }
                    },
                    ageBand = settings.ageBand.wireValue,
                    tone = settings.tone.name,
                    length = settings.length.name,
                    voice = settings.voice.apiName,
                    accent = settings.accent.name,
                    status = StoryStatus.TEXT_READY.wireValue,
                    sentItems = sentItems,
                    neverSentItems = neverSentItems,
                    mapsGroundingUsed = generated.mapsGroundingUsed,
                    photoCount = approvedPhotos.size.toLong(),
                    durationSeconds = 0L
                )

                val saveResult = syncCoordinator.saveGeneratedStory(record, session)
                if (saveResult.isFailure) {
                    throw saveResult.exceptionOrNull()
                        ?: IllegalStateException("Could not save generated story.")
                }

                _state.value = _state.value.copy(
                    isGenerating = false,
                    routingStage = RoutingStage.NARRATING,
                    createdStoryId = storyId,
                    hasNavigatedToCreatedStory = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isGenerating = false,
                    generationError = e.localizedMessage ?: "Cloud story creation failed. Your photos never left your phone."
                )
            }
        }
    }

    fun markCreatedStoryNavigated() {
        _state.value = _state.value.copy(hasNavigatedToCreatedStory = true)
    }

    fun resetSession() {
        describeJob?.cancel()
        generateJob?.cancel()
        val currentSettings = _state.value.settings
        _state.value = StoryCreationState(settings = currentSettings)
    }

    private fun updatePhoto(photoId: String, transform: (PhotoDraft) -> PhotoDraft) {
        _state.value = _state.value.copy(
            photos = _state.value.photos.map { if (it.id == photoId) transform(it) else it }
        )
    }
}
