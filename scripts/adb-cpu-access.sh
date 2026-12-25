#!/usr/bin/env bash
# Grant or revoke the development-only diagnostic permission on a connected device.
set -euo pipefail
command -v adb >/dev/null || { echo 'Install Android platform-tools (adb) first.' >&2; exit 1; }
case "${1:-}" in
  grant|revoke) operation=$1 ;;
  *) echo "Usage: $0 grant|revoke" >&2; exit 2 ;;
esac
adb shell pm "$operation" org.widelogic.droidtask android.permission.DUMP
if [[ "$operation" == grant ]]; then
  echo 'Open Droid Task Manager > Settings > CPU access > ADB diagnostics.'
else
  echo 'Diagnostic permission revoked. Select Standard in the app.'
fi
