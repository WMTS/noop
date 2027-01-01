package com.noop.ui

import com.noop.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector

// MARK: - AppChangelog (ported byte-for-byte from Strand/System/AppChangelog.swift)
//
// Single source of truth for the in-app "What's New" sheet and the expectation-setting
// copy used in onboarding. Mirrored from the macOS `AppChangelog` enum so every surface
// — macOS, Android, the repo CHANGELOG.md — tells the exact same story.
//
// Icon mapping (SF Symbol → Material, all verified to resolve in material-icons-extended):
//   flask           → Icons.Outlined.Science        (independent / experimental)
//   checkmark.seal  → Icons.Outlined.VerifiedUser   (the supported path)
//   hourglass       → Icons.Outlined.HourglassEmpty (scores build over time)
//   lock.shield     → Icons.Outlined.Shield         (everything stays on-device)

object AppChangelog {

    /**
     * Bump this when you add a release below. The "What's New" sheet shows automatically when the
     * stored last-seen version is behind this. (Decoupled from the bundle version on purpose.)
     */
    const val CURRENT_VERSION = RidgeReleaseNotes.VERSION

    data class Release(
        val version: String,
        val title: String,
        val date: String,
        val items: List<String>,
    )

    /** Newest first. */
    val releases: List<Release> = listOf(
        // B2-R (D4): the Ridge beta carries ONE entry; the earlier releases are no longer shown in the app. The text
        // lives in [RidgeReleaseNotes] so the What's new page, the Settings sheet and the Updates inbox read the same words.
        Release(
            version = RidgeReleaseNotes.VERSION,
            title = RidgeReleaseNotes.TITLE_ONE_LINE,
            date = RidgeReleaseNotes.DATE,
            items = RidgeReleaseNotes.items,
        ),
        // Fork (Rick): listed after the Ridge entry so first() stays Ridge's. What NOOP Runner adds, and how its numbers are worked out. Not a version bump, so the
        // sheet does not pop up by itself; it sits under the Ridge entry in Settings > What's new.
        Release(
            version = "Runner build 45",
            title = "NOOP Runner: running features and how they are calculated",
            date = "December 2026",
            items = listOf(
                "Interval timer. Warm-up, work and rest blocks, rounds, sets and cool-down, with saved programs and presets (Tabata, HIIT, run/walk 4:1, 6:1, 8:1, pyramid). Pick repetitions when you start (∞ repeats until you stop). Voice, beeps, a 3-2-1 countdown, phone vibration and a strap buzz call each change, and it keeps running with the screen off. More > Intervals.",
                "Run with intervals. Attach a program when you start a workout or mid-run. Each step's time, distance, pace and average and max heart rate are saved and shown on outdoor workouts.",
                "Distance call-outs. On outdoor (GPS) runs and walks your phone calls out every half mile: the distance so far, the time for that half mile and your average heart rate over it (for example: 1.5 miles. Split 7:42. Average heart rate 146). Choose every 0.25, 0.5 or 1 mile or kilometer, or turn it off, under Outdoor (GPS) when you start; the Miles / Kilometers switch at the top of the start options changes call-outs, distance and pace for this and later workouts (the same setting as Settings > Units). Paused time is left out of the split; heart rate comes from your chest strap when one is connected. Out and back: switch it on under Outdoor (GPS) and enter your total distance; at half of it the strap buzzes and your phone says Halfway, turn around, and it tells you when you're back at the full distance.",
                "Indoor track mode. For runs and walks, choose Outdoor (GPS) or Indoor track when you start. Indoor turns GPS off; save your track once as laps per mile (or metres per lap), keep your phone in your pocket and double-tap your WHOOP each time you pass your start line: the strap buzzes and the phone calls out the lap number and time. A second double-tap within 10 seconds is ignored, so an accidental extra tap does not add a lap. The saved workout lists every tapped lap with its time, pace and average heart rate, the fastest lap highlighted and a split row at each mile. When you press End the lap count is filled in from your taps; check it and fix it if needed (type it, or - and +). No taps? Just type the number. Got it wrong? Edit laps on the saved workout and the distance, pace, calories and shoe miles update. Distance is laps x lap length, and it feeds Health Connect too. Interval cues work indoors as usual, but the step-by-step Intervals table is left off indoor workouts.",
                "Treadmill distance. Start a Treadmill run (or a run or walk with GPS off and no indoor track) and the End prompt asks for the distance the treadmill shows, in miles or kilometers. It feeds pace, calories, shoe miles, Strava and Health Connect. Forgot? Tap Edit on the saved workout and type it in the Distance box; calories are re-costed from the new distance and your recorded time is kept.",
                "Run times to the hundredth. Runs (outdoor, treadmill, track and trail) show their time as minutes:seconds.hundredths, for example 19:04.37, on the finish card, the workout page and in the list, and indoor lap and mile split times do the same. The time is the active running time recorded when you press End, with pauses left out.",
                "Fix a saved workout. On a workout recorded in NOOP Runner, Workout type > Change fixes one started as the wrong type (calories are re-estimated, and an on-foot workout goes on your default shoes). The workout is changed in place, not copied. Runs and walks with no route and no laps can also get laps added (Add laps).",
                "Strava. Settings > Strava connects your own Strava account: paste the Client ID and Client Secret of a Strava API app (yours, or a friend's that allows 10 athletes; Strava requires a subscription for whoever creates it), tap Connect and approve. Workouts then upload when you press End, as a TCX file with heart rate, laps and the route, and an upload that fails for lack of signal retries later. Choose which workout types go, and whether to keep them off followers' feeds; Strava does not let apps make an activity private, so your Strava privacy setting applies. Keys and sign-in stay encrypted on your phone and carry over through updates.",
                "Send to Strava and Export TCX. Every saved workout has both buttons, so older runs can go too, and the TCX file also works with Strava's website upload, Garmin Connect and others.",
                "Chest strap for workouts. Pair any Bluetooth chest strap (Polar H10, H9, H7, Verity Sense, Garmin HRM, Wahoo TICKR and others) in Devices, pick it in Settings > Chest strap for workouts, and it connects only during workouts while your WHOOP stays connected for sleep and recovery. While the strap is sending, the workout's heart rate, HR alert and interval splits use it; if it drops out for 5 seconds the WHOOP takes over. Test connection checks it before a run.",
                "HRV by hour. On the HRV page (tap the HRV tile), the last 7 days are laid over each other hour by hour, on top of a shaded range for what is usual for you at that hour. Two or more hours in a row outside it change colour, and the line below says when and by how much. An hour is the middle of its 5-minute readings with time spent moving left out, and the range uses up to 28 past days (at least 5 for an hour). It compares you with yourself only; it can't detect a heart rhythm problem.",
                "Sleep page order. Right under the Sleep score: when you fell asleep, when you woke and your total sleep, then the sleep stages. Sleep debt, Hours vs Needed, Tonight and the rest follow.",
                "Start workout on Today. A Start workout card sits right under the score rings (hidden while a workout is running), and the Sleep ring shows the same score as the Sleep tab.",
                "Readiness in the score card and this week. The Readiness scale (Depleted to Push) and its one-line read sit under the rings in the score card, so the level shows once, and Today lists your workouts from Sunday to Saturday.",
                "Night ends when you get up. If your strap counts steps, the night stops at the first walk after which your heart rate never settles back to sleeping levels, so sitting up with coffee is not counted as sleep.",
                "Easier buttons mid-run. Pause and End are bigger, with bold white text and an icon each. Delete is a small link at the bottom of the screen and always asks 'Are you sure you want to delete your progress?', with Keep going as the big button.",
                "Heart-rate alert. Set a ceiling (stay below a bpm or the top of a zone), a floor (stay above a bpm or the bottom of a zone), or both for a range; Stay in zone sets both from one zone. Over the ceiling for 15 seconds you hear Slow down with two short buzzes; under the floor for 30 seconds you hear Pick it up with one long buzz, and it repeats at most once a minute. The floor stays quiet for the warm-up (5 minutes, adjustable), during interval rest and walk steps and while paused. Each workout shows its time in range, above and below. A target average is read out every 10 minutes. Start a workout > HR alert.",
                "Calories from distance. Runs and walks with a distance are costed with the ACSM running and walking equations: about 1 kcal per kg per km running and half that walking, whatever the pace. With intervals, each step is costed as a run or a walk, so walk breaks are not counted at running cost. Climbing adds ACSM's grade term (0.9 ml/kg per metre climbed running, 1.8 walking); descents are not credited. Workouts without a distance use heart rate (Keytel).",
                "Elevation gain. GPS workouts record how much you climbed, from the phone's barometer when it has one, otherwise from GPS altitude. Readings are smoothed and a climb only counts once it rises past a small threshold (2 m barometer, 5 m GPS), so sensor noise on flat ground adds nothing. Shown on the workout and used for calories.",
                "Smoother GPS distance. Each GPS fix is averaged with the two before it, and distance only builds once you have moved 4 m from the last counted point. Standing at a light or walking a break no longer adds distance from GPS wobble, which keeps distance, pace, splits, calories and shoe miles honest. The route map is left as recorded.",
                "Zones from your resting heart rate. Optional heart-rate reserve (Karvonen) zones: each zone starts at resting + 50/60/70/80/90% of (max - resting), using the strap's 7-day median resting heart rate, and follow it as it changes. Live zones, workout zones, zone coaching and the HR alert all use them. Settings > Runner heart rate.",
                "Max heart rate from your workouts. NOOP Runner finds the highest heart rate you held for 15 seconds in the past year of workouts (a 15-second average ignores one-off sensor spikes) and offers it as your max when it is above the current one. It never changes your max by itself. Settings > Runner heart rate.",
                "Shoe tracker. Several pairs, a default pair, a mileage limit, starting miles and retirement. Runs add their distance to the pair you pick. Settings > Shoes.",
                "Health Connect. Workouts share their interval segments or track laps, and active calories, as well as distance and heart rate. GPS routes are not shared.",
                "Each workout says how it was worked out. Workouts recorded in NOOP Runner list where their distance, calories and zones came from, in a How these numbers were worked out section.",
                "Version and updates. The version in About ends in the NOOP Runner build number (for example 12.2.4-runner.43), and Check for updates compares it with the newest NOOP Runner build on GitHub rather than with the original NOOP.",
            ),
        ),
    )

    /**
     * Expectation-setting points shown during onboarding and at the top of "What's New". This is the
     * “what is this and what should I expect” story, so people don't have to go read GitHub.
     */
    data class Expectation(
        val icon: ImageVector,
        val title: String,
        val body: String,
    )

    val expectations: List<Expectation> = listOf(
        Expectation(
            icon = Icons.Outlined.Science,
            title = uiString(R.string.l10n_app_changelog_independent_and_experimental_f9b65317),
            body = uiString(R.string.onboarding_expectation_independent_body),
        ),
        Expectation(
            icon = Icons.Outlined.VerifiedUser,
            title = uiString(R.string.l10n_app_changelog_whoop_4_0_is_the_supported_16893d9d),
            body = uiString(R.string.onboarding_expectation_whoop_support_body),
        ),
        Expectation(
            icon = Icons.Outlined.HourglassEmpty,
            title = uiString(R.string.l10n_app_changelog_your_scores_build_over_a_few_41388c54),
            body = uiString(R.string.onboarding_expectation_scores_body),
        ),
        Expectation(
            icon = Icons.Outlined.Shield,
            title = uiString(R.string.l10n_app_changelog_everything_stays_on_your_device_575125e9),
            body = uiString(R.string.onboarding_expectation_local_body),
        ),
    )
}
