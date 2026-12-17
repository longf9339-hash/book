#!/usr/bin/env bash
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w io.leafbooks.reader.test/io.leafbooks.reader.PaginationInstrument | tee /tmp/leafbooks-pagination.txt
if ! grep -F LEAFBOOKS_PAGINATION_PASS /tmp/leafbooks-pagination.txt || grep -F LEAFBOOKS_PAGINATION_FAIL /tmp/leafbooks-pagination.txt; then
  adb logcat -d -b crash
  exit 1
fi
