#!/usr/bin/env bash
# Isolated, CI-only. Gating: ArabicInputTest recreate test, force-stop survival probe, DB row check. Lamp test is a separate NON-GATING diagnostic.
mkdir -p ci-out-arabic
P=com.aistudio.omninote.hqbwr.test
gradle --no-daemon :app:installDebug :app:installDebugAndroidTest > ci-out-arabic/gradle.txt 2>&1
GR=$?
echo "gradle install exit: $GR" > ci-out-arabic/exit.txt
adb shell pm list instrumentation > ci-out-arabic/instrumentation.txt 2>&1
INSTR=$(sed -n 's/^instrumentation:\([^ ]*\) .*/\1/p' ci-out-arabic/instrumentation.txt | head -1)
echo "instrumentation: $INSTR" >> ci-out-arabic/exit.txt
FAIL=0
[ "$GR" -eq 0 ] || FAIL=1
adb logcat -c || true
# 1) GATING: Arabic type, save, recreate, back, reopen
adb shell am instrument -w -r -e class com.example.ArabicFontsTest#arabicFontsHaveGlyphsAndPersist "$INSTR" > ci-out-arabic/instrument-arabic.txt 2>&1
grep -q "^OK (1 test)" ci-out-arabic/instrument-arabic.txt && A=PASS || { A=FAIL; FAIL=1; }
grep -qE "INSTRUMENTATION_CODE: -1" ci-out-arabic/instrument-arabic.txt || { A=FAIL; FAIL=1; }
echo "GATING arabic recreate test: $A" >> ci-out-arabic/exit.txt
grep -E "Tests run|FAILURES|Arabic checks" ci-out-arabic/instrument-arabic.txt | head -5 >> ci-out-arabic/exit.txt
adb logcat -d -s FontsTest > ci-out-arabic/arabic-log.txt 2>&1 || true
for d in $P $P.test; do adb pull "/sdcard/Android/data/$d/files/" ci-out-arabic/shots >> ci-out-arabic/pull.txt 2>&1 || true; done
# 2) GATING: kill process, relaunch, saved note must be on Home
adb shell am force-stop $P
sleep 2
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 > ci-out-arabic/relaunch.txt 2>&1
sleep 10
adb exec-out screencap -p > ci-out-arabic/after-kill-home.png
adb shell uiautomator dump /sdcard/u.xml > ci-out-arabic/dump.txt 2>&1
adb shell cat /sdcard/u.xml > ci-out-arabic/ui.xml 2>&1
AR=$(grep -o 'خطوط عربية' ci-out-arabic/ui.xml | wc -l)
UT=$(grep -o 'Untitled' ci-out-arabic/ui.xml | wc -l)
echo "after force-stop+relaunch: arabic title nodes=$AR untitled nodes=$UT (ui.xml text; screenshot after-kill-home.png)" >> ci-out-arabic/exit.txt
grep -q "No activities found" ci-out-arabic/relaunch.txt && { echo "relaunch FAILED: no launcher activity" >> ci-out-arabic/exit.txt; FAIL=1; }
[ "$AR" -ge 1 ] || { echo "survival probe FAIL: Arabic card not found on Home" >> ci-out-arabic/exit.txt; FAIL=1; }
[ "$UT" -eq 0 ] || { echo "survival probe FAIL: Untitled card on Home" >> ci-out-arabic/exit.txt; FAIL=1; }
# 3) GATING: database rows (ids and content) after the run
adb shell am force-stop $P
mkdir -p ci-out-arabic/db
for f in $(adb shell run-as $P ls databases 2>/dev/null | tr -d '\r'); do adb exec-out run-as $P cat databases/$f > ci-out-arabic/db/$f 2>/dev/null; done
ls -la ci-out-arabic/db >> ci-out-arabic/exit.txt 2>&1
python3 - >> ci-out-arabic/exit.txt 2>&1 <<'PY'
import sqlite3, glob, sys, os
bad = 0
for f in glob.glob('ci-out-arabic/db/*'):
    if f.endswith(('-wal', '-shm', '-journal')): continue
    try:
        c = sqlite3.connect(f)
        for (t,) in c.execute("select name from sqlite_master where type='table'"):
            cols = [r[1] for r in c.execute(f'pragma table_info("{t}")')]
            if t == 'notes' and 'title' in cols and 'content' in cols:
                rows = c.execute(f'select id,title,length(content),isTrashed,substr(content,1,28) from "{t}" order by id').fetchall() if 'isTrashed' in cols else c.execute(f'select id,title,length(content),0,substr(content,1,28) from "{t}" order by id').fetchall()
                print('DB notes', f, t, rows)
                ar = [r for r in rows if 'خطوط' in (r[1] or '')]
                blank = [r for r in rows if not (r[1] or '').strip() and (r[2] or 0) == 0]
                print('DB arabic rows:', ar, 'blank rows:', blank)
                if len(ar) != 1 or (ar and not ar[0][2]) or blank or not ar or not ar[0][4].startswith('<!--omni-style:1,0,6'): bad = 1
    except Exception as e:
        print('db read error', f, e); bad = 1
print('DB CHECK', 'FAIL' if bad else 'PASS')
sys.exit(bad)
PY
[ $? -eq 0 ] || FAIL=1
# 4) NON-GATING diagnostic: lamp motion (the Compose test clock freezes animations; real-app motion is proven by the main flow)
adb logcat -c || true
adb shell am instrument -w -r -e class com.example.ArabicFontsTest#scriptCoverageViaSystemFallback "$INSTR" > ci-out-arabic/instrument-lamp.txt 2>&1
grep -q "^OK (1 test)" ci-out-arabic/instrument-lamp.txt && L=PASS || { L=FAIL; FAIL=1; }
echo "Script-coverage test (gates only Latin+Arabic; full per-script table in lamp-log.txt): $L" >> ci-out-arabic/exit.txt
adb logcat -d -s FontsTest > ci-out-arabic/lamp-log.txt 2>&1 || true
for d in $P $P.test; do adb pull "/sdcard/Android/data/$d/files/" ci-out-arabic/shots >> ci-out-arabic/pull.txt 2>&1 || true; done
echo "OVERALL gating result: $([ $FAIL -eq 0 ] && echo PASS || echo FAIL)" >> ci-out-arabic/exit.txt
cat ci-out-arabic/exit.txt
exit $FAIL
