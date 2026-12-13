package com.sgradio.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.sgradio.app.MainActivity
import com.sgradio.app.data.Prayer
import com.sgradio.app.data.PrayerTimetable
import com.sgradio.app.data.SG_ZONE
import com.sgradio.app.data.Station
import com.sgradio.app.playback.PlaybackService
import org.json.JSONObject
import java.time.ZonedDateTime

/**
 * Radio prayer time alarm.
 * enabled: prayers with the alarm on. early: prayers that ring 30 seconds before.
 * days: bit 0 = Monday … bit 6 = Sunday. station: what plays (Warna 94.2).
 */
data class PrayerAlarmSettings(
    val enabled: Set<Prayer> = emptySet(),
    val early: Set<Prayer> = emptySet(),
    val days: Int = EVERY_DAY,
    val station: Station? = null,
) {
    companion object {
        const val EVERY_DAY = 0b1111111
    }
}

data class NextAlarm(val prayer: Prayer, val at: ZonedDateTime, val early: Boolean)

object PrayerAlarms {
    private const val PREFS = "prayer_alarm"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_EARLY = "early"
    const val EXTRA_TEST = "test"
    const val EARLY_SECONDS = 30L

    fun load(context: Context): PrayerAlarmSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun prayers(key: String): Set<Prayer> =
            (p.getString(key, "") ?: "").split(',')
                .mapNotNull { name -> Prayer.entries.firstOrNull { it.name == name } }
                .toSet()
        return PrayerAlarmSettings(
            enabled = prayers("enabled"),
            early = prayers("early"),
            days = p.getInt("days", PrayerAlarmSettings.EVERY_DAY),
            station = p.getString("station", null)?.let {
                runCatching { Station.fromJson(JSONObject(it)) }.getOrNull()
            },
        )
    }

    fun save(context: Context, settings: PrayerAlarmSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("enabled", settings.enabled.joinToString(",") { it.name })
            .putString("early", settings.early.joinToString(",") { it.name })
            .putInt("days", settings.days)
            .putString("station", settings.station?.toJson()?.toString())
            .apply()
        reschedule(context, settings)
    }

    /** The next alarm to ring, looking up to a week ahead in the cached MUIS timetable. */
    fun next(
        timetable: PrayerTimetable,
        settings: PrayerAlarmSettings,
        now: ZonedDateTime = ZonedDateTime.now(SG_ZONE),
    ): NextAlarm? {
        if (settings.enabled.isEmpty() || settings.days == 0) return null
        for (offset in 0L..8L) {
            val date = now.toLocalDate().plusDays(offset)
            val mondayFirst = date.dayOfWeek.value - 1
            if (settings.days and (1 shl mondayFirst) == 0) continue
            val day = timetable.day(date) ?: continue
            var best: NextAlarm? = null
            for (p in Prayer.entries) {
                if (p !in settings.enabled) continue
                val time = day.at(p) ?: continue
                val early = p in settings.early
                val fire = if (early) time.minusSeconds(EARLY_SECONDS) else time
                if (fire.isAfter(now) && (best == null || fire.isBefore(best.at))) best = NextAlarm(p, fire, early)
            }
            if (best != null) return best
        }
        return null
    }

    fun canSchedule(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    fun reschedule(
        context: Context,
        settings: PrayerAlarmSettings = load(context),
        now: ZonedDateTime = ZonedDateTime.now(SG_ZONE),
    ) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(firePendingIntent(context, Intent(context, AlarmReceiver::class.java)))
        if (!canSchedule(context)) return
        val next = next(PrayerTimetable.get(context), settings, now) ?: return
        val fire = firePendingIntent(
            context,
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_PRAYER, next.prayer.name)
                .putExtra(EXTRA_EARLY, next.early),
        )
        val show = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // setAlarmClock: exact, rings in Doze, and shows the alarm icon in the status bar.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(next.at.toInstant().toEpochMilli(), show), fire)
    }

    /** Rings the alarm right now so the user can check it. */
    fun test(context: Context) {
        context.sendBroadcast(Intent(context, AlarmReceiver::class.java).putExtra(EXTRA_TEST, true))
    }

    private fun firePendingIntent(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = PrayerAlarms.load(context)
        val test = intent.getBooleanExtra(PrayerAlarms.EXTRA_TEST, false)
        val prayer = intent.getStringExtra(PrayerAlarms.EXTRA_PRAYER)
            ?.let { name -> Prayer.entries.firstOrNull { it.name == name } }
        val title = when {
            test -> "Testing your prayer time alarm"
            prayer == null -> "Prayer time"
            intent.getBooleanExtra(PrayerAlarms.EXTRA_EARLY, false) -> "${prayer.label} in 30 seconds"
            else -> "It's time for ${prayer.label}"
        }
        val start = Intent(context, PlaybackService::class.java)
            .setAction(PlaybackService.ACTION_ALARM)
            .putExtra(PlaybackService.EXTRA_STATION, settings.station?.toJson()?.toString())
            .putExtra(PlaybackService.EXTRA_TITLE, title)
        ContextCompat.startForegroundService(context, start)
        // Arm the next prayer. The small offset makes sure this one isn't picked again.
        if (!test) PrayerAlarms.reschedule(context, settings, ZonedDateTime.now(SG_ZONE).plusSeconds(5))
    }
}

/** Re-arms the alarm after a restart, an app update, or a clock or time zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerAlarms.reschedule(context)
    }
}
