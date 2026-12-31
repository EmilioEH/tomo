package com.emilioeh.tomo.fakes

import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.contracts.OwnSoundStore
import com.emilioeh.tomo.contracts.PcmSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Forgets everything when the app closes. */
class InMemoryOwnSoundStore : OwnSoundStore {
    private val kept = MutableStateFlow<Map<String, Pair<OwnSound, Map<String, PcmSource>>>>(emptyMap())
    override val all: Flow<List<OwnSound>> = kept.map { all -> all.values.map { it.first }.sortedByDescending { it.id } }

    override suspend fun save(sound: OwnSound, pcm: Map<String, PcmSource>): Result<Unit> = runCatching {
        require(sound.id.isNotEmpty()) { "It has no id." }
        val needed = sound.pads.mapNotNull { it.sample?.pcm }.toSet()
        kept.update { it + (sound.id to (sound to (it[sound.id]?.second.orEmpty() + pcm).filterKeys(needed::contains))) }
    }

    override suspend fun pcm(id: String): Map<String, PcmSource> = kept.value[id]?.second.orEmpty()

    override suspend fun delete(id: String): Result<Unit> {
        kept.update { it - id }
        return Result.success(Unit)
    }
}
