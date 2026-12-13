package com.sgradio.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sgradio.app.alarm.PrayerAlarmSettings
import com.sgradio.app.alarm.PrayerAlarms
import com.sgradio.app.data.Country
import com.sgradio.app.data.Library
import com.sgradio.app.data.PrayerTimetable
import com.sgradio.app.data.RadioBrowser
import com.sgradio.app.data.Station
import com.sgradio.app.data.StationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = StationRepository(app)
    val library = Library.get(app)
    val timetable = PrayerTimetable.get(app)

    // ---- Stations --------------------------------------------------------------------------

    val country = MutableStateFlow(Country.SG)
    private val lists = Country.entries.associateWith { MutableStateFlow(repo.cached(it)) }
    private val refreshed = mutableSetOf<Country>()

    val stations: StateFlow<List<Station>> =
        combine(country, lists.getValue(Country.SG), lists.getValue(Country.MY)) { c, sg, my ->
            if (c == Country.SG) sg else my
        }.stateIn(viewModelScope, SharingStarted.Eagerly, lists.getValue(Country.SG).value)

    val loading = MutableStateFlow<Set<Country>>(emptySet())
    val errors = MutableStateFlow<Map<Country, String>>(emptyMap())

    val query = MutableStateFlow("")
    val tag = MutableStateFlow<String?>(null)
    val worldResults = MutableStateFlow<List<Station>?>(null)
    val worldLoading = MutableStateFlow(false)

    // ---- Prayer times and alarm ------------------------------------------------------------

    /** Bumped whenever the timetable changes, so screens re-read it. */
    val prayerVersion = MutableStateFlow(0)
    val prayerLoading = MutableStateFlow(false)
    val prayerError = MutableStateFlow<String?>(null)
    val alarm = MutableStateFlow(PrayerAlarms.load(app))
    val warnaMissing = MutableStateFlow(false)

    init {
        refresh()
        refreshPrayerTimes()
    }

    fun selectCountry(c: Country) {
        if (country.value == c) return
        country.value = c
        tag.value = null
        worldResults.value = null
        if (c !in refreshed) refresh()
    }

    fun refresh() {
        val c = country.value
        if (c in loading.value) return
        viewModelScope.launch {
            loading.value = loading.value + c
            errors.value = errors.value - c
            try {
                lists.getValue(c).value = repo.refresh(c)
                refreshed += c
            } catch (e: Exception) {
                if (lists.getValue(c).value.isEmpty()) {
                    errors.value = errors.value + (c to "Check your internet connection, then try again.")
                }
            } finally {
                loading.value = loading.value - c
            }
            if (c == Country.SG) findWarna()
        }
    }

    fun setQuery(q: String) {
        query.value = q
        worldResults.value = null
    }

    fun setTag(t: String?) {
        tag.value = t
    }

    fun searchWorldwide() {
        val q = query.value.trim()
        if (q.length < 2) return
        viewModelScope.launch {
            worldLoading.value = true
            worldResults.value = try {
                repo.searchWorldwide(q)
            } catch (e: Exception) {
                emptyList()
            }
            worldLoading.value = false
        }
    }

    fun onPlayed(station: Station) {
        library.addRecent(station)
        viewModelScope.launch(Dispatchers.IO) { RadioBrowser.countClick(station.id) }
    }

    fun refreshPrayerTimes(force: Boolean = false) {
        if (prayerLoading.value) return
        if (!force && !timetable.needsRefresh()) {
            PrayerAlarms.reschedule(app, alarm.value)
            return
        }
        viewModelScope.launch {
            prayerLoading.value = true
            try {
                timetable.refresh()
                prayerError.value = null
            } catch (e: Exception) {
                prayerError.value = if (timetable.hasData) null
                else "Couldn't load the MUIS prayer timetable. Check your internet connection, then try again."
            } finally {
                prayerLoading.value = false
                prayerVersion.value = prayerVersion.value + 1
                PrayerAlarms.reschedule(app, alarm.value)
            }
        }
    }

    fun updateAlarm(settings: PrayerAlarmSettings) {
        alarm.value = settings
        PrayerAlarms.save(app, settings)
        if (settings.station == null && settings.enabled.isNotEmpty()) findWarna()
    }

    /** Finds Warna 94.2 for the prayer alarm, first in the Singapore list, then by searching the directory. */
    fun findWarna() {
        if (alarm.value.station != null) return
        viewModelScope.launch {
            val local = lists.getValue(Country.SG).value.pickWarna()
            val found = local ?: withContext(Dispatchers.IO) {
                runCatching { RadioBrowser.search("warna").pickWarna() }.getOrNull()
            }
            if (found != null) {
                warnaMissing.value = false
                updateAlarm(alarm.value.copy(station = found))
            } else {
                warnaMissing.value = true
            }
        }
    }
}

private fun List<Station>.pickWarna(): Station? {
    val warna = filter { it.name.lowercase().contains("warna") }
    return warna.firstOrNull { s -> s.name.filter { it.isDigit() }.contains("942") } ?: warna.firstOrNull()
}

private val genericTags = setOf(
    "singapore", "malaysia", "sg", "my", "fm", "am", "radio", "online", "internet", "station", "stations",
    "live", "webradio",
)

/** The most common genres in the list, for the filter chips. */
fun topTags(stations: List<Station>): List<String> =
    stations.flatMap { it.tags }
        .filter { it !in genericTags && it.length in 2..18 }
        .groupingBy { it }
        .eachCount()
        .filter { it.value >= 2 }
        .entries
        .sortedByDescending { it.value }
        .take(10)
        .map { it.key }

/** Matches name, genre, or frequency ("942" finds "Warna 94.2"). */
fun filterStations(stations: List<Station>, query: String, tag: String?): List<Station> {
    val q = query.trim().lowercase()
    val compact = q.filter { it.isLetterOrDigit() }
    return stations.filter { s ->
        val tagOk = tag == null || tag in s.tags
        val name = s.name.lowercase()
        val queryOk = q.isEmpty() ||
            name.contains(q) ||
            s.tags.any { it.contains(q) } ||
            (compact.isNotEmpty() && name.filter { it.isLetterOrDigit() }.contains(compact))
        tagOk && queryOk
    }
}
