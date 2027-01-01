# Each track to the left or right

On 2027-01-01, after making a video with build 31, Emilio wrote: "I can figure out how to change subdivisions or to pan tracks" (he meant that he can't). Until then Tomo had no way to pan a track. This is no part of the two things he is [trying](2026-12-31-live-and-friendlier-words.md), so it is in commits of its own, which go onto `main` without them.

## What he has

- **In the mixer**, under each track's loudness, a small slider with `L` and `R`. **Among a track's own options**, on `Effects`, the same slider over the full width, with `Left` and `Right`.
- It goes along with his finger from where it is, so a touch moves nothing, and his finger may go on past its narrow place. It likes to rest in the middle. **A tap puts it back to the middle.**
- All tracks begin in the middle, and a new song puts them all back there.
- With the red button on, a move of it is kept and goes along with the song, like those of the other sliders.

## What is heard

- **The rule for sounds that are wide by themselves:** nothing gets lost. The side a track leaves goes over to the other one, so a wide piano only gets narrower until all of it is on one side. What stands in the middle of a sound stays as loud as it was.
- It comes after the track's distortion and warmth and before its echo and space, so the echo comes from where the track is.
- It is the same in Play, for what he plays by hand, in a recording and in a mix. A loop is recorded as he plays it, and not panned on tape, so he can still change his mind.
- In the middle a track takes the same way as before, to the last bit.
- **Not for tracks that the FM-1 plays.** Their sound never comes through the phone. There the slider is dim. Some firmwares have a pan number of their own (CC 10), which could come later.

## Saving

`FxKnob.PAN` is one more of a track's own effects, saved in `SessionDoc.fx` as `track.N.pan`, from 0 to 1, with .5 in the middle. `core/contracts` did not change. A song with a track that stands left or right is version 12, and every other song stays the version it was. An older song has no such number, so it opens in the middle.

## Room for more

He was asked whether sliding a shape sideways in Live should do this, too. That would be `SoundModel.setTrackFx(track, FxKnob.PAN, …)`.
