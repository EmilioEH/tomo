package com.emilioeh.tomo

import android.content.Context

/** What Tomo has told him and need not say again, and what it should show him. It is no part of a song or of what is saved with one. */
interface TipsSeen {
    /** That a tap on Tomo opens Live. */
    var live: Boolean

    /** Marks on the pads that the other tracks play. He turns them on himself, and then he knows what they are. */
    var others: Boolean
}

/** For as long as the app runs. */
class TipsInMemory(override var live: Boolean = true, override var others: Boolean = false) : TipsSeen

/** In a small file of their own. */
class TipsOnPhone(context: Context) : TipsSeen {
    private val file by lazy { context.getSharedPreferences("tips", Context.MODE_PRIVATE) }
    override var live: Boolean
        get() = file.getBoolean(LIVE, false)
        set(seen) = file.edit().putBoolean(LIVE, seen).apply()
    override var others: Boolean
        get() = file.getBoolean(OTHERS, false)
        set(on) = file.edit().putBoolean(OTHERS, on).apply()

    private companion object {
        const val LIVE = "live"
        const val OTHERS = "others"
    }
}
