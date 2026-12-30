package com.emilioeh.tomo.data.audio

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioPlaybackCaptureConfiguration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper

/** Music and games, whatever app they come from, but never Tomo itself. */
internal fun appSoundRules(projection: MediaProjection, tomo: Int): AudioPlaybackCaptureConfiguration =
    AudioPlaybackCaptureConfiguration.Builder(projection)
        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
        .addMatchingUsage(AudioAttributes.USAGE_GAME)
        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
        .excludeUid(tomo)
        .build()

/** Lets Tomo hear another app, after Android asked him. */
interface AppSound {
    /** Android's own question. Its answer goes to [begin]. It is asked every time. */
    fun question(): Intent

    /**
     * With what he answered. [then] gets true once Tomo may listen as [CaptureOwner.APP_PLAYBACK].
     * [onEnded] comes when Android ends it, which it also does when the screen locks.
     */
    fun begin(resultCode: Int, data: Intent?, onEnded: () -> Unit, then: (Boolean) -> Unit)

    fun end()
}

class AppSoundBridge(private val context: Context) : AppSound {
    private val manager = context.getSystemService(MediaProjectionManager::class.java)
    private var ended: (() -> Unit)? = null

    override fun question(): Intent = manager.createScreenCaptureIntent()

    override fun begin(resultCode: Int, data: Intent?, onEnded: () -> Unit, then: (Boolean) -> Unit) {
        if (resultCode != Activity.RESULT_OK || data == null) return then(false)
        TomoForegroundService.share(context) { allowed ->
            val projection = if (!allowed) null else try {
                manager.getMediaProjection(resultCode, data)
            } catch (_: SecurityException) {
                null // Android took the yes back
            } catch (_: IllegalStateException) {
                null
            }
            projection?.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        if (AppSoundBridge.projection !== projection) return
                        val tell = ended
                        end()
                        tell?.invoke()
                    }
                },
                Handler(Looper.getMainLooper()),
            )
            AppSoundBridge.projection = projection
            ended = onEnded
            if (allowed && projection == null) TomoForegroundService.start(context) // back to being only a music app
            then(projection != null)
        }
    }

    override fun end() {
        val open = projection ?: return
        projection = null
        ended = null
        open.stop()
        TomoForegroundService.start(context) // back to being only a music app
    }

    internal companion object {
        /** There is only one at a time in the whole phone. */
        @Volatile var projection: MediaProjection? = null
    }
}
