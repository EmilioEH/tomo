#!/usr/bin/env bash
# Runs the phone test step by step on the phone or emulator that adb sees, and ends Tomo in between.
set -uo pipefail
APP=com.emilioeh.tomo
TEST=$APP.WholeAppOnAPhoneTest
OUT=phone-out
mkdir -p "$OUT"
adb root > /dev/null 2>&1 && sleep 3 && adb wait-for-device # only an emulator allows it; it is for reading why Tomo hangs
put() { for _ in 1 2 3 4 5 6; do adb install -r "$@" && return; sleep 10; done; exit 1; } # right after its start a phone may refuse
put -g app/build/outputs/apk/debug/app-debug.apk
put app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell appops set $APP PROJECT_MEDIA allow
adb logcat -c
failed=0
for step in ${STEPS:-reads_every_kind_of_sound_file every_instrument_opens_and_sounds plays_everything_at_once_saves_it_and_makes_a_mix a_saved_jam_is_still_there_the_next_time \
  the_jam_he_did_not_save_is_offered what_he_taps_loops_exactly_as_he_tapped_it the_groove_is_still_there_the_next_time \
  his_first_take_leads_and_the_loop_can_be_dragged his_sounds_have_a_track_and_there_can_be_more a_progression_lights_up_and_is_saved a_jazz_progression_is_on_the_pads_and_is_saved flavors_tracks_that_follow_and_a_slider_that_moves a_track_goes_to_the_right_and_stays_there_with_its_song \
  step_sizes_an_octave_and_swing a_song_and_a_performance names_copies_and_a_sound_that_goes_up a_sound_he_shapes_and_keeps his_kept_sound_is_there_the_next_time a_drum_kit_he_puts_together his_drum_kit_is_there_the_next_time tomo_dances_and_fills_the_screen live_with_tomo_and_friendlier_words \
  another_app_and_the_mic_can_be_recorded_but_never_tomo_itself}; do
  echo "== $step"
  timeout 300 adb shell am instrument -w -e class "$TEST#$step" $APP.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/$step.txt"
  grep -q "^OK" "$OUT/$step.txt" || failed=1
  adb logcat -d -s TomoTest | tail -4
  if ! grep -qE "^OK|^FAILURES|INSTRUMENTATION" "$OUT/$step.txt"; then # it hangs: where?
    adb exec-out screencap -p > "$OUT/stuck-$step.png"
    adb shell "kill -3 \$(pidof $APP)"; sleep 4
    adb shell 'cat $(ls -t /data/anr/* | head -1)' > "$OUT/stuck-$step.txt"
    for thread in '"main" ' '"Instr: ' 'tomo-out'; do grep -A28 "$thread" "$OUT/stuck-$step.txt" | head -30; done
    adb shell dumpsys window | grep -iE "mCurrentFocus|not responding" | head -4
  fi
  adb shell am force-stop $APP
done
adb pull /sdcard/Android/data/$APP/files/phone "$OUT/" > /dev/null
adb logcat -d > "$OUT/log.txt"
for f in "$OUT"/phone/*.txt; do echo "-- $f"; cat "$f"; done
grep -E "FATAL|AndroidRuntime|ANR in" "$OUT/log.txt" | head -40
[ -z "${SHOW:-}" ] || python3 -m pip install -q --break-system-packages pillow > /dev/null 2>&1
for name in ${SHOW:-}; do # small, as text
  [ -f "$OUT/phone/$name.png" ] || continue
  echo "== picture $name"
  python3 - "$OUT/phone/$name.png" <<'PY'
import base64, io, sys
from PIL import Image
picture = Image.open(sys.argv[1]).convert("RGB")
picture.thumbnail((720, 1138))
out = io.BytesIO()
picture.save(out, "WEBP", quality=70)
text = base64.b64encode(out.getvalue()).decode()
print("\n".join(text[i:i + 2000] for i in range(0, len(text), 2000)))
PY
  echo "== end"
done
exit $failed
