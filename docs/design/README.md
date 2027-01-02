# Tomo's look

Emilio approved this look on 2026-12-29, and its change to one jam with a living Tomo on 2026-12-30 ("Build it"). The same day he asked for three pages instead of four; where they differ from the pictures here, the [three pages plan](../plans/2026-12-30-three-pages.md) is right. It covers every page at both screen sizes, the app icon, and how things move.

**The older pictures show the older look.** Where a picture and the words here differ, the words win. The [one jam plan](../plans/2026-12-30-one-jam.md) has the reasons.

**Since 2027-01-02 his screens are made for a phone:** plain pads, wide sliders, joined rows and panels from the bottom, and the real music terms as labels. Where this folder says something else, the [newer plan](../plans/2027-01-02-made-for-a-phone.md) is right. The colors, Tomo, the type and the print grain stay as they are here.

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

Pick a part once, and every page is about that part. Tomo is alive beside the tabs on all of them.

## Tomo

Tomo is the character from the icon: two soft forms that melt into one, with a bright overlap and small triangles. The left form is him or the FM-1, the right form is Tomo. No face, no drops, triangles and never circles.

- **Tomo is the only thing with two forms, and the only thing whose colors wander.** Everything else is one form with one fixed color.
- It stands at the top left of every page, 92 dp on the cover and 114 dp unfolded, with nothing of a page beside or under it. A tap lets it fill the screen, a swipe stirs it. The words beside it name the FM-1 and open its details.
- It never delays a touch or a sound, and it is never the only sign of anything: a word always stands beside it.

| What happens | What Tomo does |
|---|---|
| Tomo starts | Unfolds in the middle, then glides to its place beside the tabs |
| Quiet | Melts like a lava lamp, with now and then a catch, a see-saw or a peek |
| No FM-1 | The two wait apart and look out for each other |
| FM-1 plugged in | Snap |
| Play | One smooth sway from side to side over two beats, a touch behind the beat, that grows in over a bar and settles slowly at the end. The music only says how big and how deep: bass sinks it deeper into each step, drums give it a small nod, chords bring the two closer and light up the lens, a tune lets it lean. No single hit ever moves it. Colors never follow the music ([how](../plans/2026-12-31-tomo-dances.md)) |
| Recording | The left stands tall, the right lies low and listens |
| A take lands | Catch |
| Another letter, A to D | They change places on the new bar |
| Saved, erased | High five, shake |

The code is in `app/.../ui/being/`: `Being` (springs), `Melter` (the soft outline), `Moods`, `Hues`.

## Colors

One color for one idea, the same on every page.

| Name | Value | Use it for |
|---|---|---|
| Orange | `#FF9A45` | Drums |
| Blue | `#3C8BFF` | Bass |
| Violet | `#C6A8FF` | Rhythm |
| Pink | `#FF7DB4` | Lead |
| Light blue | `#8FE6F2` | His own sounds |
| Mint | `#36D3A3` | The FM-1: its page, and the small `FM-1` tag on a part it plays |
| Gold | `#FFD15C` | The whole jam: play, beat, A to D, effects, `All` |
| Red | `#FF4D4D` | Recording, and nothing else |
| White | `#F6F2FB` | A chosen setting, and main text |
| Night | `#161324` | Page background, with 6% of the chosen part's color in it |
| Panel | `#211C35` | Side panel |
| Control | `#2D2747` | Resting buttons and slider tracks |
| Line | `#443C66` | Rings and a switch that is off |
| Quiet text | `#B9B1D0` | Second lines and resting labels |
| Ink | `#1B1020` | Text and symbols on any bright color |
| FM-1 body, button, print | `#1B2B3A`, `#263C49`, `#9FC4BF` | The faceplate only |

Rules:

- **The page button and the page take the chosen part's color.** The FM-1 page is mint.
- **Never white text on a bright color.** Use ink.
- Calculated contrast: each bright color is 5.5:1 or better on night, and ink is 5.5:1 or better on each. For red/green-weak eyes mint and pink, and orange and gold come close, so a word is always there too.

## Shapes

- **Pebbles.** Pads, loops and round buttons use the icon's own two outlines, caught at different moments. Neighbors should not look identical. The code is `contour()` in [`source/lib.js`](source/lib.js). Work the outlines out once and keep them; do not recompute them for every frame.
- **Picks.** The small rounded triangles from the icon are the beat dots and every slider thumb.
- **Strings.** Drops that are thin at the top and fat at the foot. Low notes are left and long, high notes are right and short.
- **Sliders.** A string on its side or standing up: thin at the quiet end, fat at the loud end.
- **Side panel.** On the open screen it is one huge pebble that runs off the edge, never a straight line.
- **Grain.** A light print grain sits on colored shapes (overlay, about 17%). Leave it off text, dark controls and thin lines. If it costs frames, drop it before anything else.

## Shape and word, never color alone

Every state has its own shape **and** its own word. Picture: [16](screens/16-what-the-shapes-tell-you.webp).

| Thing | State | Shape | Word |
|---|---|---|---|
| FM-1 link | Not there | Tomo's two forms wait apart | No FM-1 |
| | Connecting | Still apart | Plugging in |
| | Ready | They snap together | The firmware's name |
| Part or loop | Empty | Dotted outline with a plus | Tap to start |
| | Waiting for bar 1 | Dim, a big count | Get ready |
| | Recording | Fills round as the loop fills | Recording |
| | Playing | Moves in its own small time, with its notes or its sound wave on it | Playing |
| | Muted | Melted flat and dim | Muted |
| Pad | Resting | One pebble in the part's color, slowly alive | Its drum, note or chord |
| | Pressed | Swells, gets lighter, soft ring around it | Same |

A part's color says which part it is. A small mint `FM-1` tag says that the FM-1 plays it.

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

These are from before the change to one jam, so colors and the bar differ.

| Page | Unfolded | Cover Screen | Without an FM-1 |
|---|---|---|---|
| Play | [01](screens/01-play-open.webp), and [15](screens/15-play-open-melodee.webp) for Melodee | [02](screens/02-play-cover.webp) | [12](screens/12-play-open-no-fm1.webp), [13](screens/13-play-cover-no-fm1.webp) |
| Groove | [1, 3, 6](screens/groove/) | [2, 4, 5, 7 to 9](screens/groove/) | Same page |
| Tape, now part of Groove | [03](screens/03-tape-open.webp) | [04](screens/04-tape-cover.webp) | |
| Sound | [05](screens/05-sound-open.webp) | [06](screens/06-sound-cover-effects.webp) effects, [07](screens/07-sound-cover-recording.webp) recording | Same page |
| FM-1 | [08](screens/08-fm1-open.webp) | [09](screens/09-fm1-cover.webp) | [14](screens/14-fm1-open-no-fm1.webp) |
| Kid Lock | [10](screens/10-kidlock-open.webp) | [11](screens/11-kidlock-cover.webp) | Same page |

**Where a control goes.** In the step of making a jam where he reaches for it: set up, play and record, fix the notes, shape the sound, perform, finish and share. Never where there is room ([every control](../plans/2026-12-31-every-control-in-its-step.md)).

**The frame.** The same on every page ([how](../plans/2026-12-31-one-frame.md)): the tabs at the top with a small Tomo in line with them, every heading at the left edge, the tracks in a row, one timeline under it, and right under that the bar with play, record, key, progression, tempo and the mixer. Record keeps what is on the screen: a dot in it means notes, sliders mean moves. Notes go into the chosen track, and a take goes on when he changes page. Choosing another track ends the take and keeps it.

**The tracks.** All of them in one row over the timeline, each with its shape, color and name, and `Add` at the end. The picked one is filled with its color, a muted one is crossed out, an empty one is dotted. Swiped down, a thin line of their colors stays, and the picked one is thicker. Sliding along the line shows the names above the finger. [All of it](../plans/2026-12-31-one-frame.md#his-tracks).

**The timeline.** Tall marks for bars, shorter ones for beats, short ones for steps, along its foot. Chords on top, the picked track's notes in its color, the others faint, and a gold pick where the music is.

**The mixer.** Opens from the bar over any page, and the bar stays. One strip for each track, all eight in reach at once, and All. Each has a loudness, `Mute` and `Only`. A second tab, beside it when unfolded, has the effects of the whole song. `Record song` in its head keeps everything he hears as one recording.

**One track's own options.** Hold a track at the left, a big shape or a name in the mixer, or tap the chosen track once more. They open where the page was, in the track's color: its sound, who plays it, loudness, warmth, echo, space. The Samples track begins with a button to his sounds, and an added track ends with one that takes it out.

**What the loop plays.** A white lamp on this part's own pad or string. What the others play is a small mark with a dark edge: Bass a circle, Rhythm a square, Lead a pick.

**A progression to follow.** Gold, because it is what everybody plays together: a ring around the pad to play now, dots around the next one, and a ring at the foot of each string that fits. The chords stand in the bar and on the timeline, the current one in gold ([how](../plans/2026-12-30-progressions.md)).

**Flavors and the octave.** Between the pads and the strings: `sus`, `6`, `7`, `9`, `Hold`, and the octave with a minus and a plus. White is on.

**Parts in order.** `Part A` to `Part D` stand at the top of `Arrange`. An unused one says `copies A`. Under them is their order, the one he hears in gold, and `In order` plays it once through. **A recording** is red while it is made: `End 1:24` at the end of the timeline ([how](../plans/2026-12-31-song-and-performance.md)).

**Sliders that move.** In the mixer and a track's options the red button keeps what he does with a slider, and the slider he holds is red. Beside them are an undo and `Forget moves`. A slider with a move goes up and down by itself while the jam plays ([how](../plans/2026-12-31-playing-ideas.md)).

**Folded and open.** Folded, the tabs stand beside Tomo, with one row of tools under them. Sideways they share one row. Open, `Play` has the squares of the picked track beside the pads, `Arrange` has them over the full width, and Kid Lock is beside the tabs. Folded, Kid Lock is in the setup sheet, behind the bars at the end of the timeline.

**Play: play it.** The pads of the chosen part: drums and his sounds, notes, or chords with strings. On the cover a switch says `Chords` or `Notes`, and with `Notes` the strings get all the height. Chords sit in two rows, `F C G Bb` over `Dm Am Em G7`, so each of the first three has its minor partner right below it. Firmwares without a channel for each part keep their own pads behind a switch.

**Arrange: see and build it.** The four parts and their order, and the squares of the track that is picked in the row. How it works: the [Groove plan](../plans/2026-12-30-groove.md).

**Sample: his own sounds.** Sixteen of them, how one is cut and played, playing it on the keys, and `Split`, which puts the pieces of one sound on several pads. Recording a sound fills the page with one big shape and two buttons, `Keep it` and `Throw away`.

**Songs: what he made.** All his songs and all his recordings, each song with a cover that Tomo draws from its tracks, key and tempo. One song has its name, artist, note, its recordings, and what makes another. How it works: the [catalog plan](../plans/2026-12-31-songs-catalog.md).

**FM-1: the real thing.** Follows the real front panel. What a control does now is bold; its printed name is small underneath. On FoMni-1 the knobs only show what the FM-1 does and cannot be dragged. With nothing plugged in, Tomo waits there, big.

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
- **The pulse.** Only small things keep the beat: the Play button grows a hair and gets lighter, and the small beat marks on the timeline light up and let go. Beat 1 is a little stronger. The page, its edges and the pads stay still. With less motion only the light is left.
- **Less motion.** When Android's "remove animations" is on, shapes hold still and colors stay steady. State must still be readable, because it is shape and word.
- **Parts have a small life of their own.** Drums hop with kick and snare, Bass sways, Rhythm swells on each chord, Lead hops, a muted part melts low, a new take blooms. The big moves are Tomo's alone.
- **Color drift** (Tomo and Kid Lock only). The left color wanders freely. The right one stays 72 to 138 degrees of hue away from it, so the overlap is always the true middle and nothing ever has to jump. Lightness is adjusted to stand out from the background.
- **Frames.** 60 a second, 30 when nothing is going on, none when the app is not on the screen.

The lab's color and timing code was checked by simulation, not in a real browser: the two sides never came within 40 degrees of hue in about 27 simulated minutes, and hits landed within 25 ms of the beat at 60, 96, 133 and 200 beats a minute.

## App icon

Still, on the night background, always coral, mint and gold. Picture: [17](screens/17-app-icon.webp).

- [`icon/android/`](icon/android/) has the adaptive icon: background, foreground and one-color layers as 108 dp vectors. Everything stays within about 33 dp of the center, so no launcher shape cuts it.
- The one-color layer is cut into pieces with gaps, so it reads with no color at all.
- `foreground-with-grain-1024.png` is the same front layer with the print grain, if the flat vector looks too plain. `tomo-icon-512.png` is for store or web use.
- When these move into `app/`, `ic_launcher_background.xml` goes in `res/values/`, `ic_launcher.xml` in `res/mipmap-anydpi/`, and the other two in `res/drawable/`.

## Sizes

Since 2026-12-31 there is one set of sizes for the open screen and one for the closed one ([`Sizes.kt`](../../app/src/main/kotlin/com/emilioeh/tomo/ui/theme/Sizes.kt), [why](../plans/2026-12-31-smaller-steps-octave-swing.md)). No page has its own. Closed, a button looks 40 dp tall inside a touch area of 48, words are a seventh smaller but never under 12 sp, and the phone's own text size always counts on top. Kid Lock stays big. Check the closed screen with Android's bars on it and with words 15 percent bigger, as on Emilio's phone.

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

**The opening.** Once each time Tomo starts: Tomo unfolds in the middle and glides to its place while the page appears. It never takes a touch, and with less motion it is not there.
