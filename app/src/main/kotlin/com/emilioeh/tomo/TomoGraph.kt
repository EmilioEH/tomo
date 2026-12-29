package com.emilioeh.tomo

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import com.emilioeh.tomo.check.CheckModel
import com.emilioeh.tomo.check.PhoneFacts
import com.emilioeh.tomo.contracts.MidiCheck
import com.emilioeh.tomo.contracts.MidiCheckReport
import com.emilioeh.tomo.data.audio.AndroidAudioHost
import com.emilioeh.tomo.data.audio.PhoneCheck
import com.emilioeh.tomo.data.audio.TomoForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TomoApp : Application() {
    val graph by lazy { TomoGraph(this) }
}

/** Builds every part of Tomo by hand, once. The parts outlive the activity, so folding never restarts them. */
class TomoGraph(private val context: Context, midiCheck: MidiCheck = NoFm1Yet) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio by lazy { AndroidAudioHost(context) }

    val check by lazy {
        CheckModel(
            phoneSide = PhoneCheck(audio),
            fm1Side = PhoneCheck(audio),
            midi = midiCheck,
            scope = scope,
            facts = phoneFacts(),
            keepAwake = { if (it) TomoForegroundService.start(context) else TomoForegroundService.stop(context) },
        ).also(::stopWhenSwipedAway)
    }

    fun permissionChanged() = audio.permissionChanged()

    private fun stopWhenSwipedAway(check: CheckModel) {
        scope.launch {
            var wasOn = false
            TomoForegroundService.running.collect { on ->
                if (wasOn && !on) check.stop()
                wasOn = on
            }
        }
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

/** Holds the place of A3's createMidiCheck until that is on main. */
private object NoFm1Yet : MidiCheck {
    override suspend fun run() = MidiCheckReport(null, null, null, null, null, emptyList())
    override fun playTestNote(atNanos: Long) = false
}
