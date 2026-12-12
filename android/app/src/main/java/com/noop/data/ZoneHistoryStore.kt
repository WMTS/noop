package com.noop.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noop.analytics.LocalClock
import com.noop.analytics.ZoneEntry
import com.noop.analytics.ZoneHistory
import com.noop.analytics.ZoneTimeline
import com.noop.ui.NoopPrefs
import java.time.ZoneId

/**
 * Where the user's zone history is kept (RS-4a), so each past day is scored in the zone the user was in.
 *
 * Two lists: the zones the phone itself was seen in (from the moment it was seen), and the zones Health Connect's records
 * were written in, which fill the time before the phone's first entry. Kept on the phone only.
 */
object ZoneHistoryStore {
    private const val KEY_PHONE = "noop.zoneHistory.phone"
    private const val KEY_IMPORTED = "noop.zoneHistory.imported"

    private fun prefs(context: Context) = context.getSharedPreferences(NoopPrefs.NAME, Context.MODE_PRIVATE)

    /** Log the phone's current zone, if it differs from the last one logged. */
    @Synchronized
    fun recordCurrent(context: Context, nowSec: Long = System.currentTimeMillis() / 1000L) {
        val p = prefs(context)
        val entries = ZoneHistory.decode(p.getString(KEY_PHONE, null))
        val next = ZoneHistory.record(entries, nowSec, ZoneId.systemDefault().id)
        if (next !== entries) p.edit().putString(KEY_PHONE, ZoneHistory.encode(next)).apply()
    }

    /** Store the history taken from Health Connect records. The new read wins over the time it covers; entries from
     *  before it are kept, so an import that reads a shorter window never forgets an older zone. */
    @Synchronized
    fun setImported(context: Context, entries: List<ZoneEntry>) {
        if (entries.isEmpty()) return
        val p = prefs(context)
        val firstNew = entries.minOf { it.fromTs }
        val kept = ZoneHistory.decode(p.getString(KEY_IMPORTED, null)).filter { it.fromTs < firstNew }
        p.edit().putString(KEY_IMPORTED, ZoneHistory.encode((kept + entries).sortedBy { it.fromTs })).apply()
    }

    /** The clock the scoring engine reads: the phone's zones, with Health Connect's before them. */
    fun clock(context: Context): LocalClock {
        val p = prefs(context)
        val merged = ZoneHistory.merge(
            ZoneHistory.decode(p.getString(KEY_PHONE, null)),
            ZoneHistory.decode(p.getString(KEY_IMPORTED, null)),
        )
        return ZoneTimeline(merged, ZoneId.systemDefault())
    }
}

/** Logs a time-zone change when it happens, so the change is dated to the minute and not to the next app launch. */
class ZoneChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) ZoneHistoryStore.recordCurrent(context)
    }
}
