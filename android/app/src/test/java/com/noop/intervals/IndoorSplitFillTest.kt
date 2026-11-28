package com.noop.intervals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndoorSplitFillTest {
    private fun split(i: Int, kind: StepKind, s: Int, d: Double? = 0.0) =
        IntervalSplit(index = i, kind = kind, name = kind.label, round = 0, set = 0, durationS = s, distanceM = d, avgHr = null, maxHr = null)

    @Test fun runWalkSharesByTimeWithWalkAtHalfPace() {
        val sp = listOf(split(0, StepKind.WORK, 240), split(1, StepKind.REST, 60))
        // weights 240 and 33; total 2730 m.
        val f = IndoorSplitFill.fill(sp, 2730.0, 300.0)
        assertEquals(2400.0, f[0].distanceM!!, 1e-6)
        assertEquals(330.0, f[1].distanceM!!, 1e-6)
    }

    @Test fun timeOutsideTheProgramKeepsItsShare() {
        val sp = listOf(split(0, StepKind.WORK, 300))
        val f = IndoorSplitFill.fill(sp, 2000.0, 600.0)
        assertEquals(1000.0, f[0].distanceM!!, 1e-6)
    }

    @Test fun needsFillWhenStepsDoNotAddUp() {
        val zeros = listOf(split(0, StepKind.WORK, 240), split(1, StepKind.REST, 60))
        assertTrue(IndoorSplitFill.needsFill(zeros, 1000.0))
        val ok = listOf(split(0, StepKind.WORK, 240, 800.0), split(1, StepKind.REST, 60, 190.0))
        assertFalse(IndoorSplitFill.needsFill(ok, 1000.0))
    }
}
