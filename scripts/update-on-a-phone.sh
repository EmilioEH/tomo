#!/usr/bin/env bash
# Installs one signed test build, makes and saves a song in it with a finger, installs a newer one over it, and opens the song there.
# FROM and TO are tags such as stage-27-build-32. Needs an emulator that adb may be root on, and gh.
set -euo pipefail
APP=com.emilioeh.tomo
OUT=phone-out/update
mkdir -p "$OUT/from" "$OUT/to"
gh release download "$FROM" -p '*.apk' -D "$OUT/from"
gh release download "$TO" -p '*.apk' -D "$OUT/to"
adb root > /dev/null 2>&1 || true; sleep 3; adb wait-for-device
adb shell settings put global animator_duration_scale 0 # with less motion, the screen can be read
adb uninstall "$APP" > /dev/null 2>&1 || true

look() { for _ in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1 && return; sleep 2; done; echo "The screen could not be read"; return 1; }
# Taps what is called like this, for a screen reader or in words.
tap() {
  for _ in 1 2 3 4 5 6; do
    look || true
    at=$(python3 - "$OUT/ui.xml" "$1" <<'PY' || true
import re, sys, xml.etree.ElementTree as E
for n in E.parse(sys.argv[1]).iter("node"):
    if re.fullmatch(sys.argv[2], n.get("content-desc") or "") or re.fullmatch(sys.argv[2], n.get("text") or ""):
        a = list(map(int, re.findall(r"\d+", n.get("bounds"))))
        print((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)
        break
PY
)
    if [ -n "$at" ]; then echo "tap $1 at $at"; adb shell input tap $at; sleep 2; return; fi
    sleep 2
  done
  echo "Nothing is called $1. There is:"; grep -oE '(text|content-desc)="[^"]+"' "$OUT/ui.xml" | sort -u | head -60; shot "missing"; return 1
}
has() { look && grep -q "\"$1\"" "$OUT/ui.xml"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
start() { adb shell monkey -p "$APP" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 8; }
version() { adb shell dumpsys package "$APP" | grep -m1 versionName | tr -d ' \r'; }
song() { adb shell "cat /data/data/$APP/files/sessions/*/session.json"; }

adb install "$OUT"/from/*.apk; start
echo "first: $(version)"
# It starts on Drums, where a second tap would open the options.
tap "Try a beat"; tap "Bass"; tap "Try an idea"; shot "1-before"
tap "Songs"; tap "Save this song"; sleep 3; shot "2-saved"
song > "$OUT/before.json"
adb shell am force-stop "$APP"

adb install -r "$OUT"/to/*.apk; start
echo "then: $(version)"
song > "$OUT/after.json"
cmp "$OUT/before.json" "$OUT/after.json" && echo "the update left the saved song as it was"
shot "3-updated"
# Live is there for everyone, also where its old switch was off.
has "Tap Tomo to play live."; tap "Tomo"; has "All out"; shot "3-live"; tap "Bring Tomo back to the corner"
if has "Tap Tomo to play live."; then echo "It still tells him"; exit 1; fi
tap "Songs"; sleep 1; shot "4-songs"
name=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["name"])' "$OUT/before.json")
echo "his song is called $name"
# Tomo starts with an empty song, as before. This opens his and plays it.
tap "Play $name"; sleep 3; shot "5-plays"
tap "Pause the song"
python3 - "$OUT/before.json" <<'PY'
import json, sys
song = json.load(open(sys.argv[1]))
print("saved as version", song["schemaVersion"], "with", sum(len(t["notes"]) for p in song["groove"]["parts"] for l in p["patterns"] for t in l["takes"]), "notes")
PY
# Another note, and the newer build saves it over the old one.
tap "Arrange"; has "Kick, beat 2, square 2" || tap "Drums"; tap "Kick, beat 2, square 2"; tap "Songs"; tap "Save this song"; sleep 3; shot "6-saved-again"
song > "$OUT/again.json"
python3 - "$OUT/before.json" "$OUT/again.json" <<'PY'
import json, sys
def notes(name):
    song = json.load(open(name))
    return song["schemaVersion"], [(p["part"], n["beat"]) for p in song["groove"]["parts"] for l in p["patterns"][:1] for t in l["takes"] for n in t["notes"]]
(old, a), (new, b) = map(notes, sys.argv[1:])
print("version", old, "then", new, "and", len(a), "notes, then", len(b))
assert old == new and len(b) == len(a) + 1 and all(n in b for n in a), (a, b)
PY
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in $APP" && exit 1
echo "OK: $FROM, then $TO"
