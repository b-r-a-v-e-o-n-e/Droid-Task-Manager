#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
command -v gradle >/dev/null || { echo 'Install Gradle 8.9 and JDK 17 first (or use GitHub Actions).'; exit 1; }
[[ -n "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" || -f local.properties ]] || { echo 'Set ANDROID_HOME to an Android SDK with platform 35.'; exit 1; }
bash scripts/test.sh
gradle --no-daemon :app:assembleDebug :app:lintDebug
printf '\nAPK: %s/app/build/outputs/apk/debug/app-debug.apk\n' "$PWD"
