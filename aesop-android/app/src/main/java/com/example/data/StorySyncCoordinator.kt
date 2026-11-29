package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.LocalStoryEntry
import com.example.model.SessionMode
import com.example.model.StoryRecord
import com.example.model.StorySettings
import com.example.model.StoryStatus
import com.example.work.NarrationWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import java.util.concurrent.ConcurrentHashMap

class StorySyncCoordinator(
    private val context: Context,
    private val localStore: LocalStoryStore,
    private val firestoreRepo: FirestoreStoryRepository
) {

    fun observeLibrary(session: SessionMode): Flow<List<LocalStoryEntry>> {
        return when (session) {
            is SessionMode.Unauthenticated -> flowOf(emptyList())
            is SessionMode.Guest -> {
                localStore.localVersion.combine(flowOf(Unit)) { _, _ ->
                    localStore.listStoriesForScope("guest")
                }
            }
            is SessionMode.GoogleSignedIn -> {
                val uid = session.uid
                val resilientCloudFlow: Flow<List<StoryRecord>?> = firestoreRepo.observeStories(uid)
                    .map<List<StoryRecord>, List<StoryRecord>?> { it }
                    .onEach { rawCloudStories ->
                        if (rawCloudStories != null) {
                            pullCloudStoriesAndHydrateAudio(uid, rawCloudStories)
                        }
                    }
                    .map { stories ->
                        stories?.filterNot { it.id in pendingDeletedIds }
                    }
                    .onStart { emit(null) }
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Cloud story stream unavailable; showing local stories", err)
                        emit(null)
                    }
                combine(
                    resilientCloudFlow,
                    localStore.localVersion
                ) { cloudStories, _ ->
                    val localList = localStore.listStoriesForScope(uid)
                        .filterNot { it.record.id in pendingDeletedIds }
                    if (localList.isNotEmpty() || cloudStories == null) {
                        localList
                    } else {
                        cloudStories.map { story ->
                            val hasAudio = localStore.hasValidAudio(story.id)
                            LocalStoryEntry(
                                record = story,
                                hasLocalAudio = hasAudio,
                                isSyncedToCloud = true,
                                localUpdatedAtMillis = story.createdAt?.toDate()?.time ?: 0L
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun pullCloudStoriesAndHydrateAudio(
        uid: String,
        cloudStories: List<StoryRecord>
    ) {
        val cloudIds = cloudStories.map { it.id }.toSet()
        // Clear pendingDeletedIds once the server snapshot confirms removal
        pendingDeletedIds.removeAll { it !in cloudIds }

        for (cloudStory in cloudStories) {
            if (cloudStory.id in pendingDeletedIds) continue
            val hasAudio = localStore.hasValidAudio(cloudStory.id)
            val existingLocal = localStore.readStory(cloudStory.id)

            val resolvedStatus = when {
                hasAudio -> StoryStatus.READY.wireValue
                existingLocal?.record?.status == StoryStatus.TEXT_READY.wireValue -> StoryStatus.TEXT_READY.wireValue
                else -> StoryStatus.FAILED.wireValue
            }
            val resolvedDuration = if (hasAudio && cloudStory.durationSeconds == 0L) {
                existingLocal?.record?.durationSeconds ?: 0L
            } else {
                cloudStory.durationSeconds
            }
            val syncedRecord = cloudStory.copy(
                status = resolvedStatus,
                durationSeconds = resolvedDuration
            )
            localStore.saveScript(syncedRecord, ownerScope = uid, notify = false)
        }
    }

    suspend fun saveGeneratedStory(
        record: StoryRecord,
        session: SessionMode
    ): Result<StoryRecord> {
        return when (session) {
            is SessionMode.Unauthenticated -> {
                Result.failure(IllegalStateException("Select Guest or Sign in with Google first."))
            }
            is SessionMode.Guest -> {
                val localRecord = record.copy(userId = "")
                localStore.saveScript(localRecord, ownerScope = "guest")
                NarrationWorker.enqueue(context, localRecord.id, forceKeepIfPending = false)
                Result.success(localRecord)
            }
            is SessionMode.GoogleSignedIn -> {
                val cloudRecord = record.copy(userId = session.uid)
                localStore.saveScript(cloudRecord, ownerScope = session.uid)
                val cloudResult = firestoreRepo.upsertStory(cloudRecord)
                NarrationWorker.enqueue(context, cloudRecord.id, forceKeepIfPending = false)
                if (cloudResult.isFailure) {
                    Log.w(TAG, "Cloud upsert failed; story saved locally", cloudResult.exceptionOrNull())
                }
                Result.success(cloudRecord)
            }
        }
    }

    suspend fun migrateGuestStoriesToGoogle(uid: String): Int {
        val guestStories = localStore.listStoriesForScope("guest")
        var migrated = 0
        for (entry in guestStories) {
            val updated = entry.record.copy(userId = uid)
            localStore.saveScript(updated, ownerScope = uid, localTimestampMillis = entry.localUpdatedAtMillis)
            val res = firestoreRepo.upsertStory(updated)
            if (res.isSuccess) migrated++
        }
        return migrated
    }

    suspend fun deleteStory(storyId: String, session: SessionMode): Result<Unit> {
        pendingDeletedIds.add(storyId)
        NarrationWorker.cancel(context, storyId)
        if (session is SessionMode.GoogleSignedIn) {
            val cloudResult = firestoreRepo.deleteStory(storyId)
            if (cloudResult.isFailure) {
                pendingDeletedIds.remove(storyId)
                return cloudResult
            }
            localStore.deleteStory(storyId)
            return Result.success(Unit)
        }
        localStore.deleteStory(storyId)
        pendingDeletedIds.remove(storyId)
        return Result.success(Unit)
    }

    suspend fun retryNarration(storyId: String) {
        localStore.updateLocalStatus(storyId, StoryStatus.TEXT_READY)
        NarrationWorker.enqueue(context, storyId, forceKeepIfPending = false)
    }

    suspend fun loadSettings(session: SessionMode): StorySettings {
        val local = localStore.currentLocalSettings()
        if (session is SessionMode.GoogleSignedIn) {
            val cloud = try {
                firestoreRepo.loadPreferences().getOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (cloud != null) {
                localStore.saveLocalSettings(cloud)
                return cloud
            }
        }
        return local
    }

    suspend fun saveSettings(settings: StorySettings, session: SessionMode) {
        localStore.saveLocalSettings(settings)
        if (session is SessionMode.GoogleSignedIn) {
            firestoreRepo.savePreferences(settings)
        }
    }

    companion object {
        private const val TAG = "StorySyncCoordinator"
        private val pendingDeletedIds = ConcurrentHashMap.newKeySet<String>()
    }
}
