package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Readiness scale's words: all five when they fit, else the lit word and the two nearest, never overlapping. */
class RunnerBandWordsTest {
    private val small = listOf(150, 65, 113, 108, 80)
    private val lit = listOf(215, 95, 165, 158, 115)
    private val gap = 22

    private fun widths(active: Int) = small.mapIndexed { i, w -> if (i == active) lit[i] else w }

    @Test
    fun aFoldedPhoneShowsThreeWordsAndAWideScreenFive() {
        assertFalse(BandWords.showsAll(lit, 770, gap))
        assertTrue(BandWords.showsAll(lit, 1500, gap))
    }

    @Test
    fun theLitWordSitsBetweenItsNeighboursOrLeadsInwardAtAnEnd() {
        assertEquals(listOf(0..2, 0..2, 1..3, 2..4, 2..4), (0..4).map { BandWords.nearest(it, 5) })
    }

    @Test
    fun everyShownWordIsWholeAndApart() {
        for (active in 0..4) for ((total, shown) in listOf(770 to BandWords.nearest(active, 5), 1500 to 0..4)) {
            val w = widths(active)
            val at = BandWords.place(w, shown, active, total, gap)
            assertEquals("active $active at $total", shown.toSet(), at.keys)
            val order = at.keys.sorted()
            assertTrue(at.getValue(order.first()) >= 0)
            assertTrue(at.getValue(order.last()) + w[order.last()] <= total)
            order.zipWithNext { a, b -> assertTrue(at.getValue(a) + w[a] + gap <= at.getValue(b)) }
        }
    }

    @Test
    fun aWordWithNoRoomIsDroppedRatherThanCut() {
        assertEquals(setOf(0), BandWords.place(listOf(300, 80, 80, 80, 80), 0..2, 0, 340, gap).keys)
    }
}
