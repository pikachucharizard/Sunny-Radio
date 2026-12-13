package com.sgradio.app.data

import org.json.JSONObject

data class Station(
    val id: String,
    val name: String,
    val url: String,
    val altUrl: String? = null,
    val logo: String? = null,
    val tags: List<String> = emptyList(),
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Boolean = false,
    val homepage: String? = null,
    val popularity: Int = 0,
) {
    val subtitle: String
        get() = listOfNotNull(
            tags.take(3).joinToString(" · ").ifBlank { null },
            if (bitrate > 0) "$bitrate kbps" else null,
        ).joinToString("  •  ").ifBlank { language.ifBlank { "Live radio" } }

    val initials: String
        get() = name.split(' ', '-', '.', '_')
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "FM" }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("altUrl", altUrl ?: "")
        put("logo", logo ?: "")
        put("tags", tags.joinToString(","))
        put("language", language)
        put("codec", codec)
        put("bitrate", bitrate)
        put("hls", hls)
        put("homepage", homepage ?: "")
        put("popularity", popularity)
    }

    companion object {
        fun fromJson(o: JSONObject) = Station(
            id = o.getString("id"),
            name = o.getString("name"),
            url = o.getString("url"),
            altUrl = o.optString("altUrl").ifBlank { null },
            logo = o.optString("logo").ifBlank { null },
            tags = o.optString("tags").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            language = o.optString("language"),
            codec = o.optString("codec"),
            bitrate = o.optInt("bitrate"),
            hls = o.optBoolean("hls"),
            homepage = o.optString("homepage").ifBlank { null },
            popularity = o.optInt("popularity"),
        )

        /** Maps one record from the public Radio Browser directory. */
        fun fromRadioBrowser(o: JSONObject): Station? {
            val raw = o.optString("url").trim()
            val resolved = o.optString("url_resolved").trim().ifBlank { raw }
            val name = o.optString("name").trim()
            val id = o.optString("stationuuid")
            if (resolved.isBlank() || name.isBlank() || id.isBlank()) return null
            return Station(
                id = id,
                name = name,
                url = resolved,
                altUrl = raw.takeIf { it.isNotBlank() && it != resolved },
                logo = o.optString("favicon").trim().ifBlank { null },
                tags = o.optString("tags").split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct(),
                language = o.optString("language"),
                codec = o.optString("codec"),
                bitrate = o.optInt("bitrate"),
                hls = o.optInt("hls") == 1,
                homepage = o.optString("homepage").trim().ifBlank { null },
                popularity = o.optInt("clickcount"),
            )
        }
    }
}
