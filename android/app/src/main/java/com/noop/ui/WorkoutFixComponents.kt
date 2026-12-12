package com.noop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.noop.analytics.WorkoutSport
import com.noop.data.WorkoutRow
import com.noop.intervals.IndoorLapStore
import com.noop.intervals.IndoorTrack
import com.noop.intervals.IndoorTrackStore
import com.noop.intervals.StartPrefs

/**
 * Fork addition (Rick): fix a workout recorded on the phone after the fact.
 * - Change type: pick the right sport (e.g. started as Other by mistake, really a run).
 * - Add laps: a run or walk with no GPS route and no laps yet gets a track and a lap count; distance,
 *   pace, calories, interval splits and shoe miles follow (the same path as Edit laps).
 * Only for workouts the phone recorded or that were added by hand (source "manual").
 */
@Composable
internal fun WorkoutFixSection(vm: AppViewModel, row: WorkoutRow, divider: @Composable () -> Unit) {
    if (WorkoutEditing.classify(row.source) != WorkoutSource.MANUAL) return
    val context = LocalContext.current
    var sport by remember(row.startTs) { mutableStateOf(row.sport) }
    var msg by remember(row.startTs) { mutableStateOf<String?>(null) }
    var pickingSport by remember { mutableStateOf(false) }
    var pickingTrack by remember { mutableStateOf(false) }
    var lapTrack by remember { mutableStateOf<IndoorTrack?>(null) }
    var lapsAdded by remember(row.startTs) { mutableStateOf(false) }
    val hasLaps = remember(row.startTs, lapsAdded) { IndoorLapStore.load(context, row.startTs) != null }
    val canAddLaps = IndoorTrackStore.supports(sport) && !hasLaps && row.routePolyline == null

    divider()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Workout type", style = NoopType.subhead, color = Palette.textPrimary)
            Text("  $sport", style = NoopType.body, color = Palette.textSecondary, modifier = Modifier.weight(1f))
            TextButton(onClick = { pickingSport = true }) { Text("Change") }
        }
        if (canAddLaps) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No laps or GPS route on this workout.",
                    style = NoopType.footnote, color = Palette.textTertiary, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    // Straight to the lap count on the usual track; "Change track" is in that dialog.
                    val usual = IndoorTrackStore.defaultTrack(context)
                    if (usual != null) lapTrack = usual else pickingTrack = true
                }) { Text("Add laps") }
            }
        }
        msg?.let { Text(it, style = NoopType.footnote, color = Palette.accent) }
    }

    if (pickingSport) {
        val counts = remember { StartPrefs.counts(context) }
        val sports = remember { StartPrefs.orderByUse(WorkoutSport.all, { it.name }, counts) }
        AlertDialog(
            // Fork: Ridge sheet colours and corners
            containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
            onDismissRequest = { pickingSport = false },
            title = { Text("Workout type") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    sports.forEach { sp ->
                        Text(
                            sp.name,
                            style = NoopType.body,
                            color = if (sp.name == sport) Palette.accent else Palette.textPrimary,
                            modifier = Modifier.fillMaxWidth().clickable {
                                pickingSport = false
                                if (sp.name != sport) {
                                    vm.forkChangeSport(row.copy(sport = sport), sp.name) { m ->
                                        msg = m
                                        if (!m.startsWith("Couldn't")) sport = sp.name
                                    }
                                }
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickingSport = false }) { Text("Cancel") } },
        )
    }

    if (pickingTrack) {
        IndoorTrackPickerDialog(
            selectedId = IndoorTrackStore.defaultTrack(context)?.id,
            onDismiss = { pickingTrack = false },
            onPick = { t -> pickingTrack = false; lapTrack = t },
        )
    }

    lapTrack?.let { track ->
        var text by remember { mutableStateOf("") }
        val n = text.toIntOrNull()
        AlertDialog(
            // Fork: Ridge sheet colours and corners
            containerColor = Ridge.sheetTop, titleContentColor = Ridge.ink, textContentColor = Ridge.ink,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(Ridge.radiusXl),
            onDismissRequest = { lapTrack = null },
            title = { Text("Laps on ${track.name.ifBlank { "the track" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.filter(Char::isDigit).take(3) },
                        singleLine = true, label = { Text("Laps") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    TextButton(onClick = { lapTrack = null; pickingTrack = true }) { Text("Change track") }
                    if (n != null) {
                        Text(
                            "= " + UnitFormatter.distanceFromMeters(n * track.lapMeters, UnitPrefs.distanceSystem(context)),
                            style = NoopType.subhead, color = Palette.textSecondary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(enabled = n != null && n > 0, onClick = {
                    lapTrack = null
                    vm.forkAddIndoorLaps(row.copy(sport = sport), track, n ?: 0) { m ->
                        msg = m
                        if (!m.startsWith("Couldn't")) lapsAdded = true
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { lapTrack = null }) { Text("Cancel") } },
        )
    }
}
