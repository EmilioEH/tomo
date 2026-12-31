package com.emilioeh.tomo

import android.content.Context

/**
 * Ideas that he can try and leave again. Each is off until he turns it on, and with both off Tomo is as it was before them.
 * They are about how Tomo looks, so they are no part of a song or of what is saved with one.
 */
data class Tries(
    /** The row of tracks can be pulled up. Then each track is a big shape around Tomo, to bring in and out. */
    val live: Boolean = false,
    /** Words for how things feel, with their real names while he holds them. */
    val words: Boolean = false,
)

/** Where they are remembered. */
interface TriesStore {
    fun read(): Tries
    fun write(tries: Tries)
}

/** For as long as the app runs. */
class TriesInMemory(private var now: Tries = Tries()) : TriesStore {
    override fun read() = now
    override fun write(tries: Tries) { now = tries }
}

/** In a small file of their own, so that taking them out of Tomo again leaves nothing behind in his settings. */
class TriesOnPhone(context: Context) : TriesStore {
    private val file by lazy { context.getSharedPreferences("tries", Context.MODE_PRIVATE) }
    override fun read() = Tries(live = file.getBoolean(LIVE, false), words = file.getBoolean(WORDS, false))
    override fun write(tries: Tries) = file.edit().putBoolean(LIVE, tries.live).putBoolean(WORDS, tries.words).apply()

    private companion object {
        const val LIVE = "live"
        const val WORDS = "words"
    }
}
