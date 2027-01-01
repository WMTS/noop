package com.noop.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints

/**
 * Fork (Rick): where the scale's words go. Each word is centred under its own fifth of the track and never cut short.
 * When the widest lit word is wider than a fifth, only the lit word and two others are drawn: one each side, or the
 * next two inward when the lit word is at an end.
 */
internal object BandWords {

    /** Whether every word may be drawn. Judged on the widest LIT word, so one screen always shows the same count. */
    fun showsAll(litWidths: List<Int>, total: Int, gap: Int): Boolean =
        litWidths.isEmpty() || (litWidths.max() + gap) * litWidths.size <= total

    /** The words drawn on a small screen: the lit one and the two nearest it. */
    fun nearest(active: Int, count: Int): IntRange {
        if (count <= 3) return 0 until count
        val first = (active - 1).coerceIn(0, count - 3)
        return first..first + 2
    }

    /**
     * The left edge of each word in [shown], by index. The lit word keeps its place and the others move away from it
     * until [gap] separates them. A word that would leave the track is dropped.
     */
    fun place(widths: List<Int>, shown: IntRange, active: Int, total: Int, gap: Int): Map<Int, Int> {
        fun home(i: Int): Int {
            val centre = total * (2 * i + 1) / (2 * widths.size)
            return (centre - widths[i] / 2).coerceIn(0, (total - widths[i]).coerceAtLeast(0))
        }
        val out = mutableMapOf(active to home(active))
        var right = out.getValue(active) + widths[active]
        for (i in active + 1..shown.last) {
            val x = maxOf(home(i), right + gap)
            if (x + widths[i] > total) break
            out[i] = x
            right = x + widths[i]
        }
        var left = out.getValue(active)
        for (i in active - 1 downTo shown.first) {
            val x = minOf(home(i), left - gap - widths[i])
            if (x < 0) break
            out[i] = x
            left = x
        }
        return out
    }
}

/** The scale's words under its track, laid out by [BandWords]. */
@Composable
internal fun BandWordsRow(
    words: List<String>,
    active: Int,
    activeStyle: TextStyle,
    activeColor: Color,
    style: TextStyle,
    color: Color,
) {
    val measurer = rememberTextMeasurer()
    val litWidths = words.map { measurer.measure(it, activeStyle, softWrap = false, maxLines = 1).size.width }
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            words.forEachIndexed { i, word ->
                Text(
                    word,
                    style = if (i == active) activeStyle else style,
                    color = if (i == active) activeColor else color,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val gap = Ridge.space2.roundToPx()
        val total = constraints.maxWidth
        val shown = if (BandWords.showsAll(litWidths, total, gap)) words.indices else BandWords.nearest(active, words.size)
        val at = BandWords.place(placeables.map { it.width }, shown, active, total, gap)
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(total, height) {
            at.forEach { (i, x) -> placeables[i].placeRelative(x, (height - placeables[i].height) / 2) }
        }
    }
}
