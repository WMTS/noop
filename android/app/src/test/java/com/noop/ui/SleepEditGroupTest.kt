package com.noop.ui

import com.noop.data.SleepSession
import org.junit.Assert.assertEquals
import org.junit.Test

/** RS-5a: a nap edit applies to the nap alone; a main-night fragment edit applies to the whole bridged night. */
class SleepEditGroupTest {
    private fun s(start: Long, end: Long) = SleepSession(deviceId = "d", startTs = start, endTs = end, userEdited = false)

    @Test fun aNapEditNeverMovesTheMainNight() {
        val night = listOf(s(0, 10_000), s(10_600, 25_000))
        val nap = s(60_000, 62_400)
        assertEquals(listOf(nap), sleepEditGroup(night, nap))
    }

    @Test fun aMainNightFragmentEditCoversTheWholeNight() {
        val night = listOf(s(0, 10_000), s(10_600, 25_000))
        assertEquals(night, sleepEditGroup(night, night[1]))
    }

    @Test fun withNoMainNightTheEditedSessionStandsAlone() {
        val nap = s(60_000, 62_400)
        assertEquals(listOf(nap), sleepEditGroup(emptyList(), nap))
    }
}
