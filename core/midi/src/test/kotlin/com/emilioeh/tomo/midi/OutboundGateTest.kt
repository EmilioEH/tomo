package com.emilioeh.tomo.midi

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutboundGateTest {
    @Test
    fun gate_admits_both_identity_queries() {
        val gate = OutboundGate()
        val short = hex("F0 00 32 45 00 00 00 40 7F F7")
        val full = hex("F0 00 32 45 08 00 00 40 00 7E 01 F7")

        assertContentEquals(short, assertNotNull(gate.admit(short)).copyBytes())
        assertContentEquals(full, assertNotNull(gate.admit(full)).copyBytes())
        assertContentEquals(short, OutboundGate.identityShortQuery())
        assertContentEquals(full, OutboundGate.identityFullQuery())
    }

    @Test
    fun gate_admits_screen_reader_only_when_allowed() {
        val gate = OutboundGate()
        val frames = listOf(
            hex("F0 7D 53 52 01 01 F7"),
            hex("F0 7D 53 52 02 00 F7"),
            hex("F0 7D 53 52 03 00 F7"),
        )

        for (frame in frames) {
            assertNull(gate.admit(frame))
        }

        gate.screenReaderAllowed = true
        for (frame in frames) {
            assertContentEquals(frame, assertNotNull(gate.admit(frame)).copyBytes())
        }
    }

    @Test
    fun gate_drops_update_commands() {
        val gate = OutboundGate().apply { screenReaderAllowed = true }
        assertNull(gate.admit(hex("F0 22 24 35 7F F7")))
        assertNull(gate.admit(hex("F0 22 24 35 7D F7")))
    }

    @Test
    fun gate_drops_editor_commands() {
        val gate = OutboundGate()
        for (allowed in listOf(false, true)) {
            gate.screenReaderAllowed = allowed
            for (cmd in 0x00..0x7F) {
                val frame = byteArrayOf(
                    0xF0.toByte(), 0x7D, 0x46, 0x4C, cmd.toByte(), 0xF7.toByte(),
                )
                assertNull(gate.admit(frame), "Expected editor command 0x${cmd.toString(16)} to be dropped (srAllowed=$allowed)")
            }
        }
    }

    @Test
    fun gate_drops_split_sysex() {
        val gate = OutboundGate().apply { screenReaderAllowed = true }
        assertNull(gate.admit(hex("F0 22 24")))
        assertNull(gate.admit(hex("35 7F F7")))
        assertNull(gate.admit(hex("F0 00 32 45 00")))
        assertNull(gate.admit(hex("00 00 40 7F F7")))
        assertNull(gate.admit(hex("3C 64")))
        assertNull(gate.admit(hex("F7")))
        assertNull(gate.admit(byteArrayOf()))

        // Mutating caller's array after admit cannot affect GatedMessage contents.
        val noteOn = hex("90 3C 64")
        val gated = assertNotNull(gate.admit(noteOn))
        noteOn[0] = 0xF0.toByte()
        assertContentEquals(hex("90 3C 64"), gated.copyBytes())
    }

    @Test
    fun gate_drops_sysex_with_realtime_inside() {
        val gate = OutboundGate().apply { screenReaderAllowed = true }
        assertNull(gate.admit(hex("F0 22 F8 24 35 7F F7")))
        assertNull(gate.admit(hex("F0 00 32 F8 45 00 00 00 40 7F F7")))
        assertNull(gate.admit(hex("F0 7D 53 FA 52 01 01 F7")))
    }

    @Test
    fun gate_drops_whole_call_when_one_part_is_bad() {
        val gate = OutboundGate().apply { screenReaderAllowed = true }
        assertNull(gate.admit(hex("90 3C 64 F0 22 24 35 7F F7")))
        assertNull(gate.admit(hex("F0 7D 46 4C 01 F7 90 3C 64")))
        assertNull(gate.admit(hex("90 3C 64 F0 00 32 45")))
        assertNull(gate.admit(hex("90 3C 64 90 40"))) // truncated second note-on
    }

    @Test
    fun gate_admits_notes_cc_program_and_realtime() {
        val gate = OutboundGate()
        val chordWrite = hex("81 30 00 81 34 00 81 37 00 91 39 64 91 3C 64 91 40 64")
        val mixed = hex("90 3C 64 B0 48 6B CA 07 F8 FA FB FC")

        assertContentEquals(chordWrite, assertNotNull(gate.admit(chordWrite)).copyBytes())
        assertContentEquals(mixed, assertNotNull(gate.admit(mixed)).copyBytes())
        assertContentEquals(hex("80 3C 00"), assertNotNull(gate.admit(hex("80 3C 00"))).copyBytes())
        assertContentEquals(hex("E0 00 40"), assertNotNull(gate.admit(hex("E0 00 40"))).copyBytes())
        assertContentEquals(hex("D0 40"), assertNotNull(gate.admit(hex("D0 40"))).copyBytes())
    }

    @Test
    fun gate_random_bytes_never_leak() {
        val gate = OutboundGate()
        val rng = Random(0x544F4D4F)
        val allowNoSr = setOf(
            hex("F0 00 32 45 00 00 00 40 7F F7").toList(),
            hex("F0 00 32 45 08 00 00 40 00 7E 01 F7").toList(),
        )
        val allowWithSr = allowNoSr + setOf(
            hex("F0 7D 53 52 01 01 F7").toList(),
            hex("F0 7D 53 52 02 00 F7").toList(),
            hex("F0 7D 53 52 03 00 F7").toList(),
        )
        val biased = byteArrayOf(
            0xF0.toByte(), 0xF7.toByte(), 0xF8.toByte(), 0xFA.toByte(), 0xFC.toByte(),
            0x00, 0x01, 0x02, 0x03, 0x22, 0x24, 0x32, 0x35, 0x45, 0x46, 0x4C,
            0x52, 0x53, 0x7D, 0x7E, 0x7F, 0x90.toByte(), 0x3C, 0x64,
        )

        // Real messages, good and forbidden ones, to be bent a little or run together.
        val real = (allowWithSr.map { it.toByteArray() } + listOf(
            "F0 22 24 35 7F F7", "F0 22 24 35 7D F7", "F0 7D 46 4C 01 F7", "F0 7D 46 4C 10 00 F7", "90 3C 64", "B0 4A 7F",
        ).map(::hex)).toTypedArray()

        // Before a 1.0 build: TOMO_GATE_ROUNDS=10000000 (plan, A15).
        val rounds = System.getenv("TOMO_GATE_ROUNDS")?.toInt() ?: 1_000_000
        println("gate_random_bytes_never_leak: $rounds rounds")
        val buf = ByteArray(16)
        repeat(rounds) { iter ->
            val srAllowed = iter >= rounds / 2
            if (iter == rounds / 2) gate.screenReaderAllowed = true
            val allowed = if (srAllowed) allowWithSr else allowNoSr
            if (iter % 4 == 3) {
                val bent = real[rng.nextInt(real.size)] + if (rng.nextBoolean()) real[rng.nextInt(real.size)] else ByteArray(0)
                if (rng.nextInt(4) > 0) bent[rng.nextInt(bent.size)] = rng.nextInt(256).toByte()
                gate.admit(if (rng.nextInt(4) == 0) bent.copyOf(rng.nextInt(1, bent.size)) else bent)
                    ?.let { verifyNoUnlistedSysEx(it.copyBytes(), allowed) }
                return@repeat
            }
            val len = 1 + (iter % 16)
            val input = if (len == buf.size) buf else ByteArray(len)
            if ((iter and 1) == 0) {
                for (j in 0 until len) input[j] = rng.nextInt(256).toByte()
            } else {
                for (j in 0 until len) input[j] = biased[rng.nextInt(biased.size)]
            }
            val admitted = gate.admit(input) ?: return@repeat
            verifyNoUnlistedSysEx(admitted.copyBytes(), allowed)
        }
    }

    private fun verifyNoUnlistedSysEx(bytes: ByteArray, allowed: Set<List<Byte>>) {
        // Strip realtime bytes before checking so even hidden interleaved SysEx would be caught.
        val stripped = bytes.filter { (it.toInt() and 0xFF) < 0xF8 }
        var i = 0
        while (i < stripped.size) {
            val b = stripped[i].toInt() and 0xFF
            if (b == 0xF0) {
                val end = (i + 1 until stripped.size).firstOrNull { (stripped[it].toInt() and 0xFF) == 0xF7 }
                assertNotNull(end, "Unclosed SysEx leaked: $bytes")
                val frame = stripped.subList(i, end + 1)
                assertTrue(frame in allowed, "Disallowed SysEx leaked: $frame")
                i = end + 1
            } else {
                assertTrue(b != 0xF7, "Stray F7 leaked: $bytes")
                i++
            }
        }
    }
}

internal fun hex(text: String): ByteArray =
    text.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
