package com.noop.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.noop.R
import com.noop.analytics.SleepEditGuard
import com.noop.data.HrSample
import com.noop.data.SleepSession
import com.noop.ui.ridge.RidgeButton
import com.noop.ui.ridge.RidgeButtonKind
import com.noop.ui.ridge.RidgeEyebrow
import com.noop.ui.ridge.RidgeSheet

/**
 * RS-5a: edit a nap's start and end on the day's heart-rate line, the same drag timeline and Start / End / Duration
 * tiles as the workout editor, without an activity type (a nap is a nap). Opened from the nap row on Today and from a
 * nap on the Sleep page. [loadHr] reads the day's heart rate; [onSave] receives a window already checked by
 * [SleepEditGuard.clampedEditWindow] (never in the future, never inverted).
 */
@Composable
internal fun NapEditSheet(
    nap: SleepSession,
    loadHr: suspend (fromSec: Long, toSec: Long) -> List<HrSample>,
    onDismiss: () -> Unit,
    onSave: (SleepSession, Long, Long) -> Unit,
) {
    val context = LocalContext.current
    var startMillis by remember(nap.deviceId, nap.startTs) { mutableLongStateOf(nap.effectiveStartTs * 1000L) }
    var endMillis by remember(nap.deviceId, nap.startTs) { mutableLongStateOf(nap.endTs * 1000L) }
    var dayHr by remember { mutableStateOf<List<HrSample>>(emptyList()) }
    val dayStartSec = startOfDayMillis(startMillis) / 1000L
    LaunchedEffect(dayStartSec) {
        dayHr = runCatching { loadHr(dayStartSec, dayStartSec + 86_400L) }.getOrDefault(emptyList())
    }
    RidgeSheet(onDismiss = onDismiss) {
        NapEditContent(
            startMillis = startMillis,
            endMillis = endMillis,
            dayHr = dayHr,
            onStartChange = { startMillis = it },
            onEndChange = { endMillis = it },
            onDismiss = onDismiss,
            onSave = {
                val safe = SleepEditGuard.clampedEditWindow(
                    startMillis / 1000L, endMillis / 1000L, System.currentTimeMillis() / 1000L,
                )
                if (safe == null) {
                    Toast.makeText(context, context.getString(R.string.nap_ridge_cant_save), Toast.LENGTH_SHORT).show()
                } else {
                    onSave(nap, safe.first, safe.second)
                    onDismiss()
                }
            },
        )
    }
}

/** The nap editor's body, apart from its sheet so it can be drawn in a snapshot test. */
@Composable
internal fun NapEditContent(
    startMillis: Long,
    endMillis: Long,
    dayHr: List<HrSample>,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val durationMin = ((endMillis - startMillis) / 60_000L).coerceAtLeast(0L)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.nap_ridge_edit_title),
                style = RidgeType.titleLg,
                color = Ridge.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nap_ridge_cancel), tint = Ridge.inkMuted)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RidgeEyebrow(stringResource(R.string.nap_ridge_start_end), Modifier.weight(1f))
            Text(stringResource(R.string.nap_ridge_drag), style = RidgeType.bodySm, color = Ridge.inkMuted)
        }
        WorkoutTimeDragTimeline(
            startMillis = startMillis,
            endMillis = endMillis,
            hr = dayHr,
            onStartChange = { newStart ->
                // The start never passes the end: a nap keeps at least a minute.
                onStartChange(newStart.coerceAtMost(endMillis - 60_000L))
            },
            onEndChange = { newEnd ->
                onEndChange(newEnd.coerceIn(startMillis + 60_000L, maxOf(startMillis + 60_000L, System.currentTimeMillis())))
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TimelineTile(stringResource(R.string.nap_ridge_start), timeOfDayLabel(startMillis), Modifier.weight(1f))
            TimelineTile(stringResource(R.string.nap_ridge_end), timeOfDayLabel(endMillis), Modifier.weight(1f))
            TimelineTile(
                stringResource(R.string.nap_ridge_duration),
                if (durationMin >= 60) "${durationMin / 60}h ${durationMin % 60}m" else "${durationMin}m",
                Modifier.weight(1f),
            )
        }
        Text(stringResource(R.string.nap_ridge_recalc), style = RidgeType.bodySm, color = Ridge.inkSubtle)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RidgeButton(stringResource(R.string.nap_ridge_cancel), onDismiss, modifier = Modifier.weight(1f), kind = RidgeButtonKind.Secondary)
            RidgeButton(
                stringResource(R.string.nap_ridge_save),
                onSave,
                modifier = Modifier.weight(1f),
                kind = RidgeButtonKind.Primary,
            )
        }
    }
}
