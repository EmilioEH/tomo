package com.emilioeh.tomo

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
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
import com.emilioeh.tomo.data.audio.Fm1Listener
import com.emilioeh.tomo.data.audio.PhoneCheck
import com.emilioeh.tomo.data.audio.RenderCall
import com.emilioeh.tomo.data.audio.SoundFiles
import com.emilioeh.tomo.data.audio.TomoForegroundService
import com.emilioeh.tomo.data.midi.createFm1Link
import com.emilioeh.tomo.data.midi.createMidiCheck
import com.emilioeh.tomo.data.storage.TomoStorage
import com.emilioeh.tomo.data.storage.createStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = KotlinDspEngine()
    private val render = RenderCall(engine::renderBlock)

    val model = TomoModel(
        link, EngineSound(engine), storage.settings, audio, restartSound = { audio.start(render) }, scope, storage.sessions, storage.exporter,
    )

    /** For a sound of his own from a file, or from another app. */
    val files: SoundFiles = FileSampleDecoder(context)
    val appSound: AppSound = AppSoundBridge(context)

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
    }

    fun permissionChanged() = audio.permissionChanged()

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
