package com.emilioeh.tomo

import com.emilioeh.tomo.contracts.Fm1Link
import com.emilioeh.tomo.contracts.LinkState
import com.emilioeh.tomo.data.audio.AudioHost
import com.emilioeh.tomo.data.audio.RenderCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
    /** Gives the last messages time to reach the FM-1, because closing the connection can overtake them. */
    private val settle: () -> Unit = { Thread.sleep(80) },
    private val meter: PlayMeter = PlayMeter(),
) {
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking
    private var onScreen = false
    private var on = false

    /** The sound turns on a moment after we ask. Until then the status still has the gaps of the check before it. */
    private var oldGaps = 0

    private val awake = Awake(scope, busy = { model.keepsPlaying }, ::turnOn, letGo = { model.play.letGo() }, ::turnOff)

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            audio.status.collect { now ->
                if (!now.running || now.outputDropouts < oldGaps) oldGaps = 0
                if (on && oldGaps == 0) { if (now.running) meter.sound(true, now.outputDropouts) else meter.pause() }
            }
        }
    }

    fun played(): PlayedSoFar = meter.soFar()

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
        link.start()
    }

    private fun turnOff() {
        on = false
        meter.pause()
        val fm1 = link.state.value is LinkState.Ready
        model.allQuiet()
        if (fm1) settle()
        link.stop()
        audio.stop()
        keepAwake(false)
    }
}
