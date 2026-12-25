#!/bin/bash
# Scratch: boot an emulator and play every mode, printing any crash.
P=com.oiuy.tetromino
export PATH="$ANDROID_HOME/platform-tools:$PATH"
adb version || exit 1
export ANDROID_AVD_HOME=$HOME/avds; mkdir -p "$ANDROID_AVD_HOME"
A=$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/avdmanager | sort -V | tail -n 1)
echo no | "$A" create avd -n t -k "system-images;android-35;google_apis;x86_64" -d pixel_6 --force | tail -3
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -x t || exit 1
"$ANDROID_HOME/emulator/emulator" -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -partition-size 4096 -cores 4 > /tmp/emu.log 2>&1 &
timeout 60 adb wait-for-device || { tail -20 /tmp/emu.log; exit 1; }
for i in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
adb shell wm size 720x1560; adb shell wm density 300
adb shell settings put global hide_error_dialogs 1
adb devices; tail -5 /tmp/emu.log; [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ] || exit 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
crash() { adb logcat -d -v brief | grep -E "AndroidRuntime|DEBUG  |ANR in|SOAK|lowmemory|libc.*Fatal" | tail -n ${1:-60}; }

Q() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -oE '(text|content-desc)="[^"]+"' | cut -c1-900 | head -40; }
tap() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | grep -oE "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]'); echo "tap $1 at $b"; set -- $(echo "$b" | tr '[],' '   '); adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 2; }
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png /tmp/$1.png > /dev/null; python3 -m pip install -q pillow 2>/dev/null; python3 -c "
from PIL import Image; Image.open('/tmp/$1.png').convert('RGB').resize((450,975)).save('/tmp/$1.jpg',quality=72)"; echo "SHOT $1 $(base64 -w0 /tmp/$1.jpg)"; }
start() { adb shell am start -W -n $P/.MainActivity $1 $2 $3 | grep -E "Status|Total"; }
case $1 in
solo|versus|soloSurge|versusSurge)
  adb logcat -c
  adb shell am instrument -w -e class $P.ui.SoakTest#$1 $P.test/androidx.test.runner.AndroidJUnitRunner
  crash ;;
home)
  start; for i in 1 2 3 4 5 6 7; do sleep 20; adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|Graphics:"; done; crash ;;
taps)
  for seed in 7 8 9; do adb shell monkey -p $P --throttle 30 --pct-syskeys 0 --pct-appswitch 4 --pct-touch 55 --pct-motion 41 -s $seed 4000 2>&1 | tail -n 4; done
  adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|Graphics:"; crash ;;
list)
  start; sleep 6; tap Marathon; sleep 3; adb shell am force-stop $P
  start --es boom java; sleep 1; adb shell input tap 360 665; sleep 12; echo "== after java crash in a game"; start; sleep 5; Q
  tap "Continue to the game"; sleep 2; tap Options; shot options; Q; tap "Crash reports"; Q; shot list
  crash 25 ;;
native)
  start; sleep 6; echo "== native crash"; adb shell run-as $P kill -11 $(adb shell pidof $P); sleep 8; start; sleep 5; Q; tap "See the report"; shot rep$1; adb shell "run-as com.oiuy.tetromino sh -c 'ls -la no_backup/crashes; for f in no_backup/crashes/crash*; do echo == \$f; head -c 3500 \$f; done'"
  adb shell am force-stop $P; echo "== start-up crash"; start --es boom start; sleep 5; start; sleep 5; Q
  crash 25 ;;
frozen)
  start; sleep 6; adb shell am force-stop $P
  echo "== out of memory"; start --es boom oom; sleep 20; start; sleep 5; Q
  adb shell am force-stop $P; sleep 1; adb shell settings put global hide_error_dialogs 0; echo "== freeze"; start --es boom anr; sleep 7; (for i in 1 2 3; do timeout 5 adb shell input tap 300 300; done) ; sleep 14; shot anr; tap "Close app"; sleep 3; adb shell pidof $P
  adb shell dumpsys activity exit-info $P | head -20
  start; sleep 5; Q; tap "See the report"; shot rep$1; adb shell "run-as com.oiuy.tetromino sh -c 'ls -la no_backup/crashes; for f in no_backup/crashes/crash*; do echo == \$f; head -c 3500 \$f; done'"
  crash 25 ;;
esac
true
