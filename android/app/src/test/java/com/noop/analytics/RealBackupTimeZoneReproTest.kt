package com.noop.analytics

import android.content.Context
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.noop.data.DataBackup
import com.noop.data.DeviceRegistry

import com.noop.data.WhoopDatabase
import com.noop.data.WhoopRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.TimeZone

/**
 * Local reproduction against a REAL backup (personal data, never committed): imports it, re-scores the recent days with
 * the phone in a given time zone (RS-4a), and prints what each day ends up with. `NOOP_REPRO_NOW` pins "now" (epoch s). Skipped unless `NOOP_BACKUP_FIXTURES` points at
 * a folder holding `NOOP_BACKUP_NAME`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RealBackupTimeZoneReproTest {

    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir: File? = System.getenv("NOOP_BACKUP_FIXTURES")?.let(::File)?.takeIf { it.isDirectory }
    private val saved = TimeZone.getDefault()

    @Before fun clean() { WhoopDatabase.close(); ctx.deleteDatabase(WhoopDatabase.DB_NAME) }
    @After fun tidy() { TimeZone.setDefault(saved); WhoopDatabase.close(); ctx.deleteDatabase(WhoopDatabase.DB_NAME) }

    private fun rescoreIn(zone: String) {
        assumeTrue("NOOP_BACKUP_FIXTURES not set", dir != null)
        val f = File(dir, System.getenv("NOOP_BACKUP_NAME") ?: "backup.noopbak.zip")
        assumeTrue("${f.name} not found", f.isFile)
        val r = runBlocking { withContext(Dispatchers.IO) { DataBackup.importFrom(ctx, Uri.fromFile(f), allowOversize = true) } }
        println("REPRO import -> $r")
        WhoopDatabase.close()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        val db = WhoopDatabase.get(ctx)
        val repo = WhoopRepository(db)
        val now = System.getenv("NOOP_REPRO_NOW")?.toLong() ?: (System.currentTimeMillis() / 1000L)
        runBlocking {
            IntelligenceEngine.analyzeRecent(
                repo = repo,
                importedDeviceId = "my-whoop",
                nowSeconds = now,
                // NOOP_REPRO_PROFILE "age,sex,weightKg,heightCm" (from the backup's settings.json); defaults otherwise.
                profile = System.getenv("NOOP_REPRO_PROFILE")?.split(',')?.let {
                    UserProfile(age = it[0].toDouble(), sex = it[1], weightKg = it[2].toDouble(), heightCm = it[3].toDouble())
                } ?: UserProfile(),
                ownerSource = RegistryDayOwnerSource(DeviceRegistry(db)),
                useExperimentalSleepV2 = true,
                // NOOP_REPRO_TRACE: print the sleep gate trace (every detected or rejected block, with its reason).
                sleepTraceSink = if (System.getenv("NOOP_REPRO_TRACE") != null) { l -> println("TRACE $l") } else null,
                clock = System.getenv("NOOP_REPRO_ZONES")?.let { ZoneTimeline(ZoneHistory.decode(it), java.time.ZoneId.of(zone)) },
            )
        }
        val h = db.openHelper.readableDatabase
        println("REPRO zone=$zone days (day | sleepMin | charge | effort | kcal)")
        h.query("SELECT day, totalSleepMin, recovery, strain, activeKcalEst FROM dailyMetric WHERE deviceId = 'my-whoop-noop' " +
            "AND day >= date(${now} - 21 * 86400, 'unixepoch') ORDER BY day").use { c ->
            while (c.moveToNext()) {
                fun d(i: Int) = if (c.isNull(i)) "-" else "%.0f".format(c.getDouble(i))
                println("REPRO zone=$zone ${c.getString(0)} | ${d(1)} | ${d(2)} | ${d(3)} | ${d(4)}")
            }
        }
        h.query("SELECT day, value FROM metricSeries WHERE deviceId = 'my-whoop-noop' AND key = 'body_age' ORDER BY day").use { c ->
            while (c.moveToNext()) println("REPRO zone=$zone bodyAge ${c.getString(0)} ${"%.1f".format(c.getDouble(1))}")
        }
        val tz = TimeZone.getDefault()
        h.query("SELECT startTs, endTs FROM sleepSession WHERE deviceId = 'my-whoop-noop' AND startTs >= ${now - 12 * 86_400L} ORDER BY startTs").use { c ->
            val fmt = java.text.SimpleDateFormat("MM-dd HH:mm").apply { timeZone = tz }
            while (c.moveToNext()) {
                println("REPRO zone=$zone sleep ${fmt.format(c.getLong(0) * 1000)} -> ${fmt.format(c.getLong(1) * 1000)} " +
                    "(${(c.getLong(1) - c.getLong(0)) / 60} min)")
            }
        }
    }

    /** The phone's zone comes from `NOOP_REPRO_ZONE`; `NOOP_REPRO_ZONES` ("fromTs|zoneId;…") is the zone history to score
     *  with, and without it every day takes the phone's current offset (the behaviour before RS-4a). */
    @Test fun rescoreInZone() = rescoreIn(System.getenv("NOOP_REPRO_ZONE") ?: "UTC")
}
