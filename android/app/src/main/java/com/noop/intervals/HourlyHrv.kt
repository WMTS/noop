package com.noop.intervals

import android.content.Context
import com.noop.analytics.HrvAnalyzer
import com.noop.analytics.WorkoutDetector
import com.noop.data.WhoopRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import org.json.JSONArray
import org.json.JSONObject

// Fork addition (Rick, asked for by Bill): HRV by hour of the day, for the "HRV by hour" card.

/**
 * The math, free of storage and Android so it is unit-tested. An hour's value is the median of its 5-minute rMSSDs,
 * each cleaned exactly as the nightly HRV is. Blocks spent moving are left out, because movement breaks up the beat
 * signal at the wrist and reads as a false HRV.
 */
object HourlyHrv {
    const val HOURS = 24
    const val BLOCK_SEC = 300L

    /** Clean beats a 5-minute block needs, and blocks (15 minutes) an hour needs, before it gets a number. */
    const val MIN_BEATS = 30
    const val MIN_BLOCKS = 3

    /** The share of a block spent moving that rules it out: the Stress page's own rule for an hour. */
    const val MOVING_SHARE = 0.30

    /** Days of readings an hour needs before it has a usual range. */
    const val MIN_DAYS = 5

    /** How wide the usual range is, in spreads either side of the middle. */
    const val WIDTH = 1.5

    /** The least spread allowed, as a share of the middle, so a few near-equal days can't make a hairline range. */
    const val MIN_SPREAD = 0.12

    /** Hours in a row, on the same side, before a stretch counts as outside the range. */
    const val MIN_RUN = 2

    data class Beat(val ts: Long, val rrMs: Int)
    data class Motion(val ts: Long, val moving: Boolean)

    /** One hour's usual range. */
    data class Range(val low: Double, val middle: Double, val high: Double)

    /** Hours [first]..[last] all above ([above]) or all below the usual range. */
    data class Stretch(val first: Int, val last: Int, val above: Boolean)

    /** One value per clock hour; null where there is too little still, clean signal. */
    fun dayHours(beats: List<Beat>, motion: List<Motion>, hourOf: (Long) -> Int): List<Double?> {
        val moving = motion.groupBy { Math.floorDiv(it.ts, BLOCK_SEC) }
            .filterValues { rows -> rows.count { it.moving } >= rows.size * MOVING_SHARE }.keys
        val perHour = Array(HOURS) { ArrayList<Double>() }
        beats.groupBy { Math.floorDiv(it.ts, BLOCK_SEC) }.forEach { (block, rows) ->
            if (block in moving) return@forEach
            val clean = HrvAnalyzer.cleanRRGapAware(rows.map { it.rrMs.toDouble() })
            if (clean.nn.size < MIN_BEATS) return@forEach
            val v = HrvAnalyzer.rmssdGapAware(clean.nn, clean.contiguous) ?: return@forEach
            if (v > 0.0) perHour[hourOf(block * BLOCK_SEC).coerceIn(0, HOURS - 1)].add(v)
        }
        return perHour.map { if (it.size >= MIN_BLOCKS) median(it) else null }
    }

    /**
     * The usual range for each hour, from past [days]. HRV spreads by proportion, so the middle and spread are taken
     * on a log scale; both are medians, so one odd day barely moves them. An hour never gets a tighter range than is
     * typical across the day.
     */
    fun usual(days: List<List<Double?>>): List<Range?> {
        val logs = (0 until HOURS).map { h -> days.mapNotNull { it.getOrNull(h) }.filter { it > 0.0 }.map { ln(it) } }
        val spreads = logs.map { v ->
            if (v.size < MIN_DAYS) null else median(v).let { m -> 1.4826 * median(v.map { abs(it - m) }) }
        }
        val typical = spreads.filterNotNull().takeIf { it.isNotEmpty() }?.let { median(it) } ?: return List(HOURS) { null }
        return (0 until HOURS).map { h ->
            val own = spreads[h] ?: return@map null
            val middle = median(logs[h])
            val half = WIDTH * maxOf(own, typical, MIN_SPREAD)
            Range(exp(middle - half), exp(middle), exp(middle + half))
        }
    }

    /** The stretches of [MIN_RUN] or more hours in a row outside [usual], on one side. A missing hour ends a stretch. */
    fun outside(hours: List<Double?>, usual: List<Range?>): List<Stretch> {
        fun side(h: Int): Int {
            val v = hours.getOrNull(h) ?: return 0
            val r = usual.getOrNull(h) ?: return 0
            return if (v > r.high) 1 else if (v < r.low) -1 else 0
        }
        val out = ArrayList<Stretch>()
        var h = 0
        while (h < HOURS) {
            val s = side(h)
            var end = h
            if (s != 0) {
                while (end + 1 < HOURS && side(end + 1) == s) end++
                if (end - h + 1 >= MIN_RUN) out.add(Stretch(h, end, s > 0))
            }
            h = end + 1
        }
        return out
    }

    fun median(values: List<Double>): Double {
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}

/** Reads each day's hours from the stored beats. A settled past day is worked out once and kept on the phone. */
object HourlyHrvStore {
    /** Days that feed the usual range, today not among them. */
    const val HISTORY_DAYS = 28
    private const val NAME = "fork_hourly_hrv_v1"

    /** A day is settled this long after it ends; until then a late strap sync can still add to it. */
    private const val SETTLE_SEC = 36L * 3600L
    private const val LIMIT = 200_000

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** One local [day]'s hours. Call off the main thread; holds one day of beats at a time. */
    suspend fun day(ctx: Context, repo: WhoopRepository, deviceId: String, day: LocalDate, zone: ZoneId): List<Double?> {
        val key = "$deviceId|${zone.id}|$day"
        prefs(ctx).getString(key, null)?.let { raw -> decode(raw)?.let { return it } }
        val from = day.atStartOfDay(zone).toEpochSecond()
        val to = day.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1
        val beats = repo.rrIntervalsUnion(deviceId, from, to, LIMIT).map { HourlyHrv.Beat(it.ts, it.rrMs) }
        if (beats.isEmpty()) return List(HourlyHrv.HOURS) { null }
        val motion = WorkoutDetector.activitySeries(repo.gravitySamplesUnion(deviceId, from, to, LIMIT))
            .map { HourlyHrv.Motion(it.ts, it.intensity > WorkoutDetector.motionThreshold) }
        val hours = HourlyHrv.dayHours(beats, motion) { Instant.ofEpochSecond(it).atZone(zone).hour }
        val settled = System.currentTimeMillis() / 1000 > to + SETTLE_SEC
        if (settled && hours.any { it != null }) prefs(ctx).edit().putString(key, encode(hours)).apply()
        return hours
    }

    /** Drops kept days that no longer feed the card. */
    fun prune(ctx: Context, today: LocalDate) {
        val oldest = today.minusDays(HISTORY_DAYS + 7L).toString()
        val stale = prefs(ctx).all.keys.filter { it.substringAfterLast('|') < oldest }
        if (stale.isNotEmpty()) prefs(ctx).edit().apply { stale.forEach { remove(it) } }.apply()
    }

    private fun encode(hours: List<Double?>): String =
        JSONArray().apply { hours.forEach { put(it ?: JSONObject.NULL) } }.toString()

    private fun decode(raw: String): List<Double?>? = runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { if (a.isNull(it)) null else a.getDouble(it) }.takeIf { it.size == HourlyHrv.HOURS }
    }.getOrNull()
}
