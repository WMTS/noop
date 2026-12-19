package com.noop.ui

import com.noop.ui.ridge.RidgeSegmentedPills
import com.noop.ui.ridge.RidgeToggle
import com.noop.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noop.analytics.Sport
import com.noop.analytics.WorkoutSport
import kotlinx.coroutines.delay

/**
 * The shared "Start a workout" picker — sport search + GPS toggle, then [AppViewModel.startWorkout].
 * Lives in one place so both the Live screen and the Workouts screen open the SAME sheet (#115).
 *
 * GPS needs ACCESS_FINE_LOCATION, which the BLE flow does NOT grant on Android 12+, so a GPS start
 * requests it first and falls back to a route-less workout if denied (#101). Calls [onDismiss] once
 * the workout has started (or the user cancels).
 */
@Composable
fun StartWorkoutSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit,
    initialProgramId: String? = null,
    initialRounds: Int? = null,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    // Fork: coming from the Intervals screen's "Run with GPS", preselect Running.
    var selected by remember {
        mutableStateOf<Sport>(
            if (initialProgramId != null) WorkoutSport.all.firstOrNull { it.name.equals("Running", ignoreCase = true) }
                ?: WorkoutSport.default
            // Fork: otherwise the sport started last time.
            else com.noop.intervals.StartPrefs.lastSport(context)
                ?.let { n -> WorkoutSport.all.firstOrNull { it.name.equals(n, ignoreCase = true) } }
                ?: WorkoutSport.default,
        )
    }
    // Fork: optional interval program to run alongside the recording (records per-interval splits).
    var intervalProgram by remember {
        mutableStateOf(
            if (initialProgramId != null) {
                com.noop.intervals.IntervalProgramStore.find(context, initialProgramId)
                    ?.let { p -> if (initialRounds != null) p.copy(rounds = initialRounds) else p }
            } else {
                // Fork: the program (and repetitions) used last time, or none.
                val lastRounds = com.noop.intervals.StartPrefs.lastRounds(context)
                com.noop.intervals.IntervalProgramStore.find(context, com.noop.intervals.StartPrefs.lastProgramId(context))
                    ?.let { p -> if (lastRounds != null) p.copy(rounds = lastRounds) else p }
            },
        )
    }
    var pickingProgram by remember { mutableStateOf(false) }
    // Fork: heart-rate ceiling alert, remembered between runs. 0 = off.
    var hrCapZone by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.zone(context)) }
    var hrCustomBpm by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.customBpm(context)) }
    var hrTargetAvg by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.targetAvg(context)) }
    // Fork: heart-rate floor ("stay above"), its custom bpm and the warm-up before it is watched.
    var hrFloorZone by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.floorZone(context)) }
    var hrFloorBpm by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.floorCustomBpm(context)) }
    var hrWarmupMin by remember { mutableStateOf(com.noop.intervals.HrCapPrefs.warmupMin(context)) }
    var pickingHrCap by remember { mutableStateOf(false) }
    // Fork: shoe for this run; running sports start on the default pair.
    var shoeId by remember(selected) {
        // Fork: the shoes last used for this sport ("" = None was chosen); never used: the default pair.
        val last = com.noop.intervals.StartPrefs.lastShoe(context, selected.name)
        val fallback = if (com.noop.intervals.ShoeMath.defaultsToShoe(selected.name)) com.noop.intervals.ShoeStore.defaultId(context) else null
        mutableStateOf(
            when {
                last == null -> fallback
                last.isEmpty() -> null
                com.noop.intervals.ShoeStore.find(context, last)?.retired == false -> last
                else -> fallback
            },
        )
    }
    var pickingShoe by remember { mutableStateOf(false) }
    var gpsOn by remember(selected) { mutableStateOf(com.noop.intervals.StartPrefs.lastGps(context, selected.name) ?: selected.isDistanceSport) } // Fork
    // Fork: indoor track mode for runs and walks (GPS off, Lap button, laps per mile).
    var indoor by remember(selected) {
        mutableStateOf(com.noop.intervals.IndoorTrackStore.supports(selected.name) && com.noop.intervals.IndoorTrackStore.indoorMode(context))
    }
    var indoorTrack by remember { mutableStateOf(com.noop.intervals.IndoorTrackStore.defaultTrack(context)) }
    var pickingTrack by remember { mutableStateOf(false) }
    // Fork: one list, most-started sports first (replaces the Recent section).
    val useCounts = remember { com.noop.intervals.StartPrefs.counts(context) { RecentSportsPrefs.recent(context) } }
    val filtered = com.noop.intervals.StartPrefs.orderByUse(
        WorkoutSport.all.filter { it.name.contains(query, ignoreCase = true) }, { it.name }, useCounts,
    )
    val sportScroll = rememberScrollState()
    // Live workout mode (#238): once a workout begins, the sheet transitions IN PLACE into the full
    // in-exercise screen — staying mounted so its state survives — and only tells the parent to close
    // (onDismiss) when the live workout itself is closed. Hosted HERE so BOTH entry points (Live +
    // Workouts) that use this sheet get the live workout without each screen wiring it.
    var showLiveWorkout by remember { mutableStateOf(false) }
    val startWithGps = rememberRequestLocation { granted ->
        vm.startWorkout(selected, gpsEnabled = gpsOn && granted, intervalProgram = intervalProgram, hrCapZone = hrCapZone, shoeId = shoeId)
        showLiveWorkout = true
    }

    if (showLiveWorkout) {
        Dialog(
            onDismissRequest = { showLiveWorkout = false; onDismiss() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            LiveWorkoutScreen(vm = vm, onClose = { showLiveWorkout = false; onDismiss() })
        }
        return
    }

    AlertDialog(
        // Fork: Ridge sheet colours and corners
        containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
        onDismissRequest = onDismiss,
        title = { Text(uiString(R.string.l10n_workout_start_start_a_workout_32caf94d), style = RidgeType.titleLg) }, // Fork: Ridge serif title
        text = {
            // Fork (Rick): the options below the sport list scroll too (Ridge pills and toggles are taller).
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text(uiString(R.string.l10n_workout_start_search_sport_004b7928)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    modifier = Modifier.heightIn(max = 200.dp)
                        .simpleVerticalScrollbar(sportScroll)
                        .verticalScroll(sportScroll),
                ) {
                    filtered.forEach { sp ->
                        StartSportRow(sp, isSelected = sp == selected) {
                            selected = sp // Fork: GPS and shoes follow the sport's remembered choice
                        }
                    }
                }
                // Fork: runs and walks choose Outdoor (GPS) or Indoor track instead of the plain GPS switch.
                if (com.noop.intervals.IndoorTrackStore.supports(selected.name)) {
                    IndoorModeRow(
                        indoor = indoor,
                        onIndoorChange = {
                            indoor = it; gpsOn = !it
                            com.noop.intervals.IndoorTrackStore.setIndoorMode(context, it)
                            if (it && indoorTrack == null) pickingTrack = true
                        },
                        track = indoorTrack,
                        onPickTrack = { pickingTrack = true },
                    )
                } else Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(uiString(R.string.l10n_workout_start_track_gps_route_133861c5), style = NoopType.body, color = Palette.textPrimary)
                    Spacer(Modifier.weight(1f))
                    RidgeToggle(checked = gpsOn, onCheckedChange = { gpsOn = it })
                }
                // Fork: attach an interval program to this workout.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Text("Intervals", style = NoopType.body, color = Palette.textPrimary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        intervalProgram?.name ?: "None",
                        style = NoopType.body,
                        color = if (intervalProgram != null) Palette.accent else Palette.textTertiary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (intervalProgram != null) {
                        androidx.compose.material3.TextButton(onClick = { intervalProgram = null }) { Text("Clear") }
                    }
                    androidx.compose.material3.TextButton(onClick = { pickingProgram = true }) { Text("Choose") }
                }
                // Fork: "stay in Zone N or below" heart-rate alert.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("HR alert", style = NoopType.body, color = Palette.textPrimary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        hrCapLabel(context, hrCapZone, hrTargetAvg, hrFloorZone),
                        style = NoopType.body,
                        color = if (hrCapZone > 0 || hrTargetAvg > 0 || hrFloorZone > 0) Palette.accent else Palette.textTertiary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(onClick = { pickingHrCap = true }) { Text("Choose") }
                }
                // Fork: which shoes this run's miles go on.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Shoes", style = NoopType.body, color = Palette.textPrimary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        com.noop.intervals.ShoeStore.find(context, shoeId)?.name ?: "None",
                        style = NoopType.body,
                        color = if (shoeId != null) Palette.accent else Palette.textTertiary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(onClick = { pickingShoe = true }) { Text("Choose") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                // #297: a confirmed start is a real selection — fold it into the recents (recorded even
                // if the GPS permission is then denied; the workout still starts route-less, #101).
                RecentSportsPrefs.record(context, selected.name)
                com.noop.intervals.StartPrefs.recordStart( // Fork
                    context, selected.name, intervalProgram?.id, intervalProgram?.rounds, shoeId,
                    gpsOn && !(indoor && com.noop.intervals.IndoorTrackStore.supports(selected.name)),
                )
                val indoorRun = indoor && com.noop.intervals.IndoorTrackStore.supports(selected.name) // Fork
                if (indoorRun && indoorTrack == null) {
                    pickingTrack = true // Fork: an indoor run needs a track (lap length) first
                } else if (gpsOn && !indoorRun) {
                    startWithGps() // requests location, then starts + opens live workout in the callback (#101)
                } else {
                    vm.startWorkout(
                        selected, gpsEnabled = false, intervalProgram = intervalProgram, hrCapZone = hrCapZone, shoeId = shoeId,
                        indoorTrack = if (indoorRun) indoorTrack else null,
                    )
                    showLiveWorkout = true
                }
            }) {
                Text(uiString(R.string.l10n_workout_start_start_selected_name_10603889, selected.name))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(uiString(R.string.l10n_workout_start_cancel_77dfd213)) }
        },
    )
    // Fork: choose or add the indoor track (laps per mile or metres per lap).
    if (pickingTrack) {
        IndoorTrackPickerDialog(
            selectedId = indoorTrack?.id,
            onDismiss = { pickingTrack = false },
            onPick = { t ->
                indoorTrack = t
                com.noop.intervals.IndoorTrackStore.setDefault(context, t.id)
                pickingTrack = false
            },
        )
    }
    if (pickingHrCap) {
        AlertDialog(
            // Fork: Ridge sheet colours and corners
            containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
            onDismissRequest = { pickingHrCap = false },
            title = { Text("Heart rate alert") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Warns you (voice, beep, buzz) when your heart rate stays above the ceiling for 15 seconds, or below " +
                            "the floor for 30 seconds. Set either one or both.",
                        style = NoopType.footnote, color = Palette.textTertiary,
                    )
                    Text("Ceiling", style = NoopType.subhead, color = Palette.textPrimary, modifier = Modifier.padding(top = 8.dp))
                    // Fork: a set bpm ceiling (e.g. a coach's "stay under 150").
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            hrCapZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setZone(context, hrCapZone)
                        }.padding(vertical = 8.dp),
                    ) {
                        Text(
                            "Stay below",
                            style = NoopType.body,
                            color = if (hrCapZone == com.noop.intervals.HrCapPrefs.CUSTOM) Palette.accent else Palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            hrCustomBpm = (hrCustomBpm - 5).coerceAtLeast(80)
                            com.noop.intervals.HrCapPrefs.setCustomBpm(context, hrCustomBpm)
                            hrCapZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setZone(context, hrCapZone)
                        }) { Text("−5") }
                        Text("$hrCustomBpm bpm", style = NoopType.bodyNumber, color = Palette.textPrimary)
                        androidx.compose.material3.TextButton(onClick = {
                            hrCustomBpm = (hrCustomBpm + 5).coerceAtMost(220)
                            com.noop.intervals.HrCapPrefs.setCustomBpm(context, hrCustomBpm)
                            hrCapZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setZone(context, hrCapZone)
                        }) { Text("+5") }
                    }
                    (0..4).forEach { z ->
                        Text(
                            hrCapLabel(context, z, 0),
                            style = NoopType.body,
                            color = if (z == hrCapZone) Palette.accent else Palette.textPrimary,
                            modifier = Modifier.fillMaxWidth().clickable {
                                hrCapZone = z
                                com.noop.intervals.HrCapPrefs.setZone(context, z)
                            }.padding(vertical = 10.dp),
                        )
                    }
                    // Fork: the floor ("stay above"), quiet during the warm-up and interval rest / walk steps.
                    Text("Floor", style = NoopType.subhead, color = Palette.textPrimary, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        "Waits until your warm-up is over and stays quiet during interval rest and walk steps and while paused.",
                        style = NoopType.footnote, color = Palette.textTertiary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            hrFloorZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setFloorZone(context, hrFloorZone)
                        }.padding(vertical = 8.dp),
                    ) {
                        Text(
                            "Stay above",
                            style = NoopType.body,
                            color = if (hrFloorZone == com.noop.intervals.HrCapPrefs.CUSTOM) Palette.accent else Palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            hrFloorBpm = (hrFloorBpm - 5).coerceAtLeast(60)
                            com.noop.intervals.HrCapPrefs.setFloorCustomBpm(context, hrFloorBpm)
                            hrFloorZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setFloorZone(context, hrFloorZone)
                        }) { Text("-5") }
                        Text("$hrFloorBpm bpm", style = NoopType.bodyNumber, color = Palette.textPrimary)
                        androidx.compose.material3.TextButton(onClick = {
                            hrFloorBpm = (hrFloorBpm + 5).coerceAtMost(200)
                            com.noop.intervals.HrCapPrefs.setFloorCustomBpm(context, hrFloorBpm)
                            hrFloorZone = com.noop.intervals.HrCapPrefs.CUSTOM
                            com.noop.intervals.HrCapPrefs.setFloorZone(context, hrFloorZone)
                        }) { Text("+5") }
                    }
                    (0..5).forEach { z ->
                        Text(
                            hrFloorLabel(context, z),
                            style = NoopType.body,
                            color = if (z == hrFloorZone) Palette.accent else Palette.textPrimary,
                            modifier = Modifier.fillMaxWidth().clickable {
                                hrFloorZone = z
                                com.noop.intervals.HrCapPrefs.setFloorZone(context, z)
                            }.padding(vertical = 10.dp),
                        )
                    }
                    // Quick range: one tap sets both ends to a zone.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Stay in zone", style = NoopType.body, color = Palette.textPrimary, modifier = Modifier.weight(1f))
                        (1..4).forEach { z ->
                            androidx.compose.material3.TextButton(onClick = {
                                hrCapZone = z
                                com.noop.intervals.HrCapPrefs.setZone(context, z)
                                hrFloorZone = z
                                com.noop.intervals.HrCapPrefs.setFloorZone(context, z)
                            }) { Text("$z") }
                        }
                    }
                    val capNow = com.noop.intervals.HrCapPrefs.capBpm(context, hrCapZone)
                    val floorNow = com.noop.intervals.HrCapPrefs.floorBpm(context, hrFloorZone)
                    if (capNow != null && floorNow != null && floorNow >= capNow) {
                        Text(
                            "The floor ($floorNow) must be below the ceiling ($capNow). Only the ceiling will be used.",
                            style = NoopType.footnote, color = Palette.statusWarning,
                        )
                    }
                    if (hrFloorZone > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Warm-up", style = NoopType.body, color = Palette.textPrimary)
                                Text("No low alerts until then", style = NoopType.footnote, color = Palette.textTertiary)
                            }
                            androidx.compose.material3.TextButton(onClick = {
                                hrWarmupMin = (hrWarmupMin - 1).coerceAtLeast(0)
                                com.noop.intervals.HrCapPrefs.setWarmupMin(context, hrWarmupMin)
                            }) { Text("-1") }
                            Text("$hrWarmupMin min", style = NoopType.bodyNumber, color = Palette.textPrimary)
                            androidx.compose.material3.TextButton(onClick = {
                                hrWarmupMin = (hrWarmupMin + 1).coerceAtMost(15)
                                com.noop.intervals.HrCapPrefs.setWarmupMin(context, hrWarmupMin)
                            }) { Text("+1") }
                        }
                    }
                    // Fork: target average, read out every 10 minutes.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Target average", style = NoopType.body, color = Palette.textPrimary)
                            Text("Read out every 10 minutes", style = NoopType.footnote, color = Palette.textTertiary)
                        }
                        androidx.compose.material3.TextButton(onClick = {
                            hrTargetAvg = if (hrTargetAvg <= 80) 0 else hrTargetAvg - 5
                            com.noop.intervals.HrCapPrefs.setTargetAvg(context, hrTargetAvg)
                        }) { Text("−5") }
                        Text(if (hrTargetAvg > 0) "$hrTargetAvg" else "Off", style = NoopType.bodyNumber, color = Palette.textPrimary)
                        androidx.compose.material3.TextButton(onClick = {
                            hrTargetAvg = if (hrTargetAvg == 0) 140 else (hrTargetAvg + 5).coerceAtMost(220)
                            com.noop.intervals.HrCapPrefs.setTargetAvg(context, hrTargetAvg)
                        }) { Text("+5") }
                    }
                }
            },
            confirmButton = { Button(onClick = { pickingHrCap = false }) { Text("Done") } },
        )
    }
    if (pickingShoe) {
        ShoePickerDialog(
            selectedId = shoeId,
            onDismiss = { pickingShoe = false },
            onPick = { id -> shoeId = id; pickingShoe = false },
        )
    }
    if (pickingProgram) {
        StartSheetProgramPicker(
            onDismiss = { pickingProgram = false },
            onPick = { p -> intervalProgram = p; pickingProgram = false },
        )
    }
}

/** Fork: a floor choice in the HR alert dialog: "Off", "Zone 2 or above (min 115 bpm)". */
private fun hrFloorLabel(context: android.content.Context, zone: Int): String {
    if (zone == 0) return "No floor"
    val f = com.noop.intervals.HrCapPrefs.floorBpm(context, zone)
    return if (f != null) "Zone $zone or above (min $f bpm)" else "Zone $zone or above"
}

/** Fork: "Off", "Below 150 bpm", "Zone 2 or below (max 142 bpm)" or "120 to 150 bpm", plus the target average if set. */
private fun hrCapLabel(context: android.content.Context, zone: Int, targetAvg: Int, floorZone: Int = 0): String {
    val cap = com.noop.intervals.HrCapPrefs.capBpm(context, zone)
    val floor = com.noop.intervals.HrCapPrefs.floorBpm(context, floorZone)?.takeIf { cap == null || it < cap }
    val limit = when {
        floor != null && cap != null -> "$floor to $cap bpm"
        floor != null -> "Above $floor bpm"
        zone == 0 -> null
        zone == com.noop.intervals.HrCapPrefs.CUSTOM -> "Below $cap bpm"
        cap != null -> "Zone $zone or below (max $cap bpm)"
        else -> "Zone $zone or below"
    }
    val avg = if (targetAvg > 0) "avg $targetAvg" else null
    return listOfNotNull(limit, avg).joinToString(", ").ifEmpty { "Off" }
}

/** Fork: wraps the program picker for the start sheet. */
@Composable
private fun StartSheetProgramPicker(onDismiss: () -> Unit, onPick: (com.noop.intervals.IntervalProgram) -> Unit) {
    IntervalProgramPickerDialog(title = "Intervals for this workout", onDismiss = onDismiss, onPick = onPick)
}

/** One tappable sport row — shared by the #297 Recent block and the full catalogue list. */
@Composable
private fun StartSportRow(sp: Sport, isSelected: Boolean, onPick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(vertical = 10.dp),
    ) {
        // Per-sport glyph (shared sportIcon catalogue), so the picker reads by icon like the iOS
        // workout selection screen and the Workouts list rows — not a bare text list.
        Icon(
            sportIcon(sp.name), contentDescription = null,
            tint = if (isSelected) Palette.accent else Palette.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            sp.name, style = NoopType.body,
            color = if (isSelected) Palette.accent else Palette.textPrimary,
        )
        if (sp.isDistanceSport) {
            Spacer(Modifier.width(6.dp))
            Text(uiString(R.string.l10n_workout_start_gps_124667d8), style = NoopType.footnote, color = Palette.textTertiary)
        }
    }
}

/**
 * Start-a-workout entry for the Workouts screen (#115) — mirrors the Live screen's control so a user
 * can begin a session from either place. Shows a compact "running" banner while a workout is active
 * (the rich live card stays on Live); otherwise an action row with Start (when a strap is bonded, since
 * a live session needs the strap to stream) beside Add — or just Add when there's no strap.
 */
@Composable
fun WorkoutStartSection(vm: AppViewModel, onAdd: () -> Unit) {
    val live by vm.live.collectAsStateWithLifecycle()
    val activeWorkout by vm.activeWorkout.collectAsStateWithLifecycle()
    var showSportPicker by remember { mutableStateOf(false) }
    var confirmingEnd by remember { mutableStateOf(false) }
    // Live workout mode (#238): the full-screen in-exercise view. StartWorkoutSheet opens it the
    // moment a workout begins; this re-entry lets the user re-open it from the compact banner after
    // dismissing. Closing just hides the overlay — the workout keeps recording in the background.
    var showLiveWorkout by remember { mutableStateOf(false) }

    val w = activeWorkout
    if (w != null) {
        var nowMs by remember { mutableStateOf(w.startMs) }
        LaunchedEffect(w.startMs) {
            while (true) { nowMs = System.currentTimeMillis(); delay(1000) }
        }
        val elapsedS = ActiveWorkoutClock.activeElapsedSeconds(
            startMs = w.startMs, pausedAtMs = w.pausedAtMs,
            pausedDurationMs = w.pausedDurationMs, nowMs = nowMs,
        )
        // Recording: the live banner, with Add kept visible below so a past workout can still be logged
        // mid-session (it used to live in the range bar).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NoopCard {
                // Two rows, not one: this banner already carried a sport label, a clock, Open and End,
                // and a third button would squeeze all five onto one line on a narrow phone. The state
                // reads on top, the actions sit below with equal weight.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    // The board's "Workout in progress" header: a pulsing Recording chip + sport, then a big
                    // Playfair clock and the live HR (data-heart) read-out.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        StatePill(uiString(R.string.recording_chip_title_recording), tone = StrandTone.Accent, pulsing = w.pausedAtMs == null)
                        Spacer(Modifier.width(8.dp))
                        Text(w.sport.name, style = NoopType.body, color = Palette.textPrimary)
                        if (w.pausedAtMs != null) {
                            Spacer(Modifier.width(8.dp))
                            Text(uiString(R.string.workout_action_paused), style = NoopType.overline, color = Palette.textSecondary)
                        }
                    }
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                        // elapsedClock, not a local %d:%02d — that one had no hour roll-over at all, so a
                        // 90-minute session read "90:00" here while every other surface read "1:30:00".
                        Text(elapsedClock(elapsedS), style = RidgeType.numeralLg, color = Ridge.ink)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                live.heartRate?.toString() ?: "—",
                                style = RidgeType.numeralMd, color = Ridge.dataHeart,
                            )
                            Text("bpm", style = NoopType.caption, color = Palette.textTertiary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        // End was reachable here and Pause was not, so the only control this banner
                        // offered without opening the live view was the irreversible one.
                        Button(
                            onClick = { vm.toggleWorkoutPause() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                if (w.pausedAtMs != null) uiString(R.string.workout_action_resume)
                                else uiString(R.string.workout_action_pause),
                                style = NoopType.captionNumber,
                            )
                        }
                        // Re-open the full-screen live workout view.
                        OutlinedButton(
                            onClick = { showLiveWorkout = true },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.accent),
                        ) { Text(uiString(R.string.l10n_workout_start_open_cf9b7706), style = NoopType.captionNumber) }
                        Button(
                            onClick = { confirmingEnd = true },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Palette.statusCritical, contentColor = Palette.surfaceBase,
                            ),
                        ) { Text(uiString(R.string.l10n_workout_start_end_a2bb9d34), style = NoopType.captionNumber) }
                    }
                }
            }
            AddWorkoutButton(onAdd, Modifier.fillMaxWidth())
        }
    } else if (live.bonded) {
        // Start + Add as an equal-width action row (EXP-018 parity with the iOS workoutActionRow).
        // Both actions use the shared opaque button surfaces: unlike the old accent-muted/translucent
        // pair, their fills and labels keep their contrast over the full-bleed daytime scene (#1625).
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            NoopButton(
                text = uiString(R.string.l10n_workout_start_start_workout_d0f3f2cd),
                kind = NoopButtonKind.Primary,
                onClick = { showSportPicker = true },
                modifier = Modifier.weight(1f),
            )
            AddWorkoutButton(onAdd, Modifier.weight(1f))
        }
    } else {
        // No strap to stream from: no live Start, but keep Add so a user with no imports can still log.
        // PRIMARY here, unlike the pair above. There is no Start to be secondary to, and this is the
        // only action the screen offers, so the secondary treatment would leave a wearer with no strap
        // looking at the faintest control in the app as their sole way forward.
        AddWorkoutButton(onAdd, Modifier.fillMaxWidth(), kind = NoopButtonKind.Primary)
    }

    if (showSportPicker) {
        StartWorkoutSheet(vm = vm, onDismiss = { showSportPicker = false })
    }

    // The full-screen live workout overlay (#238). A plain full-screen Dialog so it floats over
    // whichever screen launched it. Dismiss just hides it; End (inside) stops the workout.
    if (showLiveWorkout && activeWorkout != null) {
        Dialog(
            onDismissRequest = { showLiveWorkout = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            LiveWorkoutScreen(vm = vm, onClose = { showLiveWorkout = false })
        }
    }

    if (confirmingEnd) {
        EndWorkoutConfirmationDialog(
            onConfirm = {
                confirmingEnd = false
                vm.endWorkout()
            },
            onDismiss = { confirmingEnd = false },
            extra = {
                // Fork: lap count on an indoor track, typed distance on a treadmill.
                activeWorkout?.let { aw ->
                    IndoorEndAdjust(workoutStartMs = aw.startMs)
                    TreadmillEndEntry(workoutStartMs = aw.startMs, sport = aw.sport.name, gpsEnabled = aw.gpsEnabled)
                }
            },
        )
    }
}

/**
 * A thin scroll indicator drawn on the right edge of a vertically-scrolling container, so a capped
 * list — like the named-sport picker (~25 sports, WorkoutSport.all) — visibly reads as scrollable
 * rather than complete. Only paints when there is overflow.
 */
private fun Modifier.simpleVerticalScrollbar(state: ScrollState, width: Dp = 3.dp): Modifier =
    drawWithContent {
        drawContent()
        if (state.maxValue > 0) {
            val viewport = size.height
            val contentH = viewport + state.maxValue
            val thumbH = (viewport / contentH) * viewport
            val thumbY = (state.value.toFloat() / state.maxValue) * (viewport - thumbH)
            val w = width.toPx()
            drawRoundRect(
                color = Palette.textTertiary.copy(alpha = 0.5f),
                topLeft = Offset(size.width - w, thumbY),
                size = Size(w, thumbH),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
