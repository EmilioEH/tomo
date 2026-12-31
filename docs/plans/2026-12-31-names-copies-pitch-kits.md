# Names, copies, pitch, and his own drum kits

On 2026-12-31 Emilio asked for four things: "rename tracks and samples", "duplicate tracks and samples", "pitch shift samples" and "create custom track instruments packs". A pack is a drum kit he puts together: "I like this hihat with this bass drum". His own samples can go in it, too.

They come as two updates: names, copies and pitch first, his own kits next.

## Where each one stands

By [the step he needs it in](2026-12-31-every-control-in-its-step.md):

- **A track's name and its copy** are at the top of its options, where its sound is picked. A copy is also the last row of `Add a track`.
- **A sound's name, copy and pitch** are where its wave is, on the Sound page.
- `In tune` moved into the pitch panel, because it is about pitch. `Pads` and `Keys` moved to the pads that they change, which left the closed screen as roomy as before.

## Names

- At most 18 letters. A long name shrinks to 10 dp and then ends in dots. Its color never changes.
- An empty name brings the usual one back (`Bass 2`). `Back to Bass 2` does that in one tap. A sound always needs a name, so an empty one changes nothing.

## Copies

- **A copied track** gets its notes under every letter, its sound, step size, octave, loudness, mute, effects, slider moves and its recorded loop. He goes on in the copy. Whatever he changes on one leaves the other alone.
- What belongs to a track by its number (`track.N.` in the effects) is copied as a whole, not from a list, so later knobs come along.
- The two share one recording until one of them is changed (`TomoAudioEngine.copyTrack`).
- **The phone plays the copy of a track that the FM-1 plays**, because the FM-1 has only four. Tomo says so.
- With all eight places taken, or while the track still records, Tomo says why there is no copy.
- **A copied sound** lands on the next empty pad with its cuts, pitch and everything else. Its recording is saved once.
- `Kick` becomes `Kick 2`. `Mic 1` becomes `Mic 1b`, because `Mic 2` is another recording.

## Pitch

- Two octaves either way, in half steps or tenths of one. Each change is heard at once, and `Back to 0` takes it back.
- **Like a tape:** higher is shorter, lower is longer. That is how it starts out.
- **`Keep length`** keeps it as long as it was. Tomo makes it on the side, and until then it plays like a tape. The method is WSOLA (Verhelst and Roucos, 1993), written from scratch: short overlapping grains, each moved a little so that its wave goes on where the last one ended. Every new hit in the sound starts a grain of its own, so drums stay sharp and in time.
- The keys stay in tune with the new pitch. Notes that he played with the sound go along, and so do mixes, songs and performances.
- Split cuts the moved sound where he hears it, and the pieces stay moved.
- A track's recorded loop is sound that was already caught, so it does not change with the pad.

**Found on the way:** Split took every wave of a low, steady note for a new sound. Now a new sound has to be louder for longer than one wave.

## Saving

`PartDoc.name`, `SampleDoc.pitchCents` and `SampleDoc.keepsLength`, all with defaults. A jam that uses one of them is saved as version 8, and older builds say that they need an update. Every other jam keeps the version it had.

## Not tried yet

On a real Fold or FM-1: how `Keep length` sounds on real recordings, and how long it takes there for a long one.
