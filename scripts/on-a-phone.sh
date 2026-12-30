#!/usr/bin/env bash
# Runs the phone test step by step on the phone or emulator that adb sees, and ends Tomo in between.
set -uo pipefail
APP=com.emilioeh.tomo
TEST=$APP.WholeAppOnAPhoneTest
OUT=phone-out
mkdir -p "$OUT"
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell appops set $APP PROJECT_MEDIA allow
adb logcat -c
failed=0
for step in reads_every_kind_of_sound_file plays_everything_at_once_saves_it_and_makes_a_mix a_saved_jam_is_still_there_the_next_time \
  the_jam_he_did_not_save_is_offered another_app_and_the_mic_can_be_recorded_but_never_tomo_itself; do
  echo "== $step"
  adb shell am instrument -w -e class "$TEST#$step" $APP.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/$step.txt"
  grep -q "^OK" "$OUT/$step.txt" || failed=1
  adb shell am force-stop $APP
done
adb pull /sdcard/Android/data/$APP/files/phone "$OUT/" > /dev/null
adb logcat -d > "$OUT/log.txt"
for f in "$OUT"/phone/*.txt; do echo "-- $f"; cat "$f"; done
grep -E "FATAL|AndroidRuntime|ANR in" "$OUT/log.txt" | head -40
exit $failed
