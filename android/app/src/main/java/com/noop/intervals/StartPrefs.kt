package com.noop.intervals

import android.content.Context
import org.json.JSONObject

/**
 * Fork addition (Rick): what the Start a workout sheet remembers between workouts.
 *
 * - How often each sport was started, so the list puts the most-used sports first (no Recent section).
 * - The last sport started, pre-selected when the sheet opens.
 * - The last interval program and its repetitions (or "none" when the last start had none).
 * - Per sport: the last shoes and whether GPS was on.
 *
 * HR alert, indoor/outdoor, the indoor track, distance call-outs and Out and back already remember
 * themselves in their own stores.
 */
object StartPrefs {
    private const val NAME = "runner_start"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** Pure: sports ordered by start count, most first; equal counts keep the catalogue order. */
    fun <T> orderByUse(items: List<T>, name: (T) -> String, counts: Map<String, Int>): List<T> =
        items.withIndex()
            .sortedWith(compareByDescending<IndexedValue<T>> { counts[name(it.value).lowercase()] ?: 0 }.thenBy { it.index })
            .map { it.value }

    /**
     * Pure: first-run counts from the old most-recent-first Recent list, so the list does not start flat.
     * The most recent gets the highest count (size), the oldest 1.
     */
    fun seedFromRecents(recents: List<String>): Map<String, Int> =
        recents.withIndex().associate { (i, n) -> n.trim().lowercase() to (recents.size - i) }

    fun counts(ctx: Context, recents: () -> List<String> = { emptyList() }): Map<String, Int> {
        val raw = p(ctx).getString("counts", null)
        if (raw == null) {
            val seeded = seedFromRecents(recents())
            saveCounts(ctx, seeded)
            return seeded
        }
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.optInt(it, 0) }
        }.getOrDefault(emptyMap())
    }

    private fun saveCounts(ctx: Context, counts: Map<String, Int>) {
        val o = JSONObject()
        counts.forEach { (k, v) -> o.put(k, v) }
        p(ctx).edit().putString("counts", o.toString()).apply()
    }

    fun lastSport(ctx: Context): String? = p(ctx).getString("lastSport", null)

    /** Lower-case key used for per-sport settings. */
    private fun key(sport: String) = sport.trim().lowercase()

    /** Saved program id, or null when the last start had no intervals. */
    fun lastProgramId(ctx: Context): String? = p(ctx).getString("lastProgram", null)
    fun lastRounds(ctx: Context): Int? = if (p(ctx).contains("lastRounds")) p(ctx).getInt("lastRounds", 0) else null

    /** Last shoes for [sport]: null = never chosen for it (caller falls back), "" = chosen None. */
    fun lastShoe(ctx: Context, sport: String): String? = p(ctx).getString("shoe." + key(sport), null)

    /** Last GPS choice for [sport], or null when never started. */
    fun lastGps(ctx: Context, sport: String): Boolean? =
        if (p(ctx).contains("gps." + key(sport))) p(ctx).getBoolean("gps." + key(sport), false) else null

    /** Record a confirmed start. */
    fun recordStart(
        ctx: Context,
        sport: String,
        programId: String?,
        rounds: Int?,
        shoeId: String?,
        gpsOn: Boolean,
    ) {
        val counts = counts(ctx).toMutableMap()
        counts[key(sport)] = (counts[key(sport)] ?: 0) + 1
        saveCounts(ctx, counts)
        val e = p(ctx).edit()
            .putString("lastSport", sport)
            .putString("shoe." + key(sport), shoeId ?: "")
            .putBoolean("gps." + key(sport), gpsOn)
        if (programId != null) e.putString("lastProgram", programId) else e.remove("lastProgram")
        if (programId != null && rounds != null) e.putInt("lastRounds", rounds) else e.remove("lastRounds")
        e.apply()
    }
}
