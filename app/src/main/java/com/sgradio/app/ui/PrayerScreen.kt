package com.sgradio.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sgradio.app.MainViewModel
import com.sgradio.app.alarm.PrayerAlarmSettings
import com.sgradio.app.alarm.PrayerAlarms
import com.sgradio.app.data.Prayer
import com.sgradio.app.data.SG_ZONE
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PrayerScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val version by vm.prayerVersion.collectAsStateWithLifecycle()
    val loading by vm.prayerLoading.collectAsStateWithLifecycle()
    val error by vm.prayerError.collectAsStateWithLifecycle()
    val alarm by vm.alarm.collectAsStateWithLifecycle()
    val warnaMissing by vm.warnaMissing.collectAsStateWithLifecycle()
    val is24 = DateFormat.is24HourFormat(context)
    val timeFmt = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", Locale.ENGLISH) }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH) }
    val shortFmt = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "EEE HH:mm" else "EEE h:mm a", Locale.ENGLISH) }

    var now by remember { mutableStateOf(ZonedDateTime.now(SG_ZONE)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = ZonedDateTime.now(SG_ZONE)
        }
    }
    var canSchedule by remember { mutableStateOf(PrayerAlarms.canSchedule(context)) }
    LifecycleResumeEffect(Unit) {
        canSchedule = PrayerAlarms.canSchedule(context)
        vm.refreshPrayerTimes()
        onPauseOrDispose { }
    }

    val today = now.toLocalDate()
    val day = remember(version, today) { vm.timetable.day(today) }
    val next = remember(version, now) { vm.timetable.nextPrayer(now) }
    val nextAlarm = remember(version, now, alarm) { PrayerAlarms.next(vm.timetable, alarm, now) }

    fun update(s: PrayerAlarmSettings) = vm.updateAlarm(s)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Dimens.xl),
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        ScreenHeader("Prayer times") {
            IconButton(onClick = { vm.refreshPrayerTimes(force = true) }, enabled = !loading) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload prayer times")
            }
        }
        Text(
            "${today.format(dayFmt)} · Singapore",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l),
        )

        // Next prayer, on a sunrise gradient
        if (next != null) {
            val (prayer, at) = next
            val left = Duration.between(now, at)
            val hours = left.toHours()
            val minutes = left.toMinutes() % 60
            Box(
                Modifier
                    .padding(horizontal = Dimens.l)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Dimens.radiusLarge))
                    .background(Rainbow.sunBrush)
                    .padding(Dimens.l)
            ) {
                Column {
                    Text("Next prayer", style = MaterialTheme.typography.labelLarge, color = Rainbow.onBright[2])
                    Text(
                        "${prayer.label} at ${at.format(timeFmt)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Rainbow.onBright[2],
                    )
                    Text(
                        if (hours > 0) "in ${hours}h ${minutes}m" else "in ${minutes}m",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Rainbow.onBright[2],
                    )
                }
            }
        }

        when {
            day == null && loading -> repeat(5) { SkeletonRow() }
            day == null -> EmptyState(
                Icons.Rounded.EventBusy,
                "Today's timetable isn't here yet",
                error ?: "MUIS may not have published this date yet. Tap below to check again.",
            ) {
                Button(onClick = { vm.refreshPrayerTimes(force = true) }) { Text("Try again") }
            }
            else -> {
                Prayer.entries.forEachIndexed { i, prayer ->
                    val time = day.at(prayer)
                    PrayerRow(
                        index = i,
                        prayer = prayer,
                        time = time?.format(timeFmt) ?: "--:--",
                        isNext = next?.first == prayer && next.second.toLocalDate() == today,
                        alarmOn = prayer in alarm.enabled,
                        early = prayer in alarm.early,
                        onAlarm = { on ->
                            update(alarm.copy(enabled = if (on) alarm.enabled + prayer else alarm.enabled - prayer))
                        },
                        onEarly = { on ->
                            update(alarm.copy(early = if (on) alarm.early + prayer else alarm.early - prayer))
                        },
                    )
                    if (prayer == Prayer.SUBUH && day.syuruk != null) {
                        Text(
                            "Syuruk (sunrise) ${day.syuruk.format(timeFmt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Dimens.xl),
                        )
                    }
                }
            }
        }

        // About the alarm
        SectionTitle("Radio prayer time alarm", 5)
        Column(Modifier.padding(horizontal = Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Text(
                "Turn on a prayer above and Sunny Radio plays Warna 94.2 at that time. Each alarm switches itself off after 3 minutes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Radio, contentDescription = null, tint = Rainbow.strong(3))
                Spacer(Modifier.width(Dimens.s))
                Text(
                    when {
                        alarm.station != null -> "Plays: ${alarm.station!!.name}"
                        warnaMissing -> "Couldn't find Warna 94.2 in the station list. A normal alarm tone will ring instead."
                        else -> "Looking for Warna 94.2…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (alarm.station == null && warnaMissing) {
                    TextButton(onClick = vm::findWarna) { Text("Retry") }
                }
            }
            if (alarm.enabled.isNotEmpty()) {
                Text(
                    when {
                        !canSchedule -> "Android needs your OK before alarms can ring on time."
                        nextAlarm != null -> "Next alarm: ${nextAlarm.prayer.label}, ${nextAlarm.at.format(shortFmt)}" +
                            if (nextAlarm.early) " (30 seconds early)" else ""
                        else -> "No alarm in the next week. Check the days below."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (!canSchedule && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Button(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("Allow alarms") }
            }
        }

        // Repeat days
        SectionTitle("Repeat", 6)
        Column(Modifier.padding(horizontal = Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            DayPicker(alarm.days, onChange = { d -> if (d != 0) update(alarm.copy(days = d)) })
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                TextButton(onClick = { update(alarm.copy(days = PrayerAlarmSettings.EVERY_DAY)) }) { Text("Every day") }
                TextButton(onClick = { update(alarm.copy(days = 0b0011111)) }) { Text("Weekdays") }
                TextButton(onClick = { update(alarm.copy(days = 0b1100000)) }) { Text("Weekends") }
            }
            OutlinedButton(onClick = { PrayerAlarms.test(context) }) {
                Icon(Icons.Rounded.Alarm, contentDescription = null)
                Spacer(Modifier.width(Dimens.s))
                Text("Try the alarm now")
            }
            Text(
                "Times from MUIS (Majlis Ugama Islam Singapura), via data.gov.sg.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PrayerRow(
    index: Int,
    prayer: Prayer,
    time: String,
    isNext: Boolean,
    alarmOn: Boolean,
    early: Boolean,
    onAlarm: (Boolean) -> Unit,
    onEarly: (Boolean) -> Unit,
) {
    Surface(
        color = Rainbow.soft(index),
        shape = RoundedCornerShape(Dimens.radius),
        modifier = Modifier
            .padding(horizontal = Dimens.l)
            .fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(Dimens.stripe)
                    .fillMaxHeight()
                    .background(Rainbow.bright[index])
            )
            Column(Modifier.padding(start = Dimens.m, end = Dimens.s, top = Dimens.s, bottom = Dimens.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            prayer.label + if (isNext) "  · next" else "",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Rainbow.strong(index),
                        )
                        Text(time, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                    Icon(
                        if (alarmOn) Icons.Rounded.Alarm else Icons.Rounded.AlarmOff,
                        contentDescription = null,
                        tint = if (alarmOn) Rainbow.strong(index) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(Dimens.s))
                    Switch(
                        checked = alarmOn,
                        onCheckedChange = onAlarm,
                        modifier = Modifier.semantics { contentDescription = "${prayer.label} alarm" },
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = early, enabled = alarmOn, role = Role.Checkbox, onValueChange = onEarly),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = early, onCheckedChange = null, enabled = alarmOn)
                    Spacer(Modifier.width(Dimens.xs))
                    Text(
                        "Ring 30 seconds before",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (alarmOn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
