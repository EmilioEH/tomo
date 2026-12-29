export ANDROID_AVD_HOME=$HOME/.android/avd; mkdir -p $ANDROID_AVD_HOME out
SM=$(find $ANDROID_HOME/cmdline-tools -name sdkmanager | head -1); AM=$(dirname $SM)/avdmanager
yes | $SM --licenses >/dev/null || true
$SM --install "platform-tools" "emulator" "system-images;android-36;google_apis;x86_64" >/dev/null
echo no | $AM create avd -n t -k "system-images;android-36;google_apis;x86_64" -d pixel_6 --force
nohup $ANDROID_HOME/emulator/emulator -avd t -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3072 > emu.txt 2>&1 &
export PATH=$PATH:$ANDROID_HOME/platform-tools
timeout 150 adb wait-for-device || exit 1; timeout 240 sh -c 'while [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" != 1 ]; do sleep 3; done'
sleep 15; adb install -r app/build/outputs/apk/debug/app-debug.apk
D=out; P=com.emilioeh.tomo
find_() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml >/dev/null; python3 - "$1" <<'E' > xy
import re,sys
s=open('u.xml').read(); q=re.escape(sys.argv[1])
m=re.search(r'<node[^>]*(?:text|content-desc)="%s[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%q,s)
print(*( [(int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2] if m else ['0','0']))
E
echo "$1 at $(cat xy)" >> $D/taps.txt; }
tap() { find_ "$1"; adb shell input tap $(cat xy); }
hold() { find_ "$1"; adb shell input swipe $(cat xy) $(cat xy) $2; }
shot() { adb exec-out screencap -p > $D/$1.png; }
state() { { echo "== $1"; adb shell dumpsys audio | grep -E "u/pid.*|$P" | grep -i "$(adb shell pidof $P | tr -d '\r')" | head -5; adb shell dumpsys activity services $P | grep -iE 'ServiceRecord|isForeground' ; } >> $D/state.txt; }
cover() { adb shell wm size 1248x1972; adb shell wm density 420; sleep 6; }
open_() { adb shell wm size 2448x1848; adb shell wm density 420; sleep 6; }

adb shell settings put secure immersive_mode_confirmations confirmed
cover
adb logcat -c
adb shell settings put global animator_duration_scale 0
adb shell pm grant $P android.permission.RECORD_AUDIO
adb shell am start -W -n $P/.MainActivity; sleep 5
tap "No FM-1"; sleep 2; tap "Check my setup"; sleep 2; shot 01-check
tap "Check FM-1"; sleep 2; shot 02-looking; sleep 6; shot 03-not-found
tap "Back to playing"; sleep 3; shot 04-play; state "back to play"
tap "No FM-1"; sleep 2; tap "Check my setup"; sleep 2; tap "Check FM-1"; sleep 1; tap "Back to playing"; sleep 3; shot 05-play-again; state "stopped halfway"
adb shell pidof $P > $D/pid.txt || echo dead > $D/pid.txt
adb logcat -d | grep -E "FATAL|$P|ForegroundService|Midi" | tail -150 > $D/log.txt
exit 0
