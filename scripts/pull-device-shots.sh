#!/usr/bin/env bash
# Copies the screenshots the instrumented tests leave on the device, so a failing flow
# can be looked at rather than guessed about (PW-063). The tests copy them to
# /data/local/tmp because Gradle uninstalls the app, and its files, when the run ends.
set -uo pipefail

package="com.pagewise.app"
out="device-shots"
mkdir -p "$out"

names=$(adb shell "ls /data/local/tmp" 2>/dev/null | tr -d '\r' | grep -E '\.png$' || true)
for name in $names; do
  if adb pull "/data/local/tmp/$name" "$out/$name" >/dev/null 2>&1; then
    echo "collected $name"
  else
    echo "could not pull $name"
  fi
done

if ! ls "$out"/*.png >/dev/null 2>&1; then
  echo "nothing in /data/local/tmp, trying the app's own directory"
  for name in $(adb shell "run-as $package ls files/shots" 2>/dev/null | tr -d '\r' | grep -E '\.png$' || true); do
    adb exec-out "run-as $package cat files/shots/$name" > "$out/$name" 2>/dev/null || rm -f "$out/$name"
  done
fi

ls -l "$out" || true
