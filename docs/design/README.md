# Tomo's look

Emilio approved this look on 2026-12-29. It covers every page at both screen sizes, the app icon, and how things move.

**What wins when sources differ**

1. The [design spec](../specs/2026-12-29-tomo-design.md) decides what a page does.
2. This folder decides how it looks, where things sit, and the words on the screen.
3. The older files in [`docs/mockups/`](../mockups/README.md) no longer decide anything visual.

**The pictures are not the whole spec.** Some controls were never drawn. They are listed under [Not drawn yet](#not-drawn-yet), with how they came out.

| Folder | What it holds |
|---|---|
| [`screens/`](screens/) | 17 pictures |
| [`icon/`](icon/) | The still app icon and its Android layers |
| [`built/`](built/) | How the parts nobody had drawn came out |
| [`motion-lab/`](motion-lab/index.html) | A page to open in a browser and try the movement. Download it first; GitHub shows only its code |
| [`source/`](source/README.md) | The scripts that drew the pictures, and the font |

## The idea in one line

Coral is you and the phone. Mint is the FM-1. Where they overlap, you get gold.

## Colors

| Name | Value | Use it for |
|---|---|---|
| Coral | `#F26A63` | You and the phone: chord pads, your sounds, recording |
| Mint | `#36D3A3` | The FM-1: its knobs and keys, and its half of anything shared |
| Gold | `#FFD15C` | Both together. Also the beat, progress and the plucked string **while an FM-1 is plugged in** |
| Violet | `#9B90F5` | Tools: strings, sliders, effects, drum pads, a chosen setting |
| Dim violet | `#3E3768` | Effects that are not chosen, and the X/Y pad |
| Night | `#161324` | Page background |
| Panel | `#211C35` | Side panel |
| Control | `#2D2747` | Resting buttons and slider tracks |
| Line | `#443C66` | Rings and a switch that is off |
| Text | `#F6F2FB` | Main text |
| Quiet text | `#B9B1D0` | Second lines and resting labels |
| Ink | `#1B1020` | Text and symbols on coral, mint, gold or violet |
| FM-1 body | `#1B2B3A` | The faceplate only |
| FM-1 button | `#263C49` | The faceplate only |
| FM-1 print | `#9FC4BF` | The small printed names on the faceplate |

Rules:

- **No FM-1, no gold.** The beat, progress, plucked strings and the main play button turn coral. Kid Lock is the exception: it keeps its own colors.
- **Colors stay steady while playing.** They drift only in Kid Lock and in the opening animation.
- **Never white text on coral, mint, gold or violet.** Use ink.
- Measured contrast: text, quiet text and the four bright colors are all 4.7:1 or better on night, panel and control. Ink is 6.1:1 or better on the four bright colors. Dimmed colors were not measured, so check any text that sits on one.

## Shapes

- **Pebbles.** Pads, loops and round buttons use the icon's own two outlines, caught at different moments. Neighbors should not look identical. The code is `contour()` in [`source/lib.js`](source/lib.js). Work the outlines out once and keep them; do not recompute them for every frame.
- **Picks.** The small rounded triangles from the icon are the four beat dots and every slider thumb.
- **Strings.** Drops that are thin at the top and fat at the foot. Low notes are left and long, high notes are right and short.
- **Sliders.** A string on its side or standing up: thin at the quiet end, fat at the loud end.
- **Side panel.** On the open screen it is one huge pebble that runs off the edge, never a straight line.
- **Grain.** A light print grain sits on colored shapes (overlay, about 17%). Leave it off text, dark controls and thin lines. If it costs frames, drop it before anything else.

## Shape and word, never color alone

Every state has its own shape **and** its own word. Picture: [16](screens/16-what-the-shapes-tell-you.webp).

| Thing | State | Shape | Word |
|---|---|---|---|
| FM-1 link | Not there | Two shapes apart, mint one dim | No FM-1 |
| | Connecting | They touch | Plugging in |
| | Ready | They snap together, gold in the middle | The firmware's name, then "Plugged in" |
| Part or loop | Empty | Dotted outline with a plus | Tap to start |
| | Waiting for bar 1 | Dim halves pulled apart, a big count | Get ready |
| | Recording | Halves close in as the loop fills | Recording |
| | Playing | Together and upright, with the loop's sound wave across it | Playing |
| | Muted | Melted flat and dim | Muted |
| Pad | Resting | One coral pebble | Its chord or note |
| | Pressed, phone only | Swells, gets lighter, soft ring around it | Same |
| | Pressed, FM-1 plugged in | Becomes the icon: coral, mint and gold | Same |

A loop's color says who made it: coral for you, mint for the FM-1, both when it was both.

The small pair of shapes at the top left is the connection light on every page. Tapping it opens the device details.

## Type

[Gabarito](source/fonts/), under the SIL Open Font License ([text](source/fonts/OFL-LICENSE.txt)). Ship the license with the app.

| Weight | Use |
|---|---|
| 500 | Second lines |
| 600 | Short values |
| 700 | Labels and buttons |
| 800 | Page headings, chord names, the tempo |
| 900 | Kid Lock, big counts |

Sentence case everywhere, no all-caps labels. The FM-1's own printed names keep their capitals.

## Screens

The pictures are 2448 x 1848 (Unfolded) and 1248 x 1972 (Cover Screen), drawn at 2.5 pixels per dp. That density is an assumption. Stage 1 of the [build plan](../plans/2026-12-29-tomo-build-plan.md) measures the real window sizes, so treat positions as proportions, not fixed numbers.

| Page | Unfolded | Cover Screen | Without an FM-1 |
|---|---|---|---|
| Play | [01](screens/01-play-open.webp), and [15](screens/15-play-open-melodee.webp) for Melodee | [02](screens/02-play-cover.webp) | [12](screens/12-play-open-no-fm1.webp), [13](screens/13-play-cover-no-fm1.webp) |
| Groove | [1, 3, 6](screens/groove/) | [2, 4, 5, 7 to 9](screens/groove/) | Same page, coral in place of gold |
| Tape, now part of Groove | [03](screens/03-tape-open.webp) | [04](screens/04-tape-cover.webp) | |
| Sound | [05](screens/05-sound-open.webp) | [06](screens/06-sound-cover-effects.webp) effects, [07](screens/07-sound-cover-recording.webp) recording | Same page, coral in place of gold |
| FM-1 | [08](screens/08-fm1-open.webp) | [09](screens/09-fm1-cover.webp) | [14](screens/14-fm1-open-no-fm1.webp) |
| Kid Lock | [10](screens/10-kidlock-open.webp) | [11](screens/11-kidlock-cover.webp) | Same page |

**Shell.** Unfolded has a slim left rail: Play, Groove, Sound, FM-1, and Kid Lock at the bottom. Cover Screen has the four pages at the bottom and Kid Lock at the top right. The chosen page sits on a filled shape: coral, gold, violet or mint, in that order.

**Play.** Chords sit in two rows, `F C G Bb` over `Dm Am Em G7`, so each of the first three has its minor partner right below it. Under them: `Minor`, `+7th`, `Hold`, `Drums`. Then 16 strings. Unfolded adds the four parts in small and four of your sounds. Firmwares with piano-style keys get scale pads that always fit the key, plus four drum pads.

**Groove**, which took the place of Tape. Loop length on top, play or pause and Tape Stop at the bottom, one Warmth slider. Unfolded shows the chosen part in the side panel. Erase is press and hold. Pictures: [`screens/groove/`](screens/groove/); how it works: the [Groove plan](../plans/2026-12-30-groove.md). Four big shapes, one for each part. Dots, bars or chord names inside a shape are notes, a wave is a recording. The button under a shape opens the part. A note that sounds right now is gold.

**Sound.** Effects on the left, your sounds on the right. Cover Screen switches between the two at the top. Recording fills the page with one big coral shape and two buttons, `Keep it` and `Throw away`.

**FM-1.** Follows the real front panel. What a control does now is bold; its printed name is small underneath. On FoMni-1 the knobs only show what the FM-1 does and cannot be dragged. Cover Screen shows four knobs, eight buttons and four pads instead of 27 tiny keys.

**Kid Lock.** Big overlapping pairs that share notes, so the middle can play both:

| Pair | Left | Middle | Right |
|---|---|---|---|
| 1 | C | Am7 | Am |
| 2 | F | Dm7 | Dm |
| 3 (Unfolded only) | G | Em7 | Em |

Nine strings Unfolded, six on Cover Screen. Each shape keeps its own color family and drifts only a little inside it, so "the orange one" stays the orange one. The lock ring sits in the corner above the short strings and needs a 2 second hold.

## Words on the screen

The screen uses plain words. Code, saved files and test names can keep the spec's names.

| Spec | On the screen |
|---|---|
| FX & Sample | Sound |
| Filter, Tape Character, Compressor, Delay, Reverb | Bright, Warmth, Punch, Echo, Space |
| Clean, Warm Cassette, Dreamy Harp, Dub Echo, Lo-Fi Toy | Clean, Warm tape, Dreamy harp, Big echo, Toy radio |
| One-Shot, Loop, Gate | Play once, Repeat, While held |
| Reverse, Normalize | Backwards, Louder |
| Overdub | Add a layer |
| Guarded Clear | Hold to erase |
| Record source | Record from: Both, Phone, FM-1 |
| FM-1 Keys → Sampler, on FoMni-1 | Strum it on the FM-1 |

## Movement

Open the [motion lab](motion-lab/index.html) to see it.

- **Hits land on the beat.** The clap, the snap, the bounce and the catch touch exactly on a beat.
- **A tap answers at once.** The shape leans back a little right away, then lands on the next beat. The sound never waits for the animation.
- **One clock.** In the app, beat movement follows the audio engine's clock (`EngineSnapshot` in the build plan). The lab has its own clock only because it has no engine.
- **Less motion.** When Android's "remove animations" is on, shapes hold still and colors stay steady. State must still be readable, because it is shape and word.
- **Color drift** (Kid Lock and opening only). The left color wanders freely. The right one stays 112 to 148 degrees of hue away from it. The middle is always the midpoint between them, and lightness is adjusted to stand out from the background. This keeps the two sides from turning into the same color.

The lab's color and timing code was checked by simulation, not in a real browser: the two sides never came within 40 degrees of hue in about 27 simulated minutes, and hits landed within 25 ms of the beat at 60, 96, 133 and 200 beats a minute.

## App icon

Still, on the night background, always coral, mint and gold. Picture: [17](screens/17-app-icon.webp).

- [`icon/android/`](icon/android/) has the adaptive icon: background, foreground and one-color layers as 108 dp vectors. Everything stays within about 33 dp of the center, so no launcher shape cuts it.
- The one-color layer is cut into pieces with gaps, so it reads with no color at all.
- `foreground-with-grain-1024.png` is the same front layer with the print grain, if the flat vector looks too plain. `tomo-icon-512.png` is for store or web use.
- When these move into `app/`, `ic_launcher_background.xml` goes in `res/values/`, `ic_launcher.xml` in `res/mipmap-anydpi/`, and the other two in `res/drawable/`.

## Known limits of the pictures

- **Touch size.** Some controls are drawn under 48 dp, such as the `Save` and `Share` buttons and the `Pads` / `Keys` switch. The build plan's 48 dp rule wins: keep the drawn size and make the touch area bigger, or make the control bigger.
- **Small print.** The FM-1's printed names are drawn at 11 to 14 sp. Go larger where there is room, and check at 1.5x text.
- **FM-1 buttons.** The picture follows the maker's panel drawing. That panel also has `EDIT` and `SAVE`. No FoMni-1 job was found for them, so they show only their printed names.

## Not drawn yet

All of these are built now (2026-12-30), by the rules above. Emilio has not seen them on his phone yet. How they look: [the sheets](built/not-drawn-before.webp), [Play and FM-1 with Melodee](built/melodee.webp), [the opening](built/opening.webp).

**On any screen**

- Who keeps time (`INT` / `FOLLOW`) and `Sync Bar 1`
- Metronome switch and tap tempo
- `Live Monitor` and `FM-1 Return`
- Filter resonance, saved X/Y sets, and switching the X/Y pad to FM-1 knobs
- Session list, "Your last jam", and the mix export choices
- A loop that is busy saving
- Key and scale picker, on-screen keyboard for playing a sound, recording from another app
- Device details, choosing the firmware by hand, "Check my setup", delay calibration
- Warnings, tips and permission questions
- The opening animation as screens (the lab's `Launch Unfold` shows the movement)

**Cover Screen only**

- Speaker choice, memory chip, the keys-to-sounds switch
- Loops and quick sounds beside `Play`
- Settings for one loop: loudness, length, record from, add a layer, erase
- `Save` and `Share`
- Sound editor: trim, play mode, backwards, louder

**Firmwares**

- `Play` for LOOM-8 (12 throw pads, 8 scenes) and stock V16 (scale pads, key lights)
- The `FM-1` page for anything other than FoMni-1

**Words chosen while building**

| Spec | On the screen |
|---|---|
| `INT` / `FOLLOW` | Who keeps time: Tomo / FM-1 |
| `Sync Bar 1` | Bar 1 is now |
| Live Monitor | Hear the FM-1 here too |
| Filter resonance | Whistle |
| Delay calibration | Line up my recordings |

**The opening.** One second, once each time Tomo starts. The icon's two shapes pull apart, clap on their way back, and hop to their place at the top left while the page appears. It never takes a touch, and with less motion it is not there.
