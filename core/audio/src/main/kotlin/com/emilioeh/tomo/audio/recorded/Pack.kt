package com.emilioeh.tomo.audio.recorded

import com.emilioeh.tomo.audio.After
import com.emilioeh.tomo.audio.NoteSource
import com.emilioeh.tomo.audio.Timbre
import com.emilioeh.tomo.audio.Touch
import com.emilioeh.tomo.audio.Turned
import com.emilioeh.tomo.audio.modeled.Played
import com.emilioeh.tomo.audio.modeled.Workshop
import java.nio.ShortBuffer
import kotlin.math.abs

/** One recording inside a pack, and the notes or the pad it is for. */
internal class Strip(
    val low: Int,
    val high: Int,
    /** For the softest touch it is meant for, and the hardest. */
    val softest: Int,
    val hardest: Int,
    /** The note that was played, with the hundredths it was off. */
    val root: Double,
    val from: Int,
    val frames: Int,
)

/** All recordings of one instrument, one after the other in one piece of memory outside the Java heap. */
internal class Strips(val pcm: ShortBuffer, val channels: Int, val all: Array<Strip>, val chokes: Boolean) {
    /** For each pad, its layers from soft to hard, and in each the versions that take turns. */
    val pads: Array<Array<Array<Strip>>> = Array((all.maxOfOrNull { it.low } ?: 0).coerceAtMost(15) + 1) { pad ->
        all.filter { it.low == pad }.groupBy { it.hardest }.toSortedMap().values.map { it.toTypedArray() }.toTypedArray()
    }

    fun find(note: Int, velocity: Int): Strip? {
        for (strip in all) if (note in strip.low..strip.high && velocity in strip.softest..strip.hardest) return strip
        return null
    }

    /** The sample on [side] at [frame] of [strip], and nothing outside of it. */
    fun at(strip: Strip, frame: Int, side: Int): Float =
        if (frame < 0 || frame >= strip.frames) 0f else pcm.get((strip.from + frame) * channels + if (channels == 1) 0 else side) / 32_768f
}

/**
 * The recordings behind a sound. They are big, so they are only in memory while someone needs them: whoever lets him
 * pick a sound reads [file] and hands it to [fill] first. Until then [spare] plays.
 */
class Pack internal constructor(val file: String, private val workshop: (() -> Workshop)? = null) {
    @Volatile internal var strips: Strips? = null
        private set

    val ready: Boolean get() = strips != null

    /**
     * Takes over the decoded recordings. [index] is the list beside the file and [pcm] all of its samples at 48 kHz.
     * False when they do not belong together.
     */
    fun fill(index: String, pcm: ShortBuffer): Boolean {
        strips = read(index, pcm) ?: return false
        return true
    }

    /** There is no file. Tomo plays the notes itself, once, with [make]. */
    val made: Boolean get() = workshop != null

    /**
     * Plays all its notes in advance, which is seconds of hard work. [together] gets every piece of it and does them in
     * any order, best side by side.
     */
    suspend fun make(together: suspend (List<() -> Any>) -> List<Any>): Boolean {
        val shop = workshop?.invoke() ?: return false
        strips = shop.pack(together(shop.takes.indices.map { take -> { shop.play(take) } }).map { it as Played })
        return true
    }

    /** Notes that sound keep theirs until they are over. */
    fun forget() {
        strips = null
    }

    companion object {
        /** How many channels and frames the file with this [index] has. Null when it is no index. */
        fun shape(index: String): Pair<Int, Int>? {
            val whole = index.lineSequence().firstOrNull { it.startsWith("whole ") }?.split(" ") ?: return null
            return (whole.getOrNull(1)?.toIntOrNull() ?: return null) to (whole.getOrNull(2)?.toIntOrNull() ?: return null)
        }

        /**
         * Where each file of the instrument begins, in frames. Long ones come in several, so that a phone can open
         * them side by side.
         */
        fun parts(index: String): List<Int> =
            index.lineSequence().filter { it.startsWith("part ") }.mapNotNull { it.trim().split(" ").getOrNull(1)?.toIntOrNull() }.toList().ifEmpty { listOf(0) }

        internal fun read(index: String, pcm: ShortBuffer): Strips? {
            val lines = index.lines().filter { it.isNotBlank() }.map { it.trim().split(" ") }
            val (channels, frames) = shape(index) ?: return null
            if (channels !in 1..2 || pcm.capacity() < channels * 4_800) return null
            // Some decoders add a few frames at the start or drop some. The click at the start of each file tells how many.
            val mark = lines.first { it[0] == "whole" }[3].toInt()
            val parts = parts(index)
            val moves = parts.map { (firstLoud(pcm, channels, it) ?: return null) - it - mark }
            if (moves.any { abs(it) > 2_400 }) return null
            val there = pcm.capacity() / channels
            val strips = lines.mapNotNull { line ->
                if (line[0] != "zone" && line[0] != "hit") return@mapNotNull null
                val from = line[line.size - 2].toInt()
                val long = line[line.size - 1].toInt()
                val moved = moves[parts.indexOfLast { it <= from }.coerceAtLeast(0)]
                when (line[0]) {
                    "zone" -> Strip(line[1].toInt(), line[2].toInt(), line[3].toInt(), line[4].toInt(), line[5].toDouble(), from + moved, long)
                    else -> Strip(line[1].toInt(), line[1].toInt(), 0, line[2].toInt(), 0.0, from + moved, long)
                }
            }
            if (strips.isEmpty() || strips.any { it.from < 0 || it.from + it.frames > minOf(there, frames + 2_400) }) return null
            return Strips(pcm, channels, strips.toTypedArray(), chokes = "chokes" in lines[0])
        }

        private fun firstLoud(pcm: ShortBuffer, channels: Int, from: Int): Int? =
            (from until minOf(from + 4_000, pcm.capacity() / channels)).firstOrNull { abs(pcm.get(it * channels).toInt()) > 10_000 }
    }
}

/** Notes played from a [Pack]. */
internal class Recorded(
    val pack: Pack,
    val level: Double,
    override val releaseFrames: Int,
    /** Plays until the recordings are in memory, or if they cannot be read at all. */
    val spare: Timbre,
    override val chorus: Double = 0.0,
    override val glide: Double = 0.0,
    override val touch: Touch? = null,
    override val after: After? = null,
    plain: Recorded? = null,
) : NoteSource {
    override val plain: Recorded = plain ?: this

    /** A recording is what it is, so all of it is done to the sound that comes out. */
    fun shaped(turned: Turned) = Recorded(
        pack, level, (releaseFrames * turned.releases).toInt().coerceIn(minOf(releaseFrames, 1_200), 144_000), spare.shaped(turned), chorus + (1 - chorus) * .8 * turned.thick,
        turned.glide, turned.touch(own = false), turned.after(turned.bright), plain,
    )
}
