package com.sgradio.app.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.sgradio.app.data.Station
import org.json.JSONObject

const val KEY_ALT = "alt_url"
const val KEY_HLS = "hls"
const val KEY_STATION = "station_json"
const val KEY_NOW_PLAYING = "now_playing"
const val CMD_SLEEP = "com.sgradio.app.SLEEP"
const val ARG_MINUTES = "minutes"

fun Station.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(KEY_ALT, altUrl)
        putBoolean(KEY_HLS, hls)
        putString(KEY_STATION, toJson().toString())
    }
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setStation(name)
                .setArtist(subtitle)
                .setArtworkUri(logo?.let { Uri.parse(it) })
                .build()
        )
        // The URI travels in request metadata because items sent from a controller to the session lose their local URI.
        .setRequestMetadata(
            MediaItem.RequestMetadata.Builder()
                .setMediaUri(Uri.parse(url))
                .setExtras(extras)
                .build()
        )
        .build()
}

fun MediaItem.station(): Station? =
    requestMetadata.extras?.getString(KEY_STATION)?.let {
        runCatching { Station.fromJson(JSONObject(it)) }.getOrNull()
    }
