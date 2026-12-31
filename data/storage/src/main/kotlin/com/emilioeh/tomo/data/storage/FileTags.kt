package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.FileWords
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Name and artist inside a WAV, for the end of the file. Both ways that apps look for them: the old list of a WAV, and an ID3 tag. */
internal fun wavTags(words: FileWords): ByteArray {
    fun chunk(name: String, inside: ByteArray): ByteArray {
        val even = inside.size + inside.size % 2
        return ByteBuffer.allocate(8 + even).order(ByteOrder.LITTLE_ENDIAN).put(name.toByteArray()).putInt(inside.size).put(inside).array()
    }
    val named = listOf("INAM" to words.title, "IART" to words.artist).filter { it.second.isNotEmpty() }
    val list = named.fold("INFO".toByteArray()) { all, (name, text) -> all + chunk(name, text.toByteArray() + 0) }
    val frames = listOf("TIT2" to words.title, "TPE1" to words.artist).filter { it.second.isNotEmpty() }.fold(ByteArray(0)) { all, (name, text) ->
        val inside = byteArrayOf(1) + text.toByteArray(Charsets.UTF_16) // with the mark for its byte order
        all + ByteBuffer.allocate(10).put(name.toByteArray()).putInt(inside.size).putShort(0).array() + inside
    }
    val size = ByteArray(4) { (frames.size shr 7 * (3 - it) and 0x7F).toByte() }
    return chunk("LIST", list) + chunk("id3 ", "ID3".toByteArray() + byteArrayOf(3, 0, 0) + size + frames)
}

/**
 * Puts name, artist and cover into an MP4 file. Its table of contents, `moov`, is written again at the end with them in it, and the
 * old one becomes free space. So no sound moves, and nothing that points at the sound has to change.
 */
internal fun tagMp4(file: File, words: FileWords) = RandomAccessFile(file, "rw").use { all ->
    var at = 0L
    while (at + 8 <= all.length()) {
        all.seek(at)
        val short = all.readInt().toLong() and 0xFFFF_FFFFL
        val name = ByteArray(4).also(all::readFully).decodeToString()
        val size = when (short) { 0L -> all.length() - at; 1L -> all.readLong(); else -> short }
        if (size < 8 || at + size > all.length()) break
        if (name == "moov") {
            if (short == 1L || size > MOST_MOOV) break
            val old = ByteArray((size - 8).toInt())
            all.readFully(old)
            val fresh = box("moov", old + udta(words))
            all.seek(all.length())
            all.write(fresh)
            all.seek(at)
            all.writeInt(size.toInt()) // it may have said "up to the end"
            all.write("free".toByteArray())
            return@use
        }
        at += size
    }
    throw IOException("no moov in ${file.name}")
}

private const val MOST_MOOV = 64_000_000L

private fun udta(words: FileWords): ByteArray {
    fun data(kind: Int, inside: ByteArray) = box("data", ByteBuffer.allocate(8).putInt(kind).putInt(0).array() + inside)
    fun text(name: ByteArray, text: String) = if (text.isEmpty()) ByteArray(0) else box(name, data(1, text.toByteArray()))
    val c = 0xA9.toByte()
    val list = text(byteArrayOf(c) + "nam".toByteArray(), words.title) + text(byteArrayOf(c) + "ART".toByteArray(), words.artist) +
        (words.coverJpeg?.let { box("covr", data(13, it)) } ?: ByteArray(0))
    val handler = box("hdlr", ByteBuffer.allocate(25).putInt(0).putInt(0).put("mdirappl".toByteArray()).array())
    return box("udta", box("meta", ByteArray(4) + handler + box("ilst", list)))
}

private fun box(name: String, inside: ByteArray) = box(name.toByteArray(), inside)

private fun box(name: ByteArray, inside: ByteArray): ByteArray =
    ByteArrayOutputStream(8 + inside.size).apply { write(ByteBuffer.allocate(4).putInt(8 + inside.size).array()); write(name); write(inside) }.toByteArray()
