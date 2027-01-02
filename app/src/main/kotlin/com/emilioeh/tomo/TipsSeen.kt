package com.emilioeh.tomo

import android.content.Context

/** What Tomo has told him and need not say again. It is no part of a song or of what is saved with one. */
interface TipsSeen {
    /** That a tap on Tomo opens Live. */
    var live: Boolean
}

/** For as long as the app runs. */
class TipsInMemory(override var live: Boolean = true) : TipsSeen

/** In a small file of their own. */
class TipsOnPhone(context: Context) : TipsSeen {
    private val file by lazy { context.getSharedPreferences("tips", Context.MODE_PRIVATE) }
    override var live: Boolean
        get() = file.getBoolean(LIVE, false)
        set(seen) = file.edit().putBoolean(LIVE, seen).apply()

    private companion object { const val LIVE = "live" }
}
