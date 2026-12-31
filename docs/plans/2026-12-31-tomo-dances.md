# Tomo dances

On 2026-12-31 Emilio asked for two things on the same night: "Tomo should move and react to the music and if a user taps tomo it should go full screen", and "It would be great if the whole app moved or visually indicated quarter note pulse".

## What moves what

| He hears | Tomo |
|---|---|
| A low drum | One form lands heavy and squashes, and that throws the other one up. The next time it is the other way round. Both triangles hop |
| A bright drum | One triangle hops, the other one the next time. Both forms stretch up a little |
| Bass | Both swell and sink into it for as long as the note lasts |
| A chord | They fall into each other's arms, and the lens they share gets brighter. Without an FM-1 the two stand apart, and chords are when they meet |
| A tune | A quick lean with each note, one way and then the other |
| His own sounds, the FM-1, a performance he listens to | They can be anything, so it goes by how low or high they are |

How loud something is says how much. In silence Tomo goes back to its quiet life. Colors keep to themselves.

## How it hears

- **By itself, at his time.** `LevelMeter` in the engine measures each track after its loudness, mute and Tape Stop: 3 ranges, one moment every 10 ms, each with the time it is heard. `HeardLevels` keeps three seconds, so Bluetooth is no problem. The audio thread makes no objects and never waits.
- `Dance` reads what is due at each picture. Something that suddenly gets louder is a beginning and pushes. How loud it is now is a pose.
- **The FM-1:** its sound over USB has a time of its own, because he hears it earlier than the phone. Where Tomo cannot hear it, the notes it sends count.

## How it moves

His brief stays the rule: springs, squash and stretch, no jumps. The wax's own springs are far too slow for a beat, so each ball has a second, quicker one on top (`Jump`) that is only pushed and pulled. It slows down softly before it is thrown too far, and pushes add up only so much.

## All of the screen

- A tap in the corner opens it, on both screens. It grows out of the corner while night falls over the pages. The music, a take and a performance go on.
- A swipe stirs it, a tap bounces it, Back or the small cross bring it home. Play stays in reach. Folding keeps it open. The screen stays lit while there is music.
- From close by the outline has twice as many steps. The pages under it are not drawn.
- With less motion it opens at once and holds still.
- Kid Lock has none of it.

## The pulse

`pulseAt(beats, bpm)` is a soft hill around each quarter note: it rises for a tenth of a second, is fullest right on the beat, and lets go. The first of a bar is nearly twice as strong. It follows the tape, so it slows down with it and fades when it stands still, and it keeps to what he hears.

`LocalPulse` gives it to everything on the screen. Read it while drawing, never for a layout. Now it is seen as light from the edges in the color of what the page is about, as pads that grow by up to 6 dp without moving their touch area, and as light on the bar.

Fast tempos get less of it. From 180 beats a minute on, even the brightest corner changes by less than a tenth of full brightness, the limit for flashes in WCAG 2.3.1 (`PulseTest`).
