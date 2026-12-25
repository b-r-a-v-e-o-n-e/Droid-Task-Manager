#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
command -v adb >/dev/null || { echo 'Install Android platform-tools (adb).'; exit 1; }
apk=${1:-app/build/outputs/apk/debug/app-debug.apk}
[[ -f "$apk" ]] || { echo "APK not found: $apk"; exit 1; }
adb install -r "$apk"
