package com.noop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.noop.ui.ridge.GlassCard

/**
 * Fork (Rick): Ridge dropped the switch that turns the AI coach (Sage) on, so a phone that had it off in older
 * NOOP could never get it back. This card is that switch; on, Sage is the AI coach tile in Hub.
 */
@Composable
internal fun SageCoachSettingsCard() {
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("AI coach (Sage)", style = RidgeType.titleSm, color = Ridge.ink)
            RidgeToggleRow(
                title = "Show Sage",
                note = "Sage opens from the AI coach tile at the top of Hub. Your saved coach key is kept when it is off.",
                on = BottomBarStyleStore.coachEnabled,
                onChange = { BottomBarStyleStore.setCoachEnabled(context, it) },
            )
        }
    }
}
