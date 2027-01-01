package com.noop.intervals

import com.noop.intervals.HourlyHrv.Beat
import com.noop.intervals.HourlyHrv.Motion
import com.noop.intervals.HourlyHrv.Stretch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HourlyHrvTest {
    private val hourOf = { ts: Long -> ((ts / 3600) % 24).toInt() }

    /** Beats a second apart whose neighbours differ by [step] ms, so their rMSSD is [step]. */
    private fun beats(from: Long, seconds: Long, step: Int) =
        (0 until seconds).map { Beat(from + it, if (it % 2 == 0L) 900 else 900 + step) }

    /** A day shaped like a wave: high overnight, low in the afternoon. */
    private fun wave(shift: Double = 0.0) = List<Double?>(24) { h -> (if (h in 8..20) 20.0 else 32.0) + shift }
    private val history = listOf(-2.0, -1.0, 0.0, 1.0, 2.0, 0.5, -0.5).map { wave(it) }

    @Test
    fun anHourReadsItsOwnHrvForDifferentLevels() {
        for (step in listOf(12, 25, 48)) {
            val hours = HourlyHrv.dayHours(beats(3 * 3600L, 3600, step), emptyList(), hourOf)
            assertEquals(step.toDouble(), hours[3]!!, 0.5)
            assertEquals(1, hours.count { it != null })
        }
    }

    @Test
    fun tooLittleSignalLeavesAGap() {
        assertNull(HourlyHrv.dayHours(beats(3600L, 600, 25), emptyList(), hourOf)[1])
        assertTrue(HourlyHrv.dayHours(emptyList(), emptyList(), hourOf).all { it == null })
    }

    @Test
    fun movingBlocksDoNotCount() {
        val still = beats(7200L, 1800, 20)
        val moving = beats(9000L, 1800, 90)
        val motion = (0 until 3600L).map { Motion(7200L + it, it >= 1800) }
        assertEquals(20.0, HourlyHrv.dayHours(still + moving, motion, hourOf)[2]!!, 0.5)
        assertNull(HourlyHrv.dayHours(moving, motion, hourOf)[2])
    }

    @Test
    fun theUsualRangeFollowsTheDailyWaveAndNeedsFiveDays() {
        assertTrue(HourlyHrv.usual(history.take(4)).all { it == null })
        val usual = HourlyHrv.usual(history)
        assertEquals(20.0, usual[14]!!.middle, 0.1)
        assertEquals(32.0, usual[2]!!.middle, 0.1)
        usual.forEach { assertTrue(it!!.low < it.middle && it.middle < it.high) }
    }

    @Test
    fun anOrdinaryDayIsNotFlagged() {
        val usual = HourlyHrv.usual(history)
        history.forEach { assertEquals(emptyList<Stretch>(), HourlyHrv.outside(it, usual)) }
    }

    @Test
    fun twoHoursInARowAreFlaggedAndOneIsNot() {
        val usual = HourlyHrv.usual(history)
        val one = wave().toMutableList().also { it[14] = 60.0 }
        assertEquals(emptyList<Stretch>(), HourlyHrv.outside(one, usual))
        val low = wave().toMutableList().also { it[1] = 10.0; it[2] = 11.0; it[3] = 10.0 }
        assertEquals(listOf(Stretch(1, 3, above = false)), HourlyHrv.outside(low, usual))
        val late = wave().toMutableList().also { it[22] = 90.0; it[23] = 90.0 }
        assertEquals(listOf(Stretch(22, 23, above = true)), HourlyHrv.outside(late, usual))
    }

    @Test
    fun aGapOrAChangeOfSideEndsAStretch() {
        val usual = HourlyHrv.usual(history)
        val gap = wave().toMutableList().also { it[10] = 60.0; it[11] = null; it[12] = 60.0 }
        assertEquals(emptyList<Stretch>(), HourlyHrv.outside(gap, usual))
        val flip = wave().toMutableList().also { it[10] = 60.0; it[11] = 5.0 }
        assertEquals(emptyList<Stretch>(), HourlyHrv.outside(flip, usual))
    }

    @Test
    fun oneOddDayBarelyMovesTheRange() {
        val a = HourlyHrv.usual(history)[14]!!
        val b = HourlyHrv.usual(history + listOf(wave(150.0)))[14]!!
        assertEquals(a.middle, b.middle, 1.0)
    }
}
