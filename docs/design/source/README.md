# Drawing scripts

These drew the pictures in [`../screens/`](../screens/) and the icon in [`../icon/`](../icon/). They are for docs only and are not app code.

Needs Node. Install the drawing library outside the repo, then point `CANVAS` at it:

```bash
mkdir -p /tmp/tomo-draw/icon/android && cd /tmp/tomo-draw && npm i @napi-rs/canvas
export CANVAS=/tmp/tomo-draw/node_modules/@napi-rs/canvas
cd -   # back to this folder
node screens.js /tmp/tomo-draw   # every page; add a name such as "tape" for some
node states.js /tmp/tomo-draw    # picture 16
node icon.js /tmp/tomo-draw      # icon layers and picture 17
node groove.js /tmp/tomo-draw    # the Groove pages, in screens/groove/
```

- `lib.js`: colors, the pebble outlines, picks, strings, grain
- `parts.js`: pads, loops, sliders, buttons, symbols
- `screens.js`, `states.js`, `icon.js`, `groove.js`: the pictures
- `groove-timing.py`: the pretend player behind the timing numbers in the [Groove plan](../../plans/2026-12-30-groove.md). `python3 groove-timing.py`

The scripts write PNG. The pictures in the repo are the same ones saved as WebP to keep the repo small.

Font: Gabarito, SIL Open Font License, in [`fonts/`](fonts/).
