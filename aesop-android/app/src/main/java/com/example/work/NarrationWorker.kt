package com.example.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.ai.NarrationGenerator
import com.example.ai.ensureAppCheckConfigured
import com.example.config.ModelConfigStore
import com.example.config.PromptLoader
import com.example.data.FirestoreStoryRepository
import com.example.data.LocalStoryStore
import com.example.model.AgeBand
import com.example.model.StoryAccent
import com.example.model.StoryStatus
import com.example.model.StoryTone
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException

class NarrationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val storyId = inputData.getString(KEY_STORY_ID) ?: return Result.failure()
        val localStore = LocalStoryStore(applicationContext)
        val entry = localStore.readStory(storyId) ?: return Result.failure()
        val record = entry.record

        ensureAppCheckConfigured(applicationContext)
        val configStore = ModelConfigStore(applicationContext)
        val config = configStore.currentConfig()
        val narrationGenerator = NarrationGenerator(applicationContext, PromptLoader(applicationContext))

        return try {
            localStore.updateLocalStatus(storyId, StoryStatus.TEXT_READY)
            val result = narrationGenerator.generateWavToFile(
                storyTitle = record.title,
                storyBody = record.body,
                ageBand = AgeBand.fromWire(record.ageBand),
                tone = StoryTone.fromWire(record.tone),
                voiceName = record.voice,
                accent = StoryAccent.fromWire(record.accent),
                config = config,
                outputFile = localStore.audioFile(storyId)
            )
            localStore.updateLocalStatus(
                storyId = storyId,
                status = StoryStatus.READY,
                durationSeconds = result.durationSeconds.toLong()
            )
            if (Firebase.auth.currentUser != null && record.userId == Firebase.auth.currentUser?.uid) {
                val repo = FirestoreStoryRepository(applicationContext)
                repo.updateStoryNarrationState(
                    storyId = storyId,
                    status = StoryStatus.READY,
                    durationSeconds = result.durationSeconds.toLong()
                )
            }
            postReadyNotification(record.title, storyId)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background narration failed for $storyId", e)
            localStore.updateLocalStatus(storyId, StoryStatus.FAILED)
            if (Firebase.auth.currentUser != null && record.userId == Firebase.auth.currentUser?.uid) {
                FirestoreStoryRepository(applicationContext).updateStoryNarrationState(
                    storyId = storyId,
                    status = StoryStatus.FAILED,
                    durationSeconds = 0L
                )
            }
            Result.failure()
        }
    }

    private fun postReadyNotification(storyTitle: String, storyId: String) {
        val channelId = applicationContext.getString(R.string.notification_channel_id)
        val channelName = applicationContext.getString(R.string.notification_channel_name)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when your story narration audio is ready to play."
            }
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_STORY_ID, storyId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            storyId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Your story is ready to listen")
            .setContentText("\"$storyTitle\" has finished narrating and is saved on your phone.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(storyId.hashCode(), notification)
    }

    companion object {
        private const val TAG = "NarrationWorker"
        const val KEY_STORY_ID = "story_id"
        const val EXTRA_STORY_ID = "extra_story_id"

        private fun workName(storyId: String) = "narration_$storyId"

        fun enqueue(context: Context, storyId: String, forceKeepIfPending: Boolean) {
            val request = OneTimeWorkRequestBuilder<NarrationWorker>()
                .setInputData(workDataOf(KEY_STORY_ID to storyId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .addTag(workName(storyId))
                .build()

            val policy = if (forceKeepIfPending) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
            WorkManager.getInstance(context).enqueueUniqueWork(
                workName(storyId),
                policy,
                request
            )
        }

        fun cancel(context: Context, storyId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(storyId))
        }
    }
}
