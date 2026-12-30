package com.emilioeh.tomo.midi

import com.emilioeh.tomo.fakes.RecordingKeyListener
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PartKeyEventsTest {
    @Test
    fun forwards_only_configured_channels_and_releases_cleanly() {
        val listener = RecordingKeyListener()
        val events = PartKeyEvents()
        events.listener = listener
        events.channels = setOf(1, 2, 3, 4)

        events.onNote(1, 60, 100, 10L)
        events.onNote(2, 36, 95, 20L)
        events.onNote(3, 64, 90, 30L)
        events.onNote(4, 38, 110, 40L)
        events.onNote(5, 67, 100, 50L) // ignored
        events.onNote(10, 36, 100, 60L) // ignored

        assertEquals(
            listOf(1 to 60, 2 to 36, 3 to 64, 4 to 38),
            listener.notes.map { it.channel to it.note },
        )

        // Duplicate note-off for a note that is not down is dropped.
        events.onNote(1, 72, 0, 70L)
        assertEquals(4, listener.notes.size)

        // Valid release on channel 2.
        events.onNote(2, 36, 0, 80L)
        assertEquals(5, listener.notes.size)

        // Changing channel set releases held notes once.
        events.channels = setOf(1, 2)
        assertEquals(1, listener.releaseAllCount)
        assertTrue(listener.held.isEmpty())

        // Changing channels again with nothing held does not emit an extra release.
        events.channels = setOf(1, 2, 3, 4)
        assertEquals(1, listener.releaseAllCount)

        // Listener swap while notes are down releases the old listener.
        events.onNote(3, 65, 100, 90L)
        val second = RecordingKeyListener()
        events.listener = second
        assertEquals(2, listener.releaseAllCount)

        // Unplug/lost message always releases.
        events.releaseAll()
        assertEquals(1, second.releaseAllCount)

        // clearChannelsSilently clears channels and held notes without firing onReleaseAll.
        events.onNote(3, 66, 100, 100L)
        events.clearChannelsSilently()
        assertEquals(1, second.releaseAllCount)
        assertTrue(events.channels.isEmpty())
        events.onNote(3, 67, 100, 110L)
        assertEquals(0, second.notes.size)
    }
}
