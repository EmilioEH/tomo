# Tomo dances

On 2026-12-31 Emilio asked for two things on the same night: "Tomo should move and react to the music and if a user taps tomo it should go full screen", and "It would be great if the whole app moved or visually indicated quarter note pulse".

After he used it he said: "the visual quarter note pulse is too strong", "tomos dancing to the music is too eratic. I want it to be more smooth and grooving", and "Pads stay still". So both work differently now. This page tells how it is, and the last part what changed and why.

## What the music does

Tomo sways from side to side, one step on every beat, so once over and back in two. That goes on whatever plays. The music only changes how big and how deep it is, over about a bar.

| He hears | Tomo |
|---|---|
| A beat alone | A small sway |
| More music, or louder | A bigger one |
| Bass | It sinks deeper into every step |
| Drums | A small nod on the beat |
| Chords | The two come closer, and the lens they share gets brighter. Without an FM-1 they stand apart, and chords are when they meet |
| A tune | It leans, slowly, to one side and then to the other |
| His own sounds, the FM-1, a performance he listens to | They can be anything, so it goes by how low or high they are |

When the music stops, it settles over a few seconds and goes back to its quiet life. Colors keep to themselves.

## How it hears

- **By itself, at his time.** `LevelMeter` in the engine measures each track after its loudness, mute and Tape Stop: 3 ranges, one moment every 10 ms, each with the time it is heard. `HeardLevels` keeps three seconds, so Bluetooth is no problem. The audio thread makes no objects and never waits.
- `Dance` reads what is due at each picture and turns it into four amounts, for drums, bass, chords and a tune. Each remembers the last hit for a while and follows slowly, so that a rhythm does not make them flutter.
- **The FM-1:** its sound over USB has a time of its own, because he hears it earlier than the phone. Where Tomo cannot hear it, the notes it sends count.

## How it moves

- `Sway` is one number that only ever goes forward: a whole number is a step. It stays with `SongTime.felt`, the song as he hears it, 45 ms behind. When the song jumps, the tape is dragged or the tempo changes, it hurries or waits a little until it fits again. It never jumps and never turns back.
- Above 138 beats a minute it takes a step on every other beat.
- With no beat to go by, for example when only the FM-1 plays, it swings on by itself and leans into what it hears, until steps and hits fall together.
- It leans over from the feet. The feet lead, the head follows a little later, the right one a little after the left one, and the triangles trail behind and rise while the two sink. The weight lands with the beat.
- All of that is worked out, not thrown by springs, so nothing can swing too far or pile up.

## All of the screen

- A tap in the corner opens it, on both screens. It grows out of the corner while night falls over the pages. The music, a take and a performance go on.
- A swipe stirs it, a tap bounces it, Back or the small cross bring it home. Play stays in reach. Folding keeps it open. The screen stays lit while there is music.
- From close by the outline has twice as many steps. The pages under it are not drawn.
- With less motion it opens at once and holds still.
- Kid Lock has none of it.

## The pulse

`pulseAt(beats, bpm)` is a soft hill around each quarter note: it rises for a tenth of a second, is fullest right on the beat, and lets go. The first of a bar is a little stronger. It follows the tape, so it slows down with it and fades when it stands still, and it keeps to what he hears.

Only two small things show it, both from `SongTime.pulse`: the Play button, and the beat marks at the foot of the timeline. Read it while drawing, never for a layout.

## What changed after he used it

- In build 26 to 28 every beginning of a sound pushed the two on a quick spring: seven tracks, seven ways. Measured on a made-up busy song with seven tracks at 96 beats a minute, the head turned round about three times in every beat, and up and down five times. Now it turns once a beat, 92 to 95 percent of its movement is the two-beat sway, and the changes of speed are about sixteen times smaller (`SwayTest`, `DanceTest`).
- Light from the edges and the growing pads are gone.
