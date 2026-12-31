package com.emilioeh.tomo.audio.synth

import com.emilioeh.tomo.audio.DrumVoices
import com.emilioeh.tomo.audio.PreviewSynth
import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.recorded.Pack
import com.emilioeh.tomo.contracts.DrumVoice
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/**
 * Writes clips to listen to, played by the same code as in the app. Not a test: run [main] with a folder of phrases
 * (`name.txt`, one `frame on|off key velocity` a line, the first line being the length), a folder to write to, and
 * `sound=phrase` for each clip.
 */
object ClipMaker {
    @JvmStatic
    fun main(args: Array<String>) {
        val packs = args[2]
        for (job in args.drop(3)) {
            val (sound, phrase) = job.split("=")
            val lines = File(args[0], "$phrase.txt").readLines()
            val frames = lines[0].toInt()
            val steps = lines.drop(1).map { it.split(" ") }.map { Step(it[0].toInt(), it[1] == "on", it[2].toInt(), it[3].toInt()) }
            val play = player(PartSound.valueOf(sound).also { fill(it, packs) })
            val out = ByteBuffer.allocate(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
            val left = FloatArray(256)
            val right = FloatArray(256)
            var at = 0
            var next = 0
            while (at < frames) {
                while (next < steps.size && steps[next].frame <= at) play.step(steps[next++])
                val count = minOf(256, frames - at, if (next < steps.size) steps[next].frame - at else 256)
                left.fill(0f)
                right.fill(0f)
                play.render(left, right, count)
                for (i in 0 until count) out.putFloat(left[i]).putFloat(right[i])
                at += count
            }
            File(args[1], "$sound.f32").writeBytes(out.array())
        }
    }

    private class Step(val frame: Int, val on: Boolean, val key: Int, val velocity: Int)

    private interface Player {
        fun step(step: Step)
        fun render(left: FloatArray, right: FloatArray, frames: Int)
    }

    /** The recordings as plain samples: name.s16 beside the app's name.txt, in the two folders `a:b`. */
    private fun fill(sound: PartSound, folders: String) {
        val pack = sound.pack ?: return
        if (pack.made) return pack.makeNow()
        val (indexes, samples) = folders.split(":")
        val pcm = ByteBuffer.wrap(File(samples, "${pack.file}.s16").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        check(pack.fill(File(indexes, "${pack.file}.txt").readText(), pcm)) { sound }
    }

    private fun player(sound: PartSound): Player {
        val keys = sound.keys
        if (keys == null) {
            val drums = DrumVoices().apply { use(sound.kit) }
            return object : Player {
                override fun step(step: Step) = if (step.on) drums.hit(DrumVoice.entries[step.key], step.velocity) else Unit
                override fun render(left: FloatArray, right: FloatArray, frames: Int) = drums.render(left, right, frames)
            }
        }
        val synth = PreviewSynth(keys, keys)
        return object : Player {
            override fun step(step: Step) = if (step.on) synth.press(step.key, step.velocity) else synth.letGo(step.key)
            override fun render(left: FloatArray, right: FloatArray, frames: Int) = synth.render(left, right, frames)
        }
    }
}

/** Without a phone's many hands: one after the other. */
internal fun Pack.makeNow() {
    var worked: Result<Boolean>? = null
    val all: suspend () -> Boolean = { make { pieces -> pieces.map { it() } } }
    all.startCoroutine(Continuation(EmptyCoroutineContext) { worked = it })
    check(worked!!.getOrThrow())
}
