package com.noop.ui.ridge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.noop.data.HrSample
import com.noop.ui.NapEditContent
import com.noop.ui.Ridge
import java.util.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** RS-5a: the nap editor, a 40-minute nap at 10:00 with the heart rate dipping under it. Synthetic data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h700dp-xxhdpi")
class Rs5aSnapshotTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun napEditor() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val day = 1_796_083_200L                      // a midnight, UTC
        val start = day + 10 * 3_600L
        val end = start + 40 * 60L
        // Waking ~85 bpm, falling to ~57 inside the nap, synthetic.
        val hr = (day + 8 * 3_600L until day + 13 * 3_600L step 30L).map { t ->
            val inNap = t in start..end
            HrSample(deviceId = "t", ts = t, bpm = if (inNap) 57 + ((t / 30) % 3).toInt() else 82 + ((t / 30) % 7).toInt())
        }
        compose.setContent {
            Box(Modifier.background(Ridge.bg100).padding(20.dp).fillMaxWidth()) {
                NapEditContent(start * 1000L, end * 1000L, hr, {}, {}, {}, {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/snapshots/ridge/rs5a_nap_editor.png")
    }
}
