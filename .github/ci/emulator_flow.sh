#!/usr/bin/env bash
# CI-only emulator walkthrough: screenshots, a short screen recording and cold-start timings.
# Debug build with a dummy Firebase config. Not a release build and not production.
set -u
PKG=com.aistudio.omninote.hqbwr
ACT=$PKG/com.example.MainActivity
OUT=ci-out
mkdir -p "$OUT"

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

# tap_text "text": find a node whose text contains the string and tap its centre.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
  python3 - "$1" <<'PY' > "$OUT/tap.txt"
import re,sys,xml.etree.ElementTree as ET
q=sys.argv[1].lower()
for n in ET.parse('ci-out/ui.xml').iter('node'):
    t=(n.get('text') or '')+' '+(n.get('content-desc') or '')
    if q in t.lower():
        m=re.findall(r'\d+',n.get('bounds'))
        x1,y1,x2,y2=map(int,m)
        print((x1+x2)//2,(y1+y2)//2,x1,x2,y1,y2)
        break
PY
  read -r X Y X1 X2 Y1 Y2 < "$OUT/tap.txt" || true
  if [ -n "${X:-}" ]; then adb shell input tap "$X" "$Y"; echo "tapped '$1' at $X,$Y"; else echo "NOT FOUND: $1"; fi
}

adb install -r apk/app-debug.apk

# Launcher icon: home screen and app drawer
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell input swipe 160 560 160 120 300
sleep 2
shot 00-launcher-drawer

# Cold start timings (CI emulator, not a phone)
: > "$OUT/startup.txt"
for i in 1 2 3; do
  adb shell am force-stop $PKG
  sleep 2
  adb shell am start -W -n "$ACT" | grep -E 'TotalTime|WaitTime|ThisTime' >> "$OUT/startup.txt"
  echo "--" >> "$OUT/startup.txt"
  sleep 4
done

adb shell screenrecord --time-limit 45 /sdcard/demo.mp4 &
REC=$!
sleep 3
adb shell am force-stop $PKG
adb shell am start -n "$ACT"
sleep 1
shot 01-launch-animation-early
sleep 8
shot 02-home

tap_text "Welcome to OmniNote"
sleep 3
shot 03-editor-normal

tap_text "Typewriter paper"
adb shell input tap 270 "$Y"
sleep 2
shot 04-typewriter-on

tap_text "TITLE"
sleep 1
adb shell input text "Typewriter%stest"
sleep 1
shot 05-typewriter-title

adb shell input tap 160 330
sleep 1
adb shell input text "First%sline%sof%stext%sto%ssee%sthe%scarriage"
sleep 1
adb shell input keyevent KEYCODE_ENTER
sleep 1
adb shell input text "Second%sline"
sleep 1
shot 06-typewriter-typed
adb shell input text "A%svery%slong%sline%sthat%skeeps%sgoing%sand%sgoing%sto%scheck%sthe%scursor%sstays%svisible"
sleep 2
shot 07-typewriter-long-line

# Leave and reopen to check the text was saved
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell input keyevent KEYCODE_BACK
sleep 2
shot 08-after-back
tap_text "Typewriter"
sleep 3
shot 09-reopened-note

# Dark mode
adb shell cmd uimode night yes
sleep 3
shot 10-dark
adb shell cmd uimode night no

wait $REC 2>/dev/null || true
sleep 2
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4" || true

# Wider phone size
adb shell wm size 411x891
adb shell wm density 420
adb shell am force-stop $PKG
adb shell am start -n "$ACT"
sleep 8
shot 11-wide-phone
adb shell wm size reset
adb shell wm density reset

adb logcat -d -s AndroidRuntime:E > "$OUT/crash-log.txt"
rm -f "$OUT/ui.xml" "$OUT/tap.txt"
ls -l "$OUT"
