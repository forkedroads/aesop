package com.example

import com.example.ai.buildHelpfulAppCheckException
import com.example.ai.isAppCheckOrTokenExpiredError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckRecoveryTest {

    @Test
    fun detectsExpiredAppCheckErrorsThroughCauseChain() {
        val root = RuntimeException("Firebase App Check token expired.")
        val wrapped = IllegalStateException("ServerException", root)

        assertTrue(isAppCheckOrTokenExpiredError(wrapped))
        assertTrue(isAppCheckOrTokenExpiredError(IllegalStateException("HTTP 403 App attestation failed")))
        assertTrue(isAppCheckOrTokenExpiredError(IllegalStateException("401 Unauthenticated")))
    }

    @Test
    fun ignoresUnrelatedCloudErrors() {
        assertFalse(isAppCheckOrTokenExpiredError(IllegalStateException("Tool googleMaps is not supported on this tier")))
        assertFalse(isAppCheckOrTokenExpiredError(IllegalStateException("Generated story body was empty.")))
    }

    @Test
    fun helpfulAppCheckExceptionPreservesRootDetailAndGuidance() {
        val err = RuntimeException("Firebase App Check token expired.")
        val helpful = buildHelpfulAppCheckException(err)

        val msg = helpful.message.orEmpty()
        assertTrue(msg.contains("Firebase App Check token expired."))
        assertTrue(msg.contains("Date & Time"))
    }
}
