package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.noop.data.WorkoutRow

/**
 * Fork (NOOP Runner on Ridge): the running sections of a saved workout, shown in one card at the end of
 * [WorkoutDetailContent] (both the Ridge workout page and the sheet). Each section hides itself when it has
 * nothing to show; dividers only appear between sections that do show.
 */
@Composable
internal fun RunnerWorkoutSections(vm: AppViewModel, row: WorkoutRow) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Per-interval splits, when recorded with an interval program; not on indoor track runs,
        // where steps have no distance of their own.
        val hasIntervalSplits = remember(row.startTs) {
            com.noop.intervals.IntervalSplitStore.load(ctx, row.startTs) != null &&
                com.noop.intervals.IndoorLapStore.load(ctx, row.startTs) == null
        }
        if (hasIntervalSplits) IntervalSplitsSection(row.startTs)
        // Which shoes this run was on (changeable), for on-foot workouts.
        if (row.sport in com.noop.analytics.WorkoutSport.ON_FOOT_SPORTS ||
            com.noop.intervals.ShoeStore.shoeForRun(ctx, row.startTs) != null
        ) {
            if (hasIntervalSplits) RunnerDivider()
            WorkoutShoeSection(row)
        }
        WorkoutElevationSection(row.startTs) { RunnerDivider() }
        WorkoutFixSection(vm, row) { RunnerDivider() }
        IndoorLapsSection(row.startTs, onSetLaps = { n, done -> vm.forkSetIndoorLaps(row, n, done) }, lapHr = { vm.forkLapAvgHr(row, it) }) { RunnerDivider() }
        RunnerMethodNote(row) { RunnerDivider() }
        HrRangeSection(row.startTs) { RunnerDivider() }
        StravaWorkoutSection(vm, row) { RunnerDivider() }
    }
}

@Composable
private fun RunnerDivider() {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Palette.hairline))
}
