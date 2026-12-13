package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noop.BuildConfig
import com.noop.ui.ridge.GlassCard

/**
 * Fork (Rick): What's new reads NOOP Runner's own notes and links to NOOP Runner's releases, in place of the
 * "Welcome to Noop Ridge" hero and Ridge's release cards. Ridge is still credited in About's footer.
 */
internal object RunnerReleaseNotes {
    const val RELEASES_URL = "https://github.com/WMTS/noop/releases"
}

@Composable
internal fun RunnerReleaseNotesBody() {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(Ridge.space4)) {
        AppChangelog.releases.filter { it.version.startsWith("Runner") }.forEach { release ->
            GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(Ridge.space5)) {
                Column(verticalArrangement = Arrangement.spacedBy(Ridge.space3)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NOOP Runner " + BuildConfig.VERSION_NAME, style = RidgeType.titleSm, color = Ridge.ink)
                        Text(release.title + " · " + release.date, style = RidgeType.bodySm, color = Ridge.inkMuted)
                    }
                    release.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(Ridge.brand))
                            Text(inlineBold(item), style = RidgeType.bodySm, color = Ridge.inkMuted, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Text(
            "All NOOP Runner builds on GitHub",
            style = RidgeType.bodySm.copy(fontWeight = FontWeight.SemiBold), color = Ridge.brand,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Ridge.radiusSm))
                .clickable { runCatching { uriHandler.openUri(RunnerReleaseNotes.RELEASES_URL) } }
                .padding(vertical = Ridge.space2),
        )
    }
}
