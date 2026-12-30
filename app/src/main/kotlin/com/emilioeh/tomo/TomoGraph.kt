package com.emilioeh.tomo

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.check.CheckModel
import com.emilioeh.tomo.check.PhoneFacts
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SettingsStore
import com.emilioeh.tomo.contracts.WavExporter
import com.emilioeh.tomo.data.audio.AndroidAudioHost
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.CaptureSink
import com.emilioeh.tomo.data.audio.FileSampleDecoder
import com.emilioeh.tomo.data.audio.MicSampler
import com.emilioeh.tomo.data.audio.PhoneCheck
import com.emilioeh.tomo.data.audio.PlaybackCaptureBridge
import com.emilioeh.tomo.data.audio.RenderCall
import com.emilioeh.tomo.data.audio.TomoForegroundService
import com.emilioeh.tomo.data.midi.createFm1Link
import com.emilioeh.tomo.data.midi.createMidiCheck
import com.emilioeh.tomo.data.storage.TomoStorage
import com.emilioeh.tomo.data.storage.createStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class TomoApp : Application() {
    val graph by lazy { makeGraph() }
    protected open fun makeGraph() = TomoGraph(this)
}

/** Builds every part of Tomo by hand, once. The parts outlive the activity, so folding never restarts them. */
class TomoGraph(
    private val context: Context,
    private val audio: AudioHost = AndroidAudioHost(context),
    settings: SettingsStore? = null,
    link: Fm1Link? = null,
    midiCheck: MidiCheck = createMidiCheck(context),
    sessions: SessionStore? = null,
    exporter: WavExporter? = null,
) {
    private val storage: TomoStorage? = if (settings == null || sessions == null || exporter == null) createStorage(context) else null
    private val actualSettings = settings ?: checkNotNull(storage).settings
    private val actualSessions = sessions ?: checkNotNull(storage).sessions
    private val actualExporter = exporter ?: checkNotNull(storage).exporter
    private val actualLink = link ?: createFm1Link(context, actualSettings)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = KotlinDspEngine()
    private val render = RenderCall(engine::renderBlock)

    private val micSampler = MicSampler(audio)
    private val fileDecoder = FileSampleDecoder(context)
    private val appCapture = PlaybackCaptureBridge(context, audio) { sound, stoppedBySystem ->
        scope.launch { model.onAppCaptureFinished(sound, stoppedBySystem) }
    }

    private var openRate = 0
    private var openChannels = 0
    private val fm1Capture = CaptureSink { samples, frames, channels, sampleRate, soundedAtNanos ->
        if (sampleRate != openRate || channels != openChannels) {
            engine.fm1Input.open(sampleRate, channels)
            openRate = sampleRate
            openChannels = channels
        }
        engine.fm1Input.write(samples, frames, soundedAtNanos)
    }

    val model: TomoModel = TomoModel(
        link = actualLink,
        phone = EngineSound(engine),
        settings = actualSettings,
        audio = audio.status,
        restartSound = { audio.start(render) },
        scope = scope,
        sessions = actualSessions,
        exporter = actualExporter,
        captureHooks = CaptureHooks(
            onStartMic = { route, onAutoStop -> micSampler.start(route, onAutoStop) },
            onStopMic = { micSampler.stop() },
            onStopApp = { appCapture.stop() },
        ),
    )

    val check = CheckModel(
        phoneSide = PhoneCheck(audio),
        fm1Side = PhoneCheck(audio),
        midi = midiCheck,
        scope = scope,
        facts = phoneFacts(),
        keepAwake = ::keepAwake,
        letGoOfFm1 = { withContext(Dispatchers.IO) { (midiCheck as? AutoCloseable)?.close() } },
    )

    val life = TomoLife(
        scope = scope,
        model = model,
        link = actualLink,
        audio = audio,
        render = render,
        keepAwake = ::keepAwake,
        endCheck = check::finish,
        fm1Capture = fm1Capture,
        onAudioStopped = {
            openRate = 0
            openChannels = 0
            engine.fm1Input.close()
        },
    )

    init {
        TomoForegroundService.onSwipedAway = life::swipedAway
        scope.launch {
            appCapture.state.collect { state ->
                model.updateAppSamplingState(state.seconds, state.notice)
            }
        }
    }

    fun permissionChanged() = audio.permissionChanged()

    fun importSampleFile(slot: Int, uri: Uri?) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { fileDecoder.decode(uri) }
            model.applyFileDecodeResult(slot, result)
        }
    }

    fun createAppCaptureIntent(slot: Int): Intent {
        model.selectSampleSlot(slot)
        return appCapture.createConsentIntent()
    }

    fun onAppCaptureConsent(slot: Int, resultCode: Int, data: Intent?) {
        if (appCapture.onConsentResult(resultCode, data)) {
            model.beginAppSampling(slot)
        }
    }

    private fun keepAwake(on: Boolean) {
        if (on) TomoForegroundService.start(context) else TomoForegroundService.stop(context)
    }

    private fun phoneFacts(): PhoneFacts {
        val memory = context.getSystemService(ActivityManager::class.java)
        return PhoneFacts(
            androidVersion = Build.VERSION.RELEASE,
            memoryClassMb = memory.memoryClass,
            largeMemoryClassMb = memory.largeMemoryClass,
            tomoVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown",
        )
    }
}
