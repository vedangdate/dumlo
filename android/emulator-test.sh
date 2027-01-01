#!/bin/bash
# Installs the test build on the running emulator, runs the tests there and collects the pictures they take.
set -x; mkdir -p shots
find built -name "*.apk"
adb install -r "$(find built -name "*x86_64-debug.apk")" && adb install -r "$(find built -name "*androidTest.apk")" || exit 1
adb logcat -c
adb shell am instrument -w app.dumlo.test.test/androidx.test.runner.AndroidJUnitRunner | tee shots/result.txt
adb logcat -d > shots/log.txt
adb exec-out run-as app.dumlo.test tar c -C /data/data/app.dumlo.test/files shots | tar x
# The key used in the tests must not turn up in the log
if grep -q "sk-ant-" shots/log.txt; then echo "A key reached the log"; exit 1; fi
grep -q "^OK (" shots/result.txt
