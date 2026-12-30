package com.emilioeh.tomo.data.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.SoundRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppCaptureConfig(
    val matchUsages: List<Int>,
    val excludedUid: Int,
)

data class PlaybackCaptureState(
    val active: Boolean = false,
    val seconds: Float = 0f,
    val notice: String? = null,
    val lastSound: Sound? = null,
    val stoppedBySystem: Boolean = false,
)

internal interface ProjectionOps {
    fun startProjectionService(): Boolean
    fun stopProjectionService()
    fun acquireProjection(token: Any): ProjectionSession?
}

internal interface ProjectionSession {
    fun registerStopCallback(onStop: () -> Unit)
    fun openInputPort(config: AppCaptureConfig): InputPort?
    fun stop()
}

/**
 * Pure controller enforcing the exact Android `MediaProjection` playback-capture order (C23):
 * 1. Fresh user consent per session
 * 2. Foreground service started with `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION`
 * 3. `getMediaProjection(...)` + `registerCallback(...)`
 * 4. `AudioPlaybackCaptureConfiguration` with `USAGE_MEDIA` + `USAGE_GAME` + `excludeUid(myUid)`
 */
class PlaybackCaptureController internal constructor(
    private val ops: ProjectionOps,
    private val audio: AudioHost,
    private val myUid: Int,
    private val onFinished: (sound: Sound?, stoppedBySystem: Boolean) -> Unit = { _, _ -> },
) {
    private val _state = MutableStateFlow(PlaybackCaptureState())
    val state: StateFlow<PlaybackCaptureState> = _state.asStateFlow()

    @Volatile
    private var session: ProjectionSession? = null

    @Volatile
    private var recorder: SoundRecorder? = null

    var consentRequestCount: Int = 0
        private set

    var lastConfig: AppCaptureConfig? = null
        private set

    fun requestConsent(): Boolean {
        consentRequestCount++
        return true
    }

    /** Handles the result of the single-use consent prompt. Returns `true` if capture started. */
    fun onConsentResult(granted: Boolean, token: Any?): Boolean {
        if (!granted || token == null) {
            _state.value = PlaybackCaptureState(active = false, notice = null)
            return false
        }
        if (!ops.startProjectionService()) {
            _state.value = PlaybackCaptureState(
                active = false,
                notice = "Android could not start recording from another app.",
            )
            return false
        }
        val acquired = ops.acquireProjection(token)
        if (acquired == null) {
            ops.stopProjectionService()
            _state.value = PlaybackCaptureState(
                active = false,
                notice = "Android could not start recording from another app.",
            )
            return false
        }

        // Register the stop callback before starting capture so screen lock preserves audio.
        acquired.registerStopCallback { finishCapture(stoppedBySystem = true) }

        val config = AppCaptureConfig(
            matchUsages = listOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME),
            excludedUid = myUid,
        )
        lastConfig = config
        val rec = SoundRecorder(channels = 2)
        session = acquired
        recorder = rec
        _state.value = PlaybackCaptureState(active = true)

        val host = audio as? AndroidAudioHost
        if (host != null) {
            host.attachAppPlayback { acquired.openInputPort(config) }
        }
        audio.setCapture(CaptureOwner.APP_PLAYBACK) { samples, frames, channels, sampleRate, _ ->
            feedPcm(samples, frames, channels, sampleRate)
        }
        return true
    }

    internal fun feedPcm(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int) {
        val rec = recorder ?: return
        val keepGoing = rec.write(samples, frames, channels, sampleRate)
        val notice = if (rec.silentSeconds >= SILENCE_THRESHOLD_SECONDS) SILENT_APP_MESSAGE else null
        _state.value = _state.value.copy(
            active = keepGoing,
            seconds = rec.seconds,
            notice = notice,
        )
        if (!keepGoing) {
            finishCapture(stoppedBySystem = false)
        }
    }

    fun recent(): FloatArray = recorder?.recent() ?: FloatArray(SoundRecorder.RECENT)

    fun stop(): Sound? = finishCapture(stoppedBySystem = false)

    private fun finishCapture(stoppedBySystem: Boolean): Sound? {
        val currentSession = session ?: return null
        session = null
        val rec = recorder
        recorder = null

        val sound = rec?.finish()
        runCatching { currentSession.stop() }
        (audio as? AndroidAudioHost)?.attachAppPlayback(null)
        audio.setCapture(CaptureOwner.IDLE)
        ops.stopProjectionService()

        _state.value = PlaybackCaptureState(
            active = false,
            seconds = sound?.let { it.frames / 48_000f } ?: 0f,
            notice = if (stoppedBySystem && sound != null) "Recording paused when the screen locked. Your sound was kept." else _state.value.notice,
            lastSound = sound,
            stoppedBySystem = stoppedBySystem,
        )
        onFinished(sound, stoppedBySystem)
        return sound
    }

    companion object {
        const val SILENCE_THRESHOLD_SECONDS: Float = 3.0f
        const val SILENT_APP_MESSAGE: String = "This app doesn't allow recording"
    }
}

/** Android wrapper around [PlaybackCaptureController] using `MediaProjectionManager`. */
class PlaybackCaptureBridge(
    context: Context,
    audio: AudioHost,
    onFinished: (sound: Sound?, stoppedBySystem: Boolean) -> Unit = { _, _ -> },
) {
    private val appContext = context.applicationContext
    private val projectionManager = appContext.getSystemService(MediaProjectionManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    val controller = PlaybackCaptureController(
        ops = object : ProjectionOps {
            override fun startProjectionService(): Boolean =
                TomoForegroundService.startForProjection(appContext)

            override fun stopProjectionService() {
                TomoForegroundService.endProjection(appContext)
            }

            override fun acquireProjection(token: Any): ProjectionSession? {
                val data = token as? Intent ?: return null
                val projection = projectionManager?.getMediaProjection(android.app.Activity.RESULT_OK, data) ?: return null
                return AndroidProjectionSession(projection, mainHandler)
            }
        },
        audio = audio,
        myUid = Process.myUid(),
        onFinished = onFinished,
    )

    val state: StateFlow<PlaybackCaptureState> = controller.state

    fun createConsentIntent(): Intent {
        controller.requestConsent()
        return projectionManager.createScreenCaptureIntent()
    }

    fun onConsentResult(resultCode: Int, data: Intent?): Boolean =
        controller.onConsentResult(granted = resultCode == android.app.Activity.RESULT_OK && data != null, token = data)

    fun recent(): FloatArray = controller.recent()

    fun stop(): Sound? = controller.stop()
}

private class AndroidProjectionSession(
    private val projection: MediaProjection,
    private val handler: Handler,
) : ProjectionSession {
    private var callback: MediaProjection.Callback? = null

    override fun registerStopCallback(onStop: () -> Unit) {
        val cb = object : MediaProjection.Callback() {
            override fun onStop() = onStop()
        }
        callback = cb
        projection.registerCallback(cb, handler)
    }

    @SuppressLint("MissingPermission")
    override fun openInputPort(config: AppCaptureConfig): InputPort? {
        val builder = AudioPlaybackCaptureConfiguration.Builder(projection)
        for (usage in config.matchUsages) {
            builder.addMatchingUsage(usage)
        }
        // Exclude Tomo's own UID only (never combine with addMatchingUid()).
        builder.excludeUid(config.excludedUid)
        val captureConfig = builder.build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(48_000)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        val bufferBytes = 48_000 / 4 * 2 * Short.SIZE_BYTES
        val record = try {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        } catch (_: Exception) {
            return null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        return SimpleRecordPort(record, "App playback", 48_000, 2)
    }

    override fun stop() {
        callback?.let { runCatching { projection.unregisterCallback(it) } }
        callback = null
        runCatching { projection.stop() }
    }
}

private class SimpleRecordPort(
    private val record: AudioRecord,
    override val name: String,
    override val sampleRate: Int,
    override val channels: Int,
) : InputPort {
    override val blockFrames: Int = sampleRate / 100
    override val delayMs: Double? = null
    override val fromRightDevice: Boolean = true

    override fun record() = record.startRecording()
    override fun soundedAtNanos(frame: Long): Long = System.nanoTime()
    override fun read(block: ShortArray): Int {
        val got = record.read(block, 0, block.size, AudioRecord.READ_BLOCKING)
        return if (got < 0) -1 else got / channels
    }
    override fun halt() {
        if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
    }
    override fun release() = record.release()
}
