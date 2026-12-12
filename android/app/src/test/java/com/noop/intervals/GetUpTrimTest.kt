package com.noop.intervals

import com.noop.data.DailyMetric
import com.noop.data.WhoopRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GetUpTrimTest {

    // A night from minute 0 to 600 (10 h). Sleeping HR 50 (band = 58), awake HR 70.
    private fun hr(vararg spans: Triple<Int, Int, Double>): Map<Long, Double> {
        val m = HashMap<Long, Double>()
        for ((a, b, v) in spans) for (t in a..b) m[t.toLong()] = v
        return m
    }

    private fun walk(vararg minutes: Int): Map<Long, Int> = minutes.associate { it.toLong() to 25 }

    @Test fun getUpWithoutReturnToSleep_endsTheNight() {
        // Asleep until 470, walks at 470-471, then sits awake at HR 70 until 600.
        val h = hr(Triple(0, 469, 50.0), Triple(470, 600, 70.0))
        assertEquals(470L, GetUpTrim.getUpMinute(0, 600, 50, h, walk(470, 471)))
    }

    @Test fun bathroomTripThenSleep_isKept() {
        // Walk at 200-201, HR back to 50 from 205 for the rest of the night.
        val h = hr(Triple(0, 199, 50.0), Triple(200, 204, 70.0), Triple(205, 600, 50.0))
        assertNull(GetUpTrim.getUpMinute(0, 600, 50, h, walk(200, 201)))
    }

    @Test fun earliestQualifyingWalkWins() {
        // A bathroom trip at 200 (back to sleep), then the real get-up at 470 with more walking at 520.
        val h = hr(Triple(0, 199, 50.0), Triple(200, 204, 70.0), Triple(205, 469, 50.0), Triple(470, 600, 72.0))
        assertEquals(470L, GetUpTrim.getUpMinute(0, 600, 50, h, walk(200, 201, 470, 471, 520, 521)))
    }

    @Test fun singleTurnOverMinute_isNotAWalk() {
        val h = hr(Triple(0, 469, 50.0), Triple(470, 600, 70.0))
        assertNull(GetUpTrim.getUpMinute(0, 600, 50, h, mapOf(470L to 25)))
    }

    @Test fun walkTooEarlyOrTooLate_isIgnored() {
        val h = hr(Triple(0, 600, 70.0))
        assertNull(GetUpTrim.getUpMinute(0, 600, 50, h, walk(30, 31)))
        assertNull(GetUpTrim.getUpMinute(0, 600, 50, h, walk(595, 596)))
    }

    @Test fun noHeartRateInTail_isNotJudged() {
        val h = hr(Triple(0, 469, 50.0))
        assertNull(GetUpTrim.getUpMinute(0, 600, 50, h, walk(470, 471)))
    }
}
