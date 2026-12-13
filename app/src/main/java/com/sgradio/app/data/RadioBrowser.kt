package com.sgradio.app.data

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client for the community-run Radio Browser directory (https://www.radio-browser.info).
 * Blocking calls: run them off the main thread.
 */
object RadioBrowser {
    private val hosts = listOf(
        "all.api.radio-browser.info",
        "de1.api.radio-browser.info",
        "de2.api.radio-browser.info",
        "fi1.api.radio-browser.info",
    )
    private const val USER_AGENT = "SunnyRadio/1.1 (personal Android app)"

    fun byCountry(country: Country): List<Station> =
        parse(get("/json/stations/bycountrycodeexact/${country.code}?hidebroken=true&order=clickcount&reverse=true&limit=500"))
            .featuredFirst(country.featured)

    fun search(query: String): List<Station> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        return parse(get("/json/stations/search?name=$q&hidebroken=true&order=clickcount&reverse=true&limit=60"))
    }

    /** Tells the directory a station was played, as its usage guidelines ask. */
    fun countClick(stationId: String) {
        runCatching { get("/json/url/$stationId") }
    }

    private fun get(path: String): String {
        var last: Exception? = null
        for (host in hosts) {
            try {
                val conn = URL("https://$host$path").openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("User-Agent", USER_AGENT)
                try {
                    if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode} from $host")
                    return conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("No directory server reachable")
    }

    private fun parse(body: String): List<Station> {
        val arr = JSONArray(body)
        val out = ArrayList<Station>(arr.length())
        for (i in 0 until arr.length()) {
            Station.fromRadioBrowser(arr.getJSONObject(i))?.let(out::add)
        }
        return out.dedupe()
    }
}

enum class Country(val code: String, val label: String, val featured: List<String>) {
    SG("SG", "Singapore", listOf("warna", "yes 933", "class 95", "987", "938", "kiss92", "one fm", "ria", "gold 905", "capital", "love 972", "ufm")),
    // Popular Malaysian names shown first; the rest of the list follows by popularity.
    MY(
        "MY", "Malaysia",
        listOf(
            "era", "hitz", "sinar", "suria", "best 104", "thr", "nasional", "kelantan", "minnal", "kool",
            "melody", "lagenda", "classic rock", "nasyid", "hot fm", "fly fm", "my fm", "ikim", "molek", "988",
        ),
    ),
}

fun List<Station>.featuredFirst(featured: List<String>): List<Station> {
    if (featured.isEmpty()) return this
    val (top, rest) = partition { s ->
        val name = s.name.lowercase()
        featured.any { name.contains(it) }
    }
    return top + rest
}

/** The directory often lists the same station several times; keep the most-played entry. */
fun List<Station>.dedupe(): List<Station> =
    groupBy { s ->
        val key = s.name.lowercase().filter { it.isLetterOrDigit() }
        key.ifEmpty { s.name.lowercase() }
    }
        .values
        .map { group -> group.maxBy { it.popularity } }
        .sortedByDescending { it.popularity }
