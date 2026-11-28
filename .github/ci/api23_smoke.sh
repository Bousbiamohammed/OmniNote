#!/usr/bin/env bash
# CI-only API 23 (Android 6.0) smoke test: install, cold start, screenshots, crash log.
# Debug build with a dummy Firebase config. Not a release build and not production.
set -u
PKG=com.aistudio.omninote.hqbwr.test
ACT=$PKG/com.example.MainActivity
OUT=ci-out-api23
mkdir -p "$OUT"
adb shell getprop ro.build.version.sdk > "$OUT/sdk.txt"
adb shell getprop ro.build.version.release >> "$OUT/sdk.txt"
adb install -r apk/app-debug.apk 2>&1 | tee "$OUT/install.txt"
adb logcat -c
adb shell am start -W -n "$ACT" | tee "$OUT/start.txt"
sleep 10
adb exec-out screencap -p > "$OUT/a-home.png"
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
{ echo "OmniNote text on screen: $(grep -c 'OmniNote' "$OUT/ui.xml")"; echo "app process alive: $(adb shell pidof $PKG | wc -w)"; } > "$OUT/smoke.txt"
adb shell input tap 276 582
sleep 3
adb exec-out screencap -p > "$OUT/b-new-note.png"
adb shell input text "API23%stest%sTITLE23"
sleep 1
adb exec-out screencap -p > "$OUT/c-typed.png"
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell input keyevent KEYCODE_BACK
sleep 2
adb exec-out screencap -p > "$OUT/d-after-back.png"
adb shell uiautomator dump /sdcard/ui2.xml > /dev/null 2>&1
adb pull /sdcard/ui2.xml "$OUT/ui2.xml" > /dev/null 2>&1
echo "saved title TITLE23 on home: $(grep -c 'TITLE23' "$OUT/ui2.xml")" >> "$OUT/smoke.txt"
echo "app process alive at end: $(adb shell pidof $PKG | wc -w)" >> "$OUT/smoke.txt"
adb logcat -d -s AndroidRuntime:E > "$OUT/crash-log.txt"
cat "$OUT/smoke.txt"
rm -f "$OUT/ui.xml" "$OUT/ui2.xml"
