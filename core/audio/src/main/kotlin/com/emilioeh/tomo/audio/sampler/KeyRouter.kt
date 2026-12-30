package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.EngineCommand
import com.emilioeh.tomo.contracts.Fm1KeyListener

/**
 * The FM-1's keys play one of his sounds. On FoMni-1 the keys strum, so each string plays the sound at that string's
 * pitch. Called on the MIDI thread, so it only leaves messages.
 */
class KeyRouter(private val post: (EngineCommand) -> Boolean) : Fm1KeyListener {
    /** Which sound the next key plays. A key that is down keeps the one it began. */
    @Volatile var slot = 0

    private val slotOf = IntArray(128) { NONE }

    override fun onNote(channel: Int, note: Int, velocity: Int, nanos: Long) {
        if (note !in slotOf.indices) return
        if (velocity <= 0) return letGo(note)
        letGo(note)
        val slot = slot
        if (post(SampleOn(slot, note, velocity))) slotOf[note] = slot
    }

    override fun onReleaseAll() = slotOf.indices.forEach(::letGo)

    private fun letGo(note: Int) {
        val slot = slotOf[note]
        if (slot == NONE) return
        slotOf[note] = NONE
        post(SampleOff(slot, note))
    }

    private companion object {
        const val NONE = -1
    }
}
