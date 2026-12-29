package com.emilioeh.tomo.data.audio

/** Decides who listens. Everything here runs on the control thread, except the loop itself. */
internal class CaptureManager(
    private val backend: AudioBackend,
    private val control: ControlThread,
    private val threads: AudioThreads,
    /** The status changed by itself, not because of a call. */
    private val onNews: () -> Unit,
) {
    private class Wish(val owner: CaptureOwner, val sink: CaptureSink)
    private class Listening(val wish: Wish, val port: InputPort, val warning: String?) {
        lateinit var loop: AudioThreads.Loop

        /** Off while Android records from the wrong device, so the phone's mic is never taken for the FM-1. */
        @Volatile
        var trusted = true
    }

    var status = CaptureStatus()
        private set

    private var fm1: Wish? = null
    private var guest: Wish? = null
    private var current: Listening? = null
    private var waitTicks = 0

    fun set(owner: CaptureOwner, sink: CaptureSink) {
        when (owner) {
            CaptureOwner.USB_FM1 -> fm1 = Wish(owner, sink)
            CaptureOwner.FOLD_MIC, CaptureOwner.APP_PLAYBACK -> guest = Wish(owner, sink)
            CaptureOwner.IDLE -> if (guest != null) guest = null else fm1 = null
        }
        tryNow()
    }

    fun stop() {
        fm1 = null
        guest = null
        tryNow()
    }

    /** Something changed (device, permission), so do not wait for the next try. */
    fun tryNow() {
        waitTicks = 0
        refresh()
    }

    fun refresh() {
        val wish = guest ?: fm1
        if (current != null && current?.wish !== wish) close()
        if (wish == null) {
            status = CaptureStatus()
            return
        }
        val open = current
        if (open != null) report(open) else if (waitTicks > 0) waitTicks-- else open(wish)
    }

    private fun open(wish: Wish) {
        if (!backend.mayRecord()) {
            status = CaptureStatus(wish.owner, missing = wish.owner.withoutPermission())
            return
        }
        when (val answer = backend.openInput(wish.owner)) {
            is OpenInput.Opened -> listen(Listening(wish, answer.port, answer.warning))
            OpenInput.NotThere -> status = CaptureStatus(wish.owner, missing = "Plug in the FM-1 to hear it in Tomo.")
            is OpenInput.Failed -> {
                waitTicks = TICKS_BETWEEN_TRIES
                status = CaptureStatus(wish.owner, missing = answer.plainReason)
            }
        }
    }

    private fun listen(open: Listening) {
        val port = open.port
        val sink = open.wish.sink
        val block = ShortArray(port.blockFrames * port.channels)
        var heard = 0L
        current = open
        port.record()
        open.loop = threads.start("tomo-in") {
            val frames = port.read(block)
            when {
                frames < 0 -> {
                    control.run { onGone(open) }
                    false
                }
                frames == 0 || !open.trusted -> {
                    heard += frames
                    true
                }
                else -> try {
                    sink.onAudio(block, frames, port.channels, port.sampleRate, port.soundedAtNanos(heard))
                    heard += frames
                    true
                } catch (_: Exception) {
                    control.run { onSinkBroke(open) }
                    false
                }
            }
        }
        report(open)
    }

    private fun report(open: Listening) {
        val port = open.port
        open.trusted = port.fromRightDevice != false
        status = CaptureStatus(
            owner = open.wish.owner,
            listening = open.trusted,
            deviceName = port.name,
            sampleRate = port.sampleRate,
            channels = port.channels,
            delayMs = port.delayMs,
            missing = if (open.trusted) null else "Android is not giving Tomo the sound it asked for. Unplug the FM-1 and plug it in again.",
            warning = open.warning,
        )
    }

    private fun onGone(open: Listening) {
        if (current !== open) return
        close()
        tryNow()
        onNews()
    }

    private fun onSinkBroke(open: Listening) {
        if (current !== open) return
        close()
        if (guest === open.wish) guest = null else fm1 = null
        status = CaptureStatus(open.wish.owner, missing = "Something went wrong while listening, so Tomo stopped listening.")
        onNews()
    }

    private fun close() {
        val open = current ?: return
        current = null
        open.loop.askToStop()
        open.port.halt()
        if (open.loop.waitUntilStopped()) open.port.release()
    }

    private fun CaptureOwner.withoutPermission() = when (this) {
        CaptureOwner.USB_FM1 -> "Tomo can't hear the FM-1 without the microphone permission. Playing still works."
        else -> "Tomo can't record without the microphone permission. Playing still works."
    }

    private companion object {
        const val TICKS_BETWEEN_TRIES = 8 // two seconds
    }
}
