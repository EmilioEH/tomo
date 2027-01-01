package com.emilioeh.tomo

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.emilioeh.tomo.ui.coverJpeg
import com.emilioeh.tomo.audio.KotlinDspEngine
import com.emilioeh.tomo.check.CheckModel
import com.emilioeh.tomo.check.PhoneFacts
import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.data.audio.AndroidAudioHost
import com.emilioeh.tomo.data.audio.AppSound
import com.emilioeh.tomo.data.audio.AppSoundBridge
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.FileSampleDecoder
import com.emilioeh.tomo.data.audio.InstrumentShelf
import com.emilioeh.tomo.data.audio.Fm1Listener
import com.emilioeh.tomo.data.audio.PhoneCheck
import com.emilioeh.tomo.data.audio.RenderCall
import com.emilioeh.tomo.data.audio.SoundFiles
import com.emilioeh.tomo.data.audio.TomoForegroundService
import com.emilioeh.tomo.data.midi.createFm1Link
import com.emilioeh.tomo.data.midi.createMidiCheck
import com.emilioeh.tomo.data.storage.TomoStorage
import com.emilioeh.tomo.data.storage.createStorage
import com.emilioeh.tomo.fxsample.SoundFrom
import com.emilioeh.tomo.tape.PerformanceFiles
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    storage: TomoStorage = createStorage(context),
    link: Fm1Link = createFm1Link(context, storage.settings),
    midiCheck: MidiCheck = createMidiCheck(context),
    /** For a sound of his own from a file, or from another app. */
    val files: SoundFiles = FileSampleDecoder(context),
    val appSound: AppSound = AppSoundBridge(context),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = KotlinDspEngine()
    private val render = RenderCall(engine::renderBlock)

    val model = TomoModel(
        link, EngineSound(engine), storage.settings, audio, restartSound = { audio.start(render) }, scope, storage.sessions, storage.exporter,
        instruments = InstrumentShelf(context),
        cover = ::coverJpeg,
        performanceFiles = PerformanceFiles(File(context.filesDir, "performances")),
        ownSounds = storage.own,
        triesStore = TriesOnPhone(context),
    )

    /** The opening plays once each time Tomo starts, not when he folds or comes back. */
    var opened by mutableStateOf(false)

    val check = CheckModel(
        phoneSide = PhoneCheck(audio),
        fm1Side = PhoneCheck(audio),
        midi = midiCheck,
        scope = scope,
        facts = phoneFacts(),
        keepAwake = ::keepAwake,
        letGoOfFm1 = { withContext(Dispatchers.IO) { (midiCheck as? AutoCloseable)?.close() } },
    )

    val life = TomoLife(scope, model, link, audio, render, ::keepAwake, endCheck = check::finish, Fm1Listener(engine.fm1Input))

    init {
        TomoForegroundService.onSwipedAway = life::swipedAway
        // However it ended, Tomo stops listening to the other app right away.
        scope.launch { model.sound.state.map { it.catching?.from == SoundFrom.APP }.distinctUntilChanged().collect { if (!it) appSound.end() } }
    }

    /** Android wants to hear again what the notification is for, now that Tomo may listen. */
    fun permissionChanged() {
        if (TomoForegroundService.running.value) TomoForegroundService.start(context)
        audio.permissionChanged()
    }

    /** With his answer to Android's question about the other app. */
    fun recordApp(resultCode: Int, data: Intent?) = appSound.begin(resultCode, data, onEnded = model.sound::keep) { allowed ->
        if (allowed) model.sound.record(SoundFrom.APP)
        if (model.sound.state.value.catching == null) appSound.end()
    }

    fun openFile(uri: Uri) = model.sound.openFile { files.open(uri) }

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
