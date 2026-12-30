package com.emilioeh.tomo.midi

/**
 * Tracks outbound notes held on the FM-1 so [releaseAllBytes] emits clean note-offs
 * (plus CC 123 except on FoMni-1, which ignores CC input). A sustain pedal Tomo pressed counts as held
 * too: "all notes off" leaves pedalled notes ringing.
 */
class HeldNotes {
    private data class HeldKey(val channelIndex: Int, val note: Int) : Comparable<HeldKey> {
        override fun compareTo(other: HeldKey): Int =
            compareValuesBy(this, other, HeldKey::channelIndex, HeldKey::note)
    }

    private val held = sortedSetOf<HeldKey>()
    private val pedals = sortedSetOf<Int>()

    fun recordBytes(bytes: ByteArray) {
        forEachChannelMessage(bytes) { status, data1, data2 ->
            val type = status and 0xF0
            val channelIndex = status and 0x0F
            if (type == 0x90 && data2 > 0) {
                held.add(HeldKey(channelIndex, data1 and 0x7F))
            } else if (type == 0x80 || (type == 0x90 && data2 == 0)) {
                held.remove(HeldKey(channelIndex, data1 and 0x7F))
            } else if (type == 0xB0 && data1 == PEDAL) {
                if (data2 >= 64) pedals.add(channelIndex) else pedals.remove(channelIndex)
            }
        }
    }

    fun forEach(action: (channel: Int, note: Int) -> Unit) {
        for (key in held) action(key.channelIndex + 1, key.note)
    }

    fun count(): Int = held.size + pedals.size

    /** Forgets what is held and gives the bytes that let it go. Notes that [keep] says yes to stay. */
    fun releaseAllBytes(
        includeAllNotesOffCc: Boolean,
        keep: (channel: Int, note: Int) -> Boolean = { _, _ -> false },
    ): ByteArray {
        val channels = sortedSetOf<Int>()
        val out = ArrayList<Byte>(held.size * 3 + 6)
        val staying = held.filter { keep(it.channelIndex + 1, it.note) }
        held.removeAll(staying.toSet())
        for (key in held) {
            out.add((0x80 + key.channelIndex).toByte())
            out.add(key.note.toByte())
            out.add(0)
            channels.add(key.channelIndex)
        }
        held.clear()
        held.addAll(staying)
        for (ch in pedals) {
            out.add((0xB0 + ch).toByte())
            out.add(PEDAL.toByte())
            out.add(0)
            channels.add(ch)
        }
        pedals.clear()

        if (includeAllNotesOffCc) {
            if (channels.isEmpty()) channels.add(0)
            for (ch in channels) {
                out.add((0xB0 + ch).toByte())
                out.add(123)
                out.add(0)
            }
        }
        return out.toByteArray()
    }

    /**
     * Releases only held notes on the given 1-based MIDI [channels], leaving other channels,
     * pedals, and KeyLights untouched. Emits CC 123 only on channels in [channels] that held notes.
     */
    fun releaseChannelsBytes(
        channels: Set<Int>,
        includeAllNotesOffCc: Boolean,
    ): ByteArray {
        val targetIndices = channels.filter { it in 1..16 }.map { it - 1 }.toSortedSet()
        if (targetIndices.isEmpty()) return ByteArray(0)
        val releasedChannels = sortedSetOf<Int>()
        val toRelease = held.filter { it.channelIndex in targetIndices }
        if (toRelease.isEmpty()) return ByteArray(0)
        val out = ArrayList<Byte>(toRelease.size * 3 + releasedChannels.size * 3)
        for (key in toRelease) {
            held.remove(key)
            out.add((0x80 + key.channelIndex).toByte())
            out.add(key.note.toByte())
            out.add(0)
            releasedChannels.add(key.channelIndex)
        }
        if (includeAllNotesOffCc) {
            for (ch in releasedChannels) {
                out.add((0xB0 + ch).toByte())
                out.add(123)
                out.add(0)
            }
        }
        return out.toByteArray()
    }

    fun clear() {
        held.clear()
        pedals.clear()
    }

    private companion object {
        const val PEDAL = 64
    }
}
