#!/bin/bash
# Scratch: boot an emulator and play every mode, printing any crash.
P=com.oiuy.tetromino
A=$(ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/avdmanager | sort -V | tail -n 1)
echo no | "$A" create avd -n t -k "system-images;android-35;google_apis;x86_64" -d pixel_6 --force > /dev/null
"$ANDROID_HOME/emulator/emulator" -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > /tmp/emu.log 2>&1 &
adb wait-for-device
for i in $(seq 120); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
adb shell wm size 720x1560; adb shell wm density 300
adb shell settings put global hide_error_dialogs 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
crash() { adb logcat -d -v brief | grep -E "AndroidRuntime|DEBUG  |ANR in|SOAK|lowmemory|libc.*Fatal" | tail -n ${1:-60}; }
for t in solo versus soloSurge versusSurge; do
  echo "::group::$t"
  adb logcat -c
  adb shell am instrument -w -e class $P.ui.SoakTest#$t $P.test/androidx.test.runner.AndroidJUnitRunner
  crash
  echo "::endgroup::"
done
echo "::group::home screen"
adb logcat -c
adb shell am start -n $P/.MainActivity
for i in 1 2 3 4 5 6; do sleep 20; adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|Graphics:"; done
crash; echo "::endgroup::"
echo "::group::random taps"
adb logcat -c
adb shell monkey -p $P --throttle 40 --pct-syskeys 0 --pct-appswitch 5 --pct-touch 55 --pct-motion 40 -s 7 6000 2>&1 | tail -n 15
adb shell dumpsys meminfo $P | grep -E "TOTAL PSS|Graphics:"
crash; echo "::endgroup::"
true
