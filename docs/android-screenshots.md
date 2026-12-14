# Android screenshot regression tests (Roborazzi)

Device-free Compose screenshot tests run on the JVM with Robolectric and Roborazzi (no emulator, physical device, `adb`, or KVM).

## Golden location and naming

Versioned golden PNGs live in `android/app/src/test/snapshots/images/` and are named `<destination>_<state>.png` (for example `timeline_populated.png`, `settings_lit.png`, `search_populated_light.png`).

All 13 production `AppNavigation` destinations (`splash`, `timeline`, `exchange`, `friend`, `import`, `event`, `search`, `friends`, `setlists`, `confirm`, `settings`, `handover`, `programme`) are covered using deterministic synthetic state (`ScreenshotTestHost` and `ScreenshotFixtures`) with pinned API level (35), viewport/density (`411dp x 915dp`, `xhdpi`), locale (`en-rUS`), UTC clock (`2026-06-15T18:00:00Z`), font scale (`1f`), and dark/light/landscape qualifiers. Debug-only destinations (`bleprobe`) are excluded.

## Verify locally

Run the full unit test suite plus screenshot verification (same command as Android CI):

```bash
cd android
./gradlew --no-daemon verifyRoborazziDebug
```

Run only the screenshot suite:

```bash
cd android
./gradlew --no-daemon :app:verifyRoborazziDebug --tests "io.github.magnusencoded.stationtostation.screenshot.*"
```

On a mismatch or missing golden, the task fails and writes `*_actual.png` and `*_compare.png` images under `android/app/build/outputs/roborazzi/` and an HTML report under `android/app/build/reports/roborazzi/`. In CI, those directories are uploaded as the `roborazzi-diffs` artifact on failure.

## Record and review intentional golden updates

When an intentional UI change alters one or more goldens:

```bash
cd android
./gradlew --no-daemon :app:recordRoborazziDebug --tests "io.github.magnusencoded.stationtostation.screenshot.*"
```

1. Inspect `git status` and review every changed PNG in `android/app/src/test/snapshots/images/` before committing.
2. Re-run `./gradlew --no-daemon verifyRoborazziDebug` to confirm zero pixel differences against the committed goldens.
3. For UI PRs, keep attaching reviewer-visible screenshots to the PR description as required by `tools/merge-gate`; golden regression tests complement that gate and do not replace it.
