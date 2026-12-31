package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.LoadedSession
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.contracts.SessionDoc
import com.emilioeh.tomo.contracts.SessionStore
import com.emilioeh.tomo.contracts.SessionSummary
import com.emilioeh.tomo.contracts.summary
import java.nio.ShortBuffer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Forgets everything when the app closes. Copies the sound, as writing a file would. */
class InMemorySessionStore : SessionStore {
    private val saved = MutableStateFlow<Map<String, LoadedSession>>(emptyMap())

    override val sessions: Flow<List<SessionSummary>> = saved.map { all ->
        all.values.map { it.doc }
            .filter { it.id != LAST_JAM }
            .sortedByDescending { it.savedAtEpochMs }
            .map { it.summary() }
    }

    override suspend fun save(doc: SessionDoc, pcm: Map<String, PcmSource>): Result<Unit> = runCatching {
        val copy = LoadedSession(doc, pcm.mapValues { (_, source) -> CopiedPcm(source) })
        saved.update { it + (doc.id to copy) }
    }

    override suspend fun load(id: String): Result<LoadedSession> =
        saved.value[id]?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException("There is no saved song called $id."))

    override suspend fun delete(id: String): Result<Unit> {
        saved.update { it - id }
        return Result.success(Unit)
    }

    private class CopiedPcm(source: PcmSource) : PcmSource {
        override val channels = source.channels
        override val frames = source.frames
        private val samples = ShortBuffer.allocate(frames * channels).also { all ->
            var at = 0
            while (at < frames) {
                val got = source.read(at, all, frames - at)
                check(got > 0) { "The sound stopped at $at of $frames frames." }
                at += got
            }
            all.flip()
        }

        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            val count = framesToGive(startFrame, dest, frameCount)
            if (count > 0) dest.put(samples.duplicate().position(startFrame * channels).limit((startFrame + count) * channels))
            return count
        }
    }

    private companion object {
        const val LAST_JAM = "last-jam"
    }
}
