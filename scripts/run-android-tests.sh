#!/usr/bin/env bash
# Runs the instrumented reader flows on the emulator and keeps the device screenshots.
# This lives in a script because the emulator runner executes each line of its `script`
# input separately, so a failure status would not survive from one line to the next and
# a red test suite would report a green job (PW-063).
set -uo pipefail

adb shell wm dismiss-keyguard || true
adb shell input keyevent KEYCODE_WAKEUP || true

status=0
./gradlew :composeApp:connectedDebugAndroidTest --stacktrace || status=$?

bash scripts/pull-device-shots.sh || true

exit "$status"
