package com.sgradio.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

val SG_ZONE: ZoneId = ZoneId.of("Asia/Singapore")

/** The five daily prayers. [field] is the column name in MUIS's timetable. */
enum class Prayer(val field: String, val label: String) {
    SUBUH("Subuh", "Fajr (Subuh)"),
    ZOHOR("Zohor", "Zuhur"),
    ASAR("Asar", "Asar"),
    MAGHRIB("Maghrib", "Maghrib"),
    ISYAK("Isyak", "Isyak"),
}

data class PrayerDay(val date: LocalDate, val syuruk: LocalTime?, val times: Map<Prayer, LocalTime>) {
    fun at(prayer: Prayer): ZonedDateTime? = times[prayer]?.let { ZonedDateTime.of(date, it, SG_ZONE) }
}

/**
 * MUIS's official Singapore prayer timetable, which MUIS publishes as open data on data.gov.sg
 * (dataset "Muslim Prayer Timetable (consolidated)"). Cached on the phone so alarms work offline.
 */
class PrayerTimetable private constructor(context: Context) {
    private val cacheFile = File(context.filesDir, "muis_prayer_times.json")

    @Volatile
    private var days: Map<LocalDate, PrayerDay> =
        runCatching { parse(cacheFile.readText()) }.getOrDefault(emptyMap())

    fun day(date: LocalDate): PrayerDay? = days[date]

    val hasData: Boolean get() = days.isNotEmpty()

    fun needsRefresh(): Boolean {
        val today = LocalDate.now(SG_ZONE)
        val last = days.keys.maxOrNull() ?: return true
        val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
        return last < today.plusDays(14) || ageMs > WEEK_MS
    }

    /** The next prayer from [now], today or tomorrow. */
    fun nextPrayer(now: ZonedDateTime): Pair<Prayer, ZonedDateTime>? {
        for (offset in 0L..1L) {
            val d = day(now.toLocalDate().plusDays(offset)) ?: continue
            for (p in Prayer.entries) {
                val t = d.at(p) ?: continue
                if (t.isAfter(now)) return p to t
            }
        }
        return null
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val body = download()
        val parsed = parse(body)
        if (parsed.isEmpty()) throw IOException("The timetable came back empty")
        cacheFile.writeText(body)
        days = parsed
    }

    private fun download(): String {
        val conn = URL(SOURCE_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "SunnyRadio/1.1 (personal Android app)")
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Newest 400 days of the timetable: covers today and everything MUIS has published ahead. */
        const val SOURCE_URL =
            "https://data.gov.sg/api/action/datastore_search?resource_id=d_a6a206cba471fe04b62dd886ef5eaf22&limit=400&sort=_id%20desc"
        private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

        @Volatile private var instance: PrayerTimetable? = null

        fun get(context: Context): PrayerTimetable =
            instance ?: synchronized(this) {
                instance ?: PrayerTimetable(context.applicationContext).also { instance = it }
            }

        internal fun parse(body: String): Map<LocalDate, PrayerDay> {
            val records = JSONObject(body).getJSONObject("result").getJSONArray("records")
            val out = HashMap<LocalDate, PrayerDay>()
            for (i in 0 until records.length()) {
                val r = records.getJSONObject(i)
                val date = runCatching { LocalDate.parse(r.optString("Date").trim()) }.getOrNull() ?: continue
                val times = Prayer.entries.mapNotNull { p ->
                    parseTime(r.optString(p.field), afternoon = p != Prayer.SUBUH)?.let { p to it }
                }.toMap()
                if (times.size == Prayer.entries.size) {
                    out[date] = PrayerDay(date, parseTime(r.optString("Syuruk"), afternoon = false), times)
                }
            }
            return out
        }

        /** Reads "13:09" (24-hour, 2026 onwards) and "1:09" (older 12-hour files). */
        private fun parseTime(raw: String, afternoon: Boolean): LocalTime? {
            val parts = raw.trim().split(':', '.')
            if (parts.size < 2) return null
            var h = parts[0].trim().toIntOrNull() ?: return null
            val m = parts[1].trim().take(2).toIntOrNull() ?: return null
            if (afternoon && h < 11) h += 12
            if (h !in 0..23 || m !in 0..59) return null
            return LocalTime.of(h, m)
        }
    }
}
