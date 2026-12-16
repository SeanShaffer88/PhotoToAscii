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

## Architecture

```
Document picker (ACTION_OPEN_DOCUMENT)
  → ImageDecoder (software bitmap, capped at 1600 px long edge)
  → private copy at getFilesDir()/source.png
  → AsciiEngine + AsciiCore
      • crop + scaled Bitmap → single getPixels() read
      • luminance + log-toe shadow curve + optional 5×5 edge-aware detail pass
        (pre-tone buffers cached across tone/ramp/dither slider edits)
      • contrast, brightness, gamma (skipped when 1.0), invert
      • optional Floyd–Steinberg dithering → AsciiEngine.Grid
  → TypingDrawing (photo underlay + cell-aligned opaque prefix + cursor)
  → Clipboard / ACTION_CREATE_DOCUMENT / ResultProvider
```

Pure conversion math (`gridSize`, `validRamp`, luminance, shadow lift, detail
filtering, tone mapping, dithering, `typedCount`, and grid formatting) lives in
`AsciiCore` with no Android framework imports so it can be exercised directly
by JVM unit tests.

### Privacy, URI handling, and custom ramps

- **No persistent URI grants:** `MainActivity` never calls
  `takePersistableUriPermission` and does not retain the picker URI. It decodes
  the URI once during import and stores only a single bounded private copy
  (`source.png`). Backups and device transfer are disabled in `backup_rules.xml`.
- **Read-only sharing:** `ResultProvider` serves only single-segment UUID `.png`
  files inside `cache/exports/` in read-only mode (`"r"`), rejecting writes and
  arbitrary paths. The cache is pruned to eight files.
- **Custom ramp validation:** `AsciiCore.validRamp` (re-exported by
  `RenderSettings.validRamp`) accepts only non-null strings of length `2–48`
  containing printable ASCII characters (`32–126`) with at least two distinct
  characters. Invalid edits show an inline error and retain the last valid grid;
  the `RenderSettings` constructor falls back to the Classic ramp.

## Build

Android 9 / API 28 is the declared minimum. The current debug build was tested
on an Android 17 emulator; older devices and physical-phone performance have
not been qualified. This is a prototype, not a store release.

Requirements: JDK 17 or 21, Android SDK platform 36 and the Gradle wrapper.
Set your SDK path with Android Studio's local.properties or ANDROID_HOME.

Windows:

    .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug

Linux/macOS:

    ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug

Output: app/build/outputs/apk/debug/app-debug.apk. It is debug-signed.
Build tools/dependencies may need downloading; photo conversion is fully offline.

To install on a deliberately selected device:

    adb -s YOUR_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
    adb -s YOUR_SERIAL shell am start -n com.seanshaffer.phototoascii/.MainActivity

## Test

Fast JVM unit tests in `app/src/test/` cover `AsciiCore` grid bounds, ramp
validation, luminance/shadow endpoints, tone mapping, detail recovery,
dithering, `typedCount`, and grid formatting:

    ./gradlew :app:testDebugUnitTest

GitHub Actions (`.github/workflows/ci.yml`) runs fixture preparation,
`:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`,
and `:app:lintDebug` on pushes to any branch, pull requests to `main`, and
manual dispatch.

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
