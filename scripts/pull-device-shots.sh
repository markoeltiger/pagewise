#!/usr/bin/env bash
# Copies the screenshots the instrumented tests leave in the app's files dir off the
# emulator, so a failing flow can be looked at rather than guessed about (PW-063).
set -uo pipefail

package="com.pagewise.app"
out="device-shots"
mkdir -p "$out"

files=$(adb shell "run-as $package ls files/shots" 2>/dev/null | tr -d '\r' | grep -E '\.png$' || true)
if [ -z "$files" ]; then
  echo "no device screenshots to collect"
  exit 0
fi

for name in $files; do
  if adb exec-out "run-as $package cat files/shots/$name" > "$out/$name" 2>/dev/null; then
    echo "collected $out/$name"
  else
    echo "could not collect $name"
    rm -f "$out/$name"
  fi
done
ls -l "$out" || true
