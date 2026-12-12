package com.noop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noop.R

/**
 * Fork (Rick): DEPLETED · LOW · STEADY · STRONG · PUSH under the score rings. The word for today's Charge is
 * larger and coloured (red to green); the others are small and grey, separated by grey dots.
 */
@Composable
internal fun RunnerChargeScale(score: Double?) {
    if (score == null) return
    val words = listOf(
        R.string.today_synthesis_depleted, R.string.today_synthesis_low, R.string.today_synthesis_steady,
        R.string.today_synthesis_strong, R.string.today_synthesis_peak,
    )
    val active = when {
        score < 25 -> 0
        score < 50 -> 1
        score < 70 -> 2
        score < 88 -> 3
        else -> 4
    }
    // Larger type on wide screens (foldables, big phones); a step smaller on narrow ones so the row fits.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = Metrics.gap, end = Metrics.gap, bottom = Metrics.space16)) {
        val wide = maxWidth >= 400.dp
        val onStyle = NoopType.title2.copy(fontSize = if (wide) 26.sp else 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        val offStyle = NoopType.body.copy(fontSize = if (wide) 15.sp else 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            words.forEachIndexed { i, res ->
                if (i > 0) {
                    Text("·", style = offStyle, color = Palette.textTertiary, modifier = Modifier.padding(horizontal = if (wide) 7.dp else 4.dp))
                }
                val on = i == active
                Text(
                    uiString(res).uppercase(),
                    style = if (on) onStyle else offStyle,
                    color = if (on) runnerSynthesisColor(score) else Palette.textTertiary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Fork (Rick): Synthesis word colour, red (Depleted) through yellow (Steady) to green (Push). */
private fun runnerSynthesisColor(score: Double): Color = when {
    score < 25 -> Color(0xFFE5483B)
    score < 50 -> Color(0xFFF08A24)
    score < 70 -> Color(0xFFF2C53D)
    score < 88 -> Color(0xFF9BD14B)
    else -> Color(0xFF2ECC71)
}

