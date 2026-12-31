package com.emilioeh.tomo.data.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.midi.MidiManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.emilioeh.tomo.contracts.OutputRoute
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal class AndroidAudioBackend(private val context: Context) : AudioBackend {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    override var onChanged: () -> Unit = {}

    // Below onChanged, because Android may call back while this line still runs.
    private val devices = RouteWatcher(audio, context.getSystemService(MidiManager::class.java), main) { onChanged() }
    private var focus: AudioFocusRequest? = null

    override fun mayRecord() =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun takeFocus(onLost: () -> Unit): Boolean {
        giveUpFocus()
        // Lowering the volume for a short ping is left to Android; only a real loss stops Tomo.
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(MUSIC)
            .setOnAudioFocusChangeListener(
                { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost()
                },
                main,
            )
            .build()
        val granted = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) focus = request
        return granted
    }

    override fun giveUpFocus() {
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }

    override fun openOutput(wanted: OutputRoute): OutputPort? {
        val burst = audio.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()?.takeIf { it in 32..2_048 } ?: 256
        val smallest = AudioTrack.getMinBufferSize(OUTPUT_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        if (smallest <= 0) return null
        // Headphones, and Bluetooth most of all, take sound in bigger bites than the phone's own speaker. With less than one
        // of those in hand Android may play nothing at all, and hurrying gains nothing when the sound comes late anyway.
        val patient = wanted == OutputRoute.BLUETOOTH || wanted == OutputRoute.OTHER
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(MUSIC)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(OUTPUT_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(if (wanted == OutputRoute.BLUETOOTH) AudioTrack.PERFORMANCE_MODE_NONE else AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(maxOf(if (patient) smallest * 2 else smallest, burst * 8 * STEREO_FLOAT_BYTES))
                .build()
        } catch (_: UnsupportedOperationException) {
            return null
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        devices.output(wanted)?.let(track::setPreferredDevice)
        track.addOnRoutingChangedListener({ onChanged() }, main)
        return TrackPort(track, burst, maxOf(burst * 4, if (patient) smallest / STEREO_FLOAT_BYTES else 0)) { devices.routeOf(it) }
    }

    override fun outputs() = devices.outputs()

    override fun openInput(owner: CaptureOwner): OpenInput = when (owner) {
        CaptureOwner.USB_FM1 -> devices.fm1Input()?.let(::openFm1) ?: OpenInput.NotThere
        CaptureOwner.FOLD_MIC -> {
            val mic = devices.phoneMic()
            record(mic, micSource(), CapturePlan(OUTPUT_RATE, 1, null), "Phone mic")
                ?.let { OpenInput.Opened(it, null) } ?: OpenInput.Failed(BUSY)
        }
        CaptureOwner.APP_PLAYBACK -> openAppSound()
        CaptureOwner.IDLE -> OpenInput.NotThere
    }

    private fun openFm1(device: AudioDeviceInfo): OpenInput {
        val name = device.productName.toString()
        val plan = planFm1Capture(InputInfo(name, device.sampleRates.toList(), device.channelCounts.toList()))
        val port = record(device, MediaRecorder.AudioSource.VOICE_PERFORMANCE, plan, name)
            ?: record(device, MediaRecorder.AudioSource.MIC, plan.copy(channels = 2), name)
            ?: return OpenInput.Failed(BUSY)
        return OpenInput.Opened(port, plan.warning)
    }

    @SuppressLint("MissingPermission")
    private fun openAppSound(): OpenInput {
        val allowed = AppSoundBridge.projection ?: return OpenInput.Failed("Android has to ask you first.")
        val plan = CapturePlan(OUTPUT_RATE, 2, null)
        val record = try {
            AudioRecord.Builder()
                .setAudioFormat(formatOf(plan))
                .setAudioPlaybackCaptureConfig(appSoundRules(allowed, context.applicationInfo.uid))
                .setBufferSizeInBytes(bufferOf(plan))
                .build()
        } catch (_: UnsupportedOperationException) {
            return OpenInput.Failed(BUSY)
        } catch (_: IllegalStateException) {
            return OpenInput.Failed(BUSY) // he ended the sharing in the same moment
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return OpenInput.Failed(BUSY)
        }
        return OpenInput.Opened(RecordPort(record, null, "Another app", plan), null)
    }

    /** Sources that leave the sound alone. An echo canceller would erase the very clicks the setup check listens for. */
    private fun micSource() =
        if (audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") {
            MediaRecorder.AudioSource.UNPROCESSED
        } else {
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        }

    @SuppressLint("MissingPermission") // CaptureManager asks mayRecord() first
    private fun record(device: AudioDeviceInfo?, source: Int, plan: CapturePlan, name: String): InputPort? {
        val record = try {
            AudioRecord.Builder().setAudioSource(source).setAudioFormat(formatOf(plan)).setBufferSizeInBytes(bufferOf(plan)).build()
        } catch (_: UnsupportedOperationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        if (device != null) record.setPreferredDevice(device)
        record.addOnRoutingChangedListener({ onChanged() }, main)
        return RecordPort(record, device?.id, name, plan)
    }

    private fun formatOf(plan: CapturePlan) = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(plan.sampleRate).apply {
        when (plan.channels) {
            1 -> setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            2 -> setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            else -> setChannelIndexMask((1 shl plan.channels) - 1)
        }
    }.build()

    /** A quarter of a second. */
    private fun bufferOf(plan: CapturePlan) = plan.sampleRate / 4 * plan.channels * Short.SIZE_BYTES

    private companion object {
        const val OUTPUT_RATE = 48_000
        const val STEREO_FLOAT_BYTES = 8
        const val BUSY = "Android would not let Tomo listen. Close other apps that record, then try again."
        val MUSIC: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
}

private const val STAMP_EVERY_NANOS = 250_000_000L

private class TrackPort(private val track: AudioTrack, private val burst: Int, private val inHand: Int, private val routeOf: (AudioDeviceInfo) -> OutputRoute) : OutputPort {
    override val blockFrames: Int = generateSequence(burst) { it / 2 }.first { it <= 512 }

    private val clock = FrameClock(track.sampleRate)
    private val stamp = AudioTimestamp()
    private var nextStamp = 0L
    private var seenDropouts = 0

    override val route get() = track.routedDevice?.let { routeOf(it) }

    @Volatile
    private var delayNanos = -1L
    override val delayMs get() = delayNanos.takeIf { it >= 0 }?.let { it / 1e6 }
    override val dropouts get() = seenDropouts

    override fun play() {
        track.setBufferSizeInFrames(inHand)
        track.play()
    }

    override fun heardAtNanos(frame: Long): Long {
        val now = System.nanoTime()
        if (now >= nextStamp) {
            nextStamp = now + STAMP_EVERY_NANOS
            if (track.getTimestamp(stamp)) clock.onStamp(stamp.framePosition, stamp.nanoTime)
        }
        // Before the first stamp, assume the buffer is full and nothing else is in the way.
        val heardAt = if (clock.known) clock.nanosOf(frame) else now + track.bufferSizeInFrames * 1_000_000_000L / track.sampleRate
        if (clock.known) delayNanos = maxOf(0, heardAt - now)
        return heardAt
    }

    override fun write(block: FloatArray, frames: Int): Boolean {
        val dropouts = track.underrunCount
        if (dropouts > seenDropouts) {
            seenDropouts = dropouts
            // A little more room after each dropout, up to what was set aside at the start.
            track.setBufferSizeInFrames(track.bufferSizeInFrames + burst)
        }
        return track.write(block, 0, frames * 2, AudioTrack.WRITE_BLOCKING) == frames * 2
    }

    override fun halt() {
        track.pause()
        track.flush()
    }

    override fun release() = track.release()
}

private class RecordPort(
    private val record: AudioRecord,
    private val askedDevice: Int?,
    override val name: String,
    plan: CapturePlan,
) : InputPort {
    override val sampleRate = plan.sampleRate
    override val channels = plan.channels
    override val blockFrames = plan.sampleRate / 100 // 10 ms

    private val clock = FrameClock(sampleRate)
    private val stamp = AudioTimestamp()
    private var nextStamp = 0L

    @Volatile
    private var delayNanos = -1L
    override val delayMs get() = delayNanos.takeIf { it >= 0 }?.let { it / 1e6 }
    override val fromRightDevice get() = if (askedDevice == null) true else record.routedDevice?.let { it.id == askedDevice }

    override fun record() = record.startRecording()

    override fun soundedAtNanos(frame: Long): Long {
        val now = System.nanoTime()
        if (now >= nextStamp) {
            nextStamp = now + STAMP_EVERY_NANOS
            if (record.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                clock.onStamp(stamp.framePosition, stamp.nanoTime)
            }
        }
        // Called right after a block came in, so its last frame is the newest one.
        val soundedAt = if (clock.known) clock.nanosOf(frame) else now - blockFrames * 1_000_000_000L / sampleRate
        if (clock.known) delayNanos = maxOf(0, now - clock.nanosOf(frame + blockFrames))
        return soundedAt
    }

    override fun read(block: ShortArray): Int {
        val samples = record.read(block, 0, block.size, AudioRecord.READ_BLOCKING)
        return if (samples < 0) -1 else samples / channels
    }

    override fun halt() {
        if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
    }

    override fun release() = record.release()
}

internal class RealControlThread : ControlThread {
    private val worker = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "tomo-audio-control").apply { isDaemon = true } }

    override fun run(task: () -> Unit) = worker.execute(task)

    override fun repeat(task: () -> Unit) {
        worker.scheduleWithFixedDelay(task, 250, 250, TimeUnit.MILLISECONDS)
    }
}

internal class RealAudioThreads : AudioThreads {
    override fun start(name: String, step: () -> Boolean): AudioThreads.Loop {
        val loop = RealLoop(name, step)
        loop.thread.start()
        return loop
    }

    private class RealLoop(name: String, step: () -> Boolean) : AudioThreads.Loop {
        @Volatile
        private var wanted = true

        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var goOn = true
            while (goOn && wanted) goOn = step()
        }, name)

        override fun askToStop() { wanted = false }

        override fun waitUntilStopped(): Boolean {
            thread.join(500)
            return !thread.isAlive
        }
    }
}
