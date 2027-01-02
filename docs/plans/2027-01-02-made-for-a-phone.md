# Made for a phone: new screens for all of Tomo

On 2027-01-02, after a day of drawings, Emilio wrote: "I think we go forward with a full rebuild." It is the screens. His sounds, his songs and the sound engine stay. Later the same evening: "Don't alert me until it's all done", so all four parts below come to him as one update.

**This branch is not merged until he says that he wants to keep it.** It begins at `stage-27-build-32` and has all of it, Live and left and right included.

## His rules

- **The real term is the label.** "use the real terms, but include our friendly descriptors or ui or visually explain". So: `Saturation`, and beside it, smaller, `adds warmth`. A word stands there only when it says what the control does.
- **The controls are made for a phone,** not copied from a studio: "There's a ton of different real mobile ui components that might be more appropriate".
- **A hold opens everything about an instrument:** "Basically hold allows you to configure all things about that instrument".
- **Plain pads.** Character comes from color, movement and Tomo himself.
- **One thing at a time, and the rest opens from there.** What he needs while he plays stays in view: the timeline, his tracks, play and record.

## The same few controls everywhere (`ui/parts`)

| For | Control |
|---|---|
| An amount | `WideSlider`: lying down, name, friendly word and value above it. A tap on the bar sets it there, a slide takes it along from where it is, and two taps reset it. |
| One of up to five | `Choices`, one joined row |
| One of many | a list that hangs from its own button (`Instruments`), or a grid |
| More than fits | it goes on below (`moreBelow`): the last line fades out and a thin line shows where he is. There is no `More` button anywhere. |
| On or off | one button that lights up |
| A whole number | `Stepper`: minus, the number, plus |
| All settings of one thing | a sheet from the bottom, moved by its handle only. On the open screen it stands at the side. |

What he **plays** keeps its own form: pads, strings, steps, the timeline, the cut lines, the XY pad, the FM-1's knobs.

## 1. Play

- **Plain pads** (`PadGrid`) for drums, chords, notes and his sounds: all the same size, darker while they wait, bright when they are hit. A drum shows its name and its sound as a wave.
- **The sheet of a track** (`ui/track/`): hold any track, or tap the picked one. `Mix` comes first (Volume, Pan, Mute, Solo), then `Sound`, `Effects`, `Timing` and `Track`. On the closed screen it stands on the row of tracks and grows out of the one he tapped. The row and the timeline stay where they are, the pads over it still play, and the same tap closes it. Hold a drum and it opens for that drum.
- Holding a track no longer mutes it. Mute is in the sheet, in the mixer and in Live.
- **Attack** goes the way it does in all music: up is slower. What is saved stays as it is (`START`, up is sharper), only the slider is the other way round.
- **The Song page** (`Over.SONG`): key, chord progression, tempo and length, each with a picture. The `Song` button at the foot opens it and always shows key and tempo. Key, tempo and length are set right on their tiles, and the progressions open as a list. What is set once and forgotten is in `Settings`.
- **The switch for friendlier words is gone,** with the words that took the place of the real ones.

## 2. Live and the mixer

- **Live is part of Tomo.** A tap on Tomo opens it, for everyone. There is no switch and no "Try it" any more. Until he has been there or closes it, one line on Play says "Tap Tomo to play live."
- **Live:** plain pads that fill up. How full is how loud. Slide for volume, `Solo` on each pad.
- **Mutes land on the bar:** a tap brings a track in or out when the next bar starts. Until then its pad shows that it waits, and another tap takes that back.
- **Hold a pad, then slide, to perform.** He: "Maybe holding in live should be more about perfambxe changes. I'm thinking of like the wheels on keyboards?" Sideways is `Filter`: left muffled, right thin, the middle clean. Up and down is `Pitch bend`. The first way his finger clearly goes is the only one that counts until he lets go (`OneWay`). Letting go brings the clean sound back, and nothing of it is saved.
- **On Drums, holding and sliding up is a `Roll`** (he: "Add drum rolls too"): the drum just heard repeats in time, faster the higher his finger is. Letting go brings the beat back where it is by then.
- **Mixer:** wide bars that still stand, so that two fingers can move two. `Solo` instead of `Only`.

## 3. Arrange and Quantize

- One `Volume` slider for the note he holds, in place of Softer and Louder.
- **Quantize** for a whole track: `Off`, `Auto`, `1/4`, `1/8`, `1/16`, `Triplets`, and `Strength`. `Off` is exactly what he played, always, because every note keeps where it was played. This is the one change to what is saved.

## 4. Everything else

Sample, Songs, FM-1, Kid Lock and every panel. Panels come from the bottom. Then a pass over all 131 controls.

## 5. After he used it (build 35)

He tried build 34 on his Fold and told us what didn't work. What changed:

- **The song's page:** he slides or taps right on the key, the tempo and the length. Chord progressions are a list of ready-made ones. Swapping a single chord is one step further in.
- **Instruments and kits** hang as a list from their button. The list stays while he tries one after the other.
- **Words** that explained nothing are gone, and normal music words took the place of ours: `Fix latency`, `Record as: Notes, Audio`, `Play the loop: 2x`, `Mute all`, `Master`, `Duplicate`.
- **Distortion** is one frame: `Off`, `Crunch`, `Fuzz`, `Crushed`, and `Amount`. The effects on the whole song are one list with the same frame in it.
- **Live** is a place of its own, only for playing. A cross in Tomo's corner closes it, no tab is lit or there, and beside its name runs the line with the bars. Only parts that the song already has can be picked there. New ones are made on Arrange.
- **A held pad** shows the real directions: the pitch, or the roll, stands up and down, and the filter lies across. The first way he goes counts until he lets go, turns gold, and the other one is dark.
- **An empty pad** in Live says `Record on Play`, which is where a tap on it goes.
- **One drum alone:** `Solo` beside the drums in `Sound`. It ends when he goes on to something else, and is never saved.
- **Marks of the other tracks** on the pads are off until he turns on `Show other tracks` in Settings. Tomo remembers that.
- **Sliders** always get to their ends: a tap close to an end means the end, and a finger that gets there takes the value along, however far behind it was.
- **The timeline** is a line that fills, with the bars marked. The notes, the chords and the button with the bars are gone. Dragging it like tape stays. The length is on the song's page.
- **The mixer** has each name over its slider. Recording the whole song is in Songs and in Live only.
- **One red Record** that always looks the same. A take on any page also keeps the sliders that he moves during it. In the mixer, where there are no pads, it keeps the sliders.
- **Songs:** the first artist name he types is his for every song. `Save in Tomo` and `Get it out of Tomo` are two things.
- **Not built:** a stutter on every track. Up, down, left and right of a held pad all do something already, so it would need a control of its own or take the place of a bend.

Nothing in `core/contracts` or in saving changed for this. `PartScore.of` can leave out every drum but one.

## What must stay true

An update installs over build 32 with everything he made. Songs from before open and sound as they did.
