package com.noop.intervals

import android.content.Context
import com.noop.location.GpsSession
import com.noop.NoopApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Fork addition (Rick): spoken distance call-outs on outdoor (GPS) runs and walks.
 *
 * Every half mile (or the distance chosen on the start screen) the phone says the distance so far, the
 * time for that stretch, and the average heart rate over it, for example
 * "1.5 miles. Split 7:42. Average heart rate 146." Distance is the same smoothed GPS distance the workout
 * saves; heart rate is the chest strap when one is connected, else the WHOOP. Paused time is left out of
 * the split. With Out and back on, it also says "Halfway. Turn around." at half the chosen total (with a
 * strap buzz) and "You're back." at the total. The trackers are pure and unit-tested; [DistanceCues] runs
 * them during a workout.
 */
object DistanceCuePrefs {
    private const val NAME = "fork_distance_cues"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** Allowed call-out steps, in the user's distance unit (miles or kilometres). */
    val STEPS = listOf(0.25, 0.5, 1.0)

    fun enabled(ctx: Context): Boolean = p(ctx).getBoolean("enabled", true)
    fun setEnabled(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("enabled", on).apply() }

    fun step(ctx: Context): Double = p(ctx).getFloat("step", 0.5f).toDouble().takeIf { it in STEPS } ?: 0.5
    fun setStep(ctx: Context, v: Double) { p(ctx).edit().putFloat("step", v.toFloat()).apply() }

    /** Out and back: announce the turnaround at half of [returnTotal] (miles or km), and the finish at the total. */
    fun returnOn(ctx: Context): Boolean = p(ctx).getBoolean("returnOn", false)
    fun setReturnOn(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("returnOn", on).apply() }

    fun returnTotal(ctx: Context): Double = p(ctx).getFloat("returnTotal", 6f).toDouble().takeIf { it > 0 } ?: 6.0
    fun setReturnTotal(ctx: Context, v: Double) { if (v > 0) p(ctx).edit().putFloat("returnTotal", v.toFloat()).apply() }
}

/**
 * Pure out-and-back tracker: [feed] returns HALFWAY once when the distance reaches half the total, and BACK
 * once when it reaches the total. If both are crossed in one jump, BACK wins.
 */
class ReturnRunTracker(private val totalUnits: Double, private val metersPerUnit: Double) {
    enum class Event { HALFWAY, BACK }
    private var halfwayDone = false
    private var backDone = false

    fun feed(distanceM: Double): Event? {
        if (totalUnits <= 0) return null
        val units = distanceM / metersPerUnit
        if (!backDone && units >= totalUnits) { backDone = true; halfwayDone = true; return Event.BACK }
        if (!halfwayDone && units >= totalUnits / 2) { halfwayDone = true; return Event.HALFWAY }
        return null
    }

    companion object {
        fun sentence(event: Event, totalUnits: Double, imperial: Boolean): String = when (event) {
            Event.HALFWAY -> "Halfway. Turn around. " +
                DistanceCueTracker.spokenDistance(totalUnits / 2, imperial).replaceFirstChar { it.lowercase() } + " to go."
            Event.BACK -> DistanceCueTracker.spokenDistance(totalUnits, imperial) + ". You're back."
        }
    }
}

/** One call-out: the distance reached (in units), the stretch's time, and its average heart rate. */
data class DistanceCue(val units: Double, val splitMs: Long, val avgHr: Int?)

/**
 * Pure tracker. Feed it the running distance (metres), the current heart rate and the workout's active
 * time; it returns a [DistanceCue] each time a new step is crossed. If GPS jumps past two marks at once,
 * only the latest is called.
 */
class DistanceCueTracker(private val stepUnits: Double, private val metersPerUnit: Double) {
    private val stepM = stepUnits * metersPerUnit
    private var lastMark = 0
    private var segStartActiveMs = 0L
    private var hrSum = 0L
    private var hrCount = 0

    fun feed(distanceM: Double, hr: Int?, activeMs: Long): DistanceCue? {
        if (hr != null && hr > 0) { hrSum += hr; hrCount++ }
        if (stepM <= 0) return null
        val mark = floor(distanceM / stepM).toInt()
        if (mark <= lastMark) return null
        val cue = DistanceCue(
            units = mark * stepUnits,
            splitMs = (activeMs - segStartActiveMs).coerceAtLeast(0L),
            avgHr = if (hrCount > 0) (hrSum.toDouble() / hrCount).roundToInt() else null,
        )
        lastMark = mark
        segStartActiveMs = activeMs
        hrSum = 0L
        hrCount = 0
        return cue
    }

    companion object {
        const val METERS_PER_MILE = 1609.344
        const val METERS_PER_KM = 1000.0

        /** "Half a mile", "1 mile", "1.5 miles", "2.25 kilometers" and so on. */
        fun spokenDistance(units: Double, imperial: Boolean): String {
            val name = if (imperial) "mile" else "kilometer"
            return when (units) {
                0.25 -> "A quarter $name"
                0.5 -> "Half a $name"
                0.75 -> "Three quarters of a $name"
                1.0 -> "1 $name"
                else -> trim(units) + " " + name + "s"
            }
        }

        fun sentence(cue: DistanceCue, imperial: Boolean): String {
            val parts = mutableListOf(spokenDistance(cue.units, imperial), "Split " + IndoorLaps.clock(cue.splitMs))
            cue.avgHr?.let { parts += "Average heart rate $it" }
            return parts.joinToString(". ") + "."
        }

        private fun trim(v: Double): String {
            val r = (v * 100).roundToInt() / 100.0
            return if (r == floor(r)) r.toInt().toString() else r.toString().trimEnd('0').trimEnd('.')
        }
    }
}

/** Runs the call-outs during a GPS workout. Started with the workout, stopped when it ends or is discarded. */
object DistanceCues {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var cues: IntervalCues? = null

    fun start(context: Context) {
        stop()
        val ctx = context.applicationContext
        val callOuts = DistanceCuePrefs.enabled(ctx)
        val returnOn = DistanceCuePrefs.returnOn(ctx)
        if (!callOuts && !returnOn) return
        val imperial = com.noop.ui.UnitPrefs.distanceSystem(ctx) == com.noop.ui.UnitSystem.IMPERIAL
        val perUnit = if (imperial) DistanceCueTracker.METERS_PER_MILE else DistanceCueTracker.METERS_PER_KM
        val tracker = if (callOuts) DistanceCueTracker(DistanceCuePrefs.step(ctx), perUnit) else null
        val total = DistanceCuePrefs.returnTotal(ctx)
        val returnTracker = if (returnOn) ReturnRunTracker(total, perUnit) else null
        cues = IntervalCues(ctx).also { it.open() }
        job = scope.launch {
            var activeMs = 0L
            while (isActive) {
                delay(1000)
                val gps = GpsSession.state.value
                if (!gps.active) continue
                if (gps.paused) continue
                activeMs += 1000
                val ble = runCatching { (ctx as NoopApplication).ble }.getOrNull()
                val hr = WorkoutStrap.bpmOr(ble?.state?.value?.heartRate)
                val cue = tracker?.feed(gps.distanceM, hr, activeMs)
                val event = returnTracker?.feed(gps.distanceM)
                val parts = mutableListOf<String>()
                // At the turnaround or the finish, that call replaces the plain distance call.
                if (event != null) parts += ReturnRunTracker.sentence(event, total, imperial)
                else if (cue != null) parts += DistanceCueTracker.sentence(cue, imperial)
                if (event != null && cue != null) parts += "Split " + IndoorLaps.clock(cue.splitMs) + "." +
                    (cue.avgHr?.let { " Average heart rate $it." } ?: "")
                if (parts.isEmpty()) continue
                if (event != null) runCatching { ble?.buzz(2) }
                cues?.speak(parts.joinToString(" "))
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        cues?.close()
        cues = null
    }
}
