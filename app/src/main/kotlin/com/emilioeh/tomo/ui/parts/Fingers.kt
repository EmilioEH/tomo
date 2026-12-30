package com.emilioeh.tomo.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/**
 * Every finger that starts here, wherever it goes after that. [onUp] always comes, also when Android cancels the
 * touch or this leaves the screen, for example because the phone was folded. [onTime] comes first and says when the
 * touch really was, which is a little before the screen gets to it.
 */
fun Modifier.fingers(onTime: (nanos: Long) -> Unit = {}, onTouch: (finger: Long, at: Offset, size: IntSize) -> Unit, onUp: (finger: Long) -> Unit): Modifier = composed {
    val touch by rememberUpdatedState(onTouch)
    val up by rememberUpdatedState(onUp)
    val time by rememberUpdatedState(onTime)
    pointerInput(Unit) {
        val down = mutableSetOf<Long>()
        try {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { change ->
                        val finger = change.id.value
                        time(change.uptimeMillis * 1_000_000)
                        if (change.pressed) {
                            if (finger in down || !change.previousPressed) {
                                down += finger
                                touch(finger, change.position, size)
                            }
                        } else if (down.remove(finger)) {
                            up(finger)
                        }
                        change.consume()
                    }
                }
            }
        } finally {
            down.forEach(up)
        }
    }
}

/** Says when a finger comes down here, and leaves the touch to whatever is inside. */
fun Modifier.touchedAt(onDown: (nanos: Long) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.pressed && !it.previousPressed) onDown(it.uptimeMillis * 1_000_000) }
    }
}

/** A finger number that no real finger has, for taps that come from a screen reader. */
fun pretendFinger(index: Int): Long = -1L - index

/** How long a screen reader's tap holds a pad. */
const val PRETEND_TAP_MS = 500L
