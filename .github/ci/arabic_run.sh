#!/usr/bin/env bash
# Runs the Arabic and lamp instrumentation tests on the emulator, keeps the app installed, and collects screenshots. Test-only, CI-only.
mkdir -p ci-out-arabic
gradle --no-daemon :app:installDebug :app:installDebugAndroidTest > ci-out-arabic/gradle.txt 2>&1
echo "gradle install exit: $?" > ci-out-arabic/exit.txt
adb shell pm list instrumentation > ci-out-arabic/instrumentation.txt 2>&1
INSTR=$(sed -n 's/^instrumentation:\([^ ]*\) .*/\1/p' ci-out-arabic/instrumentation.txt | head -1)
echo "instrumentation: $INSTR" >> ci-out-arabic/exit.txt
adb logcat -c || true
adb shell am instrument -w -r "$INSTR" > ci-out-arabic/instrument-out.txt 2>&1
echo "instrument exit: $?" >> ci-out-arabic/exit.txt
grep -E "^OK|FAILURES|Tests run|INSTRUMENTATION_CODE|stack|Arabic checks|Lamp checks" ci-out-arabic/instrument-out.txt | head -20 >> ci-out-arabic/exit.txt
adb logcat -d -s ArabicTest > ci-out-arabic/arabic-log.txt 2>&1 || true
for d in com.aistudio.omninote.hqbwr.test com.aistudio.omninote.hqbwr; do
  adb pull "/sdcard/Android/data/$d/files/" ci-out-arabic/shots >> ci-out-arabic/pull.txt 2>&1 || true
done
adb shell ls -la /sdcard/Android/data/com.aistudio.omninote.hqbwr.test/files/ > ci-out-arabic/ls.txt 2>&1
cat ci-out-arabic/exit.txt
# Probe: force-stop (kills the process), relaunch, and check the saved Arabic note survived on Home. Not a process-death restore test.
P=com.aistudio.omninote.hqbwr.test
adb shell am force-stop $P
sleep 2
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 > ci-out-arabic/relaunch.txt 2>&1
sleep 10
adb exec-out screencap -p > ci-out-arabic/after-kill-home.png
adb shell uiautomator dump /sdcard/u.xml > ci-out-arabic/dump.txt 2>&1
adb shell cat /sdcard/u.xml > ci-out-arabic/ui.xml 2>&1
echo "after kill: arabic title nodes=$(grep -o 'مرحبا بالعالم' ci-out-arabic/ui.xml | wc -l) untitled nodes=$(grep -o 'Untitled' ci-out-arabic/ui.xml | wc -l)" | tee -a ci-out-arabic/exit.txt
