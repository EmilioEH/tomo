package com.emilioeh.tomo.midi

sealed interface IdentityAnswer {
    data class Name(val text: String, val chip: Int?) : IdentityAnswer
    data object NotIdentity : IdentityAnswer
}

/**
 * M-VAVE FM-1 `0x11` identity reply decoder patterned on `ekim-pl/android-fm1-flasher`'s `Protocol.kt`.
 */
object IdentityProtocol {
    const val CHIP_UC25HQ80: Int = 0xB36014
    const val CHIP_P25Q80: Int = 0x856014

    private const val COMMAND_IDENTITY = 0x11
    private const val IDENTITY_PAYLOAD_SIZE = 27
    private const val LEGACY_V16_CHECKSUM = 0x19

    private val THREE_DIGIT_SHORT = Regex("""^[A-Za-z0-9-]+_[0-9]{3}$""")
    private val STANDARD_IDENTITY = Regex("""^[A-Za-z0-9-]+_[0-9]{1,16}$""")
    private val COMMUNITY_OPEN = Regex("""^FM1_COMMUNITY_[0-9]+$""")
    private val OTA_IDENTITY = Regex("""^ota-[A-Za-z0-9_-]+$""")
    private val LEGACY_STOCK_PLAIN = Regex("""^[A-Za-z0-9-]+_[0-9]+$""")

    fun shortQuery(): ByteArray = OutboundGate.identityShortQuery()
    fun fullQuery(): ByteArray = OutboundGate.identityFullQuery()

    /** Firmwares on the shared base return `<name>_<3 digits>` to the short query and answer the full query. */
    fun shouldQueryFull(shortIdentity: String): Boolean = THREE_DIGIT_SHORT.matches(shortIdentity)

    internal fun checksum(bytes: ByteArray): Int =
        bytes.sumOf { it.toInt() and 0xFF }.inv() and 0xFF

    internal fun uint(bytes: ByteArray, offset: Int, length: Int): Long =
        (0 until length).fold(0L) { value, i ->
            value or ((bytes[offset + i].toLong() and 0xFF) shl (8 * i))
        }

    internal fun little(value: Long, length: Int): ByteArray =
        ByteArray(length) { (value ushr (8 * it)).toByte() }

    internal fun pack7(bytes: ByteArray): ByteArray {
        val out = ArrayList<Byte>((bytes.size * 8 + 6) / 7)
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = buffer or ((byte.toInt() and 0xFF) shl bits)
            bits += 8
            while (bits >= 7) {
                out.add((buffer and 0x7F).toByte())
                buffer = buffer ushr 7
                bits -= 7
            }
        }
        if (bits > 0) out.add((buffer and 0x7F).toByte())
        return out.toByteArray()
    }

    internal fun unpack7(bytes: ByteArray): ByteArray? {
        val out = ArrayList<Byte>((bytes.size * 7) / 8)
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            val value = byte.toInt() and 0xFF
            if (value > 0x7F) return null
            buffer = buffer or (value shl bits)
            bits += 7
            if (bits >= 8) {
                out.add((buffer and 0xFF).toByte())
                buffer = buffer ushr 8
                bits -= 8
            }
        }
        val decoded = out.toByteArray()
        return decoded.takeIf { buffer == 0 && pack7(it).contentEquals(bytes) }
    }

    internal fun parsePayload(packet: ByteArray): ByteArray? {
        if (packet.size < 4 || packet.first() != 0xF0.toByte() || packet.last() != 0xF7.toByte()) return null
        val decoded = unpack7(packet.copyOfRange(1, packet.lastIndex)) ?: return null
        if (decoded.size < 7) return null
        if (decoded[0] != 0x00.toByte() || decoded[1] != 0x59.toByte() || decoded[2] != COMMAND_IDENTITY.toByte()) {
            return null
        }
        val declaredLength = uint(decoded, 3, 3)
        if (declaredLength != (decoded.size - 7).toLong()) return null

        val payload = decoded.copyOfRange(6, decoded.lastIndex)
        if (payload.size != IDENTITY_PAYLOAD_SIZE) return null

        val sumByte = decoded.last().toInt() and 0xFF
        if (checksum(payload) != sumByte) {
            // One observed stock V16 identity retained the V15 checksum. No other exception is accepted.
            val legacyV16 = "FM-1_016".encodeToByteArray().copyOf(IDENTITY_PAYLOAD_SIZE)
            if (!payload.contentEquals(legacyV16) || sumByte != LEGACY_V16_CHECKSUM) return null
        }
        return payload
    }

    internal fun parseChip(payload: ByteArray): Int? {
        val jedec = ((payload[24].toInt() and 0xFF) shl 16) or
            ((payload[25].toInt() and 0xFF) shl 8) or
            (payload[26].toInt() and 0xFF)
        return when (jedec) {
            CHIP_UC25HQ80, CHIP_P25Q80 -> jedec
            else -> null
        }
    }

    internal fun parseIdentityText(payload: ByteArray): String? {
        val zeroIdx = (0 until 24).firstOrNull { payload[it] == 0.toByte() } ?: 24
        if (zeroIdx > 0 && (0 until zeroIdx).all { (payload[it].toInt() and 0xFF) in 0x21..0x7E }) {
            val plain = payload.copyOfRange(0, zeroIdx).decodeToString()
            if (plain == "FM1_OFFICIAL_OPEN" ||
                COMMUNITY_OPEN.matches(plain) ||
                OTA_IDENTITY.matches(plain) ||
                STANDARD_IDENTITY.matches(plain)
            ) {
                return plain
            }
        }

        // Older stock firmware places a second identity field in bytes 8..26 with ASCII '0' subtracted.
        val separator = (0 until 8).firstOrNull { payload[it] == '_'.code.toByte() } ?: return null
        if (separator !in 1..6) return null
        if ((0 until separator).any { (payload[it].toInt() and 0xFF) !in 0x21..0x7E }) return null
        val legacyPlain = payload.copyOfRange(0, 8).decodeToString()
        if (!LEGACY_STOCK_PLAIN.matches(legacyPlain)) return null

        val encoded = buildString(19) {
            for (idx in 8 until IDENTITY_PAYLOAD_SIZE) {
                append((((payload[idx].toInt() + 48) and 0xFF)).toChar())
            }
        }
        if (!encoded.startsWith(legacyPlain)) return null
        val version = encoded.drop(separator + 1).takeWhile { it in '0'..'9' }.takeIf { it.isNotEmpty() } ?: return null
        val model = payload.copyOfRange(0, separator).decodeToString()
        return "${model}_${version}"
    }

    fun buildReplyFrame(payload: ByteArray, checksumOverride: Int? = null): ByteArray {
        val check = checksumOverride ?: checksum(payload)
        val decoded = byteArrayOf(0x00, 0x59, COMMAND_IDENTITY.toByte()) +
            little(payload.size.toLong(), 3) +
            payload +
            check.toByte()
        return byteArrayOf(0xF0.toByte()) + pack7(decoded) + 0xF7.toByte()
    }
}

fun parseIdentityReply(sysEx: ByteArray): IdentityAnswer {
    val payload = IdentityProtocol.parsePayload(sysEx) ?: return IdentityAnswer.NotIdentity
    val text = IdentityProtocol.parseIdentityText(payload) ?: return IdentityAnswer.NotIdentity
    return IdentityAnswer.Name(text = text, chip = IdentityProtocol.parseChip(payload))
}
