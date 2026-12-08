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

## W32 corrections (commit 50827a6dedc1a9cfec88b193f6db067b9cabe55a, not pushed)
1. UI check now maps each ticket id to its own status node from the layout (header node + following status node), requires both TICKETS attended with the exact status line; evidence ui-rows.json, layout-after/relaunch xml, screenshots. No dedup count.
2. Fail-closed target guard: workflow asserts single device == emulator-5554, ro.kernel.qemu=1, model, ABI before install; every adb call uses -s; driver guard() (single emulator-5554, qemu=1, abi x86_64) runs before pm/am/input mutations; pm clear/run-as restricted to fixture package. Native-bridge/ARM64 checks kept.
3. adb failures raise AdbError(Exception) so poll() retries transient run-as reads; last trace saved to poll-<name>-trace.txt; permanent failures still fail with FAIL report.
Limits: nothing executed locally (py_compile + YAML parse only). Runtime UNEXECUTED/UNVERIFIED until a CI run succeeds and is inspected. Run 47946482851 used the old script. Negatives not per-row asserted; no Shared/Private UI claim. Header-node/status adjacency assumes uiautomator document order.

## W32 boot/observability fix (see commit hash via `git log -1`; not pushed)
Root cause was code, not the image: unbounded `adb wait-for-device` before the 120x5s loop; job timeout 40 min; emulator.log in RUNNER_TEMP never uploaded.
Finite bounds: job 10 min; boot step 5 min (sdkmanager 150s, wait-for-device 90s, boot loop 36x5=180s, per-call adb 10s); driver step 3 min.
Capture: emulator log written straight to `evidence/emulator.log`; `evidence/sdkmanager.log`; `evidence/runtime-state.txt` (PID alive/dead, adb devices, props, emulator/sdk versions) in an `if: always()` step; stage lines on stdout; emulator-died and each failure exit leave the log in evidence. Upload is its own always-step, before cleanup.
Cleanup (always, last): `adb -s emulator-5554 emu kill` only if qemu=1, then kill the tracked emulator PID. No other target touched. Driver guard, APK SHA/head/input checks and assertions unchanged.
Runtime still UNVERIFIED: only YAML-parsed; a CI run must succeed and its artifact be inspected.
# W34 result
Gate fix: raw child `ldd` "not found" fatal gate removed from .github/workflows/fixture809-runtime.yml; ldd now diagnostic-only (|| true, appended to evidence/avd-deps.txt). Launch only via official absolute $ANDROID_HOME/emulator/emulator; AVD home, libpulse0, -version/-list-avds checks, bounded boot, ARM/APK/UI steps unchanged. Not pushed, not run. Runtime pass still requires actual boot+target+hash+install+CTA+relaunch evidence; media = eligibility boolean only.
