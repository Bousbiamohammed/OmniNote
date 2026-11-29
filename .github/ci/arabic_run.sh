#!/usr/bin/env bash
# Runs the Arabic instrumentation test on the emulator and collects its screenshots. Test-only, CI-only.
mkdir -p ci-out-arabic
gradle --no-daemon :app:connectedDebugAndroidTest > ci-out-arabic/gradle.txt 2>&1
echo "gradle exit: $?" > ci-out-arabic/exit.txt
adb shell ls -la /sdcard/Android/data/com.aistudio.omninote.hqbwr.test/files/ > ci-out-arabic/ls.txt 2>&1
cat ci-out-arabic/exit.txt
for d in com.aistudio.omninote.hqbwr.test com.aistudio.omninote.hqbwr; do
  adb pull "/sdcard/Android/data/$d/files/" ci-out-arabic/shots >> ci-out-arabic/pull.txt 2>&1 || true
done
adb logcat -d -s ArabicTest > ci-out-arabic/arabic-log.txt 2>&1 || true
find app/build/outputs/androidTest-results -name "*.xml" -exec cp {} ci-out-arabic/ \; 2>/dev/null || true
tail -40 ci-out-arabic/gradle.txt
