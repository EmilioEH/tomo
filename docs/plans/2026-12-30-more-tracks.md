# A Samples track, up to eight tracks, and a roomier closed screen

Emilio on 2026-12-30: "Wait are sounds not recordable to the loop? Do we need to integrate samples as a new track? This also begs the question of what if we want more tracks?" and "Do both together". Then "There should be a way to split up recorded/imported audio to multiple pads", and on build 13: "The problem I'm seeing now is a cramped screen when closed." He gave the closed screen below a thumbs-up. It builds on [Three pages](2026-12-30-three-pages.md).

## Tracks

- `GroovePart` has eight places, and its order is still the order of the loops. The first five always exist: Drums, Bass, Rhythm, Lead, Samples. The other three exist once he adds them, and `PartDoc.like` says which of the first five each one is like. A place without `like` is not there.
- A note of Samples has `GrooveNote.sound`, the number of the pad. With a `place` as well, it was played as a tune.
- An added track has its own sound, notes, loop, loudness, mute, warmth, echo and space, and starts with a sound that no other track has. Its name is "Bass 2", and its color a lighter shade. Holding a button in its options takes it out.
- The loudness and effects of the Samples track are also those of his sounds on the Sound page and under the drums. The "Yours" slider is gone. Older jams keep the loudness they had: `level.sounds` is read into the new track.
- Older jams open as before. A jam with something new in it (every jam with notes has the Samples track) is saved as `schemaVersion` 3. Builds up to 14 say that it is from a newer Tomo.
- The FM-1 plays only the first four. Added tracks and Samples are the phone's.
- Opening the Sound page picks the Samples track, unless something is being recorded, and taps there go into a take. The FM-1's keys play his sounds as before, but that is not kept as notes.

## Sixteen pads and Split

There are sixteen pads instead of eight. Split cuts a sound where each new sound begins, into 2, 4 or 8 even pieces, or where he taps while it plays. Cuts can be dragged, added and taken away. Pieces only go to empty pads, the whole recording stays, and one undo takes the pieces back. Pieces share the recording, also in a saved jam.

## The closed screen

| Before | Now |
|---|---|
| A row of pages at the bottom | Gone. "No FM-1" at the top opens the FM-1's page. The Samples track has a button to his sounds, on Play and in its options. Every other page has "Play" to go back |
| Key, tempo, Kid Lock side by side | One button, "C major, 96": key, tempo, click, the marks of other tracks, where the sound comes out, Kid Lock |
| Chord pads and strings always | `Chords`, or `Notes`: only strings, at full height. For Samples `Pads` or `Notes` |
| `+7th` and `Hold` at the top | Over the short strings, only with chords |
| A row for the timing of a take, that pushed the pads up | One button beside the strip. Each tap is the next way to hear it |
| Four tracks beside play and record | A row for all tracks, so all eight can be seen without sliding |

Nothing slides or hides by itself while he plays. Unfolded, chords and strings stay together, and the key and the tempo moved from the bar to the rail.

## Next

1. Done: [a progression beside the key](2026-12-30-progressions.md).
2. Chord flavors on a held button, one progression that the tracks follow, recorded knob moves.
