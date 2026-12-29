package com.emilioeh.tomo.midi

/**
 * Tracks outbound notes held on the FM-1 so [releaseAllBytes] emits clean note-offs
 * (plus CC 123 except on FoMni-1, which ignores CC input).
 */
class HeldNotes {
    private data class HeldKey(val channelIndex: Int, val note: Int) : Comparable<HeldKey> {
        override fun compareTo(other: HeldKey): Int =
            compareValuesBy(this, other, HeldKey::channelIndex, HeldKey::note)
    }

    private val held = sortedSetOf<HeldKey>()

    fun recordBytes(bytes: ByteArray) {
        forEachChannelMessage(bytes) { status, data1, data2 ->
            val type = status and 0xF0
            val channelIndex = status and 0x0F
            if (type == 0x90 && data2 > 0) {
                held.add(HeldKey(channelIndex, data1 and 0x7F))
            } else if (type == 0x80 || (type == 0x90 && data2 == 0)) {
                held.remove(HeldKey(channelIndex, data1 and 0x7F))
            }
        }
    }

    fun count(): Int = held.size

    fun releaseAllBytes(includeAllNotesOffCc: Boolean): ByteArray {
        val channels = sortedSetOf<Int>()
        val out = ArrayList<Byte>(held.size * 3 + 6)
        for (key in held) {
            out.add((0x80 + key.channelIndex).toByte())
            out.add(key.note.toByte())
            out.add(0)
            channels.add(key.channelIndex)
        }
        held.clear()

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

    fun clear() {
        held.clear()
    }
}
