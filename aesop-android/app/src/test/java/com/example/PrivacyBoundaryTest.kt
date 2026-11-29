package com.example

import com.example.model.AgeBand
import com.example.model.CoarseLatLng
import com.example.model.StoryAccent
import com.example.model.StoryLength
import com.example.model.StoryStatus
import com.example.model.StoryTone
import com.example.privacy.KidSafetyFilter
import com.example.privacy.LocalPiiScrubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyBoundaryTest {

    @Test
    fun scrubberRedactsEmailsPhonesStreetsAndPlates() {
        val raw = "Call me at 555-234-5678 or mom@example.com near 420 Oakwood Avenue by plate ABC-1234."
        val result = LocalPiiScrubber.scrub(raw)

        assertFalse(result.cleanedText.contains("555-234-5678"))
        assertFalse(result.cleanedText.contains("mom@example.com"))
        assertFalse(result.cleanedText.contains("420 Oakwood Avenue"))
        assertFalse(result.cleanedText.contains("ABC-1234"))
        assertTrue(result.removedTags.contains("phone number"))
        assertTrue(result.removedTags.contains("email"))
        assertTrue(result.removedTags.contains("street address"))
        assertTrue(result.removedTags.contains("license plate"))
    }

    @Test
    fun kidSafetyFilterBlocksUnsafeWords() {
        val unsafe = KidSafetyFilter.verify(
            title = "A Walk",
            body = "Suddenly there was terrible violence and a weapon.",
            summary = "Short tale"
        )
        assertFalse(unsafe.isSafe)

        val safe = KidSafetyFilter.verify(
            title = "Lanterns in the Garden",
            body = "A curious little fox tiptoed past the warm glowing clover patch.",
            summary = "Gentle bedtime garden story"
        )
        assertTrue(safe.isSafe)
    }

    @Test
    fun coarseCoordinatesAndEnumsMatchFirestoreWireSchema() {
        val coarse = CoarseLatLng(37.775, -122.419)
        assertEquals("37.775, -122.419", coarse.formatted())
        assertEquals("3-5", AgeBand.AGE_3_5.wireValue)
        assertEquals("6-7", AgeBand.AGE_6_7.wireValue)
        assertEquals("8-10", AgeBand.AGE_8_10.wireValue)
        assertEquals(StoryTone.EXCITING, StoryTone.fromWire("EXCITING"))
        assertEquals(StoryLength.SHORT_2_MIN, StoryLength.fromWire("SHORT_2_MIN"))
        assertEquals(StoryAccent.EN_US, StoryAccent.fromWire("EN_US"))
        assertEquals(StoryStatus.READY, StoryStatus.fromWire("ready"))
    }
}
