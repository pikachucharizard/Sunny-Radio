package com.sgradio.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/** Everything the user keeps on the phone: favourites, recently played, theme. No account, nothing leaves the device. */
class Library private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _favourites = MutableStateFlow(load(KEY_FAVS))
    val favourites: StateFlow<List<Station>> = _favourites

    private val _recents = MutableStateFlow(load(KEY_RECENTS))
    val recents: StateFlow<List<Station>> = _recents

    private val _theme = MutableStateFlow(prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM)
    val theme: StateFlow<String> = _theme

    fun isFavourite(id: String) = _favourites.value.any { it.id == id }

    fun toggleFavourite(station: Station) {
        val list = if (isFavourite(station.id)) {
            _favourites.value.filterNot { it.id == station.id }
        } else {
            _favourites.value + station
        }
        _favourites.value = list
        save(KEY_FAVS, list)
    }

    fun addRecent(station: Station) {
        val list = (listOf(station) + _recents.value.filterNot { it.id == station.id }).take(MAX_RECENTS)
        _recents.value = list
        save(KEY_RECENTS, list)
    }

    fun clearRecents() {
        _recents.value = emptyList()
        save(KEY_RECENTS, emptyList())
    }

    fun setTheme(theme: String) {
        _theme.value = theme
        prefs.edit().putString(KEY_THEME, theme).apply()
    }

    private fun load(key: String): List<Station> = runCatching {
        val arr = JSONArray(prefs.getString(key, "[]"))
        List(arr.length()) { Station.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(key: String, list: List<Station>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        private const val KEY_FAVS = "favourites"
        private const val KEY_RECENTS = "recents"
        private const val KEY_THEME = "theme"
        private const val MAX_RECENTS = 30

        @Volatile private var instance: Library? = null

        fun get(context: Context): Library =
            instance ?: synchronized(this) {
                instance ?: Library(context.applicationContext).also { instance = it }
            }
    }
}

/** Station list with an on-device cache, so the app opens instantly and still lists stations offline. */
class StationRepository(private val context: Context) {
    private fun cacheFile(country: Country) = File(context.filesDir, "stations_${country.code.lowercase()}.json")

    fun cached(country: Country): List<Station> = runCatching {
        val arr = JSONArray(cacheFile(country).readText())
        List(arr.length()) { Station.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    suspend fun refresh(country: Country): List<Station> = withContext(Dispatchers.IO) {
        val list = RadioBrowser.byCountry(country)
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        cacheFile(country).writeText(arr.toString())
        list
    }

    suspend fun searchWorldwide(query: String): List<Station> = withContext(Dispatchers.IO) {
        RadioBrowser.search(query)
    }
}
