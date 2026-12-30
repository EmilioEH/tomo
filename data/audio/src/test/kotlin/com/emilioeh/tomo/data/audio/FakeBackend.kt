package com.emilioeh.tomo.data.audio

import com.emilioeh.tomo.contracts.OutputRoute

/** A phone made of variables. Nothing moves until a test says so. */
internal class FakeBackend : AudioBackend {
    override var onChanged: () -> Unit = {}
    var permission = true
    var focusFree = true
    var outputWorks = true
    var inputs = mutableMapOf<CaptureOwner, OpenInput>()
    val outputs = mutableListOf<FakeOutput>()
    var route: OutputRoute? = OutputRoute.SPEAKER
    private var onLost: () -> Unit = {}

    val output get() = outputs.last()

    override fun mayRecord() = permission
    override fun takeFocus(onLost: () -> Unit) = focusFree.also { this.onLost = onLost }
    override fun giveUpFocus() = Unit
    override fun openOutput(wanted: OutputRoute) = if (outputWorks) FakeOutput(this).also { outputs += it } else null
    private var appPlaybackFactory: (() -> InputPort?)? = null
    override fun setAppPlaybackFactory(factory: (() -> InputPort?)?) { appPlaybackFactory = factory }
    override fun openInput(owner: CaptureOwner): OpenInput {
        if (owner == CaptureOwner.APP_PLAYBACK) {
            val port = appPlaybackFactory?.invoke()
            if (port != null) return OpenInput.Opened(port, null)
        }
        return inputs[owner] ?: OpenInput.NotThere
    }

    fun someoneCalls() = onLost()

    fun plugIn(input: FakeInput, warning: String? = null) {
        inputs[CaptureOwner.USB_FM1] = OpenInput.Opened(input, warning)
        onChanged()
    }

    fun unplug(input: FakeInput) {
        inputs.remove(CaptureOwner.USB_FM1)
        input.gone = true
        onChanged()
    }
}

internal class FakeOutput(private val phone: FakeBackend) : OutputPort {
    override val blockFrames = 4
    override val route get() = phone.route
    override val delayMs = 12.0
    override var dropouts = 0
    var gone = false
    var playing = false
    var released = false
    var last = FloatArray(0)

    override fun play() { playing = true }
    override fun heardAtNanos(frame: Long) = 1_000 + frame
    override fun write(block: FloatArray, frames: Int): Boolean {
        check(!released) { "written after release" }
        last = block.copyOf(frames * 2)
        return !gone
    }
    override fun halt() { playing = false }
    override fun release() { released = true }
}

internal class FakeInput(
    override val name: String = "FoMni FM-1",
    override val sampleRate: Int = 44_100,
    override val channels: Int = 2,
) : InputPort {
    override val blockFrames = 3
    override val delayMs = 8.0
    override var fromRightDevice: Boolean? = true
    var gone = false
    var recording = false
    var released = false

    override fun record() { recording = true }
    override fun soundedAtNanos(frame: Long) = 5_000 + frame
    override fun read(block: ShortArray): Int {
        check(!released) { "read after release" }
        block.fill(7)
        return if (gone) -1 else blockFrames
    }
    override fun halt() { recording = false }
    override fun release() { released = true }
}

/** Runs tasks in order, one at a time, as the real one does. */
internal class FakeControl : ControlThread {
    private val waiting = ArrayDeque<() -> Unit>()
    private var busy = false
    private val repeated = mutableListOf<() -> Unit>()

    override fun run(task: () -> Unit) {
        waiting += task
        if (busy) return
        busy = true
        while (waiting.isNotEmpty()) waiting.removeFirst()()
        busy = false
    }

    override fun repeat(task: () -> Unit) { repeated += task }
    fun tick(times: Int = 1) = repeat(times) { repeated.forEach { run(it) } }
}

internal class FakeThreads : AudioThreads {
    private class FakeLoop(val name: String, val step: () -> Boolean) : AudioThreads.Loop {
        var alive = true
        override fun askToStop() { alive = false }
        override fun waitUntilStopped() = true
    }

    private val loops = mutableListOf<FakeLoop>()
    val running get() = loops.filter { it.alive }.map { it.name }

    override fun start(name: String, step: () -> Boolean): AudioThreads.Loop = FakeLoop(name, step).also { loops += it }

    /** Lets every running loop go round [times] times. */
    fun go(times: Int = 1) = repeat(times) {
        for (loop in loops.filter { it.alive }) if (!loop.step()) loop.alive = false
    }
}

internal class Heard : CaptureSink {
    var blocks = 0
    var sampleRate = 0
    var channels = 0
    val times = mutableListOf<Long>()

    override fun onAudio(samples: ShortArray, frames: Int, channels: Int, sampleRate: Int, soundedAtNanos: Long) {
        blocks++
        this.sampleRate = sampleRate
        this.channels = channels
        times += soundedAtNanos
    }
}
