package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.OutputRoute
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.CaptureSink
import com.emilioeh.tomo.data.audio.CaptureStatus
import com.emilioeh.tomo.data.audio.HostStatus
import com.emilioeh.tomo.data.audio.RenderCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A phone with a speaker and whatever [plug] puts there. */
class FakeAudioHost(running: Boolean = false, private val log: (String) -> Unit = {}) : AudioHost {
    override val status = MutableStateFlow(HostStatus(running = running, route = OutputRoute.SPEAKER.takeIf { running }))
    var startsWith = 0
    var owner = CaptureOwner.IDLE
        private set
    var sink: CaptureSink? = null
        private set

    override fun start(render: RenderCall) { log("sound on"); status.update { HostStatus(running = true, outputDropouts = startsWith, wanted = it.wanted, outputs = it.outputs) } }
    override fun stop() { log("sound off"); status.update { it.copy(running = false) } }
    override fun setCapture(owner: CaptureOwner, sink: CaptureSink) {
        this.owner = owner
        this.sink = sink
        status.update { it.copy(capture = CaptureStatus(owner = owner, listening = owner != CaptureOwner.IDLE)) }
    }
    override fun permissionChanged() = Unit
    override fun useOutput(route: OutputRoute) = status.update { it.copy(wanted = route, route = route, lostOutput = null) }

    /** All that is there from now on. As with the real one, music that played through something else goes silent. */
    fun plug(vararg routes: OutputRoute) = status.update {
        val outputs = setOf(OutputRoute.SPEAKER) + routes
        if (it.running && it.wanted !in outputs) it.copy(outputs = outputs, lostOutput = it.wanted, route = OutputRoute.SPEAKER) else it.copy(outputs = outputs)
    }

    /** What he listened through is pulled out. */
    fun lose() = status.update { it.copy(outputs = setOf(OutputRoute.SPEAKER), lostOutput = it.wanted, route = OutputRoute.SPEAKER) }

    /** Plays into whatever is recording now. */
    fun hear(seconds: Double, channels: Int = 1, sound: (Int) -> Double = { kotlin.math.sin(it * 440 * 2 * Math.PI / 48_000) * .4 }) {
        val frames = (seconds * 48_000).toInt()
        val block = ShortArray(480 * channels)
        for (from in 0 until frames step 480) {
            for (i in 0 until 480) for (c in 0 until channels) block[i * channels + c] = (sound(from + i) * 32_767).toInt().toShort()
            sink?.onAudio(block, 480, channels, 48_000, 0L)
        }
    }
}
