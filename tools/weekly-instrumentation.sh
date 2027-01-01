#!/usr/bin/env bash
# Runs the instrumentation tests the weekly workflow runs, on the emulator that is already up,
# then copies the screenshots the tests wrote to the device into ./screenshots.
#
#   tools/weekly-instrumentation.sh [true|false]     # true: draw the screenshots again, not compare
#   ONLY_CLASS=<test class> tools/weekly-instrumentation.sh   # run that one class (the pull request picture check)
#
# The tests' exit status is the script's, so a failure still fails the job after the copy.
#
# Two tests are left out because they are run by hand: one needs a person in the system document picker,
# and one needs a plugin pushed to the device first. Each fails on purpose when its set-up is missing.
set -u
update="${1:-false}"
skip=io.github.pintofi.beanbook.app.SafExportTest,io.github.pintofi.beanbook.app.ZakatExtensionTest
# One class instead of the suite, when ONLY_CLASS is set. The skipped three are then not in play.
if [ -n "${ONLY_CLASS:-}" ]; then select="class=$ONLY_CLASS"; else select="notClass=$skip"; fi

adb shell rm -rf /sdcard/Download/beanbook-screenshots

run_tests() {  # $1: the selection, as a test runner argument value pair name=value
  ./gradlew :app:connectedExpertDebugAndroidTest \
    -Pbeancount.wheelDir="${BCA_WHEEL_DIR:?}" \
    -Pandroid.testInstrumentationRunnerArguments.updateScreenshots="$update" \
    -Pandroid.testInstrumentationRunnerArguments."$1"
}

results=app/build/outputs/androidTest-results
run_tests "$select"
status=$?

# A test that fails once on a shared CI emulator and passes alone is a flake, not a regression. The
# failed tests, and only those, run once more; one that fails again fails the job. Picture differences
# are exact comparisons, so they are never run again, and a run that failed without a failed test
# (the build, the emulator) is not retried here either.
if [ "$status" -ne 0 ] && [ "$update" != "true" ]; then
  failed=$(python3 tools/failed-tests.py "$results" --skip ScreenshotTest) || failed=""
  if [ -n "$failed" ]; then
    echo "::warning::Running these failed tests once more: $failed"
    pictures=$(python3 tools/failed-tests.py "$results" --only ScreenshotTest)
    # The second run writes over the first run's results, which say how the flake failed.
    mkdir -p screenshots/first-run
    cp -r "$results" app/build/reports/androidTests screenshots/first-run/ || true
    run_tests "class=$failed"
    status=$?
    # A picture that differed still fails the job, whatever the second run says.
    if [ -n "$pictures" ]; then status=1; fi
    if [ "$status" -eq 0 ]; then echo "::warning::Passed on the second run, so these were flakes: $failed"; fi
  fi
fi

mkdir -p screenshots
adb pull /sdcard/Download/beanbook-screenshots/. screenshots/ || true
exit "$status"
