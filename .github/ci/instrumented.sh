#!/usr/bin/env bash
# Runs the instrumented tests, then collects evidence. Exit code is the gradle exit code, never lost.
gradle --no-daemon :app:connectedDebugAndroidTest
RC=$?
mkdir -p ci-out-instr
adb shell ls -laR /sdcard/Android/media/ > ci-out-instr/media-dir-listing.txt 2>&1 || true
adb pull /sdcard/Android/media/com.aistudio.omninote.hqbwr.exp/additional_test_output ci-out-instr/device-additional/ || true
adb pull /sdcard/Android/media/com.aistudio.omninote.hqbwr.exp.test/additional_test_output ci-out-instr/device-additional-test/ || true
# gradle's own pull lands outside the uploaded paths, so copy PNGs where the artifact upload looks.
mkdir -p ci-out-instr/pngs
find app/build/outputs -name '*.png' -exec cp -n {} ci-out-instr/pngs/ \; 2>/dev/null || true
adb logcat -d -t 1500 > ci-out-instr/logcat-tail.txt || true
adb logcat -d -s FontsTest:I > ci-out-instr/fonts-test-log.txt 2>&1 || true
echo "PNG files staged for the artifact (ci-out-instr): $(find ci-out-instr -name '*.png' 2>/dev/null | wc -l)"
find ci-out-instr -name '*.png' 2>/dev/null | head -50
python3 - <<'PY'
import glob, xml.etree.ElementTree as ET
for p in sorted(glob.glob('app/build/outputs/androidTest-results/**/*.xml', recursive=True)):
    for tc in ET.parse(p).getroot().iter('testcase'):
        st = 'FAIL' if tc.find('failure') is not None or tc.find('error') is not None else ('SKIP' if tc.find('skipped') is not None else 'PASS')
        print('TESTCASE', st, tc.get('classname'), tc.get('name'))
PY
exit $RC
