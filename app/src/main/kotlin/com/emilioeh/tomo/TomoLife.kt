package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.CaptureOwner
import com.emilioeh.tomo.data.audio.Fm1Listener
import com.emilioeh.tomo.data.audio.RenderCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** When the sound and the FM-1 are on, and who has them: playing, or "Check my setup". Main thread only. */
class TomoLife(
    private val scope: CoroutineScope,
    private val model: TomoModel,
    private val link: Fm1Link,
    private val audio: AudioHost,
    private val render: RenderCall,
    private val keepAwake: (Boolean) -> Unit,
    /** Ends a check that is running and waits until it has let go of the sound. */
    private val endCheck: suspend () -> Unit,
    private val fm1Sound: Fm1Listener,
    private val meter: PlayMeter = PlayMeter(),
) {
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking
    private var onScreen = false
    private var on = false
    private var looking: Job? = null

    /** The sound turns on a moment after we ask. Until then the status still has the gaps of the check before it. */
    private var oldGaps = 0

    private val awake = Awake(scope, busy = { model.keepsPlaying }, ::turnOn, letGo = { model.play.letGo() }, ::turnOff)

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            audio.status.collect { now ->
                if (now.capture.owner != CaptureOwner.USB_FM1 || !now.capture.listening) fm1Sound.gone()
                if (!now.running || now.outputDropouts < oldGaps) oldGaps = 0
                if (on && oldGaps == 0) { if (now.running) meter.sound(true, now.outputDropouts) else meter.pause() }
            }
        }
    }

    fun played(): PlayedSoFar = meter.soFar().copy(fm1Gaps = fm1Sound.gaps)

    fun shown() {
        onScreen = true
        if (!_checking.value) awake.shown()
    }

    fun hidden() {
        onScreen = false
        if (!_checking.value) awake.hidden()
    }

    /** He closed Tomo. Everything ends now, not in a minute. */
    fun swipedAway() {
        onScreen = false
        if (_checking.value) closeCheck()
        awake.end()
    }

    fun openCheck() {
        if (_checking.value) return
        _checking.value = true
        awake.end()
    }

    fun closeCheck() {
        if (!_checking.value) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            _checking.value = false
            endCheck()
            if (onScreen && !_checking.value) awake.shown()
        }
    }

    private fun turnOn() {
        keepAwake(true)
        oldGaps = audio.status.value.run { if (running) outputDropouts else 0 }
        on = true
        audio.start(render)
        audio.setCapture(CaptureOwner.USB_FM1, fm1Sound) // waits until there is one
        link.start()
        looking = scope.launch {
            while (true) {
                model.look()
                delay(LOOK_EVERY_MS)
            }
        }
    }

    private fun turnOff() {
        on = false
        meter.pause()
        looking?.cancel()
        model.allQuiet()
        link.stop() // waits until the FM-1 has the last messages
        audio.stop()
        keepAwake(false)
    }

    private companion object {
        const val LOOK_EVERY_MS = 50L
    }
}
