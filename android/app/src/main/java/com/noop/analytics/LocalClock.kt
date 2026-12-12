package com.noop.analytics

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The UTC offset (seconds east) the user's phone was on at a moment (RS-4a).
 *
 * Scoring used the phone's CURRENT offset for every past day, so moving zones moved every earlier night by the
 * difference: a night that began just after midnight became an evening sleep on the previous day, and the wake-to-wake day
 * split lost the days around it. Each day is now scored in the zone the user was in on that day.
 */
fun interface LocalClock {
    fun offsetAt(ts: Long): Long

    companion object {
        /** One offset for every moment: exactly the behaviour before RS-4a. */
        fun fixed(offsetSec: Long): LocalClock = LocalClock { offsetSec }
    }
}

/** The offset in force on local [day] (yyyy-MM-dd): read at that date's noon UTC, inside the local day in every zone from
 *  UTC−12 to UTC+12, so a zone change part-way through a day gives the whole day one offset. */
fun LocalClock.dayOffset(day: String): Long = offsetAt(AnalyticsEngine.dayStartUtcSeconds(day) + 43_200L)

/** The local midnight that starts [day], in that day's own offset. */
fun LocalClock.dayStart(day: String): Long = AnalyticsEngine.dayStartUtcSeconds(day) - dayOffset(day)

/** The local day key of [ts], in the offset in force at [ts]. */
fun LocalClock.dayOf(ts: Long): String = AnalyticsEngine.dayString(ts, offsetAt(ts))

/** One zone-history entry: the user's zone from [fromTs] (epoch seconds) until the next entry. */
data class ZoneEntry(val fromTs: Long, val zoneId: String)

/**
 * A [LocalClock] from the recorded zone history. A moment before the first entry takes the first entry's zone (the best
 * evidence of where the user was); with no history at all, [fallback] (the phone's current zone). Zone ids keep their
 * daylight-saving rules, so a London summer day reads +01:00.
 */
class ZoneTimeline(entries: List<ZoneEntry>, private val fallback: ZoneId) : LocalClock {
    private val sorted = entries.mapNotNull { e -> runCatching { e.fromTs to ZoneId.of(e.zoneId) }.getOrNull() }
        .sortedBy { it.first }
    private val starts = LongArray(sorted.size) { sorted[it].first }

    fun zoneAt(ts: Long): ZoneId {
        if (sorted.isEmpty()) return fallback
        val i = java.util.Arrays.binarySearch(starts, ts).let { if (it >= 0) lastAt(it) else -it - 2 }
        return if (i < 0) sorted.first().second else sorted[i].second
    }

    /** With equal start times, the last-recorded entry wins. */
    private fun lastAt(found: Int): Int {
        var i = found
        while (i + 1 < starts.size && starts[i + 1] == starts[found]) i++
        return i
    }

    override fun offsetAt(ts: Long): Long =
        zoneAt(ts).rules.getOffset(Instant.ofEpochSecond(ts)).totalSeconds.toLong()
}

/** Building the zone history (RS-4a). Pure, so the rules are unit-tested without Android. */
object ZoneHistory {

    /**
     * Zone changes from timestamped offsets, as Health Connect records carry them (each record keeps the offset the
     * writing app was on). Each UTC date takes its most common offset, so one odd record cannot invent a trip; a change
     * starts at the first record of the new offset on the first date it wins. Returns fixed-offset entries ("+04:00").
     */
    fun fromOffsets(observations: List<Pair<Long, Int>>): List<ZoneEntry> {
        if (observations.isEmpty()) return emptyList()
        val byDate = observations.sortedBy { it.first }.groupBy { Math.floorDiv(it.first, 86_400L) }.toSortedMap()
        val out = ArrayList<ZoneEntry>()
        var current: Int? = null
        for ((_, obs) in byDate) {
            val winner = obs.groupingBy { it.second }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).first().key
            if (winner == current) continue
            val from = if (current == null) obs.first().first else obs.first { it.second == winner }.first
            out += ZoneEntry(from, ZoneOffset.ofTotalSeconds(winner).id)
            current = winner
        }
        return out
    }

    /** The phone's own entries are authoritative from the first one on; imported entries only fill the time before it. */
    fun merge(phone: List<ZoneEntry>, imported: List<ZoneEntry>): List<ZoneEntry> {
        val firstPhone = phone.minOfOrNull { it.fromTs } ?: return imported.sortedBy { it.fromTs }
        return (imported.filter { it.fromTs < firstPhone } + phone).sortedBy { it.fromTs }
    }

    /** Append [zoneId] at [now] unless it is already the latest zone. */
    fun record(entries: List<ZoneEntry>, now: Long, zoneId: String): List<ZoneEntry> {
        val last = entries.maxByOrNull { it.fromTs }
        return if (last?.zoneId == zoneId) entries else entries + ZoneEntry(now, zoneId)
    }

    fun encode(entries: List<ZoneEntry>): String = entries.joinToString(";") { "${it.fromTs}|${it.zoneId}" }

    fun decode(raw: String?): List<ZoneEntry> = raw.orEmpty().split(';').mapNotNull { part ->
        val bits = part.split('|')
        val ts = bits.getOrNull(0)?.toLongOrNull()
        val zone = bits.getOrNull(1)?.takeIf { it.isNotBlank() }
        if (ts == null || zone == null) null else ZoneEntry(ts, zone)
    }
}
