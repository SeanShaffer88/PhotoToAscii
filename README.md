# Photo to ASCII

An offline Android app that turns a local photo into a character grid. Its
six-second reveal replaces the original image from left to right, then down to
the next line, as if the image were being typed. Skip finishes immediately and
Replay starts again from the original. Pace choices are 6, 10 and 16 seconds.

## Features

- Local Android document-picker import; no account or upload.
- Density from 20 to 200 requested columns, bounded to 200 rows.
- Five curated ASCII ramps and a custom printable-ASCII ramp.
- Brightness, contrast, gamma, inversion and center-square crop.
- Adjustable shadow recovery and optional dithering for smoother shading.
- **Adjust → Recover detail** selects finer characters and neutral tone controls
  to restore shading after overly dark manual adjustments.
- Hold-to-compare with the original photo; click toggles for accessibility.
- Copy raw text, save text or PNG, and share through Android's chooser.
- Final PNG uses the terminal's cell geometry, with a 1600-pixel maximum long edge.

Changes preview the final result immediately; Replay runs the typing reveal.
The app keeps one bounded source copy and settings privately for restart.
Uninstall removes private app data; user-saved exports remain. Shared PNG cache
is bounded to eight files. The app requests no camera, network or broad storage
permission. It does not provide live camera, video conversion or subject cutout.

## Build

Android 9 / API 28 is the declared minimum. The current debug build was tested
on an Android 17 emulator; older devices and physical-phone performance have
not been qualified. This is a prototype, not a store release.

Requirements: JDK 17 or 21, Android SDK platform 36 and the Gradle wrapper.
Set your SDK path with Android Studio's local.properties or ANDROID_HOME.

Windows:

    .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug

Linux/macOS:

    ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug

Output: app/build/outputs/apk/debug/app-debug.apk. It is debug-signed.
Build tools/dependencies may need downloading; photo conversion is fully offline.

To install on a deliberately selected device:

    adb -s YOUR_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
    adb -s YOUR_SERIAL shell am start -n com.seanshaffer.phototoascii/.MainActivity

## Test

See [testing instructions](docs/TESTING.md) and the
[V0.5 validation summary](docs/VALIDATION.md). Eighteen instrumented tests cover
tone mapping, shadow retention, dithering, settings, export geometry, URI scope,
comparison, typing order, clipboard and completion.

Prepare the optional test photo assets before running the full device suite:

    python tools/prepare_fixtures.py

Then install the test APK, select a photo in the app once, and run the suite as
described in docs/TESTING.md. Test photos are fetched from a pinned upstream
source with SHA-256 verification; they are excluded from Git and the production
APK. User recordings, local validation media and SDK paths are also excluded.
