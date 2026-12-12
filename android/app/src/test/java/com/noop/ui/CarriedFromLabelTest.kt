package com.noop.ui

import com.noop.data.DailyMetric
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** RS-5b: a vital tile showing a value carried from an earlier day names that day; today's own value says nothing. */
class CarriedFromLabelTest {
    private val saved = Locale.getDefault()
    @Before fun uk() = Locale.setDefault(Locale.UK)
    @After fun restore() = Locale.setDefault(saved)

    private fun from(s: String) = "From $s"

    @Test fun aCarriedValueNamesItsDay() {
        assertEquals("From 6 Jun", carriedFromLabel("2026-06-06", "2026-12-07", ::from))
    }

    @Test fun todaysOwnValueAndNoValueSayNothing() {
        assertNull(carriedFromLabel("2026-12-07", "2026-12-07", ::from))
        assertNull(carriedFromLabel(null, "2026-12-07", ::from))
    }

    @Test fun sourceDaysFollowTheValuePrecedence() {
        val today = DailyMetric("d", "2026-12-07", avgHrv = 50.0, restingHr = 57)
        val june = DailyMetric("d", "2026-06-06", spo2Pct = 96.0)
        val v = vitalTileValues(today, null, null, june, emptyMap())
        assertEquals(96.0, v.spo2!!, 0.0)
        assertEquals("2026-06-06", v.spo2Day)
        assertEquals("2026-12-07", v.hrvDay)
        assertEquals("2026-12-07", v.restingHrDay)
        assertNull(v.respDay)
    }

    @Test fun theStrapEstimateHasNoSourceDay() {
        val today = DailyMetric("d", "2026-12-07")
        val v = vitalTileValues(today, null, null, null, mapOf("2026-12-07" to 95.0))
        assertEquals(true, v.spo2IsEstimate)
        assertNull(v.spo2Day)
    }
}
