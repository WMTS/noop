package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noop.intervals.HourlyHrv
import com.noop.intervals.HourlyHrvStore
import com.noop.ui.ridge.GlassCard
import com.noop.ui.ridge.RidgeSegmentedPills
import com.noop.ui.ridge.chart.PlotGeometry
import com.noop.ui.ridge.chart.RidgePlot
import com.noop.ui.ridge.chart.ScrubTip
import com.noop.ui.ridge.chart.heartAxis
import com.noop.ui.ridge.chart.ridgeEndRing
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Days drawn over each other. */
private const val OVERLAY_DAYS = 7

/**
 * Fork (Rick, asked for by Bill): the last seven days of HRV laid over each other by clock hour, on top of the usual
 * range for each hour. Stretches outside that range change colour. It compares a person with their own normal only and
 * says nothing about heart rhythm, so the wording stays "outside your usual".
 */
@Composable
internal fun RunnerHourlyHrvCard(vm: AppViewModel, accent: Color) {
    val context = LocalContext.current
    val is24h = ClockPrefs.uses24Hour(context)
    val deviceId = vm.activeStrapId
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    var days by remember(deviceId) { mutableStateOf<Map<LocalDate, List<Double?>>>(emptyMap()) }
    var loading by remember(deviceId) { mutableStateOf(true) }
    var selected by remember(deviceId) { mutableStateOf(today) }

    // Newest first, so the seven drawn days show while the older ones that feed the usual range are still being read.
    LaunchedEffect(deviceId) {
        for (back in 0..HourlyHrvStore.HISTORY_DAYS) {
            val day = today.minusDays(back.toLong())
            val hours = withContext(Dispatchers.Default) {
                runCatching { HourlyHrvStore.day(context, vm.repo, deviceId, day, zone) }.getOrNull()
            }
            if (hours != null && hours.any { it != null }) days = days + (day to hours)
        }
        loading = false
        withContext(Dispatchers.IO) { HourlyHrvStore.prune(context, today) }
    }

    val shown = remember(days) {
        (OVERLAY_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }.filter { it in days }
    }
    // The range waits for the whole history, so it never shifts under the reader while days are still loading.
    val usual = remember(days, loading) {
        if (loading) List(HourlyHrv.HOURS) { null } else HourlyHrv.usual(days.filterKeys { it != today }.values.toList())
    }

    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(Ridge.space3)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("HRV by hour", style = RidgeType.titleSm, color = Ridge.ink, modifier = Modifier.semantics { heading() })
                Text("The last 7 days over your usual day", style = TRN_SUB, color = Ridge.inkMuted)
            }
            if (shown.isEmpty()) {
                Text(
                    if (loading) "Reading your heartbeats..."
                    else "No hourly HRV in the last 7 days. Wear your strap and sync it. If this stays empty, turn on Continuous HRV capture in Settings and leave Overnight only off.",
                    style = TRN_SUB, color = Ridge.inkSubtle, modifier = Modifier.padding(vertical = 20.dp),
                )
                return@Column
            }
            val day = if (selected in shown) selected else shown.last()
            HourlyPlot(days, shown, day, usual, accent, is24h)
            HourlyLegend(accent, dayName(day, today), hasRange = usual.any { it != null })
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE))) {
                RidgeSegmentedPills(
                    items = shown, selected = day, onSelect = { selected = it },
                    label = { if (it == today) "Today" else it.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) },
                )
            }
            HourlyReadout(days.getValue(day), dayName(day, today), usual, loading, is24h)
            Text(
                "Each point is one hour, in ms. Time spent moving is left out, so gaps are normal. Hold and drag on the graph to read an hour. This compares you with your own past days and can't detect a heart rhythm problem.",
                style = TRN_LEGEND, color = Ridge.inkSubtle,
            )
        }
    }
}

@Composable
private fun HourlyPlot(
    days: Map<LocalDate, List<Double?>>,
    shown: List<LocalDate>,
    day: LocalDate,
    usual: List<HourlyHrv.Range?>,
    accent: Color,
    is24h: Boolean,
) {
    val picked = days.getValue(day)
    val axis = remember(days, shown, usual) {
        val all = shown.flatMap { days.getValue(it).filterNotNull() }
        // One wild hour must not flatten the rest: points above three times the middle sit at the top edge.
        val cap = HourlyHrv.median(all) * 3
        val band = usual.filterNotNull().takeIf { it.isNotEmpty() }?.let { r -> r.minOf { it.low }..r.maxOf { it.high }.coerceAtMost(cap) }
        heartAxis(all.map { it.coerceAtMost(cap) }, band, minSpan = 20.0, step = 5.0)
    }
    RidgePlot(
        n = HourlyHrv.HOURS, axis = axis, height = 190.dp, yLabel = { it.roundToInt().toString() },
        xLabels = listOf(0, 6, 12, 18).map { it to clockHour(it, is24h) },
        contentDescription = "HRV by hour for the last ${shown.size} days over the usual range",
        accent = accent,
        scrubY = { picked.getOrNull(it) },
        tip = { h ->
            picked.getOrNull(h)?.let { v ->
                ScrubTip(
                    "${v.roundToInt()} ms", clockHour(h, is24h),
                    usual.getOrNull(h)?.let { "usual ${it.low.roundToInt()} to ${it.high.roundToInt()}" },
                )
            }
        },
    ) { g ->
        usualBand(g, usual, Ridge.ink.copy(alpha = 0.10f))
        shown.filter { it != day }.forEach { d ->
            val hours = days.getValue(d)
            hourLine(g, hours, Ridge.inkSubtle.copy(alpha = 0.55f), 1.25.dp)
            outsideLines(g, hours, usual, Ridge.stateLow.copy(alpha = 0.60f), 1.5.dp)
        }
        hourLine(g, picked, accent, 3.dp)
        outsideLines(g, picked, usual, Ridge.stateLow, 3.5.dp)
        val last = picked.indexOfLast { it != null }
        if (last >= 0) ridgeEndRing(g, last, picked[last]!!, accent)
    }
}

/** What the picked day did, in words: each stretch outside the range, or that there was none. */
@Composable
private fun HourlyReadout(hours: List<Double?>, name: String, usual: List<HourlyHrv.Range?>, loading: Boolean, is24h: Boolean) {
    val stretches = HourlyHrv.outside(hours, usual)
    val lines = when {
        loading -> listOf("Working out your usual range...")
        hours.indices.none { hours[it] != null && usual[it] != null } ->
            listOf("Your usual range shows once an hour has ${HourlyHrv.MIN_DAYS} days of readings.")
        stretches.isEmpty() -> listOf("$name: inside your usual range.")
        else -> stretches.map { s ->
            val span = s.first..s.last
            val mean = span.mapNotNull { hours[it] }.average().roundToInt()
            val low = span.mapNotNull { usual[it]?.low }.average().roundToInt()
            val high = span.mapNotNull { usual[it]?.high }.average().roundToInt()
            val side = if (s.above) "above" else "below"
            "$name, ${clockHour(s.first, is24h)} to ${clockHour(s.last + 1, is24h)}: $side your usual. Averaged $mean ms, usually $low to $high."
        }
    }
    val flagged = !loading && stretches.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach {
            Text(it, style = TRN_SUB.copy(fontWeight = FontWeight.SemiBold), color = if (flagged) Ridge.stateLow else Ridge.inkMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HourlyLegend(accent: Color, picked: String, hasRange: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Ridge.space3), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendKey(accent, 3.dp, picked)
        LegendKey(Ridge.inkSubtle, 1.5.dp, "Other days")
        if (hasRange) {
            LegendKey(Ridge.ink.copy(alpha = 0.18f), 10.dp, "Usual range")
            LegendKey(Ridge.stateLow, 3.dp, "Outside it")
        }
    }
}

@Composable
private fun LegendKey(color: Color, thickness: Dp, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.width(16.dp).height(thickness).background(color, RoundedCornerShape(2.dp)))
        Text(text, style = TRN_LEGEND, color = Ridge.inkMuted)
    }
}

// MARK: - Drawing

/** Runs of hours next to each other for which [has] holds. */
private fun hourRuns(has: (Int) -> Boolean): List<IntRange> {
    val out = ArrayList<IntRange>()
    var start = -1
    for (h in 0..HourlyHrv.HOURS) {
        val on = h < HourlyHrv.HOURS && has(h)
        if (on && start < 0) start = h
        if (!on && start >= 0) {
            out.add(start until h)
            start = -1
        }
    }
    return out
}

/** The usual range as one shaded wave, broken where an hour has none. */
private fun DrawScope.usualBand(g: PlotGeometry, usual: List<HourlyHrv.Range?>, color: Color) {
    hourRuns { usual.getOrNull(it) != null }.filter { it.first < it.last }.forEach { run ->
        val path = Path()
        run.forEach { h ->
            val y = g.y(usual[h]!!.high)
            if (h == run.first) path.moveTo(g.x(h), y) else path.lineTo(g.x(h), y)
        }
        run.reversed().forEach { h -> path.lineTo(g.x(h), g.y(usual[h]!!.low)) }
        path.close()
        drawPath(path, color)
    }
}

/** A day's line. Unlike the daily charts it never bridges a missing hour. */
private fun DrawScope.hourLine(g: PlotGeometry, hours: List<Double?>, color: Color, width: Dp) =
    hourRuns { hours.getOrNull(it) != null }.forEach { strokeHours(g, hours, it, color, width) }

private fun DrawScope.outsideLines(g: PlotGeometry, hours: List<Double?>, usual: List<HourlyHrv.Range?>, color: Color, width: Dp) =
    HourlyHrv.outside(hours, usual).forEach { strokeHours(g, hours, it.first..it.last, color, width) }

private fun DrawScope.strokeHours(g: PlotGeometry, hours: List<Double?>, run: IntRange, color: Color, width: Dp) {
    if (run.first == run.last) {
        drawCircle(color, width.toPx(), Offset(g.x(run.first), g.y(hours[run.first]!!)))
        return
    }
    val path = Path()
    run.forEach { h ->
        val y = g.y(hours[h]!!)
        if (h == run.first) path.moveTo(g.x(h), y) else path.lineTo(g.x(h), y)
    }
    drawPath(path, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun clockHour(hour: Int, is24h: Boolean): String {
    val h = Math.floorMod(hour, 24)
    if (is24h) return String.format(Locale.US, "%02d:00", h)
    return "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"
}

private fun dayName(day: LocalDate, today: LocalDate): String =
    if (day == today) "Today" else day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
