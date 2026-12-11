# V0.5 validation summary

Package: com.seanshaffer.phototoascii/.MainActivity.
Version: 0.5 / code 5. Declared minSdk 28, targetSdk 35, compileSdk 36.

The local debug APK was 130,758 bytes with SHA-256:
E85EB16E70D6ECD5977F29DF7DC36228DDA49524C4FF989D17687F4DD12E4270

This identifies the locally tested debug artifact, not a reproducible-build
guarantee or a production release.

- Gradle assembleDebug, assembleDebugAndroidTest and lintDebug passed.
  Lint reported zero errors and 26 warnings, primarily English UI literals,
  target SDK and the existing touch-accessibility lint.
- All 18 instrumentation tests passed in 21.3 seconds.
- Source levels RGB 6 and RGB 12 previously collapsed to one character. New
  mapping and dithering retain distinct regional output levels.
- Dithering represents intermediate shades within tolerance while preserving
  true black/white endpoints. New settings persist.
- Portrait and textured-tabletop fixtures retain more output shadow grades than
  the legacy mapping in low-luminance source regions.
- Recovery preserves the original bitmap, density, crop, inversion and pace
  while selecting finer characters and resetting clipping tone adjustments.
- Existing tests cover exact text, grid bounds, PNG geometry/padding, read-only
  shared-image scope, rapid edits, invalid ramp recovery, comparison cancel/click,
  typing order, original pixels in untyped cells and final export equality.
- A six-second reveal remains running at 4.5 seconds and completes by 6.4 seconds.
- Manual emulator checks covered actual picker import, recovery, comparison,
  saved text/image fidelity, chooser previews and the typing sequence.
- Visual comparisons used the public fixtures and a local image extracted from
  user-supplied recording feedback. Recordings, screenshots, internal receipts
  and diagnostic media are kept locally and excluded from this repository.

Target: Android 17 x86_64 emulator, generic medium phone, Google SwiftShader.
No physical-device performance, frame pacing or thermal claim is made.
Older Android, landscape/large fonts, HEIF/HDR edge cases and delivery into
receiving share applications remain unqualified.

Temporary ADB disconnects interrupted some captures; partial runs were not
counted as passes. The completed final suite and capture used an isolated ADB
server connected to the same development emulator. No global device settings
or unrelated application data were changed.

Publication check: a fresh checkout of the staged source, with only a local SDK
path added, fetched and verified both test fixtures and passed assembleDebug,
assembleDebugAndroidTest and lintDebug (67 tasks). No local recording or
generated artifact was required to build the published tree.
