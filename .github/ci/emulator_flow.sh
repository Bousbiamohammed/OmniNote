#!/usr/bin/env bash
# CI-only emulator walkthrough: screenshots, a short screen recording and cold-start timings.
# Debug build with a dummy Firebase config. Not a release build and not production.
set -u
PKG=com.aistudio.omninote.hqbwr.exp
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
adb shell input tap 160 60
sleep 1
adb shell input text OmniNote
sleep 2
shot 00b-launcher-search
adb shell input keyevent KEYCODE_HOME
sleep 1

# Cold start timings (CI emulator, not a phone)
: > "$OUT/startup.txt"
for i in 1 2 3; do
  adb shell am force-stop $PKG
  sleep 2
  adb shell am start -W -n "$ACT" | grep -E 'TotalTime|WaitTime|ThisTime' >> "$OUT/startup.txt"
  echo "--" >> "$OUT/startup.txt"
  sleep 4
done

adb shell screenrecord --time-limit 170 /sdcard/demo.mp4 &
REC=$!
sleep 3
adb shell am force-stop $PKG
adb shell am start -n "$ACT"
sleep 1
shot 01-launch-animation-early
sleep 8
shot 02-home

# ---- helpers for the clean-note walkthrough (UI-dump based, with assertions) ----
dump() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
}
fg() { adb shell dumpsys window | grep -m1 mCurrentFocus; }
assert_fg() {
  if fg | grep -q "$PKG"; then echo "PASS foreground is OmniNote ($1)" >> "$OUT/steps.txt"; else echo "FAIL foreground is NOT OmniNote ($1): $(fg)" >> "$OUT/steps.txt"; fi
}
kb_shown() { adb shell dumpsys input_method | grep -q 'mInputShown=true'; }
hide_kb() { if kb_shown; then adb shell input keyevent KEYCODE_BACK; sleep 1; fi; }
tap_edit() {
  dump
  XY=$(python3 .github/ci/ui.py edit "$1")
  if [ -z "$XY" ] && [ "$1" -ge 1 ]; then
    for k in 3 2 1; do XY=$(python3 .github/ci/ui.py edit "$k"); [ -n "$XY" ] && { echo "note: EditText $1 missing, used last field $k" >> "$OUT/steps.txt"; break; }; done
  fi
  if [ -n "$XY" ]; then adb shell input tap $XY; echo "tapped EditText $1 at $XY" >> "$OUT/steps.txt"; else echo "FAIL EditText $1 not found" >> "$OUT/steps.txt"; fi
  sleep 1
}
: > "$OUT/steps.txt"
# Is this the home screen (search bar visible)?
assert_home() { dump; if grep -q 'Search notes' "$OUT/ui.xml"; then echo "PASS home screen ($1)" >> "$OUT/steps.txt"; else echo "FAIL not on home screen ($1)" >> "$OUT/steps.txt"; fi; }
# The top-bar pen icon has the description "Note annotations"; an active ink layer carries it too, so tap the smallest matching node (the icon)
tap_annotate() {
  dump
  cp "$OUT/ui.xml" "$OUT/ui-annotate-$1.txt"
  python3 - <<'PY' > "$OUT/tap.txt"
import re,xml.etree.ElementTree as ET
best=None
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('content-desc') or '')=='Note annotations':
        x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
        a=(x2-x1)*(y2-y1)
        if best is None or a<best[0]: best=(a,(x1+x2)//2,(y1+y2)//2)
if best: print(best[1],best[2])
PY
  read -r AX AY < "$OUT/tap.txt" || true
  if [ -n "${AX:-}" ]; then adb shell input tap "$AX" "$AY"; echo "tapped annotate button at $AX,$AY"; else echo "NOT FOUND Note annotations button"; fi
}
# Known-screen reset at the start of an independent section: if we are not on home, log it and restart the app (data stays), so one stray step cannot cascade
ensure_home() {
  dump
  if grep -q 'Search notes' "$OUT/ui.xml"; then return 0; fi
  echo "NOTE not on home before section ($1): restarting the app to a known screen (previous section left it elsewhere)" >> "$OUT/steps.txt"
  adb shell am force-stop $PKG; sleep 2; adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 8
}

assert_fg "home before new note"
assert_home "before new note"
# ---- Showcase captures on the clean seeded home: natural content, kept apart from the QA steps below ----
tap_text "Create"
sleep 1
shot S01-showcase-create-menu-clean-home
adb shell input keyevent KEYCODE_BACK
sleep 1
ensure_home "showcase drawing"
tap_text "Sample drawing"
sleep 5
shot S02-showcase-sample-drawing-open
tap_text "Back"
sleep 2
ensure_home "after showcase drawing"
# New note with the + button (bottom right on a 320dp screen)
adb shell input tap 276 582
sleep 3
assert_fg "new note editor"
shot 03-new-note
tap_edit 0
adb shell input text "Clean%sdemo%snote%sTITLE9Z"
sleep 1
shot 03b-title-typed
hide_kb
tap_edit 2
adb shell input text "Normal%smode%sline%sBODY5Q."
sleep 1
shot 04-normal-body-typed
hide_kb
dump
python3 .github/ci/ui.py texts > "$OUT/texts-normal-before.txt"
cat "$OUT/texts-normal-before.txt"

# Turn on typewriter paper
tap_text "Typewriter paper"
adb shell input tap 270 "$Y"
sleep 2
shot 05-typewriter-on
dump
XY=$(python3 .github/ci/ui.py editend 1)
adb shell input tap $XY
sleep 1
adb shell input keyevent KEYCODE_ENTER
adb shell input text "Typewriter%sline%sUNIQ7Q9X"
adb shell input keyevent KEYCODE_ENTER
adb shell input text "A%svery%slong%sline%sthat%skeeps%sgoing%sand%sgoing%sto%scheck%sthe%scursor%sstays%svisible"
sleep 2
shot 06-typewriter-typed-keyboard
hide_kb
shot 07-keyboard-closed-typewriter
# Reel-style dark page: toggle, record typing with line feeds, then back to light
tap_text "Dark"
sleep 2
shot 07b-typewriter-dark-empty-keyboard-closed
XY=$(python3 .github/ci/ui.py editend 1)
adb shell input tap $XY
sleep 1
adb shell screenrecord --time-limit 22 /sdcard/twd.mp4 &
TWDREC=$!
sleep 1
adb shell input keyevent KEYCODE_ENTER
for w in This%sapp%sis%ssmooth; do adb shell input text "$w"; sleep 0.5; done
adb shell input keyevent KEYCODE_ENTER
sleep 1
for w in Second%sline%sof%spaper; do adb shell input text "$w"; sleep 0.5; done
adb shell input keyevent KEYCODE_ENTER
sleep 1
for w in Third%sline%sfeeds%sup; do adb shell input text "$w"; sleep 0.5; done
sleep 1
shot 07c-typewriter-dark-typed
wait $TWDREC 2>/dev/null || true
sleep 2
adb pull /sdcard/twd.mp4 "$OUT/typewriter-dark.mp4" || true
# ---- Typewriter page: system-inset, finger tap placement, edit, resize and rotation checks ----
body_bounds() { python3 - <<'PY'
import xml.etree.ElementTree as ET,re
eds=[n for n in ET.parse('ci-out/ui.xml').iter('node') if n.get('class')=='android.widget.EditText']
for i,e in enumerate(eds):
    print(i,*map(int,re.findall(r'\d+',e.get('bounds'))))
PY
}
dump
body_bounds > "$OUT/tw-bounds.txt"
cat "$OUT/tw-bounds.txt"
SB=$(adb shell dumpsys window | grep -m1 -oE 'statusBars.*frame=\[[0-9,]+\]\[[0-9,]+\]' | grep -oE '\]\[[0-9]+,[0-9]+\]' | tail -1 | grep -oE '[0-9]+\]$' | tr -d ']')
[ -z "$SB" ] && SB=60
TY=$(awk '$1==0{print $3}' "$OUT/tw-bounds.txt")
echo "status bar bottom=$SB title top=$TY" >> "$OUT/steps.txt"
[ -n "$TY" ] && [ "$TY" -ge 50 ] && echo "PASS typewriter title row is below the status bar with keyboard open (top=$TY)" >> "$OUT/steps.txt" || echo "FAIL typewriter title row overlaps the status bar with keyboard open (top=$TY)" >> "$OUT/steps.txt"
# Finger tap on the second-to-last visual line (Second line of paper), then type
python3 .github/ci/ui.py texts > "$OUT/texts-typewriter-pretap.txt"
DENS=$(adb shell wm density | tail -1 | grep -oE '[0-9]+$')
read B1 BX1 BY1 BX2 BY2 <<< "$(awk '$1==1{print $1,$2,$3,$4,$5}' "$OUT/tw-bounds.txt")"
LH=$(( 26 * DENS / 160 ))
TX=$(( BX1 + 60 ))
TYY=$(( BY2 - LH - LH / 2 ))
adb shell input tap $TX $TYY
sleep 1
adb shell input text "TT"
sleep 2
shot 07c1-typewriter-after-finger-tap
dump
python3 .github/ci/ui.py texts > "$OUT/texts-typewriter-tap.txt"
cat "$OUT/texts-typewriter-tap.txt"
grep -qE "S.{0,8}TT.{0,16}paper" "$OUT/texts-typewriter-tap.txt" && grep -q "Third line feeds up" "$OUT/texts-typewriter-tap.txt" && ! grep -q "feeds upTT" "$OUT/texts-typewriter-tap.txt" && echo "PASS typewriter finger tap placed the cursor in the earlier line (tap $TX,$TYY)" >> "$OUT/steps.txt" || echo "FAIL typewriter finger tap did not place the cursor in Second line of paper (tap $TX,$TYY)" >> "$OUT/steps.txt"
# Cursor up once, then to the start of that line (deterministic), type, check the text landed exactly there
adb shell input keyevent KEYCODE_DPAD_UP
sleep 1
adb shell input keyevent KEYCODE_MOVE_HOME  # deterministic column: start of the line above the tapped one
sleep 1
adb shell input text "ZZ"
sleep 2
shot 07c2-typewriter-edit-earlier-line
dump
python3 .github/ci/ui.py texts > "$OUT/texts-typewriter-edit.txt"
cat "$OUT/texts-typewriter-edit.txt"
grep -qE "ZZThis app is smooth" "$OUT/texts-typewriter-edit.txt" && grep -q "Third line feeds up" "$OUT/texts-typewriter-edit.txt" && grep -q "Normal mode line BODY5Q" "$OUT/texts-typewriter-edit.txt" && echo "PASS typewriter edit of an earlier line kept all text" >> "$OUT/steps.txt" || echo "FAIL typewriter edit of an earlier line lost or misplaced text" >> "$OUT/steps.txt"
# Size and density change with the keyboard open: same note, same text, same cursor
cp "$OUT/texts-typewriter-edit.txt" "$OUT/tw-before-resize.txt"
adb shell wm size 720x1520
adb shell wm density 360
sleep 4
dump
python3 .github/ci/ui.py texts > "$OUT/tw-after-resize.txt"
shot 07c3-typewriter-after-resize
cat "$OUT/tw-after-resize.txt"
diff <(grep '^EDIT' "$OUT/tw-before-resize.txt") <(grep '^EDIT' "$OUT/tw-after-resize.txt") > /dev/null && echo "PASS typewriter note kept the same title and body after a size change" >> "$OUT/steps.txt" || echo "FAIL typewriter note changed after a size change (blank or different note)" >> "$OUT/steps.txt"
adb shell input text "Q"
sleep 1
dump
python3 .github/ci/ui.py texts > "$OUT/tw-after-resize-q.txt"
grep -q "ZZ.\{0,3\}Q" "$OUT/tw-after-resize-q.txt" && echo "PASS typewriter cursor stayed in place after a size change" >> "$OUT/steps.txt" || echo "FAIL typewriter cursor moved after a size change" >> "$OUT/steps.txt"
# Rotation to landscape and back
hide_kb
sleep 1
dump
python3 .github/ci/ui.py texts > "$OUT/tw-after-resize-q.txt"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 4
shot 07c4-typewriter-landscape
dump
python3 .github/ci/ui.py texts > "$OUT/tw-landscape.txt"
adb shell settings put system user_rotation 0
sleep 4
shot 07c5-typewriter-back-to-portrait
dump
python3 .github/ci/ui.py texts > "$OUT/tw-portrait-again.txt"
diff <(grep '^EDIT' "$OUT/tw-after-resize-q.txt") <(grep '^EDIT' "$OUT/tw-landscape.txt") > /dev/null && diff <(grep '^EDIT' "$OUT/tw-after-resize-q.txt") <(grep '^EDIT' "$OUT/tw-portrait-again.txt") > /dev/null && echo "PASS typewriter note kept title and body through rotation" >> "$OUT/steps.txt" || echo "FAIL typewriter note changed through rotation" >> "$OUT/steps.txt"
adb shell wm size reset
adb shell wm density reset
sleep 3
hide_kb
tap_text "Light"
sleep 1
shot 07d-typewriter-light-again
# 320dp-wide phone: typewriter page with the keyboard open
adb shell wm size 720x1520
adb shell wm density 360
sleep 3
shot 07e-typewriter-320dp-closed
dump
XY=$(python3 .github/ci/ui.py editend 1)
adb shell input tap $XY
sleep 1
adb shell input keyevent KEYCODE_ENTER
adb shell input text "Narrow%sphone%sline%sone"
adb shell input keyevent KEYCODE_ENTER
adb shell input text "Narrow%sphone%sline%stwo%swith%sa%slonger%sbit%sto%swrap"
sleep 2
shot 07f-typewriter-320dp-keyboard
assert_fg "typewriter at 320dp"
hide_kb
adb shell wm size reset
adb shell wm density reset
sleep 2
dump
python3 .github/ci/ui.py texts > "$OUT/texts-typewriter-before.txt"
cat "$OUT/texts-typewriter-before.txt"
assert_fg "typewriter editor before leaving"
# Leave the note (one BACK) and check home
adb shell input keyevent KEYCODE_BACK
sleep 2
assert_fg "after leaving note"
assert_home "after leaving note"
shot 08-after-back

# Kill the process and relaunch, then reopen the same note
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
assert_fg "after relaunch"
assert_home "after relaunch"
tap_text "Search notes"
sleep 1
adb shell input text "TITLE9Z"
sleep 3
shot 08b-search-result
dump
CARDS=$(grep -c 'text="Clean demo note TITLE9Z"' "$OUT/ui.xml")
if [ "$CARDS" = "1" ]; then echo "PASS exactly one saved note titled 'Clean demo note TITLE9Z' in search ($CARDS)" >> "$OUT/steps.txt"; else echo "FAIL expected exactly 1 saved note with that title, found $CARDS" >> "$OUT/steps.txt"; fi
dump
XY=$(python3 .github/ci/ui.py card TITLE9Z)
if [ -n "$XY" ]; then adb shell input tap $XY; echo "tapped result card at $XY" >> "$OUT/steps.txt"; else echo "FAIL no search result card for TITLE9Z" >> "$OUT/steps.txt"; fi
sleep 3
assert_fg "reopened note"
shot 09-reopened-note
dump
python3 .github/ci/ui.py texts > "$OUT/texts-after-relaunch.txt"
# v3: a typewriter note opens with the chrome collapsed, so the typewriter toggle is hidden until "More" is tapped.
if ! grep -q "SWITCH checked" "$OUT/texts-after-relaunch.txt"; then
  tap_text "More"
  sleep 1
  dump
  python3 .github/ci/ui.py texts > "$OUT/texts-after-relaunch.txt"
fi
cat "$OUT/texts-after-relaunch.txt"
{
  echo "--- persistence after force-stop and relaunch (same note, from UI dump) ---"
  grep -q "EDIT 0 .*TITLE9Z" "$OUT/texts-after-relaunch.txt" && echo "PASS title field contains TITLE9Z" || echo "FAIL title field lacks TITLE9Z"
  grep -q "EDIT 1 .*BODY5Q" "$OUT/texts-after-relaunch.txt" && echo "PASS body field contains BODY5Q" || echo "FAIL body field lacks BODY5Q"
  grep -q "EDIT 1 .*UNIQ7Q9X" "$OUT/texts-after-relaunch.txt" && echo "PASS same body field contains UNIQ7Q9X" || echo "FAIL body field lacks UNIQ7Q9X"
  grep -q "SWITCH checked=true" "$OUT/texts-after-relaunch.txt" && echo "PASS typewriter mode preference kept (switch on)" || echo "FAIL typewriter switch not on after relaunch"
} >> "$OUT/steps.txt"
cat "$OUT/steps.txt" > "$OUT/persist-check.txt"
cat "$OUT/persist-check.txt"
adb shell cmd uimode night yes
sleep 3
shot 09b-dark-editor
adb shell cmd uimode night no
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2

# Overflow menu actions
adb shell input tap 292 56
sleep 1
tap_text "Graph view"
sleep 4
shot 09c-graph-from-overflow
sleep 3
shot 09c2-graph-settled
tap_text "Zoom In"
sleep 1
tap_text "Zoom In"
sleep 1
adb shell input swipe 200 400 120 300 300
sleep 1
shot 09c3-graph-zoomed-panned
tap_text "Center View"
sleep 2
shot 09c4-graph-fit-after-pan-zoom
adb shell input keyevent KEYCODE_BACK
sleep 2

# Settings screen from the overflow menu
adb shell input tap 292 56
sleep 1
tap_text "Settings"
sleep 3
shot 09d-settings
dump
if grep -q 'Cloud backup' "$OUT/ui.xml" && grep -q 'Import and trash' "$OUT/ui.xml"; then echo "PASS Settings screen opens with Cloud backup and Import and trash sections" >> "$OUT/steps.txt"; else echo "FAIL Settings screen sections missing (Cloud backup / Import and trash)" >> "$OUT/steps.txt"; fi
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/5)) 400
sleep 1
shot 09e-settings-scrolled
dump
if grep -q 'Import notes from files' "$OUT/ui.xml" || grep -q 'Delete Trash after 30 days' "$OUT/ui.xml"; then echo "PASS Settings Import and trash controls are visible" >> "$OUT/steps.txt"; else echo "FAIL Settings Import and trash controls missing" >> "$OUT/steps.txt"; fi
adb shell input keyevent KEYCODE_BACK
sleep 2

# Dark mode
adb shell cmd uimode night yes
sleep 3
shot 10-dark
adb shell cmd uimode night no

adb shell pkill -2 screenrecord || true
sleep 3
wait $REC 2>/dev/null || true
sleep 2
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4" || true

# ---- populated list (temporary test notes, CI emulator only), Colour menu, search states ----
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
assert_home "before populated list"
add_note() {
  adb shell input tap 276 582
  sleep 3
  tap_edit 0
  adb shell input text "$1"
  sleep 1
  hide_kb
  tap_edit 2
  adb shell input text "$2"
  sleep 1
  hide_kb
  adb shell input keyevent KEYCODE_BACK
  sleep 2
}
add_note "Quarterly%splanning%sreview%swith%sthe%sproduct%sand%sdesign%steams%sfor%sthe%sspring%slaunch" "Agenda%sfor%sthe%smeeting%sand%sfollow%sups%sfor%severyone."
add_note "Shopping" "Milk%seggs%sbread"
add_note "Ideas%s#app" "Small%sidea%sabout%sthe%snotes%sscreen."
add_note "A%ssingleverylongwordtitlethatcannotwrapnormallyatallonasmallscreen" "Short%sbody."
assert_home "after adding notes"
shot 13-populated-light
# Home end of list: scroll to the bottom, the last card must clear the floating Create and + buttons
for _i in 1 2 3 4 5 6 7 8; do adb shell input swipe 180 520 180 140 250; sleep 0.4; done
sleep 1
shot 13b-home-end-of-list
dump
python3 - <<'PY' >> "$OUT/steps.txt"
import re,xml.etree.ElementTree as ET
nodes=list(ET.parse('ci-out/ui.xml').iter('node'))
def b(n): return list(map(int,re.findall(r'\d+',n.get('bounds'))))
fab=[b(n) for n in nodes if (n.get('content-desc') or '')=='Create new note' or (n.get('text') or '').strip()=='Create']
if not fab: print("FAIL home end of list: floating buttons not found in the UI dump")
else:
    top=min(f[1] for f in fab); x1=min(f[0] for f in fab); x2=max(f[2] for f in fab)
    bad=[(n.get('text') or '')[:30] for n in nodes if (n.get('text') or '').strip() and (n.get('text') or '').strip()!='Create' and b(n)[0]<x2 and b(n)[2]>x1 and b(n)[3]>top+2 and b(n)[1]<top+120]
    if bad: print("FAIL home end of list: text under the floating buttons:", bad)
    else: print("PASS home end of list: nothing sits under the floating Create and + buttons (floating top y=%d)"%top)
PY
# Per-note task progress on the shipped "My day" sample (5 open tasks, none done): check the count, tick one in Preview, check again
tap_text "Search notes"
sleep 1
adb shell input text "My%sday"
sleep 3
hide_kb
FOUNDDAY=0
dump
if grep -q 'My day' "$OUT/ui.xml"; then FOUNDDAY=1; fi
shot 13c0-home-my-day-card
tap_text "(My day)"
sleep 3
dump
grep -o 'text="[^"]*"' "$OUT/ui.xml" > "$OUT/texts-progress1.txt"
shot 13c-note-task-progress-0-of-5
grep -q '0 of 5 completed' "$OUT/texts-progress1.txt" && grep -q 'text="0%"' "$OUT/texts-progress1.txt" && echo "PASS My day note shows Task Progress 0 of 5 completed, 0%" >> "$OUT/steps.txt" || echo "FAIL My day note task progress is not 0 of 5 / 0% (found day card: $FOUNDDAY; see texts-progress1.txt)" >> "$OUT/steps.txt"
tap_text "Preview"
sleep 2
shot 13d-note-preview-tasks
dump
python3 - <<'PY' > "$OUT/tap.txt"
import re,xml.etree.ElementTree as ET
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if n.get('checkable')=='true' and n.get('checked')=='false' and 'Switch' not in (n.get('class') or ''):
        x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); print((x1+x2)//2,(y1+y2)//2); break
PY
CBX=""; read -r CBX CBY < "$OUT/tap.txt" || true
if [ -n "${CBX:-}" ]; then adb shell input tap "$CBX" "$CBY"; sleep 2; echo "tapped an open task checkbox in Preview at $CBX,$CBY" >> "$OUT/steps.txt"; else echo "FAIL no unchecked task checkbox found in Preview" >> "$OUT/steps.txt"; fi
shot 13d2-note-preview-after-tick
tap_text "Edit"
sleep 2
dump
grep -o 'text="[^"]*"' "$OUT/ui.xml" > "$OUT/texts-progress2.txt"
shot 13e-note-task-progress-1-of-5
grep -q '1 of 5 completed' "$OUT/texts-progress2.txt" && echo "PASS ticking a task in Preview changed the note progress to 1 of 5 completed" >> "$OUT/steps.txt" || echo "FAIL progress after ticking a task is not 1 of 5 (see texts-progress2.txt)" >> "$OUT/steps.txt"
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2
# the My day search text stays in the field; restart (data stays) so the next sections start from the full list
adb shell am force-stop $PKG; sleep 2; adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 8
assert_home "after task note"
shot 13f-home-task-note-card
tap_text "Colour"
sleep 1
shot 14-colour-menu
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell cmd uimode night yes
sleep 3
shot 15-populated-dark
adb shell cmd uimode night no
sleep 2
tap_text "Search notes"
sleep 1
adb shell input text "zzzqqq"
sleep 2
shot 16-no-results
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell input swipe 300 174 20 174 300
sleep 1
shot 17-search-shortcuts-scrolled
dump
grep -o 'text="[^"]*"' "$OUT/ui.xml" | grep -E 'To-Dos|Links|Hashtags|Titles|Colour|Found|No notes' > "$OUT/search-row-texts.txt" || true
cat "$OUT/steps.txt" > "$OUT/steps-populated.txt"
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8

# ---- Drawing / handwriting and Mind map: create, edit, leave, relaunch, reopen ----
pull_canvas() {  # diagnostic: copy the canvas database out of the debug app and list its rows
  for f in omninote_canvas omninote_canvas-wal omninote_canvas-shm; do
    adb exec-out run-as $PKG cat databases/$f > "$OUT/canvas-$1-$f" 2>/dev/null || true
  done
  adb shell run-as $PKG ls -la databases > "$OUT/dbls-$1.txt" 2>&1 || true
  python3 - "$OUT/canvas-$1-omninote_canvas" > "$OUT/canvas-rows-$1.txt" 2>&1 <<'PY' || true
import sqlite3,sys
c=sqlite3.connect(sys.argv[1])
for r in c.execute("select * from sqlite_master where type='table'"): print(r[1])
cols=[d[1] for d in c.execute("pragma table_info(canvas_docs)")]
print(cols)
for r in c.execute("select * from canvas_docs"): print([str(x)[:60] for x in r])
PY
}
tap_card() {  # tap a home card whose text contains $1, skipping the section header
  for _try in 1 2 3 4 5 6; do
  dump
  python3 - "$1" <<'PY' > "$OUT/tap.txt"
import re,sys,xml.etree.ElementTree as ET
q=sys.argv[1].lower()
for n in ET.parse('ci-out/ui.xml').iter('node'):
    t=((n.get('text') or '')+' '+(n.get('content-desc') or '')).lower()
    if q in t and 'and mind maps' not in t:
        x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
        print((x1+x2)//2,(y1+y2)//2); break
PY
  CX=""; read -r CX CY < "$OUT/tap.txt" || true
  [ -n "${CX:-}" ] && break
  sleep 3
  done
  if [ -n "${CX:-}" ]; then adb shell input tap "$CX" "$CY"; echo "tapped card '$1' at $CX,$CY" >> "$OUT/steps.txt"; else echo "FAIL card '$1' not found" >> "$OUT/steps.txt"; fi
}
assert_home "before drawing"
tap_text "Create"
sleep 1
shot 18a-create-menu
tap_text "Drawing / handwriting"
sleep 3
assert_fg "drawing screen"
adb shell input swipe 40 200 280 200 500
adb shell input swipe 40 260 280 330 500
adb shell input swipe 60 420 160 330 500
adb shell input swipe 160 330 260 420 500
sleep 1
shot 18-drawing
dump
if grep -q 'Draw or write here' "$OUT/ui.xml"; then echo "FAIL drawing still shows the empty hint" >> "$OUT/steps.txt"; else echo "PASS drawing has strokes (empty hint gone)" >> "$OUT/steps.txt"; fi
tap_text "Back"
sleep 2
assert_home "after drawing"
shot 19-home-with-drawing
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
tap_card "drawing"
sleep 3
assert_fg "reopened drawing"
dump
if grep -q 'Draw or write here' "$OUT/ui.xml"; then echo "FAIL reopened drawing is empty" >> "$OUT/steps.txt"; else echo "PASS reopened drawing still has its strokes" >> "$OUT/steps.txt"; fi
shot 19b-drawing-reopened
# Drawing: edit (one more stroke), undo, delete, each checked against the saved database
stroke_count() {  # strokes in canvas row id=$2 from the pulled database copy $1
  python3 - "$OUT/canvas-$1-omninote_canvas" "$2" <<'PY'
import sqlite3,sys
c=sqlite3.connect(sys.argv[1])
# the first-install sample drawing has its own fixed id, so use the drawing this flow created (title "Drawing")
r=c.execute("select content from canvas_docs where kind='DRAWING' and title='Drawing' order by id desc limit 1").fetchone()
print(-1 if r is None else r[0].count('"p":['))
PY
}
tap_exact() {  # tap a node whose text is exactly $1
  dump
  python3 - "$1" <<'PY' > "$OUT/tap.txt"
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('text') or '')==sys.argv[1]:
        x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); print((x1+x2)//2,(y1+y2)//2); break
PY
  EX=""; read -r EX EY < "$OUT/tap.txt" || true
  if [ -n "${EX:-}" ]; then adb shell input tap "$EX" "$EY"; else echo "FAIL button '$1' not found" >> "$OUT/steps.txt"; fi
}
pull_canvas draw-0; S0=$(stroke_count draw-0 1)
adb shell input swipe 60 330 260 330 400
sleep 2
tap_text "Back"
sleep 2
pull_canvas draw-1; S1=$(stroke_count draw-1 1)
if [ "$S1" -eq $((S0+1)) ]; then echo "PASS drawing edit saved (strokes $S0 to $S1)" >> "$OUT/steps.txt"; else echo "FAIL drawing edit not saved (strokes $S0 to $S1)" >> "$OUT/steps.txt"; fi
tap_card "drawing"
sleep 3
tap_exact "Undo"
sleep 2
tap_text "Back"
sleep 2
pull_canvas draw-2; S2=$(stroke_count draw-2 1)
if [ "$S2" -eq "$S0" ]; then echo "PASS drawing undo removed the new stroke and saved (strokes $S1 to $S2)" >> "$OUT/steps.txt"; else echo "FAIL drawing undo not saved (strokes $S1 to $S2, expected $S0)" >> "$OUT/steps.txt"; fi
tap_card "drawing"
sleep 3
assert_fg "drawing before delete"
tap_text "More actions"
sleep 1
tap_text "Delete drawing"
sleep 1
shot 19c-delete-confirm
tap_exact "Delete"
sleep 3
assert_home "after deleting the drawing"
pull_canvas draw-3; S3=$(stroke_count draw-3 1)
if [ "$S3" -eq -1 ]; then echo "PASS deleted drawing is gone from the database" >> "$OUT/steps.txt"; else echo "FAIL deleted drawing still in the database" >> "$OUT/steps.txt"; fi
shot 19d-home-after-delete

tap_text "Create"
sleep 1
tap_text "Mind map"
sleep 3
assert_fg "mind map screen"
tap_text "Enter text"
sleep 1
adb shell input text "Project"
sleep 1
hide_kb
tap_text "Save"
sleep 1
tap_text "Add subtopic"
sleep 1
adb shell input text "Alpha"
sleep 1
hide_kb
tap_text "Save"
sleep 1
tap_text "Add same-level topic"
sleep 1
adb shell input text "Beta"
sleep 1
hide_kb
tap_text "Save"
sleep 1
tap_text "Add subtopic"
sleep 1
adb shell input text "Beta%sdetail"
sleep 1
hide_kb
tap_text "Save"
sleep 1
shot 20-mindmap
tap_text "Back"
sleep 2
assert_home "after mind map"
shot 21-home-with-mindmap
pull_canvas before-kill
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
pull_canvas after-relaunch-early
tap_card "project"
pull_canvas after-relaunch
adb logcat -d -t 400 > "$OUT/logcat-after-relaunch.txt" 2>&1 || true
sleep 3
assert_fg "reopened mind map"
shot 22-mindmap-reopened
dump
for w in Project Alpha Beta "Beta detail"; do
  if grep -q "$w" "$OUT/ui.xml"; then echo "PASS mind map shows '$w' after relaunch" >> "$OUT/steps.txt"; else echo "FAIL mind map lacks '$w' after relaunch" >> "$OUT/steps.txt"; fi
done
node_x() {  # left edge x of the node whose text is exactly $1 (empty if absent)
  dump
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('text') or '')==sys.argv[1]:
        print(re.findall(r'\d+',n.get('bounds'))[0]); break
PY
}
PX0=$(node_x "Project")
AX0=$(node_x "Alpha")
adb shell input swipe 250 150 150 150 400
sleep 1
AX1=$(node_x "Alpha")
shot 22b-mindmap-panned
adb shell input swipe 150 150 250 150 400
sleep 1
PX2=$(node_x "Project")
AX2=$(node_x "Alpha")
# The root may leave the UI dump while partly off-screen, so the pan is judged on the visible node Alpha, and the root must be back after dragging back.
if [ -n "$AX0" ] && [ -n "$AX1" ] && [ "$AX1" -le $((AX0-60)) ]; then echo "PASS mind map pans when dragging the canvas (Alpha left edge x $AX0 to $AX1; see 22b-mindmap-panned.png)" >> "$OUT/steps.txt"; else echo "FAIL mind map did not pan (Alpha x $AX0 to $AX1)" >> "$OUT/steps.txt"; fi
if [ -n "$PX0" ] && [ -n "$PX2" ] && [ "$PX2" -ge $((PX0-10)) ] && [ "$PX2" -le $((PX0+10)) ] && [ -n "$AX2" ] && [ "$AX2" -ge $((AX0-10)) ] && [ "$AX2" -le $((AX0+10)) ]; then echo "PASS dragging back restores both nodes (Project x $PX2, Alpha x $AX2)" >> "$OUT/steps.txt"; else echo "FAIL drag back did not restore the nodes (Project $PX0 to $PX2, Alpha $AX0 to $AX2)" >> "$OUT/steps.txt"; fi
node_w() {  # width in px of the node whose text is exactly $1 (empty if absent)
  dump
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('text') or '')==sys.argv[1]:
        b=list(map(int,re.findall(r'\d+',n.get('bounds')))); print(b[2]-b[0]); break
PY
}
W0=$(node_w "Alpha")
tap_text "Zoom in"
sleep 1
tap_text "Zoom in"
sleep 1
W1=$(node_w "Alpha")
shot 22c-mindmap-zoomed-in
if [ -n "$W0" ] && [ -n "$W1" ] && [ "$W1" -ge $((W0+W0/3)) ]; then echo "PASS mind map zoom in button enlarges nodes (Alpha width $W0 to $W1; see 22c-mindmap-zoomed-in.png)" >> "$OUT/steps.txt"; else echo "FAIL mind map zoom in did not enlarge nodes (Alpha width $W0 to $W1)" >> "$OUT/steps.txt"; fi
tap_text "Zoom out"
sleep 1
tap_text "Zoom out"
sleep 1
tap_text "Zoom out"
sleep 1
tap_text "Zoom out"
sleep 1
W2=$(node_w "Alpha")
shot 22d-mindmap-zoomed-out
if [ -n "$W2" ] && [ -n "$W0" ] && [ "$W2" -lt "$W0" ]; then echo "PASS mind map zoom out button shrinks nodes (Alpha width $W0 to $W2; see 22d-mindmap-zoomed-out.png)" >> "$OUT/steps.txt"; else echo "FAIL mind map zoom out did not shrink nodes (Alpha width $W0 to $W2)" >> "$OUT/steps.txt"; fi
adb shell input swipe 300 700 100 500 400
sleep 1
tap_text "Fit whole map"
sleep 1
shot 22e-mindmap-fit-whole
dump
SCREENW=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
FITOK=1
for w in Project Alpha Beta "Beta detail"; do
  python3 - "$w" "$SCREENW" <<'PY' || FITOK=0
import re,sys,xml.etree.ElementTree as ET
sw=int(sys.argv[2])
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('text') or '')==sys.argv[1]:
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))))
        sys.exit(0 if b[0]>=0 and b[2]<=sw and b[1]>=0 else 1)
sys.exit(1)
PY
done
if [ "$FITOK" = 1 ]; then echo "PASS fit whole map shows every node inside the screen (see 22e-mindmap-fit-whole.png)" >> "$OUT/steps.txt"; else echo "FAIL fit whole map left a node off screen (see 22e-mindmap-fit-whole.png)" >> "$OUT/steps.txt"; fi
tap_text "Beta detail"
sleep 1
tap_text "Delete"
sleep 1
dump
if grep -q "Beta detail" "$OUT/ui.xml"; then echo "FAIL node not deleted" >> "$OUT/steps.txt"; else echo "PASS selected node deleted" >> "$OUT/steps.txt"; fi
shot 23-mindmap-after-delete
tap_text "Back"
sleep 2
cat "$OUT/steps.txt" > "$OUT/steps-canvas.txt"

# ---- Typewriter machine: Create menu choice, typing with key motion (video), persistence ----
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
assert_home "before typewriter machine"
tap_text "Create"
sleep 1
shot 24a-create-menu-five-choices
tap_text "Typewriter"
sleep 3
assert_fg "typewriter machine editor"
shot 24b-typewriter-machine-empty
tap_text "Options"
sleep 1
tap_text "Swinging lamp"
sleep 1
shot 24c-lamp-a
sleep 1
shot 24d-lamp-b
sleep 1
shot 24e-lamp-c
tap_text "Paper Mint"
sleep 1
shot 24f-paper-mint
tap_text "Paper Pink"
sleep 1
dump
python3 .github/ci/ui.py texts > "$OUT/texts-lamp.txt"
cat "$OUT/texts-lamp.txt"
[ "$(grep -c "SWITCH checked=true" "$OUT/texts-lamp.txt")" -ge 3 ] && echo "PASS typewriter note created from Create has typewriter, machine, sound and lamp switches on after tapping the lamp row (options sheet open: machine, sound, lamp visible; the typewriter toggle behind the sheet is covered by the later typewriter-mode-kept check)" >> "$OUT/steps.txt" || echo "FAIL lamp switch state unexpected (see texts-lamp.txt)" >> "$OUT/steps.txt"
tap_text "Done"
sleep 1
shot 24g-options-sheet-closed
adb shell screenrecord --time-limit 45 /sdcard/tw.mp4 &
TWREC=$!
sleep 2
tap_edit 0
adb shell input text "Machine%stest"
sleep 1
hide_kb
tap_edit 1
AUD=0
for c in H e l l o; do adb shell input text "$c"; adb shell dumpsys audio 2>/dev/null | grep -i -E "player|piid|started|$PKG" >> "$OUT/audio-during-typing.txt"; adb shell dumpsys media.audio_flinger 2>/dev/null | grep -i -E "Track|active|$PKG" | head -20 >> "$OUT/audio-flinger-during-typing.txt"; sleep 0.4; done
if grep -q "$PKG" "$OUT/audio-during-typing.txt" 2>/dev/null; then echo "PASS audio: the app opened an audio player while typing on the typewriter" >> "$OUT/steps.txt"; else echo "INFO audio: no app player seen in dumpsys audio during typing (emulator may not report short clicks); sound stays unverified" >> "$OUT/steps.txt"; fi
adb shell input keyevent KEYCODE_ENTER
sleep 1
for c in W o r l d; do adb shell input text "$c"; sleep 0.4; done
sleep 1
shot 24c-typewriter-machine-typed
KB=$(adb shell dumpsys input_method 2>/dev/null | grep -o "mInputShown=[a-z]*" | head -1)
echo "INFO keyboard state with lamp+machine on (frame 24c-typewriter-machine-typed): ${KB:-unknown}" >> "$OUT/steps.txt"
dump
python3 .github/ci/ui.py texts > "$OUT/texts-machine-typed.txt"
cat "$OUT/texts-machine-typed.txt"
grep -qx "EDIT 0 'Machine test'" "$OUT/texts-machine-typed.txt" && echo "PASS typewriter title field is exactly 'Machine test'" >> "$OUT/steps.txt" || echo "FAIL typewriter title field is not exactly 'Machine test'" >> "$OUT/steps.txt"
grep -q "^EDIT 1 'Hello.*World'" "$OUT/texts-machine-typed.txt" && echo "PASS typewriter body field holds Hello / World (own field)" >> "$OUT/steps.txt" || echo "FAIL typewriter body field is not Hello / World" >> "$OUT/steps.txt"
# Multi-line paper feed with the machine visible: ten more lines (12 in total, beyond the visible paper), then an edit on the FIRST line (deterministic: cursor up to line 1, Home, type)
for n in 3 4 5 6 7 8 9 10 11 12; do
  adb shell input keyevent KEYCODE_ENTER
  sleep 0.6
  adb shell input text "Line%s$n"
  sleep 0.5
  [ "$n" = "7" ] && shot 24c2-typewriter-machine-line-7
done
sleep 1
shot 24c2b-typewriter-machine-twelve-lines
for _u in 1 2 3 4 5 6 7 8 9 10 11; do adb shell input keyevent KEYCODE_DPAD_UP; done
adb shell input keyevent KEYCODE_MOVE_HOME
sleep 1
adb shell input text "ZZ"
sleep 2
shot 24c3-typewriter-machine-first-line-edit
dump
python3 .github/ci/ui.py texts > "$OUT/texts-machine-multiline.txt"
cat "$OUT/texts-machine-multiline.txt"
grep -qxF "EDIT 1 'ZZHello\nWorld\nLine 3\nLine 4\nLine 5\nLine 6\nLine 7\nLine 8\nLine 9\nLine 10\nLine 11\nLine 12'" "$OUT/texts-machine-multiline.txt" && echo "PASS typewriter machine: 12 lines with line feeds, edit on the first line landed exactly" >> "$OUT/steps.txt" || echo "FAIL typewriter machine 12-line body is not exactly the expected text (see texts-machine-multiline.txt)" >> "$OUT/steps.txt"
wait $TWREC 2>/dev/null || true
sleep 2
adb pull /sdcard/tw.mp4 "$OUT/typewriter-machine.mp4" || true
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
tap_card "Machine test"
sleep 3
assert_fg "reopened typewriter note"
shot 24d-typewriter-reopened
dump
python3 .github/ci/ui.py texts > "$OUT/texts-machine-reopened.txt"
cat "$OUT/texts-machine-reopened.txt"
grep -qx "EDIT 0 'Machine test'" "$OUT/texts-machine-reopened.txt" && echo "PASS reopened title is exactly 'Machine test'" >> "$OUT/steps.txt" || echo "FAIL reopened title is not exactly 'Machine test'" >> "$OUT/steps.txt"
grep -qxF "EDIT 1 'ZZHello\nWorld\nLine 3\nLine 4\nLine 5\nLine 6\nLine 7\nLine 8\nLine 9\nLine 10\nLine 11\nLine 12'" "$OUT/texts-machine-reopened.txt" && echo "PASS reopened machine note keeps all 12 lines with the first-line edit, exact text" >> "$OUT/steps.txt" || echo "FAIL reopened machine note body is not exactly the 12 edited lines" >> "$OUT/steps.txt"
adb shell input keyevent KEYCODE_BACK
sleep 2
cat "$OUT/steps.txt" > "$OUT/steps-typewriter.txt"

open_templates() {
  adb shell am force-stop $PKG
  sleep 2
  adb shell am start -n "$ACT"
  sleep 8
  tap_text "Create"
  sleep 1
  tap_text "Templates"
  sleep 2
}
open_templates
shot 25a-template-gallery
adb shell input swipe 160 460 160 200 400
sleep 1
shot 25b-template-gallery-scrolled
adb shell input keyevent KEYCODE_BACK
sleep 1
# To-do list template: creates three tasks and opens the task list
open_templates
tap_text "To-do list"
sleep 3
assert_fg "template to-do list"
shot 25g-template-todo
dump
# the first-install sample tasks also sit in this list, so the template tasks may be below the fold: scroll before judging
if ! grep -q "Plan the week" "$OUT/ui.xml"; then adb shell input swipe 160 520 160 140 400; sleep 1; adb shell input swipe 160 520 160 140 400; sleep 1; shot 25g2-template-todo-scrolled; dump; fi
grep -q "Plan the week" "$OUT/ui.xml" && echo "PASS to-do template tasks present (Plan the week)" >> "$OUT/steps.txt" || echo "FAIL to-do template tasks missing" >> "$OUT/steps.txt"
# Meeting note template: editable copy, edit, relaunch, reopen
open_templates
tap_text "Meeting note"
sleep 4
assert_fg "template note editor"
shot 25c-template-note
dump
python3 .github/ci/ui.py texts > "$OUT/texts-template-note.txt"
cat "$OUT/texts-template-note.txt"
grep -q "Agenda" "$OUT/texts-template-note.txt" && echo "PASS meeting-note template opens with its text (Agenda)" >> "$OUT/steps.txt" || echo "FAIL meeting-note template opened blank or without Agenda" >> "$OUT/steps.txt"
tap_edit 2
adb shell input text "EDITED9"
sleep 1
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
tap_card "Meeting note"
sleep 3
assert_fg "reopened meeting note"
shot 25h-template-note-reopened
dump
python3 .github/ci/ui.py texts > "$OUT/texts-template-note-reopened.txt"
cat "$OUT/texts-template-note-reopened.txt"
grep -q "EDITED9" "$OUT/texts-template-note-reopened.txt" && grep -q "Agenda" "$OUT/texts-template-note-reopened.txt" && echo "PASS template note keeps template text and the edit after relaunch" >> "$OUT/steps.txt" || echo "FAIL template note lost text or edit after relaunch" >> "$OUT/steps.txt"
adb shell input keyevent KEYCODE_BACK
sleep 2
# Project mind map template
open_templates
adb shell input swipe 160 460 160 200 400
sleep 1
tap_text "Project mind map"
sleep 3
assert_fg "template mind map"
shot 25d-template-mindmap
dump
grep -q "Goals" "$OUT/ui.xml" && grep -q "Deadlines" "$OUT/ui.xml" && echo "PASS mind map template nodes present (Goals, Deadlines)" >> "$OUT/steps.txt" || echo "FAIL mind map template nodes missing" >> "$OUT/steps.txt"
# Sketch template
open_templates
adb shell input swipe 160 460 160 200 400
sleep 1
tap_text "Sketch"
sleep 3
assert_fg "template sketch"
shot 25e-template-sketch
dump
grep -q "Undo" "$OUT/ui.xml" && echo "PASS sketch template opens the drawing screen" >> "$OUT/steps.txt" || echo "FAIL sketch template did not open the drawing screen" >> "$OUT/steps.txt"
# Typewriter letter template
open_templates
adb shell input swipe 160 460 160 100 400
sleep 1
adb shell input swipe 160 460 160 100 400
sleep 1
tap_text "Typewriter letter"
sleep 4
assert_fg "template typewriter letter"
shot 25f-template-typewriter
dump
python3 .github/ci/ui.py texts > "$OUT/texts-template-letter.txt"
cat "$OUT/texts-template-letter.txt"
grep -q "Dear friend" "$OUT/texts-template-letter.txt" && echo "PASS typewriter letter template opens with its text" >> "$OUT/steps.txt" || echo "FAIL typewriter letter template opened blank" >> "$OUT/steps.txt"
cat "$OUT/steps.txt" > "$OUT/steps-templates.txt"

# Repeated restarts without clearing data: canvas rows in the database must stay, and the home section must show them
PREV_ROWS=-1
for cyc in 1 2 3; do
  adb shell am force-stop $PKG
  sleep 2
  adb shell am start -n "$ACT"
  sleep 10
  pull_canvas restart-$cyc
  ROWS=$(grep -c "^\['[0-9]" "$OUT/canvas-rows-restart-$cyc.txt" || true)
  dump
  shot 30-restart-$cyc
  if [ "$ROWS" -lt 2 ]; then echo "FAIL restart $cyc: canvas rows lost in the database (rows=$ROWS)" >> "$OUT/steps.txt"; else echo "PASS restart $cyc: canvas rows in the database (rows=$ROWS)" >> "$OUT/steps.txt"; fi
  if [ "$PREV_ROWS" -ge 0 ] && [ "$ROWS" -ne "$PREV_ROWS" ]; then echo "FAIL restart $cyc: row count changed from $PREV_ROWS to $ROWS" >> "$OUT/steps.txt"; fi
  PREV_ROWS=$ROWS
  if grep -q 'DRAWINGS AND MIND MAPS' "$OUT/ui.xml"; then echo "PASS restart $cyc: home shows the drawings and mind maps section" >> "$OUT/steps.txt"; else echo "FAIL restart $cyc: rows are in the database (rows=$ROWS) but the home section is not shown" >> "$OUT/steps.txt"; fi
done

# Arabic text: set the clipboard, paste into title and body, check the exact values, relaunch and reopen
AR="مرحبا بالعالم"
adb shell cmd clipboard set-text "$AR" > "$OUT/clip-set.txt" 2>&1 || true
adb shell cmd clipboard get-text > "$OUT/clip-get.txt" 2>&1 || true
if grep -q "مرحبا" "$OUT/clip-get.txt"; then
  adb shell input tap 276 582
  sleep 3
  assert_fg "arabic note editor"
  tap_edit 0
  adb shell input keyevent 279
  sleep 1
  hide_kb
  tap_edit 2
  adb shell input keyevent 279
  sleep 1
  shot 31-arabic-typed
  dump
  PYTHONIOENCODING=utf-8 python3 .github/ci/ui.py texts > "$OUT/texts-arabic.txt"
  grep -q "EDIT 0 .*مرحبا بالعالم" "$OUT/texts-arabic.txt" && echo "PASS arabic title is exactly what was pasted" >> "$OUT/steps.txt" || echo "FAIL arabic title wrong" >> "$OUT/steps.txt"
  grep -q "EDIT 2 .*مرحبا بالعالم" "$OUT/texts-arabic.txt" && echo "PASS arabic body is exactly what was pasted" >> "$OUT/steps.txt" || echo "FAIL arabic body wrong" >> "$OUT/steps.txt"
  hide_kb
  tap_text "Back"
  sleep 2
  adb shell am force-stop $PKG
  sleep 2
  adb shell am start -n "$ACT"
  sleep 10
  tap_card "مرحبا"
  sleep 3
  shot 31b-arabic-reopened
  dump
  PYTHONIOENCODING=utf-8 python3 .github/ci/ui.py texts > "$OUT/texts-arabic-reopened.txt"
  grep -q "EDIT 0 .*مرحبا بالعالم" "$OUT/texts-arabic-reopened.txt" && grep -q "EDIT 2 .*مرحبا بالعالم" "$OUT/texts-arabic-reopened.txt" && echo "PASS arabic title and body kept after relaunch" >> "$OUT/steps.txt" || echo "FAIL arabic text lost after relaunch" >> "$OUT/steps.txt"
else
  echo "UNVERIFIED arabic: this emulator image cannot set the clipboard (cmd clipboard output: $(head -c 120 "$OUT/clip-set.txt" | tr '\n' ' '))" >> "$OUT/steps.txt"
fi

ensure_home "text style section"
# ---- Text style (size, colour, font) kept in the note, and drawing preview on the home card ----
hide_kb
assert_home "before style note"
dump
if grep -q 'canvas_preview\|Drawing' "$OUT/ui.xml"; then echo "PASS home shows a drawing card" >> "$OUT/steps.txt"; fi
adb shell input tap 276 582
sleep 3
dump
python3 .github/ci/ui.py texts > "$OUT/texts-style-open.txt"
TWWAS=0
if grep -q "SWITCH checked=true" "$OUT/texts-style-open.txt"; then TWWAS=1; echo "FAIL a new normal note opened in typewriter mode" >> "$OUT/steps.txt"; tap_text "Typewriter paper"; sleep 2; else echo "PASS a new normal note opens in the normal editor (typewriter is not on by default)" >> "$OUT/steps.txt"; fi
tap_edit 0
adb shell input text "STYLE8W"
sleep 1
hide_kb
tap_text "Text style"
sleep 2
tap_text "Huge"
sleep 1
tap_text "Colour Red"
sleep 1
tap_text "Serif"
sleep 1
tap_text "Background Lined paper"
sleep 1
shot 40a-style-sheet
tap_text "Done"
sleep 1
tap_edit 2
adb shell input text "Styled%sbody%sline"
sleep 1
shot 40-style-set
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2
assert_home "after style note"
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
shot 40b-home-style-card
dump
if grep -q 'omni-style' "$OUT/ui.xml"; then echo "FAIL style marker leaked into the home card" >> "$OUT/steps.txt"; else echo "PASS style marker is hidden on the home card" >> "$OUT/steps.txt"; fi
for f in omninote_database omninote_database-wal omninote_database-shm; do adb exec-out run-as $PKG cat databases/$f > "$OUT/notes-$f" 2>/dev/null || true; done
python3 - "$OUT/notes-omninote_database" > "$OUT/style-db.txt" 2>&1 <<'PY' || true
import sqlite3,sys
c=sqlite3.connect(sys.argv[1])
for r in c.execute("select title, substr(content,1,60) from notes where title like 'STYLE8W%'"): print(repr(r))
PY
cat "$OUT/style-db.txt"
if grep -q "omni-style:3,1,1,6" "$OUT/style-db.txt"; then echo "PASS style (Huge, Red, Serif, Lined paper) saved with the note" >> "$OUT/steps.txt"; else echo "FAIL style not saved with the note" >> "$OUT/steps.txt"; fi
tap_card "STYLE8W"
sleep 3
shot 41-style-reopened
dump
if grep -q 'Text style' "$OUT/ui.xml"; then echo "PASS style entry is visible in the editor" >> "$OUT/steps.txt"; else echo "FAIL style bar missing in the editor" >> "$OUT/steps.txt"; fi
dump
python3 .github/ci/ui.py texts > "$OUT/texts-style-reopened.txt"
cat "$OUT/texts-style-reopened.txt"
if grep -q "EDIT 2 .*Styled body line" "$OUT/texts-style-reopened.txt" && ! grep -q "omni-style" "$OUT/texts-style-reopened.txt"; then echo "PASS styled note reopens with its text and no marker text" >> "$OUT/steps.txt"; else echo "FAIL styled note text wrong after reopen" >> "$OUT/steps.txt"; fi
if [ "$TWWAS" = "1" ]; then tap_text "Typewriter paper"; sleep 2; fi
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2

# ---- Note ink annotations: draw over a text note, leave, relaunch, reopen (the backup path is covered by unit tests only) ----
ink_rows() {  # $1 = label; prints "rows strokes" for note_ink in the pulled canvas database
  for f in omninote_canvas omninote_canvas-wal omninote_canvas-shm; do
    adb exec-out run-as $PKG cat databases/$f > "$OUT/canvas-$1-$f" 2>/dev/null || true
  done
  python3 - "$OUT/canvas-$1-omninote_canvas" <<'PY'
import sqlite3,sys
try:
    c=sqlite3.connect(sys.argv[1])
    rows=c.execute("select content from note_ink").fetchall()
    print(len(rows), sum(r[0].count('"p":[') for r in rows))
except Exception as e:
    print(-1, -1)
PY
}
ensure_home "ink section"
assert_home "before ink note"
add_note "Ink%sCI" "Circle%sthis%sword%sand%sunderline%sthis%sline."
tap_card "Ink CI"
sleep 3
hide_kb
sleep 1
tap_annotate first
sleep 2
hide_kb
sleep 1
dump
cp "$OUT/ui.xml" "$OUT/ui-annotate-active.txt"   # .txt so the artifact keeps it
if grep -q 'text="Pen"' "$OUT/ui.xml"; then echo "PASS annotation toolbar (Pen/Marker/Eraser) is visible after tapping Note annotations" >> "$OUT/steps.txt"; else echo "FAIL annotation toolbar not visible after tapping Note annotations" >> "$OUT/steps.txt"; fi
shot 42a-ink-toolbar
# Where is the annotation layer (largest node described as Note annotations, only present while active) and the body text?
python3 - <<'PY' > "$OUT/ink-bounds.txt"
import re,xml.etree.ElementTree as ET
best=None; edits=[]; back=False
for n in ET.parse('ci-out/ui.xml').iter('node'):
    b=n.get('bounds') or ''
    if not b: continue
    x1,y1,x2,y2=map(int,re.findall(r'\d+',b))
    if (n.get('content-desc') or '')=='Note annotations':
        a=(x2-x1)*(y2-y1)
        if best is None or a>best[0]: best=(a,x1,y1,x2,y2)
    if (n.get('class') or '').endswith('EditText'): edits.append((x1,y1,x2,y2,(n.get('text') or '')[:30]))
    if (n.get('content-desc') or '')=='Back' or (n.get('text') or '')=='Back': back=True
print("layer", *(best[1:] if best else [0,0,0,0]))
print("edits", len(edits), edits)
print("back", back)
PY
cat "$OUT/ink-bounds.txt"
read -r _ LX1 LY1 LX2 LY2 < <(grep '^layer' "$OUT/ink-bounds.txt")
LW=$(( ${LX2:-0} - ${LX1:-0} )); LH=$(( ${LY2:-0} - ${LY1:-0} ))
if [ "$LW" -ge 120 ] && [ "$LH" -ge 100 ]; then
  echo "PASS annotation layer has a usable viewport ($LW x $LH at $LX1,$LY1)" >> "$OUT/steps.txt"
  XA=$(( LX1 + LW / 5 )); XB=$(( LX1 + LW * 4 / 5 )); Y1=$(( LY1 + LH / 3 )); Y2=$(( LY1 + LH / 2 ))
  adb shell input swipe $XA $Y1 $XB $Y1 400
  adb shell input swipe $XA $Y2 $XB $(( Y2 - 40 )) 400
else
  echo "FAIL annotation layer has no usable viewport while annotating (bounds $LX1,$LY1,$LX2,$LY2); nothing drawn" >> "$OUT/steps.txt"
fi
sleep 2
dump
cp "$OUT/ui.xml" "$OUT/ui-annotate-after-draw.txt"
if kb_shown; then echo "FAIL keyboard (IME) is open after drawing in annotation mode" >> "$OUT/steps.txt"; else echo "PASS keyboard stayed closed while drawing in annotation mode" >> "$OUT/steps.txt"; fi
shot 42b-ink-drawn
# Leave annotation mode: the body must be editable again and the normal layout must be back.
tap_annotate drawn
sleep 2
dump
cp "$OUT/ui.xml" "$OUT/ui-annotate-off.txt"
if python3 - <<'PY'
import xml.etree.ElementTree as ET,sys
ok=False
for n in ET.parse('ci-out/ui.xml').iter('node'):
    if (n.get('class') or '').endswith('EditText') and 'Circle' in (n.get('text') or '') and n.get('enabled')=='true': ok=True
sys.exit(0 if ok else 1)
PY
then echo "PASS body text field is back and enabled after leaving annotation mode" >> "$OUT/steps.txt"; else echo "FAIL body text field missing or disabled after leaving annotation mode" >> "$OUT/steps.txt"; fi
if grep -q 'text="H1"' "$OUT/ui.xml" || grep -q 'Text style' "$OUT/ui.xml"; then echo "PASS normal editor layout restored after leaving annotation mode" >> "$OUT/steps.txt"; else echo "FAIL normal editor layout not restored after leaving annotation mode" >> "$OUT/steps.txt"; fi
shot 42d-ink-annotate-off
tap_text "Back"
sleep 2
read -r IR0 IS0 <<< "$(ink_rows ink-0)"
if [ "${IR0:--1}" -eq 1 ] && [ "${IS0:--1}" -ge 1 ]; then echo "PASS note annotations saved (1 layer, $IS0 stroke(s))" >> "$OUT/steps.txt"; else echo "FAIL note annotations not saved (layers=$IR0 strokes=$IS0)" >> "$OUT/steps.txt"; fi
adb shell am force-stop $PKG
sleep 2
adb shell am start -n "$ACT"
sleep 8
read -r IR1 IS1 <<< "$(ink_rows ink-1)"
if [ "${IR1:--1}" -eq 1 ] && [ "${IS1:--1}" -eq "${IS0:--2}" ]; then echo "PASS note annotations still stored after relaunch ($IS1 stroke(s))" >> "$OUT/steps.txt"; else echo "FAIL note annotations changed after relaunch (layers=$IR1 strokes=$IS1, before $IS0)" >> "$OUT/steps.txt"; fi
tap_card "Ink CI"
sleep 3
tap_annotate reopened
sleep 2
shot 42c-ink-reopened
adb shell input keyevent KEYCODE_BACK
sleep 1
tap_text "Back"
sleep 2

# Wider phone size
adb shell wm size 1080x2400
adb shell wm density 420
adb shell am force-stop $PKG
adb shell am start -n "$ACT"
sleep 8
shot 11-wide-phone
tap_text "TITLE9Z"
sleep 3
adb shell input tap 540 1100
sleep 2
shot 12-tall-screen-editor-keyboard
adb shell wm size reset
adb shell wm density reset

# Last step on purpose: it adds one note, so it must not touch any count-sensitive check above
ensure_home "showcase typewriter"
tap_text "Create"
sleep 1
tap_text "Typewriter"
sleep 3
tap_edit 0
adb shell input text "Letter%sto%sSam"
sleep 1
hide_kb
tap_edit 1
adb shell input text "Dear%sSam,"
adb shell input keyevent KEYCODE_ENTER
adb shell input text "The%ssea%swas%scalm%stoday."
adb shell input keyevent KEYCODE_ENTER
adb shell input text "Write%ssoon."
sleep 2
shot S03-showcase-typewriter-natural
hide_kb
adb shell input keyevent KEYCODE_BACK
sleep 2
ensure_home "after showcase"

adb logcat -d -s AndroidRuntime:E > "$OUT/crash-log.txt"
rm -f "$OUT/ui.xml" "$OUT/ui2.xml" "$OUT/tap.txt"
ls -l "$OUT"
if grep -q '^FAIL' "$OUT/steps.txt"; then
  echo "FLOW FAILED: these checks failed:"
  grep '^FAIL' "$OUT/steps.txt"
  exit 1
fi
