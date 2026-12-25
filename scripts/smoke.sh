#!/usr/bin/env bash
set -euo pipefail
apk=${1:?APK required}
mkdir -p smoke-output
pkg=org.widelogic.droidtask
adb install -r "$apk"
adb logcat -c
adb shell am start -W -n "$pkg/.MainActivity" | tee smoke-output/launch.txt
sleep 8
adb logcat -d -s AndroidRuntime:E > smoke-output/android-runtime.txt
adb exec-out screencap -p > smoke-output/overview.png
adb shell pidof "$pkg" | grep -Eq '[0-9]+'
if grep -F "Process: $pkg," smoke-output/android-runtime.txt; then exit 1; fi
adb shell uiautomator dump /sdcard/droidtask-window.xml >/dev/null
adb pull /sdcard/droidtask-window.xml smoke-output/window.xml >/dev/null
python3 - <<'PY'
import xml.etree.ElementTree as ET
root=ET.parse('smoke-output/window.xml')
texts=[n.get('text','') for n in root.iter('node')]
assert 'Droid Task Manager' in texts, texts
assert 'Overview' in texts, texts
assert 'CPU LOAD' in texts, texts
assert 'MEMORY' in texts, texts
assert not any('Sampling error:' in t for t in texts), texts
print('PASS: launched dashboard and collected first sample')
PY
