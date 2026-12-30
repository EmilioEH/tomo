package com.emilioeh.tomo.data.audio

import android.content.Context
import com.emilioeh.tomo.contracts.OutputRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Make one and keep it as long as the app lives. */
class AndroidAudioHost internal constructor(
    private val backend: AudioBackend,
    private val control: ControlThread,
    private val threads: AudioThreads,
) : AudioHost {
    constructor(context: Context) : this(AndroidAudioBackend(context.applicationContext), RealControlThread(), RealAudioThreads())

    private val _status = MutableStateFlow(HostStatus())
    override val status: StateFlow<HostStatus> = _status

    private val capture = CaptureManager(backend, control, threads, onNews = ::refresh)
    private var wanted = OutputRoute.SPEAKER
    private var routeDisappeared = false
    private var render: RenderCall? = null
    private var playing: Playing? = null
    private var stoppedReason: String? = null
    private var earlierDropouts = 0
    private var reopened = 0

    private class Playing(val port: OutputPort) {
        lateinit var loop: AudioThreads.Loop

        @Volatile
        var muted = false
        var mutedReason: String? = null
    }

    init {
        backend.onChanged = {
            control.run {
                capture.tryNow()
                refresh()
            }
        }
        control.repeat {
            reopened = 0
            capture.refresh()
            refresh()
        }
    }

    override fun start(render: RenderCall) = control.run {
        this.render = render
        closeOutput()
        earlierDropouts = 0
        stoppedReason = null
        routeDisappeared = false
        if (backend.takeFocus { control.run(::onFocusLost) }) openOutput() else stoppedReason = SOUND_TAKEN
        refresh()
    }

    override fun stop() = control.run {
        closeOutput()
        backend.giveUpFocus()
        stoppedReason = null
        routeDisappeared = false
        capture.stop()
        refresh()
    }

    override fun setCapture(owner: CaptureOwner, sink: CaptureSink) = control.run {
        capture.set(owner, sink)
        refresh()
    }

    override fun permissionChanged() = control.run {
        capture.tryNow()
        refresh()
    }

    override fun setWantedRoute(route: OutputRoute) = control.run {
        if (wanted == route && !routeDisappeared) return@run
        wanted = route
        routeDisappeared = false
        if (playing != null) {
            closeOutput()
            openOutput()
        }
        refresh()
    }

    internal fun attachAppPlayback(factory: (() -> InputPort?)?) {
        backend.setAppPlaybackFactory(factory)
    }

    private fun openOutput() {
        val render = render ?: return
        val port = backend.openOutput(wanted)
        if (port == null) {
            stoppedReason = OUTPUT_FAILED
            return
        }
        val now = Playing(port)
        val block = FloatArray(port.blockFrames * 2)
        var made = 0L
        var loudness = 1f
        playing = now
        checkRoute(now)
        port.play()
        now.loop = threads.start("tomo-out") {
            val fine = try {
                render.render(block, port.blockFrames, port.heardAtNanos(made))
                true
            } catch (_: Exception) {
                control.run { onRenderBroke(now) }
                false
            }
            if (fine) {
                // Going quiet and coming back takes one block, so neither clicks.
                val target = if (now.muted) 0f else 1f
                if (loudness != 1f || target != 1f) {
                    val step = (target - loudness) / port.blockFrames
                    for (i in block.indices) block[i] *= loudness + step * (i / 2 + 1)
                    loudness = target
                }
                made += port.blockFrames
            }
            fine && port.write(block, port.blockFrames).also { if (!it) control.run { onOutputGone(now) } }
        }
    }

    private fun checkRoute(now: Playing) {
        val route = now.port.route ?: return
        if (wanted != OutputRoute.SPEAKER && route == OutputRoute.SPEAKER) {
            wanted = OutputRoute.SPEAKER
            routeDisappeared = true
        }
        val decision = decideRoute(wanted, route)
        now.muted = decision.mute
        now.mutedReason = decision.plainReason.takeIf { decision.mute }
    }

    private fun onFocusLost() {
        if (playing == null) return
        closeOutput()
        stoppedReason = SOUND_TAKEN
        refresh()
    }

    private fun onRenderBroke(now: Playing) {
        if (playing !== now) return
        closeOutput()
        stoppedReason = RENDER_FAILED
        refresh()
    }

    /** Happens when Android rebuilds its sound system. Opening again is normal; opening again and again is not. */
    private fun onOutputGone(now: Playing) {
        if (playing !== now) return
        closeOutput()
        if (wanted != OutputRoute.SPEAKER) {
            wanted = OutputRoute.SPEAKER
            routeDisappeared = true
        }
        if (++reopened <= 3) openOutput() else stoppedReason = OUTPUT_FAILED
        refresh()
    }

    private fun closeOutput() {
        val now = playing ?: return
        playing = null
        now.loop.askToStop()
        now.port.halt()
        earlierDropouts += now.port.dropouts
        if (now.loop.waitUntilStopped()) now.port.release()
    }

    private fun refresh() {
        val now = playing
        if (now != null) checkRoute(now)
        _status.value = HostStatus(
            running = now != null,
            route = now?.port?.route,
            wantedRoute = wanted,
            routeDisappeared = routeDisappeared,
            outputDelayMs = now?.port?.delayMs,
            outputDropouts = earlierDropouts + (now?.port?.dropouts ?: 0),
            mutedReason = now?.mutedReason,
            stoppedReason = stoppedReason,
            capture = capture.status,
        )
    }

    private companion object {
        const val SOUND_TAKEN = "A call or another app is using the sound. Tap to start Tomo again."
        const val RENDER_FAILED = "Something went wrong while making sound, so Tomo stopped. Tap to start it again."
        const val OUTPUT_FAILED = "Android would not play Tomo's sound. Tap to try again."
    }
}
