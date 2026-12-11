# Device testing

Always choose a device serial explicitly. Do not clear application data to make
tests pass. The app's cached photo is a precondition for activity flow tests.

1. Run python tools/prepare_fixtures.py. This verifies/downloads the two public
   scikit-image v0.24.0 sample files and copies them into androidTest assets.
2. Build both APKs:

       .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug

3. Install on your selected device:

       adb -s YOUR_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
       adb -s YOUR_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

4. Open the launcher entry and choose a local photo with Android's picker. The
   optional fixtures can be pushed into Downloads first:

       adb -s YOUR_SERIAL push fixtures/portrait.png /sdcard/Download/portrait.png
       adb -s YOUR_SERIAL push fixtures/clutter.png /sdcard/Download/clutter.png
       adb -s YOUR_SERIAL shell am start -n com.seanshaffer.phototoascii/.MainActivity

5. Run the instrumented suite:

       adb -s YOUR_SERIAL shell am instrument -w com.seanshaffer.phototoascii.test/android.test.InstrumentationTestRunner

The final output must say OK (18 tests); command exit status alone is insufficient.
Flow tests retain the original render settings after changing them temporarily.

Manual checks: choose both fixtures, Replay to completion, Skip during a row,
adjust rendering, hold/release/cancel comparison, save both formats with Android's
document picker, inspect saved text spacing and PNG padding, open both share
choosers, background/resume, and restart with the last photo retained. Check
physical-device smoothness and accessibility independently from emulator results.

The optional snapshotCachedPhoto test-runner argument writes diagnostic PNGs
into the selected app's private cache. Do not use it on personal media unless
you intend to create those local diagnostic copies.

## Fixture sources

The preparation script uses immutable file hashes for these upstream tag URLs:

- https://raw.githubusercontent.com/scikit-image/scikit-image/v0.24.0/skimage/data/astronaut.png
- https://raw.githubusercontent.com/scikit-image/scikit-image/v0.24.0/skimage/data/coffee.png

See the [upstream data directory](https://github.com/scikit-image/scikit-image/tree/v0.24.0/skimage/data)
for original dataset documentation and attribution. These inputs are not stored
in this repository or bundled in the production app. The Android test APK
includes them only after explicit fixture preparation.
