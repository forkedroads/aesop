package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.model.SessionMode
import com.example.ui.components.AdaptiveAppScaffold
import com.example.ui.components.AppTab
import com.example.ui.components.NanoDiagnosticsDialog
import com.example.ui.screens.BedtimeTabScreen
import com.example.ui.screens.DebugConfigDialog
import com.example.ui.screens.DescribingScreen
import com.example.ui.screens.GeneratingScreen
import com.example.ui.screens.HomeLibraryScreen
import com.example.ui.screens.PickerScreen
import com.example.ui.screens.PlaybackScreen
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.PhotoStoryTheme
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.PlaybackViewModel
import com.example.viewmodel.SessionViewModel
import com.example.viewmodel.StoryCreationViewModel
import com.example.work.NarrationWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object Routes {
    const val HOME = "home"
    const val PICKER = "picker"
    const val DESCRIBING = "describing"
    const val REVIEW = "review"
    const val GENERATING = "generating"
    const val PLAYBACK = "playback/{storyId}"
    const val BEDTIME = "bedtime"

    fun playback(storyId: String) = "playback/$storyId"
}

class MainActivity : ComponentActivity() {

    private val pendingDeepLinkStoryId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check before any Firebase AI Logic / Firestore calls
        configureAppCheck(this, intent)
        pendingDeepLinkStoryId.value = intent?.getStringExtra(NarrationWorker.EXTRA_STORY_ID)

        enableEdgeToEdge()
        setContent {
            PhotoStoryTheme {
                val deepLinkStoryId by pendingDeepLinkStoryId.asStateFlow().collectAsStateWithLifecycle()
                PhotoStoryApp(
                    deepLinkStoryId = deepLinkStoryId,
                    onConsumeDeepLink = { pendingDeepLinkStoryId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
        val storyId = intent.getStringExtra(NarrationWorker.EXTRA_STORY_ID)
        if (!storyId.isNullOrBlank()) {
            pendingDeepLinkStoryId.value = storyId
        }
    }
}

@Composable
fun PhotoStoryApp(
    deepLinkStoryId: String?,
    onConsumeDeepLink: () -> Unit,
    sessionViewModel: SessionViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
    creationViewModel: StoryCreationViewModel = viewModel(),
    playbackViewModel: PlaybackViewModel = viewModel()
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val sessionMode by sessionViewModel.sessionMode.collectAsStateWithLifecycle()
    val authBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
    val authError by sessionViewModel.authError.collectAsStateWithLifecycle()
    val guestStoryCount by sessionViewModel.guestStoryCount.collectAsStateWithLifecycle()
    val migrationMessage by sessionViewModel.migrationMessage.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        sessionViewModel.attemptAutoSignInIfNeeded(context, credentialManager)
    }

    LaunchedEffect(sessionMode) {
        libraryViewModel.setSession(sessionMode)
        if (sessionMode != SessionMode.Unauthenticated) {
            creationViewModel.loadInitialSettings(sessionMode)
        }
    }

    if (sessionMode is SessionMode.Unauthenticated) {
        WelcomeAuthScreen(
            isBusy = authBusy,
            authError = authError,
            guestStoryCount = guestStoryCount,
            onSignInWithGoogle = {
                sessionViewModel.signInWithGoogle(context, credentialManager, migrateGuestStories = true)
            },
            onContinueAsGuest = {
                sessionViewModel.continueAsGuest()
            },
            onDismissError = { sessionViewModel.clearAuthError() }
        )
        return
    }

    val sessionKey = when (val mode = sessionMode) {
        is SessionMode.GoogleSignedIn -> "google:${mode.uid}"
        is SessionMode.Guest -> "guest"
        is SessionMode.Unauthenticated -> "none"
    }

    key(sessionKey) {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }

        val storiesState by libraryViewModel.storiesState.collectAsStateWithLifecycle()
        val nanoAvailability by libraryViewModel.nanoAvailability.collectAsStateWithLifecycle()
        val isDownloadingNano by libraryViewModel.isDownloadingNano.collectAsStateWithLifecycle()
        val nanoDiagnostics by libraryViewModel.nanoDiagnostics.collectAsStateWithLifecycle()
        val selfTestOutput by libraryViewModel.selfTestOutput.collectAsStateWithLifecycle()
        val isRunningSelfTest by libraryViewModel.isRunningSelfTest.collectAsStateWithLifecycle()
        val modelConfig by libraryViewModel.modelConfig.collectAsStateWithLifecycle()
        val actionMessage by libraryViewModel.actionMessage.collectAsStateWithLifecycle()

        val creationState by creationViewModel.state.collectAsStateWithLifecycle()

        var showDebugDialog by remember { mutableStateOf(false) }
        var showNanoDiagnosticsDialog by remember { mutableStateOf(false) }

        LaunchedEffect(actionMessage) {
            val msg = actionMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                libraryViewModel.clearActionMessage()
            }
        }

        LaunchedEffect(deepLinkStoryId) {
            val targetId = deepLinkStoryId
            if (!targetId.isNullOrBlank()) {
                onConsumeDeepLink()
                navController.navigate(Routes.playback(targetId)) {
                    launchSingleTop = true
                }
            }
        }

        // Navigate automatically once story text is saved and background narration starts
        LaunchedEffect(creationState.createdStoryId, creationState.hasNavigatedToCreatedStory) {
            val storyId = creationState.createdStoryId
            if (!storyId.isNullOrBlank() && !creationState.hasNavigatedToCreatedStory) {
                creationViewModel.markCreatedStoryNavigated()
                navController.navigate(Routes.playback(storyId)) {
                    popUpTo(Routes.HOME) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }

        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { _ ->
            // Proceed to cloud generation + narration regardless of notification toggle
            navController.navigate(Routes.GENERATING) {
                launchSingleTop = true
            }
            creationViewModel.approveAndGenerateStory(sessionMode)
        }

        val currentEntry by navController.currentBackStackEntryAsState()
        val currentRoute = currentEntry?.destination?.route
        val showNavBar = currentRoute in setOf(Routes.HOME, Routes.PICKER, Routes.BEDTIME)
        val selectedTab = when (currentRoute) {
            Routes.PICKER -> AppTab.CREATE
            Routes.BEDTIME -> AppTab.BEDTIME
            else -> AppTab.STORIES
        }

        AdaptiveAppScaffold(
            showNavBar = showNavBar,
            selectedTab = selectedTab,
            onSelectTab = { tab ->
                when (tab) {
                    AppTab.STORIES -> {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    AppTab.CREATE -> {
                        creationViewModel.resetSession()
                        navController.navigate(Routes.PICKER) {
                            launchSingleTop = true
                        }
                    }
                    AppTab.BEDTIME -> {
                        navController.navigate(Routes.BEDTIME) {
                            popUpTo(Routes.HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerModifier ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = innerModifier
            ) {
                composable(Routes.HOME) {
                    HomeLibraryScreen(
                        session = sessionMode,
                        storiesState = storiesState,
                        nanoAvailability = nanoAvailability,
                        isDownloadingNano = isDownloadingNano,
                        migrationMessage = migrationMessage,
                        onDismissMigrationMessage = { sessionViewModel.clearMigrationMessage() },
                        onMakeStory = {
                            creationViewModel.resetSession()
                            navController.navigate(Routes.PICKER)
                        },
                        onOpenStory = { storyId ->
                            navController.navigate(Routes.playback(storyId))
                        },
                        onDeleteStory = { storyId ->
                            libraryViewModel.deleteStory(storyId)
                        },
                        onRetryNarration = { storyId ->
                            libraryViewModel.retryNarration(storyId)
                        },
                        onDownloadNano = {
                            libraryViewModel.downloadNanoModel()
                        },
                        onRefreshNano = {
                            libraryViewModel.refreshNanoStatus()
                        },
                        onOpenDiagnostics = {
                            libraryViewModel.refreshDiagnostics()
                            showNanoDiagnosticsDialog = true
                        },
                        onSignInFromGuest = {
                            sessionViewModel.signInWithGoogle(
                                context = context,
                                credentialManager = credentialManager,
                                migrateGuestStories = true
                            )
                        },
                        onSignOut = {
                            creationViewModel.resetSession()
                            sessionViewModel.signOut(credentialManager)
                        },
                        onOpenDebugSettings = {
                            showDebugDialog = true
                        }
                    )
                }

                composable(Routes.PICKER) {
                    PickerScreen(
                        state = creationState,
                        onPhotosPicked = { uris -> creationViewModel.onPhotosPicked(uris) },
                        onRemovePhoto = { id -> creationViewModel.removePhoto(id) },
                        onMovePhoto = { from, to -> creationViewModel.movePhoto(from, to) },
                        onAnalyzePhotos = {
                            if (creationViewModel.validatePhotoCountForDescribe()) {
                                creationViewModel.startOnDeviceDescriptions()
                                navController.navigate(Routes.DESCRIBING)
                            }
                        },
                        onCancel = {
                            creationViewModel.resetSession()
                            navController.popBackStack(Routes.HOME, inclusive = false)
                        }
                    )
                }

                composable(Routes.DESCRIBING) {
                    DescribingScreen(
                        state = creationState,
                        nanoAvailability = nanoAvailability,
                        isDownloadingNano = isDownloadingNano,
                        onDownloadNano = {
                            libraryViewModel.downloadNanoModel()
                        },
                        onOpenDiagnostics = {
                            libraryViewModel.refreshDiagnostics()
                            showNanoDiagnosticsDialog = true
                        },
                        onRetryPhoto = { id -> creationViewModel.retrySinglePhoto(id) },
                        onSaveManualDescription = { id, what, who, setting, mood, visibleText ->
                            creationViewModel.saveManualDescription(
                                photoId = id,
                                what = what,
                                who = who,
                                setting = setting,
                                mood = mood,
                                visibleText = visibleText
                            )
                        },
                        onSkipPhoto = { id -> creationViewModel.skipPhoto(id) },
                        onContinueToReview = {
                            creationViewModel.markReadyForReview()
                            navController.navigate(Routes.REVIEW)
                        },
                        onBack = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(Routes.REVIEW) {
                    ReviewScreen(
                        state = creationState,
                        onMovePhoto = { from, to -> creationViewModel.movePhoto(from, to) },
                        onToggleExpand = { id -> creationViewModel.togglePhotoExpanded(id) },
                        onExpandAll = { expanded -> creationViewModel.setAllExpanded(expanded) },
                        onUpdatePhotoFields = { id, what, who, setting, mood, visibleText, placeName, placeNote ->
                            creationViewModel.updatePhotoReviewFields(
                                photoId = id,
                                what = what,
                                who = who,
                                setting = setting,
                                mood = mood,
                                visibleText = visibleText,
                                placeName = placeName,
                                placeNote = placeNote
                            )
                        },
                        onUpdateSettings = { updated ->
                            creationViewModel.updateSettings(updated, sessionMode)
                        },
                        onApproveAndMakeStory = {
                            val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            if (needsNotifPerm) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                navController.navigate(Routes.GENERATING) {
                                    launchSingleTop = true
                                }
                                creationViewModel.approveAndGenerateStory(sessionMode)
                            }
                        },
                        onBack = { navController.popBackStack() },
                        onCancel = {
                            creationViewModel.resetSession()
                            navController.popBackStack(Routes.HOME, inclusive = false)
                        }
                    )
                }

                composable(Routes.GENERATING) {
                    GeneratingScreen(
                        state = creationState,
                        onRetry = {
                            creationViewModel.approveAndGenerateStory(sessionMode)
                        },
                        onBackToReview = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(
                    route = Routes.PLAYBACK,
                    arguments = listOf(navArgument("storyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val storyId = backStackEntry.arguments?.getString("storyId").orEmpty()
                    val entry by playbackViewModel.storyEntry.collectAsStateWithLifecycle()
                    val audioState by playbackViewModel.audioState.collectAsStateWithLifecycle()
                    val routingStage by playbackViewModel.routingStage.collectAsStateWithLifecycle()
                    val isDeleted by playbackViewModel.isDeleted.collectAsStateWithLifecycle()
                    val statusMsg by playbackViewModel.statusMessage.collectAsStateWithLifecycle()

                    LaunchedEffect(storyId) {
                        if (storyId.isNotBlank()) {
                            playbackViewModel.loadStory(storyId)
                        }
                    }

                    LaunchedEffect(isDeleted) {
                        if (isDeleted) {
                            creationViewModel.resetSession()
                            navController.popBackStack(Routes.HOME, inclusive = false)
                        }
                    }

                    val sessionPhotos = if (creationState.createdStoryId == storyId) {
                        creationState.photos.map { it.localUri }
                    } else {
                        emptyList()
                    }

                    PlaybackScreen(
                        entry = entry,
                        audioState = audioState,
                        routingStage = routingStage,
                        sessionPhotoUris = sessionPhotos,
                        statusMessage = statusMsg,
                        onDismissStatusMessage = { playbackViewModel.clearStatusMessage() },
                        onTogglePlayPause = { playbackViewModel.togglePlayPause() },
                        onReplay = { playbackViewModel.replay() },
                        onStop = { playbackViewModel.stop() },
                        onSeekTo = { ms -> playbackViewModel.seekTo(ms) },
                        onSkipBy = { delta -> playbackViewModel.skipBy(delta) },
                        onChangeSpeed = { speed -> playbackViewModel.setSpeed(speed, sessionMode) },
                        onSetSleepTimer = { mins -> playbackViewModel.setSleepTimerMinutes(mins) },
                        onNarrateAgain = { playbackViewModel.narrateAgain() },
                        onDeleteStory = { playbackViewModel.deleteStory(sessionMode) },
                        onBack = {
                            creationViewModel.resetSession()
                            navController.popBackStack(Routes.HOME, inclusive = false)
                        }
                    )
                }

                composable(Routes.BEDTIME) {
                    BedtimeTabScreen(
                        storiesState = storiesState,
                        onOpenStory = { storyId ->
                            navController.navigate(Routes.playback(storyId))
                        },
                        onMakeStory = {
                            creationViewModel.resetSession()
                            navController.navigate(Routes.PICKER)
                        }
                    )
                }
            }
        }

        if (showDebugDialog) {
            DebugConfigDialog(
                currentConfig = modelConfig,
                loadPrompt = { libraryViewModel.loadPromptTemplate(it) },
                hasPromptOverride = { libraryViewModel.hasPromptOverride(it) },
                onSaveModels = { storyModel, ttsModel, grounding ->
                    libraryViewModel.saveDebugOverrides(storyModel, ttsModel, grounding)
                },
                onResetModels = { libraryViewModel.resetDebugOverrides() },
                onSavePrompt = { name, text -> libraryViewModel.savePromptOverride(name, text) },
                onResetPrompt = { name -> libraryViewModel.resetPromptOverride(name) },
                onDismiss = { showDebugDialog = false }
            )
        }

        if (showNanoDiagnosticsDialog) {
            NanoDiagnosticsDialog(
                diagnostics = nanoDiagnostics,
                availability = nanoAvailability,
                isDownloadingNano = isDownloadingNano,
                selfTestOutput = selfTestOutput,
                isRunningSelfTest = isRunningSelfTest,
                onRefresh = { libraryViewModel.refreshDiagnostics() },
                onRunSelfTest = { libraryViewModel.runNanoSelfTest() },
                onDownloadModel = { libraryViewModel.downloadNanoModel() },
                onDismiss = { showNanoDiagnosticsDialog = false }
            )
        }
    }
}
