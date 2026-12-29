package com.emilioeh.tomo.midi

interface MidiSink {
    fun onShort(status: Int, data1: Int, data2: Int, nanos: Long) // data2 is -1 when there is none
    fun onSysEx(bytes: ByteArray, nanos: Long)
    fun onLost(nanos: Long)
}

/**
 * Streaming MIDI 1.0 byte parser supporting running status, messages split across reads,
 * and system realtime bytes interleaved inside channel messages or SysEx frames.
 */
class MidiParser(
    private val sink: MidiSink,
    private val maxSysExBytes: Int = 4096,
) {
    init {
        require(maxSysExBytes >= 2) { "maxSysExBytes must be at least 2" }
    }

    private var runningStatus: Int = 0
    private var currentStatus: Int = 0
    private var expectedData: Int = 0
    private var dataCount: Int = 0
    private var data1: Int = 0

    private var inSysEx: Boolean = false
    private var sysExOverflow: Boolean = false
    private var sysExBuffer = ByteArray(minOf(128, maxSysExBytes))
    private var sysExLen: Int = 0

    fun feed(bytes: ByteArray, offset: Int, count: Int, nanos: Long) {
        require(offset >= 0 && count >= 0 && offset <= bytes.size - count) {
            "Invalid slice: size=${bytes.size}, offset=$offset, count=$count"
        }

        for (i in offset until offset + count) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b >= 0xF8 -> {
                    // System realtime does not disturb running status, short messages, or SysEx.
                    if (b != 0xF9 && b != 0xFD) {
                        sink.onShort(b, -1, -1, nanos)
                    }
                }

                b == 0xF0 -> {
                    clearShortState()
                    runningStatus = 0
                    inSysEx = true
                    sysExOverflow = false
                    sysExLen = 0
                    appendSysExByte(b)
                }

                b == 0xF7 -> {
                    clearShortState()
                    runningStatus = 0
                    if (inSysEx) {
                        inSysEx = false
                        if (!sysExOverflow && sysExLen < maxSysExBytes) {
                            appendSysExByte(b)
                            val frame = sysExBuffer.copyOf(sysExLen)
                            sysExLen = 0
                            sink.onSysEx(frame, nanos)
                        } else {
                            sysExOverflow = false
                            sysExLen = 0
                        }
                    }
                }

                b in 0xF1..0xF6 -> {
                    // Non-realtime system common aborts SysEx and clears running status.
                    abortSysEx()
                    clearShortState()
                    runningStatus = 0
                    when (b) {
                        0xF6 -> sink.onShort(b, -1, -1, nanos)
                        0xF1, 0xF3 -> {
                            currentStatus = b
                            expectedData = 1
                        }
                        0xF2 -> {
                            currentStatus = b
                            expectedData = 2
                        }
                    }
                }

                b in 0x80..0xEF -> {
                    abortSysEx()
                    runningStatus = b
                    currentStatus = b
                    expectedData = channelDataLength(b)
                    dataCount = 0
                }

                // Data byte (0x00..0x7F)
                inSysEx -> {
                    if (!sysExOverflow) {
                        // Reserve 1 byte for the terminating 0xF7.
                        if (sysExLen >= maxSysExBytes - 1) {
                            sysExOverflow = true
                            sysExLen = 0
                        } else {
                            appendSysExByte(b)
                        }
                    }
                }

                currentStatus != 0 -> {
                    consumeShortDataByte(b, nanos)
                }

                runningStatus != 0 -> {
                    currentStatus = runningStatus
                    expectedData = channelDataLength(runningStatus)
                    dataCount = 0
                    consumeShortDataByte(b, nanos)
                }
            }
        }
    }

    /** Clears all partial state after a disconnect or inbox discontinuity so cut SysEx never splices. */
    fun reset() {
        runningStatus = 0
        clearShortState()
        abortSysEx()
    }

    private fun consumeShortDataByte(b: Int, nanos: Long) {
        if (expectedData == 1) {
            val status = currentStatus
            clearShortState()
            sink.onShort(status, b, -1, nanos)
        } else if (dataCount == 0) {
            data1 = b
            dataCount = 1
        } else {
            val status = currentStatus
            val first = data1
            clearShortState()
            sink.onShort(status, first, b, nanos)
        }
    }

    private fun channelDataLength(status: Int): Int = if (status in 0xC0..0xDF) 1 else 2

    private fun clearShortState() {
        currentStatus = 0
        expectedData = 0
        dataCount = 0
        data1 = 0
    }

    private fun abortSysEx() {
        inSysEx = false
        sysExOverflow = false
        sysExLen = 0
    }

    private fun appendSysExByte(b: Int) {
        if (sysExLen == sysExBuffer.size) {
            val newSize = minOf(sysExBuffer.size * 2, maxSysExBytes)
            sysExBuffer = sysExBuffer.copyOf(newSize)
        }
        sysExBuffer[sysExLen++] = b.toByte()
    }
}
