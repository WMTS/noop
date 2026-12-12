package com.noop.intervals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DistanceCueTest {
    private val mile = DistanceCueTracker.METERS_PER_MILE

    @Test fun callsEachHalfMileWithSplitAndAverage() {
        val t = DistanceCueTracker(0.5, mile)
        assertNull(t.feed(400.0, 140, 120_000))
        val c = t.feed(0.5 * mile + 1, 150, 240_000)!!
        assertEquals(0.5, c.units, 1e-9)
        assertEquals(240_000L, c.splitMs)
        assertEquals(145, c.avgHr)
        assertNull(t.feed(0.9 * mile, 160, 400_000))
        val d = t.feed(1.0 * mile + 1, 162, 480_000)!!
        assertEquals(1.0, d.units, 1e-9)
        assertEquals(240_000L, d.splitMs)
        assertEquals(161, d.avgHr)
    }

    @Test fun gpsJumpCallsOnlyTheLatestMark() {
        val t = DistanceCueTracker(0.5, mile)
        val c = t.feed(1.2 * mile, null, 600_000)!!
        assertEquals(1.0, c.units, 1e-9)
        assertNull(c.avgHr)
    }

    @Test fun sentences() {
        assertEquals("Half a mile. Split 7:42. Average heart rate 146.",
            DistanceCueTracker.sentence(DistanceCue(0.5, 462_000, 146), imperial = true))
        assertEquals("1.5 miles. Split 7:30.",
            DistanceCueTracker.sentence(DistanceCue(1.5, 450_000, null), imperial = true))
        assertEquals("1 kilometer", DistanceCueTracker.spokenDistance(1.0, imperial = false))
        assertEquals("2.25 miles", DistanceCueTracker.spokenDistance(2.25, imperial = true))
    }

    @Test fun outAndBackCallsTurnaroundOnceThenBack() {
        val t = ReturnRunTracker(6.0, mile)
        assertNull(t.feed(2.9 * mile))
        assertEquals(ReturnRunTracker.Event.HALFWAY, t.feed(3.0 * mile + 1))
        assertNull(t.feed(4.0 * mile))
        assertEquals(ReturnRunTracker.Event.BACK, t.feed(6.0 * mile + 1))
        assertNull(t.feed(6.5 * mile))
    }

    @Test fun outAndBackSentences() {
        assertEquals("Halfway. Turn around. 3 miles to go.",
            ReturnRunTracker.sentence(ReturnRunTracker.Event.HALFWAY, 6.0, imperial = true))
        assertEquals("Halfway. Turn around. half a mile to go.",
            ReturnRunTracker.sentence(ReturnRunTracker.Event.HALFWAY, 1.0, imperial = true))
        assertEquals("6 miles. You're back.",
            ReturnRunTracker.sentence(ReturnRunTracker.Event.BACK, 6.0, imperial = true))
    }
}
