package com.emilioeh.tomo.ui.words

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.groove.Lane
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.groove.jam
import com.emilioeh.tomo.groove.nameOf
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.isRich
import com.emilioeh.tomo.play.name

/**
 * What things are called on the screen. When [friendly], by how they feel or what they do, and otherwise by the names that
 * they have in music. Only what is drawn goes through here: songs, tracks and the FM-1 never hear of it, and with [friendly]
 * off every word is the one it always was.
 */
data class Say(val friendly: Boolean = false, val key: Key = Key(0, Scale.MAJOR), /** Chords from outside the key are on the pads. These words don't fit them, so all chords keep their names. */ val jazz: Boolean = false) {
    private val feels get() = friendly && !jazz

    /** A chord, with the flavor it has. */
    fun chord(chord: Chord): String = feeling(chord)?.let { word -> flavorOf(chord)?.let { "${flavor(it)} $word" } ?: word } ?: chord.name

    /** The same on its pad. That one keeps its word while a flavor is on, because the flavor's own button shows it. */
    fun onPad(chord: Chord): String = feeling(chord) ?: chord.name

    /** Which of the eight it is, seen from the key, or null for any other chord. */
    private fun feeling(chord: Chord): String? {
        if (!feels || chord.quality.isRich) return null
        val minorKey = key.scale == Scale.MINOR
        val up = (chord.root - key.root - if (minorKey) 3 else 0).mod(12)
        val minor = chord.quality.minor
        return when {
            minor && up == 2 -> "Drift"
            minor && up == 9 -> if (minorKey) "Home" else "Sigh"
            minor && up == 4 -> "Hush"
            minor -> null
            up == 5 -> "Lift"
            up == 0 -> if (minorKey) "Bright" else "Home"
            up == 7 -> if (chord.quality == ChordQuality.SEVENTH) (if (minorKey) "Lean" else "Almost") else "Reach"
            up == 10 -> "Bold"
            else -> null
        }
    }

    private fun flavorOf(chord: Chord): Flavor? = when (chord.quality) {
        ChordQuality.SUS, ChordQuality.MINOR_SUS -> Flavor.SUS
        ChordQuality.SIXTH, ChordQuality.MINOR_SIXTH -> Flavor.SIXTH
        ChordQuality.SEVENTH, ChordQuality.MINOR_SEVENTH -> Flavor.SEVENTH.takeUnless { chord.quality == ChordQuality.SEVENTH && feeling(chord).let { it == "Almost" || it == "Lean" } }
        ChordQuality.NINTH, ChordQuality.MINOR_NINTH -> Flavor.NINTH
        else -> null
    }

    fun flavor(flavor: Flavor): String = if (!friendly) flavor.word else when (flavor) {
        Flavor.SUS -> "Floaty"
        Flavor.SIXTH -> "Sweet"
        Flavor.SEVENTH -> "Bluesy"
        Flavor.NINTH -> "Sparkly"
    }

    /** A drum by the sound it makes. What has a plain name already keeps it. */
    fun drum(name: String): String = if (!friendly) name else when (name) {
        "Kick", "808 kick" -> "Boom"
        "Snare" -> "Crack"
        "Soft snare" -> "Soft crack"
        "Hat" -> "Tss"
        "Open hat" -> "Tsss"
        "Ride" -> "Ting"
        "Side stick", "Rim" -> "Tick"
        else -> name
    }

    /** A pad on Play. The chord is what lies on the strings, too. */
    fun pad(lane: Lane): String = chordOf(lane)?.let(::onPad) ?: plain(lane)

    /** A row on Arrange, where chords with a flavor stand beside those without. */
    fun row(lane: Lane): String = lane.takeIf { it.chord != null }?.let(::chordOf)?.let(::chord) ?: plain(lane)

    private fun plain(lane: Lane) = if (lane.drum != null) drum(lane.label) else lane.label
    private fun chordOf(lane: Lane): Chord? = lane.strings?.let { Chord(lane.pitch(key.jam).mod(12), it) }.takeIf { friendly }

    fun note(note: GrooveNote): String = note.chord?.takeIf { friendly }?.let { quality -> note.place?.let { chord(Chord(key.jam.note(it).mod(12), quality)) } } ?: nameOf(note, key)

    /** For a screen reader: the word he may have heard from the screen, and always the real name after it. */
    fun aloud(word: String, real: String, spoken: String) = if (word == real) spoken else "$word, $spoken"

    fun mood(scale: Scale): String = if (scale == Scale.MINOR) "Moody" else "Sunny"

    /** One of them is called like the mood of a major key, and both stand side by side. */
    fun path(name: String): String = if (friendly && name == "Sunny") "Sunbeam" else name

    fun tempo(bpm: Int): String = when {
        bpm < 70 -> "Sleepy"
        bpm < 100 -> "Stroll"
        bpm < 120 -> "Walk"
        bpm < 140 -> "Dance"
        else -> "Run"
    }

    fun steps(size: StepSize): String = if (!friendly) size.title else when (size) {
        StepSize.FOURTHS -> "Big"
        StepSize.EIGHTHS -> "Medium"
        StepSize.SIXTEENTHS -> "Small"
        StepSize.THIRTY_SECONDS -> "Tiny"
        StepSize.TRIPLETS -> "Threes"
    }

    /** One or the other, for words that stand in one place only. */
    fun or(friendlier: String, real: String): String = if (friendly) friendlier else real
}

val LocalSay = compositionLocalOf { Say() }

// ---- the real name, one hold away

/** So long he rests on a word until it shows its real name. A tap shows none of it. */
const val PEEK_MS = 350L

/** Whether he holds one button right now, to see what it is really called. */
class Peek(internal val friendly: Boolean) {
    var open by mutableStateOf(false)
        internal set

    fun say(friendlier: String, real: String) = if (friendly && !open) friendlier else real
}

@Composable
fun rememberPeek(): Peek {
    val friendly = LocalSay.current.friendly
    return remember(friendly) { Peek(friendly) }
}

/** For a button that says something friendly. While he holds it, it says its real name, and letting go is no tap then. */
fun Modifier.peeks(peek: Peek, /** Off for what does something for as long as he holds it. */ takes: Boolean = true): Modifier = if (!peek.friendly) this else pointerInput(peek) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        try {
            try {
                withTimeout(PEEK_MS) { while (true) if (awaitPointerEvent(PointerEventPass.Initial).changes.none { it.id == down.id && it.pressed }) break }
                return@awaitEachGesture
            } catch (_: PointerEventTimeoutCancellationException) {
                peek.open = true
            }
            while (true) {
                val one = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!one.pressed) {
                    if (takes) one.consume()
                    break
                }
            }
        } finally {
            peek.open = false
        }
    }
}
