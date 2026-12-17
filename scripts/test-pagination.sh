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
adb logcat -d -s LeafBooksTest:I '*:S' | grep -F REAL_READER_DENSITY_PASS
mkdir -p screenshots
adb exec-out run-as io.leafbooks.reader cat files/pagination-screen.png > screenshots/pagination-screen.png
test -s screenshots/pagination-screen.png
adb logcat -d -s LeafBooksTest:I '*:S' | grep -F REAL_EPUB3_PASS
adb exec-out run-as io.leafbooks.reader cat files/epub-screen.png > screenshots/epub-screen.png
test -s screenshots/epub-screen.png
adb logcat -d -s LeafBooksTest:I '*:S' | grep -F DISCLAIMER_UI_PASS
