#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -z "${ANDROID_SERIAL:-}" ]]; then
  echo 'Set ANDROID_SERIAL to the intended phone from adb devices -l.' >&2
  exit 1
fi
adb -s "$ANDROID_SERIAL" install --no-incremental -r dist/peqdb-live.apk
adb -s "$ANDROID_SERIAL" shell pm grant app.peqdblive android.permission.DUMP
adb -s "$ANDROID_SERIAL" shell pm grant app.peqdblive android.permission.POST_NOTIFICATIONS
adb -s "$ANDROID_SERIAL" shell am start -n app.peqdblive/.MainActivity
