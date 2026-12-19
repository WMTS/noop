package com.noop.intervals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunClockTest {
    @Test fun formatsHundredths() {
        assertEquals("19:04.37", RunClock.format(1144.371))
        assertEquals("0:59.99", RunClock.format(59.994))
        assertEquals("1:00.00", RunClock.format(59.996))
        assertEquals("1:02:03.45", RunClock.format(3723.45))
        assertEquals("0:00.00", RunClock.format(-3.0))
        assertEquals("1:32.50", RunClock.formatMs(92_500))
    }

    @Test fun runSports() {
        assertTrue(RunClock.isRun("Running"))
        assertTrue(RunClock.isRun("Treadmill run"))
        assertTrue(RunClock.isRun("track running"))
        assertFalse(RunClock.isRun("Walking"))
        assertFalse(RunClock.isRun("Cycling"))
    }

    @Test fun treadmillApplies() {
        assertTrue(TreadmillEntry.applies("Treadmill run", gpsEnabled = false, hasIndoorTrack = false))
        assertTrue(TreadmillEntry.applies("Running", gpsEnabled = false, hasIndoorTrack = false))
        assertFalse(TreadmillEntry.applies("Running", gpsEnabled = true, hasIndoorTrack = false))
        assertFalse(TreadmillEntry.applies("Running", gpsEnabled = false, hasIndoorTrack = true))
        assertFalse(TreadmillEntry.applies("Cycling", gpsEnabled = false, hasIndoorTrack = false))
    }

    @Test fun parsesDistance() {
        assertEquals(1609.344 * 3.1, TreadmillEntry.parseMeters("3.1", imperial = true)!!, 1e-6)
        assertEquals(5000.0, TreadmillEntry.parseMeters(" 5,0 ", imperial = false)!!, 1e-6)
        assertNull(TreadmillEntry.parseMeters("", imperial = true))
        assertNull(TreadmillEntry.parseMeters("0", imperial = true))
        assertNull(TreadmillEntry.parseMeters("abc", imperial = true))
        assertNull(TreadmillEntry.parseMeters("500", imperial = true))
    }

    @Test fun takeIsForThisWorkoutOnly() {
        TreadmillEntry.set(1000L, 4000.0)
        assertNull(TreadmillEntry.take(2000L))
        TreadmillEntry.set(1000L, 4000.0)
        assertEquals(4000.0, TreadmillEntry.take(1000L)!!, 0.0)
        assertNull(TreadmillEntry.take(1000L))
    }
}
