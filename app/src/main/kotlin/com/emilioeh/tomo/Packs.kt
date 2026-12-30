package com.emilioeh.tomo

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.recorded.Pack
import com.emilioeh.tomo.data.audio.Instruments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps the recordings in memory that the parts need, and a few he just tried. Main thread only. */
class Packs(private val instruments: Instruments, private val scope: CoroutineScope, private val inUse: () -> List<Pack>, private val onProblem: () -> Unit) {
    private val turn = Mutex()

    /** The newest last. */
    private val recent = ArrayDeque<Pack>()

    /** Runs [then] once [sound] can play as it should: at once if it needs nothing, or as soon as its recordings are there. */
    fun fetch(sound: PartSound, then: () -> Unit) {
        val pack = sound.pack
        if (pack == null || pack.ready) {
            pack?.let(::remember)
            return then()
        }
        scope.launch {
            // One after the other, so that trying many in a row never fills the memory.
            val worked = turn.withLock { pack.ready || instruments.fetch(pack) }
            if (worked) remember(pack) else onProblem()
            then()
        }
    }

    private fun remember(pack: Pack) {
        recent.remove(pack)
        recent.addLast(pack)
        val used = inUse()
        while (recent.size > KEPT) {
            val old = recent.firstOrNull { it !in used && it !== pack } ?: return
            recent.remove(old)
            old.forget()
        }
    }

    private companion object { const val KEPT = 6 }
}
