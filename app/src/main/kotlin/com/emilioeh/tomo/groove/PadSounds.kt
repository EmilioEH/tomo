package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.sampler.withLength
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SampleDoc
import java.util.concurrent.ConcurrentHashMap

/**
 * The recordings that the pads of his kits play in the song that is open, by the names that the pads call them. A song has its own copy
 * of each, so nothing that he does to a sound or to a kept kit later changes it. Any thread.
 */
class PadSounds {
    private val sounds = ConcurrentHashMap<String, Sound>()

    /** What takes a moment to make is made once. */
    private val made = ConcurrentHashMap<SampleDoc, SampleEdits>()

    operator fun get(name: String): Sound? = sounds[name]

    /** Those of a song that is opened, in place of all others. */
    fun load(all: Map<String, PcmSource>) {
        sounds.clear()
        made.clear()
        for ((name, pcm) in all) Sound.of(pcm)?.let { sounds[name] = it }
    }

    /** Under which name [sound] is here. One that is here already, also as another copy, is not kept twice. */
    @Synchronized
    fun nameOf(sound: Sound): String {
        sounds.entries.firstOrNull { it.value.isLike(sound) }?.let { return it.key }
        val name = generateSequence(1) { it + 1 }.map { "own-$it" }.first { !sounds.containsKey(it) }
        sounds[name] = sound
        return name
    }

    /** What a pad plays. Null when its recording is lost. */
    fun edits(sample: SampleDoc): SampleEdits? = made[sample] ?: sounds[sample.pcm]?.let(sample::edits)

    /** Its pads play as they should from now on. That can take a moment, so not on the main thread. */
    fun make(own: OwnSound) {
        for (sample in own.pads.mapNotNull { it.sample }) if (!made.containsKey(sample)) edits(sample)?.takeIf { it.waitsForLength }?.let { made[sample] = it.withLength() }
    }

    fun waits(own: OwnSound?): Boolean = own?.pads.orEmpty().any { pad -> pad.sample?.let { !made.containsKey(it) && edits(it)?.waitsForLength == true } == true }

    /** A kept one as this song needs it. A pad whose recording cannot be read goes, and the first kit plays there. Not on the main thread. */
    fun take(kept: OwnSound, pcm: Map<String, PcmSource>): OwnSound {
        val names = pcm.mapValues { Sound.of(it.value)?.let(::nameOf) }
        val pads = kept.pads.mapNotNull { pad -> if (pad.sample == null) pad else names[pad.sample!!.pcm]?.let { pad.copy(sample = pad.sample!!.copy(pcm = it)) } }
        return kept.copy(pads = pads).also(::make)
    }

    /** What has to be kept with [own]. */
    fun of(own: OwnSound): Map<String, PcmSource> = own.pads.mapNotNull { it.sample?.pcm }.distinct().mapNotNull { name -> sounds[name]?.let { name to it } }.toMap()
}
