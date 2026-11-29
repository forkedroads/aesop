package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private const val PROACTIVE_REFRESH_INTERVAL_MS = 15L * 60L * 1000L
private const val TOKEN_FETCH_TIMEOUT_MS = 15_000L

private val tokenRefreshMutex = Mutex()

@Volatile
private var isAppCheckProviderConfigured = false

@Volatile
private var hasRefreshedAppCheckThisProcess = false

@Volatile
private var lastAppCheckRefreshElapsedMs = 0L

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                val previousToken = prefs.getString(DEBUG_SECRET_KEY, null)
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                if (previousToken != debugToken) {
                    hasRefreshedAppCheckThisProcess = false
                    lastAppCheckRefreshElapsedMs = 0L
                }
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            appCheck.setTokenAutoRefreshEnabled(true)
            isAppCheckProviderConfigured = true
            Log.d(TAG, "DebugAppCheckProviderFactory installed. If 403 attestation error occurs after a reinstall, check Logcat for DebugAppCheckProvider's debug secret and add it to Firebase Console -> App Check -> Debug Tokens.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    val appCheck = FirebaseAppCheck.getInstance()
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    appCheck.setTokenAutoRefreshEnabled(true)
                    isAppCheckProviderConfigured = true
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun ensureAppCheckConfigured(context: Context) {
    val appContext = context.applicationContext
    if (FirebaseApp.getApps(appContext).isEmpty() || !isAppCheckProviderConfigured) {
        configureAppCheck(appContext, null)
    }
}

/**
 * Ensures Firebase App Check (and Firebase Auth ID token if signed in) are fresh before calling
 * Firebase AI Logic. Firebase AI's internal header provider calls getToken(false), which can serve
 * a stale persisted token across backgrounding or device clock skew unless refreshed explicitly.
 */
suspend fun ensureFreshCloudAuthAndAppCheck(
    context: Context,
    forceRefresh: Boolean = false
) {
    tokenRefreshMutex.withLock {
        ensureAppCheckConfigured(context)

        val nowElapsed = SystemClock.elapsedRealtime()
        val needsAppCheckRefresh = forceRefresh ||
            !hasRefreshedAppCheckThisProcess ||
            (nowElapsed - lastAppCheckRefreshElapsedMs >= PROACTIVE_REFRESH_INTERVAL_MS)

        try {
            val token = withTimeout(TOKEN_FETCH_TIMEOUT_MS) {
                FirebaseAppCheck.getInstance().getAppCheckToken(needsAppCheckRefresh).await()
            }
            if (token.token.isBlank()) {
                throw IllegalStateException("Received blank Firebase App Check token.")
            }
            if (needsAppCheckRefresh) {
                hasRefreshedAppCheckThisProcess = true
                lastAppCheckRefreshElapsedMs = SystemClock.elapsedRealtime()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "App Check token refresh failed (force=$needsAppCheckRefresh)", e)
            if (isAppCheckOrTokenExpiredError(e) || forceRefresh) {
                throw buildHelpfulAppCheckException(e)
            }
            throw e
        }

        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (currentUser != null) {
            try {
                withTimeout(TOKEN_FETCH_TIMEOUT_MS) {
                    currentUser.getIdToken(forceRefresh).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Firebase Auth ID token check failed (force=$forceRefresh)", e)
                if (forceRefresh) {
                    throw e
                }
            }
        }
    }
}

fun isAppCheckOrTokenExpiredError(error: Throwable): Boolean {
    val chain = generateSequence(error) { it.cause }.toList()
    val combinedText = chain.joinToString(" ") { node ->
        "${node.javaClass.simpleName} ${node.message.orEmpty()}"
    }.lowercase()

    if (
        combinedText.contains("app check") ||
        combinedText.contains("appcheck") ||
        combinedText.contains("app_check") ||
        combinedText.contains("attestation")
    ) {
        return true
    }

    if (combinedText.contains("token") && combinedText.contains("expired")) {
        return true
    }

    if (combinedText.contains("unauthenticated")) {
        return true
    }

    val hasAuthStatus = combinedText.contains("401") || combinedText.contains("403")
    val hasAuthTerm = combinedText.contains("token") ||
        combinedText.contains("auth") ||
        combinedText.contains("forbidden") ||
        combinedText.contains("permission") ||
        combinedText.contains("denied")

    return hasAuthStatus && hasAuthTerm
}

fun buildHelpfulAppCheckException(error: Throwable): IllegalStateException {
    val detail = generateSequence(error) { it.cause }
        .mapNotNull { it.message?.trim()?.takeIf(String::isNotBlank) }
        .distinct()
        .joinToString(" | ")
        .ifBlank { error.javaClass.simpleName }

    val hint = if (BuildConfig.DEBUG) {
        "Make sure your device Date & Time is set to Automatic, then try again. If running a debug build installed outside AI Studio, ensure the device's App Check debug token from Logcat is registered in Firebase Console."
    } else {
        "Make sure your device Date & Time is set to Automatic and Google Play Services is up to date, then try again."
    }
    return IllegalStateException("App verification failed: $detail. $hint", error)
}

