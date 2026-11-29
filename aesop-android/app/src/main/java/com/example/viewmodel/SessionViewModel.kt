package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.GoogleAuthHelper
import com.example.data.FirestoreStoryRepository
import com.example.data.LocalStoryStore
import com.example.data.StorySyncCoordinator
import com.example.model.SessionMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SessionViewModel(application: Application) : AndroidViewModel(application) {

    private val localStore = LocalStoryStore(application)
    private val firestoreRepo = FirestoreStoryRepository(application)
    private val syncCoordinator = StorySyncCoordinator(application, localStore, firestoreRepo)

    private val _sessionMode = MutableStateFlow<SessionMode>(SessionMode.Unauthenticated)
    val sessionMode: StateFlow<SessionMode> = _sessionMode.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _guestStoryCount = MutableStateFlow(0)
    val guestStoryCount: StateFlow<Int> = _guestStoryCount.asStateFlow()

    private val _migrationMessage = MutableStateFlow<String?>(null)
    val migrationMessage: StateFlow<String?> = _migrationMessage.asStateFlow()

    private var autoSignInAttempted = false

    init {
        viewModelScope.launch {
            refreshGuestCount()
            val currentUser = Firebase.auth.currentUser
            if (currentUser != null) {
                localStore.setGuestMode(false)
                _sessionMode.value = SessionMode.GoogleSignedIn(
                    uid = currentUser.uid,
                    displayName = currentUser.displayName,
                    email = currentUser.email
                )
            } else if (localStore.isGuestModeFlow.first()) {
                _sessionMode.value = SessionMode.Guest
            } else {
                _sessionMode.value = SessionMode.Unauthenticated
            }
        }
    }

    fun attemptAutoSignInIfNeeded(context: Context, credentialManager: CredentialManager) {
        if (autoSignInAttempted) return
        autoSignInAttempted = true
        viewModelScope.launch {
            if (Firebase.auth.currentUser != null) {
                val u = Firebase.auth.currentUser!!
                _sessionMode.value = SessionMode.GoogleSignedIn(u.uid, u.displayName, u.email)
                return@launch
            }
            if (localStore.isGuestModeFlow.first()) {
                _sessionMode.value = SessionMode.Guest
                return@launch
            }
            GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    val user = Firebase.auth.currentUser
                    if (user != null) {
                        viewModelScope.launch {
                            localStore.setGuestMode(false)
                            _sessionMode.value = SessionMode.GoogleSignedIn(
                                uid = user.uid,
                                displayName = user.displayName,
                                email = user.email
                            )
                        }
                    }
                },
                onUnauthenticated = {
                    _sessionMode.value = SessionMode.Unauthenticated
                },
                scope = viewModelScope
            )
        }
    }

    fun signInWithGoogle(
        context: Context,
        credentialManager: CredentialManager,
        migrateGuestStories: Boolean = true
    ) {
        _isBusy.value = true
        _authError.value = null
        GoogleAuthHelper.onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                viewModelScope.launch {
                    val user = Firebase.auth.currentUser
                    if (user != null) {
                        localStore.setGuestMode(false)
                        if (migrateGuestStories) {
                            val migrated = syncCoordinator.migrateGuestStoriesToGoogle(user.uid)
                            if (migrated > 0) {
                                _migrationMessage.value =
                                    "Synced $migrated guest ${if (migrated == 1) "story" else "stories"} to your Google account."
                            }
                        }
                        refreshGuestCount()
                        _sessionMode.value = SessionMode.GoogleSignedIn(
                            uid = user.uid,
                            displayName = user.displayName,
                            email = user.email
                        )
                    }
                    _isBusy.value = false
                }
            },
            onAuthError = { message ->
                _isBusy.value = false
                _authError.value = message
            },
            onAuthCancelled = {
                _isBusy.value = false
            },
            scope = viewModelScope
        )
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            localStore.setGuestMode(true)
            refreshGuestCount()
            _authError.value = null
            _sessionMode.value = SessionMode.Guest
        }
    }

    fun signOut(credentialManager: CredentialManager) {
        val currentMode = _sessionMode.value
        if (currentMode is SessionMode.Guest) {
            viewModelScope.launch {
                localStore.setGuestMode(false)
                _sessionMode.value = SessionMode.Unauthenticated
            }
            return
        }
        _isBusy.value = true
        GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            scope = viewModelScope,
            onSignOutComplete = {
                viewModelScope.launch {
                    localStore.setGuestMode(false)
                    refreshGuestCount()
                    _sessionMode.value = SessionMode.Unauthenticated
                    _isBusy.value = false
                }
            }
        )
    }

    fun refreshGuestCount() {
        viewModelScope.launch {
            _guestStoryCount.value = localStore.listStoriesForScope("guest").size
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearMigrationMessage() {
        _migrationMessage.value = null
    }
}
