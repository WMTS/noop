package com.noop.intervals

import java.util.Locale
import kotlin.math.roundToLong

/**
 * Fork (Rick): race-clock times for runs, to the hundredth of a second ("19:04.37", "1:02:03.45").
 * Live runs store their active time in milliseconds, so the hundredths are real, not padding.
 */
object RunClock {
    /** Running sports whose results show the race clock (outdoor, treadmill, track, trail). */
    fun isRun(sport: String): Boolean =
        sport.trim().lowercase() in setOf("running", "treadmill run", "trail running", "track running")

    /** [seconds] as h:mm:ss.cc or m:ss.cc, rounded to the nearest hundredth. */
    fun format(seconds: Double): String {
        val cs = (seconds.coerceAtLeast(0.0) * 100).roundToLong()
        val h = cs / 360_000
        val m = (cs / 6_000) % 60
        val s = (cs / 100) % 60
        val c = cs % 100
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, c)
        else String.format(Locale.US, "%d:%02d.%02d", m, s, c)
    }

    fun formatMs(ms: Long): String = format(ms / 1000.0)
}

/**
 * Fork (Rick): the distance typed on the End prompt for a run or walk with no GPS and no indoor track
 * (a treadmill). Held only between the End prompt and the save, for the workout that started at [startMs].
 */
object TreadmillEntry {
    private const val METERS_PER_MILE = 1609.344

    /** True when the End prompt should ask for a typed distance. */
    fun applies(sport: String, gpsEnabled: Boolean, hasIndoorTrack: Boolean): Boolean =
        !gpsEnabled && !hasIndoorTrack &&
            sport.trim().lowercase() in setOf("running", "walking", "treadmill run", "treadmill walk", "track running")

    /** Typed text in miles or km to metres; null when blank, unparseable, zero or over 200 units. */
    fun parseMeters(text: String, imperial: Boolean): Double? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (v <= 0.0 || v > 200.0) return null
        return if (imperial) v * METERS_PER_MILE else v * 1000.0
    }

    @Volatile private var startMs: Long = -1L
    @Volatile private var meters: Double? = null

    @Synchronized
    fun set(workoutStartMs: Long, m: Double?) { startMs = workoutStartMs; meters = m }

    /** The typed distance for this workout, cleared once read. */
    @Synchronized
    fun take(workoutStartMs: Long): Double? {
        val m = if (startMs == workoutStartMs) meters else null
        startMs = -1L; meters = null
        return m
    }
}
