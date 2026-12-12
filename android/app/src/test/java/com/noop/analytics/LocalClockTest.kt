package com.noop.analytics

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RS-4a: the zone history the scoring engine reads, and the day keys and midnights it gives. */
class LocalClockTest {

    private val utc = ZoneId.of("UTC")
    // The moment of a move from UTC+4 to London.
    private val move = 1_795_953_600L

    @Test fun fixedClockMatchesTheOldSingleOffset() {
        val c = LocalClock.fixed(14_400L)
        assertEquals("2026-11-28", c.dayOf(1_795_809_600L))           // 2026-11-27 20:00 UTC = 28th 00:00 +4
        assertEquals(AnalyticsEngine.dayStartUtcSeconds("2026-11-28") - 14_400L, c.dayStart("2026-11-28"))
    }

    @Test fun eachDayUsesTheZoneTheUserWasIn() {
        val c = ZoneTimeline(listOf(ZoneEntry(0L, "+04:00"), ZoneEntry(move, "Europe/London")), utc)
        assertEquals(14_400L, c.dayOffset("2026-11-28"))
        assertEquals(0L, c.dayOffset("2026-12-01"))
        // A night starting at 00:00 +4 stays on its own day; read on the later zone it fell on the day before.
        val onset = 1_795_809_645L
        assertEquals("2026-11-28", c.dayOf(onset))
        assertEquals("2026-11-27", AnalyticsEngine.dayString(onset, 0L))
    }

    @Test fun beforeTheFirstEntryTheFirstZoneApplies_andNoHistoryFallsBack() {
        val c = ZoneTimeline(listOf(ZoneEntry(move, "+04:00")), utc)
        assertEquals(14_400L, c.offsetAt(move - 86_400L * 300))
        assertEquals(0L, ZoneTimeline(emptyList(), utc).offsetAt(move))
    }

    @Test fun zoneIdsKeepDaylightSaving() {
        val c = ZoneTimeline(listOf(ZoneEntry(0L, "Europe/London")), utc)
        assertEquals(3_600L, c.dayOffset("2026-07-01"))
        assertEquals(0L, c.dayOffset("2026-12-01"))
    }

    @Test fun healthConnectOffsetsBecomeZoneChanges_ignoringAnOddRecord() {
        val day = 86_400L
        val start = 1_795_000_000L
        val obs = ArrayList<Pair<Long, Int>>()
        for (d in 0 until 10) for (h in 0 until 5) obs += (start + d * day + h * 3_600L) to (if (d < 6) 14_400 else 0)
        obs += (start + 2 * day + 7_000L) to 0                         // one record written on UTC, mid-trip
        val entries = ZoneHistory.fromOffsets(obs)
        assertEquals(listOf("+04:00", "Z"), entries.map { it.zoneId })
        assertEquals(start + 6 * day, entries[1].fromTs)
    }

    @Test fun thePhoneWinsFromItsFirstEntry_importsFillBeforeIt() {
        val imported = listOf(ZoneEntry(100L, "+04:00"), ZoneEntry(500L, "Z"), ZoneEntry(900L, "+01:00"))
        val phone = listOf(ZoneEntry(800L, "Europe/London"))
        assertEquals(listOf(100L, 500L, 800L), ZoneHistory.merge(phone, imported).map { it.fromTs })
        assertEquals(imported, ZoneHistory.merge(emptyList(), imported))
    }

    @Test fun recordAddsOnlyAChange_andTheListRoundTrips() {
        val one = ZoneHistory.record(emptyList(), 10L, "Asia/Dubai")
        val same = ZoneHistory.record(one, 20L, "Asia/Dubai")
        assertTrue(same === one)
        val two = ZoneHistory.record(one, 30L, "Europe/London")
        assertEquals(two, ZoneHistory.decode(ZoneHistory.encode(two)))
        assertEquals(emptyList<ZoneEntry>(), ZoneHistory.decode("junk;|x;5|"))
    }
}
