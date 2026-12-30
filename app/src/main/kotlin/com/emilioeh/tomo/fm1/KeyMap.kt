package com.emilioeh.tomo.fm1

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.FirmwareProfile
import com.emilioeh.tomo.contracts.KeyStyle
import com.emilioeh.tomo.ui.parts.fingers
import com.emilioeh.tomo.ui.theme.LocalGrain
import com.emilioeh.tomo.ui.theme.Tomo
import com.emilioeh.tomo.ui.theme.bar
import com.emilioeh.tomo.ui.theme.drawWord
import com.emilioeh.tomo.ui.theme.mix
import com.emilioeh.tomo.ui.theme.oneLine
import com.emilioeh.tomo.ui.theme.string
import com.emilioeh.tomo.ui.theme.words
import kotlin.math.abs

const val WHITE_KEYS = 16

/** Between which white keys the eleven black ones lie, counted in white keys from the left. The first key is an F. */
internal val BLACK_AT = listOf(1f, 2f, 3f, 5f, 6f, 8f, 9f, 10f, 12f, 13f, 15f)

/** Which key a finger is on: 0 to 15 are white, 16 to 26 black. */
internal fun keyAt(at: Offset, size: IntSize): Int {
    val x = (at.x / size.width).coerceIn(0f, .9999f) * WHITE_KEYS
    if (at.y > size.height * .48f) return x.toInt()
    return WHITE_KEYS + BLACK_AT.indices.minBy { abs(BLACK_AT[it] - x) }
}

/** How many half steps above the first key each key is on a piano: white ones first, then black ones. */
internal val STEPS_UP = listOf(0, 2, 4, 6, 7, 9, 11, 12, 14, 16, 18, 19, 21, 23, 24, 26) + listOf(1, 3, 5, 8, 10, 13, 15, 17, 20, 22, 25)

/** `F`, `Dm` or `G7`, the way FoMni-1 names its black keys. */
internal fun chordNamed(name: String): Chord? {
    val root = listOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B").indexOf(name.trimEnd('m', '7'))
    if (root < 0) return null
    val quality = when (name.dropWhile { it !in "m7" }) {
        "" -> ChordQuality.MAJOR
        "m" -> ChordQuality.MINOR
        "7" -> ChordQuality.SEVENTH
        "m7" -> ChordQuality.MINOR_SEVENTH
        else -> return null
    }
    return Chord(root, quality)
}

/**
 * The 27 keys, as they lie on the FM-1, and what each one does. They can be played.
 * On a firmware that strums, the white ones are strings.
 */
@Composable
fun KeyMap(profile: FirmwareProfile, lit: Set<Int>, onDown: (finger: Long, key: Int) -> Unit, onUp: (finger: Long) -> Unit, modifier: Modifier = Modifier) {
    val grain = LocalGrain.current
    val measurer = rememberTextMeasurer()
    val on = remember { mutableMapOf<Long, Int>() }
    val strums = profile.keyStyle == KeyStyle.STRUM
    Spacer(
        modifier
            .fingers(
                onTouch = { finger, at, size ->
                    val key = keyAt(at, size)
                    if (on[finger] != key) {
                        if (on.remove(finger) != null) onUp(finger)
                        on[finger] = key
                        onDown(finger, key)
                    }
                },
                onUp = { finger -> if (on.remove(finger) != null) onUp(finger) },
            )
            .semantics {
                contentDescription = if (strums) "The FM-1's keys. The dark ones are the chords ${profile.blackKeyLabels.joinToString()}. The bright ones are strings."
                else "The FM-1's keys, from ${profile.whiteKeyLabels.first()} to ${profile.whiteKeyLabels.last()}"
            }
            .drawWithCache {
                val each = size.width / WHITE_KEYS
                val w = each * .81f
                val h = size.height * .465f
                val round = minOf(w, h) / 2
                val foot = size.height - h
                val names = if (strums) emptyList() else profile.whiteKeyLabels.map { measurer.oneLine(it, words(15.sp, 800, Tomo.Ink), w * .86f) }
                val dark = profile.blackKeyLabels.map { name -> listOf(Tomo.Text, Tomo.Ink).map { measurer.oneLine(name, words(19.sp, 800, it), w * .82f) } }
                val strings = if (strums) List(WHITE_KEYS) { string(each * (it + .5f), foot + h * .2f, size.height - h * .2f, 3.dp.toPx(), 10.dp.toPx(), 0f) } else emptyList()
                val darkMint = mix(Tomo.Mint, Face.Body, .42f)
                onDrawBehind {
                    for (i in 0 until WHITE_KEYS) {
                        val x = each * (i + .5f)
                        bar(if (i in lit) Tomo.Gold else Tomo.Mint, x - w / 2, foot, w, h, round)
                        grain?.let { drawRoundRect(it, Offset(x - w / 2, foot), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(round, round), alpha = .17f, blendMode = androidx.compose.ui.graphics.BlendMode.Overlay) }
                        if (strums) drawPath(strings[i], Tomo.Ink, .55f) else names.getOrNull(i)?.let { drawWord(it, x, foot + h * .72f) }
                    }
                    BLACK_AT.forEachIndexed { i, at ->
                        val x = each * at
                        val down = WHITE_KEYS + i in lit
                        bar(if (down) Tomo.Gold else darkMint, x - w / 2, 0f, w, h, round)
                        dark.getOrNull(i)?.let { drawWord(it[if (down) 1 else 0], x, h / 2) }
                    }
                }
            },
    )
}
