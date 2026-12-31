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

## His own drum kits

- **Where:** a drum track's options, under the row of kits: `Make your own kit`. It starts from the kit he hears, so nothing changes until he picks something.
- **How:** he picks one of the four drums, and below it are that drum of every kit, whatever else has the same name, and all his samples. One tap puts it in, and he hears it with the song. The old drum plays until a kit that has to be opened first is there. `Start over` brings all four back.
- **Loudness:** a new drum is as loud as the one that was there in the first kit, as an ear hears it (`loudnessOf`). A slider changes that for each drum, and what he set stays for the next one he tries.
- **Keeping it:** a kit is a sound that he made himself, so `Keep my kit`, its name, `Undo` and deleting are the same as for a sound that he shaped. Kept ones stand first in the row of kits, in every song. To copy one, he keeps it under another name.
- **A song has its own copy**, recordings too. Changing or deleting the kept one changes no song.
- **His samples** go in as they are at that moment, with their cuts, pitch and direction. What he does to the sample later does not change the kit.
- **Hi-hats:** a closed one ends an open one, whichever kits they are from. A sample in the hat's place does that, too.
- **Shape** works on a kit as on any other, also on his samples in it.
- **What cannot be read** is the drum of the kit he began from.
- **The FM-1 plays its own drums.** The page says so, and the button is off there.

## Saving

A song with a kit is saved as version 10. The kit is `PartDoc.own` with `pads`, and its recordings are `own-N` beside the others. Build 26 keeps such pads but does not play them, so it has to say that it needs an update.

`PartDoc.name`, `SampleDoc.pitchCents` and `SampleDoc.keepsLength`, all with defaults. A jam that uses one of them is saved as version 8, and older builds say that they need an update. Every other jam keeps the version it had.

## Not tried yet

On a real Fold or FM-1: how `Keep length` sounds on real recordings, and how long it takes there for a long one. And how evenly loud the drums of a mixed kit are to a real ear.
