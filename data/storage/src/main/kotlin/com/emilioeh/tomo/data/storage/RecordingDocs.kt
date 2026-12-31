package com.emilioeh.tomo.data.storage

import com.emilioeh.tomo.contracts.RecordingDoc
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.serialization.json.Json

/** What belongs to each recording, as `<id>.json` beside its sound. One that is missing or broken costs only the words, never the sound. */
class RecordingDocs(private val folder: File) {
    private val json = Json { ignoreUnknownKeys = true }

    fun read(id: String): RecordingDoc? = runCatching { json.decodeFromString(RecordingDoc.serializer(), file(id).readText()) }.getOrNull()

    /** Written whole and then put in its place, so the old words stay until the new ones are safe. */
    fun write(id: String, doc: RecordingDoc) {
        val fresh = File(folder, "$id.json.new")
        try {
            FileOutputStream(fresh).use { it.write(json.encodeToString(RecordingDoc.serializer(), doc).toByteArray()); it.fd.sync() }
            if (!fresh.renameTo(file(id))) throw IOException("could not rename")
        } catch (e: IOException) {
            fresh.delete()
            throw e
        }
    }

    fun delete(id: String) = file(id).delete()

    private fun file(id: String) = File(folder, "$id.json")
}
