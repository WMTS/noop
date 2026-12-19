package com.noop.ui

import com.noop.ui.ridge.RidgeSegmentedPills
import com.noop.ui.ridge.RidgeToggle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noop.intervals.IndoorLapSession
import com.noop.intervals.IndoorLapStore
import com.noop.intervals.IndoorLaps
import com.noop.intervals.IndoorTrack
import com.noop.intervals.IndoorTrackStore
import kotlinx.coroutines.delay
import java.util.Locale

// Fork addition (Rick): indoor track mode UI. The Outdoor / Indoor choice and track picker on the start
// screen, the Lap panel on the live workout, the lap-count correction on the End prompt, and the Laps
// section on a saved workout.

// MARK: - Start screen

/** "Outdoor (GPS)" or "Indoor track", and which track, for runs and walks. */
@Composable
internal fun IndoorModeRow(indoor: Boolean, onIndoorChange: (Boolean) -> Unit, track: IndoorTrack?, onPickTrack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Fork (Rick): miles or kilometres for this and later workouts (the same setting as Settings > Units).
        val unitCtx = LocalContext.current
        var distUnit by remember { mutableStateOf(UnitPrefs.distanceSystem(unitCtx)) }
        RidgeSegmentedPills(
            items = listOf(UnitSystem.IMPERIAL, UnitSystem.METRIC),
            selected = distUnit,
            label = { if (it == UnitSystem.IMPERIAL) "Miles" else "Kilometers" },
            onSelect = { distUnit = it; NoopPrefs.setDistanceUnitSystem(unitCtx, it) },
            modifier = Modifier.fillMaxWidth(),
            fill = true,
        )
        RidgeSegmentedPills(
            items = listOf(false, true),
            selected = indoor,
            label = { if (it) "Indoor track" else "Outdoor (GPS)" },
            onSelect = onIndoorChange,
            modifier = Modifier.fillMaxWidth(),
            fill = true,
        )
        if (indoor) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Track", style = NoopType.body, color = Palette.textPrimary)
                Spacer(Modifier.width(12.dp))
                Text(
                    track?.let { "${it.name} · ${it.lengthLabel()}" } ?: "Add your track",
                    style = NoopType.body,
                    color = if (track != null) Palette.accent else Palette.textTertiary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onPickTrack) { Text(if (track != null) "Change" else "Add") }
            }
            val context = LocalContext.current
            var tapLaps by remember { mutableStateOf(IndoorTrackStore.doubleTapLaps(context)) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Double-tap counts laps", style = NoopType.body, color = Palette.textPrimary, modifier = Modifier.weight(1f))
                RidgeToggle(checked = tapLaps, onCheckedChange = { tapLaps = it; IndoorTrackStore.setDoubleTapLaps(context, it) })
            }
            Text(
                if (tapLaps) "GPS stays off. Double-tap your WHOOP at each lap (it buzzes and the phone calls the lap), or count them yourself. Running can trigger extra taps. Confirm the number when you press End; you can fix it later from the saved workout."
                else "GPS stays off. Count your laps yourself and type the number when you press End; you can fix it later from the saved workout.",
                style = NoopType.footnote, color = Palette.textTertiary,
            )
        } else {
            DistanceCueRow(distUnit)
        }
    }
}

/** Fork (Rick): outdoor runs call out distance, split and average heart rate every 0.25, 0.5 or 1 mile (or km). */
@Composable
private fun DistanceCueRow(distUnit: UnitSystem) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(com.noop.intervals.DistanceCuePrefs.enabled(context)) }
    var step by remember { mutableStateOf(com.noop.intervals.DistanceCuePrefs.step(context)) }
    val unit = if (distUnit == UnitSystem.IMPERIAL) "mi" else "km"
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Distance call-outs", style = NoopType.body, color = Palette.textPrimary, modifier = Modifier.weight(1f))
        RidgeToggle(checked = on, onCheckedChange = { on = it; com.noop.intervals.DistanceCuePrefs.setEnabled(context, it) })
    }
    if (on) {
        RidgeSegmentedPills(
            items = com.noop.intervals.DistanceCuePrefs.STEPS,
            selected = step,
            label = { "Every " + IndoorLaps.trim(it) + " " + unit },
            onSelect = { step = it; com.noop.intervals.DistanceCuePrefs.setStep(context, it) },
            modifier = Modifier.fillMaxWidth(),
            fill = true,
        )
        Text(
            "Your phone says the distance, the time for that stretch and your average heart rate over it.",
            style = NoopType.footnote, color = Palette.textTertiary,
        )
    }
    // Fork (Rick): out and back. Say the total; the phone calls the turnaround at half of it.
    var back by remember { mutableStateOf(com.noop.intervals.DistanceCuePrefs.returnOn(context)) }
    var totalText by remember { mutableStateOf(IndoorLaps.trim(com.noop.intervals.DistanceCuePrefs.returnTotal(context))) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Out and back", style = NoopType.body, color = Palette.textPrimary, modifier = Modifier.weight(1f))
        RidgeToggle(checked = back, onCheckedChange = { back = it; com.noop.intervals.DistanceCuePrefs.setReturnOn(context, it) })
    }
    if (back) {
        val total = totalText.toDoubleOrNull()?.takeIf { it > 0 }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = totalText,
                onValueChange = { v ->
                    totalText = v.filter { it.isDigit() || it == '.' }.take(5)
                    totalText.toDoubleOrNull()?.takeIf { it > 0 }?.let { com.noop.intervals.DistanceCuePrefs.setReturnTotal(context, it) }
                },
                singleLine = true,
                label = { Text("Total $unit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(120.dp),
            )
            Text(
                if (total != null) "Turn around at ${IndoorLaps.trim(total / 2)} $unit" else "Enter your total distance",
                style = NoopType.body, color = if (total != null) Palette.accent else Palette.textTertiary,
            )
        }
        Text(
            "At the halfway point the strap buzzes and your phone says Halfway, turn around. It tells you again when you're back.",
            style = NoopType.footnote, color = Palette.textTertiary,
        )
    }
}

/** Pick, add, edit or delete saved tracks. */
@Composable
internal fun IndoorTrackPickerDialog(selectedId: String?, onDismiss: () -> Unit, onPick: (IndoorTrack) -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val tracks = remember(revision) { IndoorTrackStore.tracks(context) }
    var editing by remember { mutableStateOf<IndoorTrack?>(null) }
    var adding by remember { mutableStateOf(tracks.isEmpty()) }

    if (adding || editing != null) {
        IndoorTrackEditorDialog(
            track = editing,
            onDismiss = {
                if (tracks.isEmpty()) onDismiss()
                adding = false; editing = null
            },
            onSave = { t ->
                IndoorTrackStore.upsert(context, t)
                adding = false; editing = null; revision++
                onPick(t)
            },
            onDelete = editing?.let { t -> { IndoorTrackStore.delete(context, t.id); revision++; editing = null } },
        )
        return
    }

    AlertDialog(
        // Fork: Ridge sheet colours and corners
        containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
        onDismissRequest = onDismiss,
        title = { Text("Indoor track") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tracks.forEach { t ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(t) },
                    ) {
                        RadioButton(selected = t.id == selectedId, onClick = { onPick(t) })
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = NoopType.body, color = Palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.lengthLabel(), style = NoopType.footnote, color = Palette.textTertiary)
                        }
                        TextButton(onClick = { editing = t }) { Text("Edit") }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { adding = true }) { Text("Add track") } },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Name plus either laps per mile or metres per lap. */
@Composable
internal fun IndoorTrackEditorDialog(
    track: IndoorTrack?,
    onDismiss: () -> Unit,
    onSave: (IndoorTrack) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(track?.name ?: "") }
    var byMeters by remember { mutableStateOf(track != null && track.lapsPerMile == null) }
    var value by remember {
        mutableStateOf(
            when {
                track == null -> ""
                track.lapsPerMile != null -> IndoorLaps.trim(track.lapsPerMile)
                else -> IndoorLaps.trim(track.lapMeters)
            },
        )
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val number = value.replace(',', '.').toDoubleOrNull()
    val valid = name.isNotBlank() && if (byMeters) IndoorLaps.validLapMeters(number) else IndoorLaps.validLapsPerMile(number)

    AlertDialog(
        // Fork: Ridge sheet colours and corners
        containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
        onDismissRequest = onDismiss,
        title = { Text(if (track == null) "Add a track" else "Edit track") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) },
                    label = { Text("Name (e.g. YMCA)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                RidgeSegmentedPills(
                    items = listOf(false, true),
                    selected = byMeters,
                    label = { if (it) "Metres per lap" else "Laps per mile" },
                    onSelect = { byMeters = it },
                    modifier = Modifier.fillMaxWidth(),
            fill = true,
                )
                OutlinedTextField(
                    value = value, onValueChange = { value = it.take(8) },
                    label = { Text(if (byMeters) "Metres per lap" else "Laps per mile") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (byMeters) "Most indoor tracks post this by the door. 200 m is a common size."
                    else "Usually posted at the track, for example 9 or 12 laps per mile.",
                    style = NoopType.footnote, color = Palette.textTertiary,
                )
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete this track", color = Palette.statusCritical)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                val n = number ?: return@Button
                val lapM = if (byMeters) n else IndoorLaps.lapMetersFromLapsPerMile(n)
                onSave(IndoorTrack(track?.id ?: IndoorTrackStore.newId(), name.trim(), lapM, if (byMeters) null else n))
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            // Fork: Ridge sheet colours and corners
            containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this track?") },
            text = { Text("Past workouts keep their laps and distance.") },
            confirmButton = { Button(onClick = { confirmDelete = false }) { Text("Keep it") } },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = Palette.statusCritical) }
            },
        )
    }
}

// MARK: - Live workout

/** Fork (Rick): during an indoor run, a one-line reminder that laps are entered at the end. */
@Composable
internal fun IndoorLapNote(workoutStartMs: Long) {
    val context = LocalContext.current
    LaunchedEffect(workoutStartMs) { IndoorLapSession.restoreIfNeeded(context) }
    val s by IndoorLapSession.state.collectAsState()
    if (!s.active || s.workoutStartMs != workoutStartMs) return
    Text(
        "Indoor track: ${s.track?.name ?: "track"}, ${s.track?.lengthLabel() ?: ""}. " +
            if (IndoorTrackStore.doubleTapLaps(context)) (if (s.laps > 0) "${s.laps} laps so far. " else "") + "Double-tap your WHOOP at each lap; confirm the count at End."
            else "Count your laps; type the number at End.",
        style = NoopType.subhead, color = Palette.textSecondary,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Laps, distance, last lap and pace, with a big Lap button. Only for the indoor workout in progress. */
@Composable
internal fun IndoorLapPanel(workoutStartMs: Long, activeElapsedS: Long) {
    val context = LocalContext.current
    LaunchedEffect(workoutStartMs) { IndoorLapSession.restoreIfNeeded(context) }
    val s by IndoorLapSession.state.collectAsState()
    if (!s.active || s.workoutStartMs != workoutStartMs) return
    val unit = UnitPrefs.distanceSystem(context)
    var ignoredAt by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val lastLapMs = if (s.taps.isNotEmpty()) IndoorLaps.lapDurationsMs(s.workoutStartMs, s.taps).last() else null
    val thisLapMs = now - (s.taps.lastOrNull() ?: s.workoutStartMs)
    val secPerKm = if (s.meters > 0) activeElapsedS / (s.meters / 1000.0) else null

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Metrics.gap), modifier = Modifier.fillMaxWidth()) {
            StatTile(label = "Laps", value = "${s.laps}", modifier = Modifier.weight(1f), accent = Palette.effortColor)
            StatTile(label = "Distance", value = UnitFormatter.distanceFromMeters(s.meters, unit), modifier = Modifier.weight(1f), accent = Palette.effortColor)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Metrics.gap), modifier = Modifier.fillMaxWidth()) {
            StatTile(label = "This lap", value = IndoorLaps.clock(thisLapMs), modifier = Modifier.weight(1f))
            StatTile(label = "Last lap", value = lastLapMs?.let { IndoorLaps.clock(it) } ?: "-", modifier = Modifier.weight(1f))
            StatTile(label = "Pace", value = UnitFormatter.paceFromSecPerKm(secPerKm, unit), modifier = Modifier.weight(1f))
        }
        Button(
            onClick = { if (!IndoorLapSession.lap(context, fromStrap = false)) ignoredAt = System.currentTimeMillis() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
            contentPadding = PaddingValues(vertical = 20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Color.White),
        ) {
            Text("LAP ${s.laps + 1}", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Text(
            if (now - ignoredAt < 4000) "That tap came within 10 seconds of the last lap, so it was not counted."
            else "${s.track?.name ?: "Track"} · ${s.track?.lengthLabel() ?: ""}. The Lap button is also in your notifications.",
            style = NoopType.footnote,
            color = if (now - ignoredAt < 4000) Palette.statusCritical else Palette.textTertiary,
        )
    }
}

/**
 * On the End prompt: type the number of laps (or nudge it with - and +). Fork (Rick): laps are entered here
 * rather than tapped during the run. The +/- buttons read the live count on each press, so quick presses
 * are never lost.
 */
@Composable
internal fun IndoorEndAdjust(workoutStartMs: Long) {
    val context = LocalContext.current
    val s by IndoorLapSession.state.collectAsState()
    if (!s.active || s.workoutStartMs != workoutStartMs) return
    val track = s.track ?: return
    val count = s.finalCount ?: s.laps
    val unit = UnitPrefs.distanceSystem(context)
    var text by remember(workoutStartMs) { mutableStateOf(if (count > 0) count.toString() else "") }
    // Keep the box in step when - or + changes the count.
    LaunchedEffect(count) { if ((text.toIntOrNull() ?: 0) != count) text = if (count > 0) count.toString() else "" }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 12.dp)) {
        Text("Laps on ${track.name.ifBlank { "the track" }}", style = NoopType.headline, color = Palette.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { IndoorLapSession.adjustFinalCount(-1) }) {
                Text("-", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter(Char::isDigit).take(3)
                    IndoorLapSession.setFinalCount(text.toIntOrNull() ?: 0)
                },
                placeholder = { Text("0") },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.textPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(110.dp),
            )
            OutlinedButton(onClick = { IndoorLapSession.adjustFinalCount(1) }) {
                Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "= " + UnitFormatter.distanceFromMeters(count * track.lapMeters, unit) +
                (if (s.laps > 0 && count != s.laps) " (you tapped ${s.laps})" else "") +
                " at ${track.lengthLabel()}",
            style = NoopType.subhead, color = Palette.textSecondary,
        )
    }
}

/**
 * On the End prompt for a run or walk with no GPS and no indoor track (a treadmill): type the distance
 * the machine shows. Fork (Rick). Left blank, the run saves with no distance, as before.
 */
@Composable
internal fun TreadmillEndEntry(workoutStartMs: Long, sport: String, gpsEnabled: Boolean) {
    val context = LocalContext.current
    val laps by IndoorLapSession.state.collectAsState()
    val hasTrack = laps.active && laps.workoutStartMs == workoutStartMs
    if (!com.noop.intervals.TreadmillEntry.applies(sport, gpsEnabled, hasTrack)) return
    val imperial = UnitPrefs.distanceSystem(context) == UnitSystem.IMPERIAL
    var text by remember(workoutStartMs) { mutableStateOf("") }
    val parsed = com.noop.intervals.TreadmillEntry.parseMeters(text, imperial)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 12.dp)) {
        Text("Distance from the treadmill", style = NoopType.headline, color = Palette.textPrimary)
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                text = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                com.noop.intervals.TreadmillEntry.set(
                    workoutStartMs, com.noop.intervals.TreadmillEntry.parseMeters(text, imperial),
                )
            },
            placeholder = { Text("0.00") },
            trailingIcon = { Text(if (imperial) "mi" else "km", color = Palette.textSecondary) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.textPrimary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(180.dp),
        )
        Text(
            if (text.isNotBlank() && parsed == null) "That doesn't look like a distance."
            else "Optional. You can also add it later with Edit on the workout.",
            style = NoopType.footnote,
            color = if (text.isNotBlank() && parsed == null) Palette.statusCritical else Palette.textTertiary,
        )
    }
}

// MARK: - Saved workout

/** Lap count, track, fastest and average lap, and each lap's time. */
@Composable
internal fun IndoorLapsSection(
    startTs: Long,
    onSetLaps: ((Int, (String) -> Unit) -> Unit)? = null,
    lapHr: (suspend (List<Pair<Long, Long>>) -> List<Int?>)? = null,
    divider: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val r = remember(startTs, rev) { IndoorLapStore.load(context, startTs) } ?: return
    val unit = UnitPrefs.distanceSystem(context)
    var editing by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    // Fork (Rick): fix the lap count after the run; distance, pace, calories, shoe miles and splits follow.
    if (editing && onSetLaps != null) {
        var text by remember { mutableStateOf(r.count.toString()) }
        val n = text.toIntOrNull()
        AlertDialog(
            // Fork: Ridge sheet colours and corners
            containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
            onDismissRequest = { editing = false },
            title = { Text("Laps on ${r.trackName.ifBlank { "the track" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.filter(Char::isDigit).take(3) },
                        singleLine = true, label = { Text("Laps") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (n != null) Text("= " + UnitFormatter.distanceFromMeters(n * r.lapMeters, unit), style = NoopType.subhead, color = Palette.textSecondary)
                }
            },
            confirmButton = {
                Button(enabled = n != null && n > 0, onClick = {
                    editing = false
                    onSetLaps(n ?: r.count) { m -> msg = m; rev++ }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
    divider()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Laps", style = NoopType.subhead, color = Palette.textPrimary, modifier = Modifier.weight(1f))
            if (onSetLaps != null) TextButton(onClick = { editing = true }) { Text("Edit laps") }
        }
        msg?.let { Text(it, style = NoopType.footnote, color = Palette.accent) }
        val length = if (r.lapsPerMile != null) "${IndoorLaps.trim(r.lapsPerMile)} laps per mile" else "${r.lapMeters.toInt()} m per lap"
        Text(
            "${r.count} laps on ${r.trackName.ifBlank { "the track" }} ($length) = ${UnitFormatter.distanceFromMeters(r.meters, unit)}",
            style = NoopType.body, color = Palette.textSecondary,
        )
        if (r.lapMs.isNotEmpty()) {
            val avg = r.lapMs.average().toLong()
            val fastest = r.lapMs.min()
            Text(
                "Fastest ${com.noop.intervals.RunClock.formatMs(fastest)} · average ${com.noop.intervals.RunClock.formatMs(avg)}",
                style = NoopType.footnote, color = Palette.textTertiary,
            )
            // Fork (Rick): one row per timed lap (time, pace, average heart rate), with a split row each mile.
            var hrs by remember(startTs, rev) { mutableStateOf<List<Int?>>(emptyList()) }
            if (lapHr != null) {
                LaunchedEffect(startTs, rev) {
                    hrs = runCatching { lapHr(r.lapStarts.zip(r.lapMs).map { (a, d) -> a to a + d }) }.getOrDefault(emptyList())
                }
            }
            fun paceOf(ms: Long, laps: Int): String =
                UnitFormatter.paceFromSecPerKm((ms / 1000.0) / (laps * r.lapMeters / 1000.0), unit)
            fun hrText(v: Int?): String = v?.let { "$it" } ?: "-"
            val perMile = r.lapsPerMile?.takeIf { it >= 1.0 && kotlin.math.abs(it - kotlin.math.round(it)) < 0.01 }?.let { kotlin.math.round(it).toInt() }
            Spacer(Modifier.height(4.dp))
            LapCells("Lap", "Time", "Pace", "HR", Palette.textTertiary, bold = true)
            r.lapMs.forEachIndexed { i, ms ->
                LapCells(
                    "${i + 1}", com.noop.intervals.RunClock.formatMs(ms), paceOf(ms, 1), hrText(hrs.getOrNull(i)),
                    if (ms == fastest) Palette.accent else Palette.textSecondary,
                )
                if (perMile != null && (i + 1) % perMile == 0) {
                    val from = i + 1 - perMile
                    val mileMs = r.lapMs.subList(from, i + 1).sum()
                    val mileHr = hrs.drop(from).take(perMile).filterNotNull().takeIf { it.isNotEmpty() }?.average()?.toInt()
                    LapCells(
                        "Mile ${(i + 1) / perMile}", com.noop.intervals.RunClock.formatMs(mileMs), paceOf(mileMs, perMile), hrText(mileHr),
                        Palette.textPrimary, bold = true,
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

/** Fork (Rick): one row of the indoor lap table. */
@Composable
private fun LapCells(lap: String, time: String, pace: String, hr: String, color: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        val w = if (bold) FontWeight.Bold else FontWeight.Normal
        Text(lap, style = NoopType.footnote, color = color, fontWeight = w, modifier = Modifier.weight(1f))
        Text(time, style = NoopType.footnote, color = color, fontWeight = w, modifier = Modifier.weight(1f))
        Text(pace, style = NoopType.footnote, color = color, fontWeight = w, modifier = Modifier.weight(1.3f))
        Text(hr, style = NoopType.footnote, color = color, fontWeight = w, modifier = Modifier.weight(0.6f))
    }
}
