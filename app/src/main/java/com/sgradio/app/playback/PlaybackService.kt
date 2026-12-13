package com.sgradio.app.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.sgradio.app.MainActivity
import com.sgradio.app.R
import com.sgradio.app.data.Station
import org.json.JSONObject
import android.media.AudioAttributes as PlatformAudioAttributes

/**
 * Plays streams in the background with lock-screen, notification and Bluetooth controls (Media3 handles those),
 * and owns the sleep timer and the prayer time alarm so both keep working when the app is closed.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())

    private var sleepUntil = 0L
    private var retriedId: String? = null
    private var ringtone: Ringtone? = null

    // Prayer alarm state
    private var alarmActive = false
    private var waitingForStream = false
    private var alarmTitle = ""

    private val sleepTicker = object : Runnable {
        override fun run() {
            if (tickSleep()) handler.postDelayed(this, 1_000)
        }
    }
    private val alarmAutoOff = Runnable { endAlarm() }
    private val streamTimeout = Runnable {
        if (alarmActive && waitingForStream && !player.isPlaying) playFallbackTone()
    }

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            val item = player.currentMediaItem
            val alt = item?.requestMetadata?.extras?.getString(KEY_ALT)
            if (item != null && !alt.isNullOrBlank() && retriedId != item.mediaId) {
                // First failure: try the station's other published address once.
                retriedId = item.mediaId
                player.setMediaItem(item.buildUpon().setUri(alt).setMimeType(null).build())
                player.prepare()
                player.play()
            } else if (alarmActive) {
                playFallbackTone()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                waitingForStream = false
                stopTone()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            session?.setSessionExtras(Bundle())
        }

        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val entry = metadata.get(i)
                if (entry is IcyInfo) {
                    val title = entry.title?.trim().orEmpty()
                    session?.setSessionExtras(Bundle().apply { putString(KEY_NOW_PLAYING, title) })
                }
            }
        }
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_SLEEP, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == CMD_SLEEP) {
                setSleep(args.getInt(ARG_MINUTES, 0))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            // The user picked a station: this is normal listening, not an alarm any more.
            retriedId = null
            cancelAlarmTimers()
            alarmActive = false
            stopTone()
            getSystemService(NotificationManager::class.java).cancel(TONE_NOTIFICATION_ID)
            if (sleepUntil == 0L) player.volume = 1f
            return Futures.immediateFuture(mediaItems.map { resolve(it) }.toMutableList())
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(listener)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(callback)
            .build()
        writeSleepUntil(0L)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ALARM -> startAlarm(
                intent.getStringExtra(EXTRA_STATION),
                intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.alarm_title),
            )
            ACTION_STOP_ALARM -> endAlarm()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopTone()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun resolve(item: MediaItem): MediaItem {
        val uri = item.requestMetadata.mediaUri ?: return item
        val hls = item.requestMetadata.extras?.getBoolean(KEY_HLS) == true
        return item.buildUpon()
            .setUri(uri)
            .setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else null)
            .build()
    }

    // ---- Sleep timer ----------------------------------------------------------------------

    private fun setSleep(minutes: Int) {
        sleepUntil = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        if (sleepUntil == 0L) player.volume = 1f
        writeSleepUntil(sleepUntil)
        handler.removeCallbacks(sleepTicker)
        handler.post(sleepTicker)
    }

    private fun writeSleepUntil(value: Long) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong(KEY_SLEEP_UNTIL, value).apply()
    }

    /** Runs once a second while the sleep timer is on. Returns whether to keep ticking. */
    private fun tickSleep(): Boolean {
        if (sleepUntil == 0L) return false
        val left = sleepUntil - System.currentTimeMillis()
        if (left <= 0L) {
            player.pause()
            player.volume = 1f
            sleepUntil = 0L
            writeSleepUntil(0L)
            return false
        }
        if (left < FADE_MS) player.volume = left / FADE_MS.toFloat()
        return true
    }

    // ---- Prayer time alarm ----------------------------------------------------------------

    private fun startAlarm(json: String?, title: String) {
        alarmTitle = title
        goForeground(ALARM_NOTIFICATION_ID, alarmNotification(getString(R.string.alarm_starting)))
        cancelAlarmTimers()
        stopTone()
        alarmActive = true
        // Every alarm switches itself off after 3 minutes, whether the radio or the backup tone is playing.
        handler.postDelayed(alarmAutoOff, ALARM_DURATION_MS)

        val station = json?.let { runCatching { Station.fromJson(JSONObject(it)) }.getOrNull() }
        if (station == null) {
            playFallbackTone()
            return
        }
        retriedId = null
        waitingForStream = true
        player.volume = 1f
        player.setMediaItem(resolve(station.toMediaItem()))
        player.prepare()
        player.play()
        // If the stream hasn't started in time, ring a normal alarm tone instead.
        handler.postDelayed(streamTimeout, STREAM_TIMEOUT_MS)
    }

    private fun endAlarm() {
        cancelAlarmTimers()
        stopTone()
        getSystemService(NotificationManager::class.java).cancel(TONE_NOTIFICATION_ID)
        if (alarmActive) {
            alarmActive = false
            waitingForStream = false
            player.stop()
            player.clearMediaItems()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun cancelAlarmTimers() {
        handler.removeCallbacks(alarmAutoOff)
        handler.removeCallbacks(streamTimeout)
    }

    private fun playFallbackTone() {
        if (ringtone?.isPlaying == true) return
        waitingForStream = false
        player.stop()
        goForeground(TONE_NOTIFICATION_ID, alarmNotification(getString(R.string.alarm_fallback)))
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
            audioAttributes = PlatformAudioAttributes.Builder()
                .setUsage(PlatformAudioAttributes.USAGE_ALARM)
                .build()
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            play()
        }
    }

    private fun stopTone() {
        ringtone?.stop()
        ringtone = null
    }

    private fun goForeground(id: Int, notification: Notification) {
        runCatching {
            ServiceCompat.startForeground(
                this, id, notification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        }
    }

    private fun alarmNotification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ALARM_CHANNEL, getString(R.string.alarm_channel), NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, PlaybackService::class.java).setAction(ACTION_STOP_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, ALARM_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_radio)
            .setContentTitle(alarmTitle.ifBlank { getString(R.string.alarm_title) })
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .addAction(0, getString(R.string.alarm_stop), stop)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_ALARM = "com.sgradio.app.ALARM"
        const val ACTION_STOP_ALARM = "com.sgradio.app.STOP_ALARM"
        const val EXTRA_STATION = "station"
        const val EXTRA_TITLE = "title"

        private const val PREFS = "playback"
        private const val KEY_SLEEP_UNTIL = "sleep_until"
        private const val ALARM_CHANNEL = "prayer_alarm"
        // Same id Media3 uses for its playback notification, so the alarm notice is replaced once audio starts.
        private const val ALARM_NOTIFICATION_ID = 1001
        private const val TONE_NOTIFICATION_ID = 2002
        private const val FADE_MS = 30_000L
        private const val ALARM_DURATION_MS = 3 * 60_000L
        private const val STREAM_TIMEOUT_MS = 25_000L

        fun sleepUntil(context: Context): Long =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SLEEP_UNTIL, 0L)
    }
}
