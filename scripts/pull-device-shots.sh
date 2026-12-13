#!/usr/bin/env bash
# Copies the screenshots the instrumented tests leave on the device, so a failing flow
# can be looked at rather than guessed about (PW-063).
set -uo pipefail

package="com.pagewise.app"
out="device-shots"
mkdir -p "$out"

external="/sdcard/Android/data/$package/files/shots"
if adb shell "ls $external" >/dev/null 2>&1; then
  echo "pulling $external"
  adb pull "$external/." "$out/" 2>&1 | tail -2 || true
else
  echo "no external shots directory at $external"
fi

if ! ls "$out"/*.png >/dev/null 2>&1; then
  echo "falling back to the internal directory"
  adb shell "run-as $package ls files" 2>&1 | head -5 || true
  for name in $(adb shell "run-as $package ls files" 2>/dev/null | tr -d '\r' | grep -E '\.png$' || true); do
    adb exec-out "run-as $package cat files/$name" > "$out/$name" 2>/dev/null || rm -f "$out/$name"
  done
fi

ls -l "$out" || true
