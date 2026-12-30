package com.emilioeh.tomo.data.audio

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps Tomo's sound going while he folds the phone or looks at another app. From Android 17 on, sound without it goes
 * silent and nothing says so, so watch [running] instead of waiting for an error.
 */
class TomoForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mayRecord = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val wantProjection = intent?.getBooleanExtra(EXTRA_PROJECTION, false) == true || projectionWanted
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        if (mayRecord) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (wantProjection) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION

        val on = goForeground(types)
            || (mayRecord && goForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE))
            || goForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        _running.value = on
        _projectionRunning.value = on && wantProjection
        if (!on || (!wanted && !projectionWanted)) stopSelf()
        return START_NOT_STICKY
    }

    /** He swiped Tomo away, so he is done. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        onSwipedAway()
        stopSelf()
    }

    override fun onDestroy() {
        _running.value = false
        _projectionRunning.value = false
        super.onDestroy()
    }

    private fun goForeground(types: Int): Boolean = try {
        startForeground(NOTIFICATION_ID, notification(), types)
        true
    } catch (_: ForegroundServiceStartNotAllowedException) {
        false // Tomo was not on screen
    } catch (_: SecurityException) {
        false // Android does not allow the microphone or projection right now
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.tomo_service_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tomo_notification)
            .setContentTitle(getString(R.string.tomo_service_title))
            .setContentText(getString(R.string.tomo_service_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "tomo-on"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_PROJECTION = "tomo.projection"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        private val _projectionRunning = MutableStateFlow(false)
        val projectionRunning: StateFlow<Boolean> = _projectionRunning

        private var wanted = false
        private var projectionWanted = false

        /** Called when he swipes Tomo away. End the sound here. */
        var onSwipedAway: () -> Unit = {}

        /** Call while Tomo is on screen, and once more after he allows the microphone. False when Android says no. */
        fun start(context: Context): Boolean = try {
            wanted = true
            context.startForegroundService(Intent(context, TomoForegroundService::class.java))
            true
        } catch (_: ForegroundServiceStartNotAllowedException) {
            false
        }

        /** Upgrades the foreground service to include `mediaProjection` immediately after user consent. */
        fun startForProjection(context: Context): Boolean = try {
            wanted = true
            projectionWanted = true
            val intent = Intent(context, TomoForegroundService::class.java).putExtra(EXTRA_PROJECTION, true)
            context.startForegroundService(intent)
            true
        } catch (_: ForegroundServiceStartNotAllowedException) {
            projectionWanted = false
            false
        } catch (_: SecurityException) {
            projectionWanted = false
            false
        }

        /** Drops `mediaProjection` mode once app playback capture finishes. */
        fun endProjection(context: Context) {
            projectionWanted = false
            _projectionRunning.value = false
            if (wanted && _running.value) {
                runCatching {
                    context.startForegroundService(Intent(context, TomoForegroundService::class.java))
                }
            }
        }

        /**
         * Android closes an app that starts this service and ends it before it is up. So when it is still on its way,
         * it ends itself on arrival. Call [start] and [stop] from the main thread.
         */
        fun stop(context: Context) {
            wanted = false
            projectionWanted = false
            if (_running.value) context.stopService(Intent(context, TomoForegroundService::class.java))
        }
    }
}
