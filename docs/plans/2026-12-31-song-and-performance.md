# From loop to song

On 2026-12-31 Emilio described the steps of making a jam and added the last one: "missing the export or share step". Then he said yes to Tomo recording a performance to share. This is steps 5 and 6 of [every control in its step](2026-12-31-every-control-in-its-step.md): perform, then finish and share.

There are two ways from a loop to something he can send.

- **A song** is put together: letters in a row, played once through. `Make the mix` makes a file of it.
- **A performance** is played: Tomo keeps what comes out while he mutes, holds Tape Stop, moves sliders and plays along.

They go together: he can perform over his song.

## A song

- `Song` stands on `Arrange`, under the letters. With it on, the letters become `+A` to `+D`: a tap puts one at the end. A tap on a place in the row takes it out. At most 32 places.
- A letter lasts one round of the jam. `A A B A` in a jam of 2 bars is 8 bars.
- Play goes through the song once and stops at its end, to the sample. The bar counts `Song, 2 of 9`.
- **A letter a part has not used stays silent**, in the app and in the mix. Nothing is filled in from another letter.
- **Recorded loops belong to the jam, not to a letter,** so they go on through the whole song. In a performance he can mute them where he wants.
- **With Song on, record is off** and says why: "Turn Song off to record. Then what you play stays in one letter."
- `Share` offers `The song` or `Just this loop`, and says how long the music gets. A mix is at most 15 minutes.

### How it plays

`GrooveModel` hands the engine one round at a time, with the `QueuePartsAt` that already changes letters, always one round ahead. A change while it plays is sent again for the round that waits, never for one that has begun. The end is `StopTapeAt(beat)`. `Mixdown` gets the same rows of notes from the same function, so the file is what he heard.

### How it is saved

`GrooveDoc.song`, a list of letters, empty without one. A jam with a song is saved as version 6, and an older Tomo says that it needs an update instead of dropping the song. A jam without one keeps the version it had, and every older jam opens as before.

## A performance

- `Share` > `Record a performance`. The bar says `Performing 1:24`, and the red `End` stands in the place of `Share`.
- Everything he does is in it: mutes, Tape Stop, sliders, pads and strings. The click is not. The silence before the first sound and after the last one is cut off.
- When it ends, `Share` opens with it on top, and nothing else: hear it, send it, delete it by holding a button, record another. Later all of them are in `Share`, newest first.
- At most 10 minutes. It needs 300 MB free to begin and ends by itself under 50 MB.
- A call, earbuds that go away or Tomo put away end it, and what was played until then is kept.

### How it is made

The engine copies its sound into a ring of 8 seconds, before the click, behind a limiter of its own (`core/audio`, `Performance.kt`), without taking memory while it plays. The app writes the ring to `files/performances/<time>.wav`. While it is written the file ends in `.half`; after a crash the next start puts the right length in and keeps it. The date is the file's name and the length comes from its size, so there is no list to get out of step. Performances are not part of a saved jam.

What the FM-1 plays itself comes in over the cable and is lined up with the rest. Hearing a performance goes through Tomo's own sound and never to the FM-1's notes.

## Left out

Different lengths for each letter, a volume for each place, and changing a performance afterwards.
