# Three pages: Play, Sound and FM-1

Emilio on 2026-12-30: "Play page should combine groove page. It should be like "free" which is the current play, then "arrange" for current groove. Sound page should only be about recording and editing samples. Mixer should be mixer and effects. Long pressing on an instrument track should bring up the options for what it sounds like, effects, and mix just for that track. ... I want this chord and strum for bass, rhythm, and lead." He agreed to the shape below the same day and chose to see it in the app ("Skip the page too"). It builds on [One jam](2026-12-30-one-jam.md).

## Where things are

| Place | What is there |
|---|---|
| Play, Free | The pads of the chosen part, the strip with its notes, the strings |
| Play, Arrange | The old Groove page: four shapes, letters A to D, length, Save, notes or sound, the steps |
| Sound | His own sounds only: record, trim, tune, play them |
| FM-1 | As it was |
| Mixer | Two tabs: Loudness, and Effects on the whole jam. Unfolded shows both |
| A track's own options | Hold a track, or tap the chosen one again: its sound, who plays it, loudness, warmth, echo, space, mute, only this |

Unfolded, Free and Arrange are side by side. Folded, a switch at the top changes between them. An FM-1 that cannot tell its parts apart (FoMni-1, SLOOP, ORBIT, LOOM-8) adds a third choice, its own pads. The chosen part, the take and the mixer tab outlive folding.

Tomo has the corner to itself: on the cover nothing begins further left than 134 dp in the top two rows.

## Chords and strings

- Bass, Rhythm and Lead have the same eight chord pads, `+7th` and `Hold`. A Bass pad plays the chord's lowest note.
- Under them lie 12 strings (16 on Rhythm). They have the chord's notes, or with `All notes` every note of the key, with their names on them. Those sound for as long as the finger stays.
- Which chord the strings follow: the one under his finger, or the one that goes round, or his last one.
- Lead and Bass can hold several notes at once in the phone's own sounds. The FM-1 still gets one Bass note at a time.

## What the loop plays, to be seen

Emilio, the same day: "As a loop as playing indicate what notes are playing that's also referencable on other instrument tracks".

- A pad or string that this part's loop plays has a white lamp on it. What he presses himself stretches and does not get the lamp.
- What Bass, Rhythm and Lead play shows on each other's pads and strings as a small mark: Bass a circle, Rhythm a square, Lead a pick, each in its color. So nobody has to go by color alone.
- The strip shows the other parts' notes faintly behind this part's.
- One switch over the strings hides all of it. Drums have no marks on other parts, and nothing of a recorded sound can be shown.
- It follows what he hears, so it uses his own line-up of sound and touch.

## Effects of one track

Each of the four tracks and his own sounds have their own warmth, and send into one shared echo and one shared space. They work on notes, recordings, playing by hand and in shared mixes. At rest a track goes through untouched, bit for bit. They are saved in `SessionDoc.fx` as `track.N.warmth`, `track.N.delay` and `track.N.reverb`, so nothing in `core/contracts` changed and older jams open as before. A part that the FM-1 plays has none of them, because the phone never gets that sound by itself.

## Next

Done in [A Samples track, up to eight tracks, and a roomier closed screen](2026-12-30-more-tracks.md), which also changes the closed screen described above.
