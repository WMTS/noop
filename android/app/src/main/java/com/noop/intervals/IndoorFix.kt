package com.noop.intervals

import android.content.Context

/**
 * Fork addition (Rick): interval split distances for indoor track runs.
 *
 * Indoor laps are entered when the run ends (the phone is in a pocket, so nobody taps a Lap button), which
 * leaves every interval step with no distance of its own. This shares the confirmed distance out over the
 * steps by time, with walk, rest and cool-down steps counted at about half running speed, and any time
 * outside the program (a jog after it finished) counted at running speed. Used when the run ends and when
 * the lap count is corrected later. Pure apart from [applyToSaved]; unit-tested.
 */
object IndoorSplitFill {
    /** Walk-type steps cover about this share of a run step's distance per minute. */
    const val WALK_WEIGHT = 0.55

    fun fill(splits: List<IntervalSplit>, totalM: Double, workoutDurationS: Double?): List<IntervalSplit> {
        if (splits.isEmpty() || totalM <= 0) return splits
        val weights = splits.map { it.durationS * (if (it.kind.isEffort) 1.0 else WALK_WEIGHT) }
        val coveredS = splits.sumOf { it.durationS }.toDouble()
        val restS = ((workoutDurationS ?: coveredS) - coveredS).coerceAtLeast(0.0)
        val sum = weights.sum() + restS
        if (sum <= 0) return splits
        return splits.mapIndexed { i, s -> s.copy(distanceM = totalM * weights[i] / sum) }
    }

    /** True when the steps' distances do not add up to the run's distance (within 5%). */
    fun needsFill(splits: List<IntervalSplit>, totalM: Double): Boolean {
        if (splits.isEmpty() || totalM <= 0) return false
        val sum = splits.sumOf { it.distanceM ?: 0.0 }
        return sum < totalM * 0.95 || sum > totalM * 1.05
    }

    /** Fill the saved splits of the indoor workout that started at [startTs] (seconds), when they need it. */
    fun applyToSaved(ctx: Context, startTs: Long, totalM: Double?, workoutDurationS: Double?, force: Boolean = false) {
        val total = totalM ?: return
        if (IndoorLapStore.load(ctx, startTs) == null) return
        val rec = IntervalSplitStore.load(ctx, startTs) ?: return
        if (!force && !needsFill(rec.splits, total)) return
        IntervalSplitStore.save(ctx, rec.copy(splits = fill(rec.splits, total, workoutDurationS)))
    }
}
