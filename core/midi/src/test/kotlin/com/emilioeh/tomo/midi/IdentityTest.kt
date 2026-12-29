package com.emilioeh.tomo.midi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IdentityTest {
    @Test
    fun chip_bytes() {
        val uc = identityFrame("FM-1_8000501", byteArrayOf(0xB3.toByte(), 0x60, 0x14))
        val puya = identityFrame("FM-1_8000501", byteArrayOf(0x85.toByte(), 0x60, 0x14))
        val zeros = identityFrame("FM-1_8000501", byteArrayOf(0x00, 0x00, 0x00))
        val unknown = identityFrame("FM-1_8000501", byteArrayOf(0x12, 0x34, 0x56))

        assertEquals(IdentityAnswer.Name("FM-1_8000501", 0xB36014), parseIdentityReply(uc))
        assertEquals(IdentityAnswer.Name("FM-1_8000501", 0x856014), parseIdentityReply(puya))
        assertNull(assertIs<IdentityAnswer.Name>(parseIdentityReply(zeros)).chip)
        assertNull(assertIs<IdentityAnswer.Name>(parseIdentityReply(unknown)).chip)
    }

    @Test
    fun reply_cut_short_or_not_identity_gives_NotIdentity() {
        val valid = identityFrame("FM-1_8000501")
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(valid.copyOf(valid.size - 1)))
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(valid.copyOfRange(1, valid.size)))
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(hex("F0 7D 53 52 01 01 F7")))
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(byteArrayOf()))

        // Bad checksum.
        val badSum = IdentityProtocol.buildReplyFrame(payload("FM-1_8000501"), checksumOverride = 0x00)
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(badSum))

        // Invalid high bit inside 7-bit SysEx payload.
        val highBit = valid.copyOf().apply { this[5] = 0x80.toByte() }
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(highBit))
    }

    @Test
    fun legacy_v16_checksum_and_older_encoded_stock_identity() {
        val v16Payload = "FM-1_016".encodeToByteArray().copyOf(27)
        val v16Frame = IdentityProtocol.buildReplyFrame(v16Payload, checksumOverride = 0x19)
        assertEquals(IdentityAnswer.Name("FM-1_016", null), parseIdentityReply(v16Frame))

        // Any other mismatch is still rejected.
        val v17Payload = "FM-1_017".encodeToByteArray().copyOf(27)
        val v17Frame = IdentityProtocol.buildReplyFrame(v17Payload, checksumOverride = 0x19)
        assertEquals(IdentityAnswer.NotIdentity, parseIdentityReply(v17Frame))

        // Older stock firmware with ASCII '0'-subtracted field in bytes 8..26.
        val plain = "FM-1_009".encodeToByteArray()
        val encoded = plain.map { (it - 48).toByte() }.toByteArray()
        val oldPayload = plain + encoded + ByteArray(11) { 0xD0.toByte() }
        assertEquals(IdentityAnswer.Name("FM-1_009", null), parseIdentityReply(IdentityProtocol.buildReplyFrame(oldPayload)))
    }

    @Test
    fun short_identity_rule_matches_three_digits_only() {
        assertTrue(IdentityProtocol.shouldQueryFull("FM-1_800"))
        assertTrue(IdentityProtocol.shouldQueryFull("FM-1_900"))
        assertFalse(IdentityProtocol.shouldQueryFull("FM-1_91061"))
        assertFalse(IdentityProtocol.shouldQueryFull("FM-1_8000501"))
    }

    private fun payload(name: String, chip: ByteArray = byteArrayOf(0, 0, 0)): ByteArray =
        name.encodeToByteArray().copyOf(27).also { out ->
            out[24] = chip[0]
            out[25] = chip[1]
            out[26] = chip[2]
        }

    private fun identityFrame(name: String, chip: ByteArray = byteArrayOf(0, 0, 0)): ByteArray =
        IdentityProtocol.buildReplyFrame(payload(name, chip))
}
