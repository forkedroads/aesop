package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ParentPreferences
import com.example.model.StoryRecord
import com.example.model.StorySettings
import com.example.model.StoryStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class FirestoreStoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeStories(userId: String): Flow<List<StoryRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/stories"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("stories")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoryRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertStory(story: StoryRecord): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stories/${story.id}"
        return try {
            val uid = requireUserId()
            require(story.id.isNotBlank() && story.id.length <= 128) { "Invalid storyId" }
            val docRef = db.collection("users").document(uid).collection("stories").document(story.id)
            docPath = docRef.path

            val safeTitle = story.title.trim().take(200).ifBlank { "Untitled Story" }
            val safeBody = story.body.trim().take(40000).ifBlank { "Story content" }
            val safeSummary = story.summary.trim().take(600)
            val safeChapters = story.chapters.take(10).map { it.take(4000) }
            val safeDescriptions = story.approvedDescriptions.take(5).map { it.take(4000) }
            val safePlaces = story.placeNames.take(5).map { it.take(4000) }
            val safeSent = story.sentItems.take(20).map { it.take(4000) }
            val safeNeverSent = story.neverSentItems.take(20).map { it.take(4000) }
            val safePhotoCount = story.photoCount.coerceIn(1L, 5L)
            val safeDuration = story.durationSeconds.coerceIn(0L, 1800L)

            withTimeout(10_000L) {
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    docRef.update(
                        mapOf(
                            "title" to safeTitle,
                            "body" to safeBody,
                            "summary" to safeSummary,
                            "chapters" to safeChapters,
                            "approvedDescriptions" to safeDescriptions,
                            "placeNames" to safePlaces,
                            "ageBand" to story.ageBand,
                            "tone" to story.tone,
                            "length" to story.length,
                            "voice" to story.voice.take(60),
                            "accent" to story.accent,
                            "status" to story.status,
                            "sentItems" to safeSent,
                            "neverSentItems" to safeNeverSent,
                            "mapsGroundingUsed" to story.mapsGroundingUsed,
                            "photoCount" to safePhotoCount,
                            "durationSeconds" to safeDuration,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    // Never include @DocumentId "id" in the payload map
                    val payload = mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "body" to safeBody,
                        "summary" to safeSummary,
                        "chapters" to safeChapters,
                        "approvedDescriptions" to safeDescriptions,
                        "placeNames" to safePlaces,
                        "ageBand" to story.ageBand,
                        "tone" to story.tone,
                        "length" to story.length,
                        "voice" to story.voice.take(60),
                        "accent" to story.accent,
                        "status" to story.status,
                        "sentItems" to safeSent,
                        "neverSentItems" to safeNeverSent,
                        "mapsGroundingUsed" to story.mapsGroundingUsed,
                        "photoCount" to safePhotoCount,
                        "durationSeconds" to safeDuration,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(payload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStoryNarrationState(
        storyId: String,
        status: StoryStatus,
        durationSeconds: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stories/$storyId"
        return try {
            val uid = requireUserId()
            require(storyId.isNotBlank()) { "storyId must not be blank" }
            val docRef = db.collection("users").document(uid).collection("stories").document(storyId)
            docPath = docRef.path
            withTimeout(10_000L) {
                docRef.update(
                    mapOf(
                        "status" to status.wireValue,
                        "durationSeconds" to durationSeconds.coerceIn(0L, 1800L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/stories/$storyId"
        return try {
            val uid = requireUserId()
            require(storyId.isNotBlank()) { "storyId must not be blank" }
            val docRef = db.collection("users").document(uid).collection("stories").document(storyId)
            docPath = docRef.path

            withTimeout(10_000L) {
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadPreferences(): Result<StorySettings?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/default"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("default")
            docPath = docRef.path
            val snap = docRef.get().await()
            val prefs = snap.toObject(
                ParentPreferences::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(prefs?.toStorySettings())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreferences(settings: StorySettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/default"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("default")
            docPath = docRef.path
            withTimeout(10_000L) {
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    docRef.update(
                        mapOf(
                            "ageBand" to settings.ageBand.wireValue,
                            "tone" to settings.tone.name,
                            "length" to settings.length.name,
                            "voice" to settings.voice.apiName.take(60),
                            "accent" to settings.accent.name,
                            "playbackSpeed" to settings.playbackSpeed.name,
                            "includeMonthYear" to settings.includeMonthYear,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "ageBand" to settings.ageBand.wireValue,
                            "tone" to settings.tone.name,
                            "length" to settings.length.name,
                            "voice" to settings.voice.apiName.take(60),
                            "accent" to settings.accent.name,
                            "playbackSpeed" to settings.playbackSpeed.name,
                            "includeMonthYear" to settings.includeMonthYear,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
