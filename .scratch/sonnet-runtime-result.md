# Fixture809 runtime verifier — result: NOT RUN (patch authored, untested)

No runtime pass is claimed. Nothing here has executed; the CI job must succeed and its `fixture809-runtime-evidence` artifact be inspected first.

## Eligibility rationale
- Target: GitHub-hosted `ubuntu-latest` (x86_64, KVM enabled via udev rule), Android SDK emulator + `system-images;android-36;google_apis;x86_64` installed with the preinstalled `sdkmanager`. No third-party actions (only `actions/checkout@v4`, `actions/upload-artifact@v4`).
- This is **translated, not native ARM64**. The `build.gradle.kts` comment (abilist `x86_64,arm64-v8a`, `libndk_translation.so`) is not treated as proof: the job asserts `ro.product.cpu.abi=x86_64`, `arm64-v8a` in the abilist and `ro.dalvik.vm.native.bridge=libndk_translation*` from the booted emulator, and fails otherwise. Whether `adb install` + launch of the ARM64 APK works is only known from the run.
- Not verified from primary docs here (no time/network use): that the image id exists as spelled and that hosted runners expose /dev/kvm. Both are checked at run time (`ls -l /dev/kvm`, sdkmanager). If the image is missing, the job fails at "Create and boot"; the minimal rerun is changing `IMAGE`.

## Exact inputs
- Run 47896912521, head `ecef534e99b07eb814b2d8a65579926eea1205f3` (job re-checks `head_sha`), artifact id 16094448958 (`app-fixture809`).
- APK SHA-256 `d78fb8737c5e2d821748b6050ec373e9478b7db11e4fafc6f48212696c4f433a`, verified with `sha256sum -c` before install. No rebuild.
- Artifact download uses `GITHUB_TOKEN` with `actions: read`; expires 2026-12-14 19:16:16 UTC.

## How to run
Push `sts-drive/813-runtime-verifier` (triggers on changes to the workflow/script paths) or `workflow_dispatch` it from that branch. Files: `.github/workflows/fixture809-runtime.yml`, `.github/scripts/fixture809_drive.py`. PR 813's files are untouched.

## Flow asserted (inside CI only)
Fresh `pm clear` → launch MAIN → tap "Seed plans" → read `files/fixture809-timelines.json` via `run-as` (debug-signed): both ticket Gigs `planned`, 1 Admission, `checkedInAt` null; CTA absent while nights ahead → tap "Age ticket plans" → CTA "I was there — record it" found by uiautomator text (swiping to scroll) → tap it twice → bounded polling (30 s) until both `attended`, Admissions unchanged, `checkedInAt` null; CTA gone; UI lines show `future=false media=true admissions=1 checkedInAt=null` for both → force-stop, relaunch, repeat. Evidence: layout XML, screenshots (synthetic only), state JSON, `report.json`, `target.txt`, `install.txt`.

## Limits
- Fixture UI shows `media=` boolean, not the real Shared/Private controls.
- Negatives (day-of, future, undated, attended, checked-in rows have no CTA) are covered only by the CTA count being exactly the two ticket taps; not asserted per row.
- JSON assertions assume `attendance` is a map keyed by Gig id holding `provenance`/`admissions`/`checkedInAt`; the script was written without a run and the schema walk may need adjusting. Selectors and swipe coordinates assume a 1080-wide screen (pixel_6).
- Unit proof ≠ runtime proof; the unit tests were not re-run.
