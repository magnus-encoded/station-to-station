#!/usr/bin/env python3
"""Drives the fixture809 UI on an emulator and asserts persisted + displayed state.
Usage: fixture809_drive.py <outdir>. Resolves SDK adb (ANDROID_HOME/platform-tools/adb or PATH) for one booted emulator."""
import json, os, re, shutil, subprocess, sys, time, traceback, xml.etree.ElementTree as ET
from pathlib import Path

PKG = "io.github.magnusencoded.stationtostation.fixture809"
P = "SYNTHETIC-809-"
TICKETS = [P + "matched-catalogue", P + "unmatched-local"]
NEG = [P + r for r in ("day-of", "future", "undated", "attended", "checked-in")]
CTA = "I was there — record it"
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
report = {"steps": [], "limits": [
    "Fixture UI prints a media-eligibility boolean (media=), not the Shared/Private controls.",
    "Per-ticket status is read from the layout (header node followed by its status node); negatives are not per-row asserted.",
    "Translated (libndk) x86_64 emulator, not native ARM64."]}

SERIAL = os.environ.get("EXPECTED_SERIAL", "emulator-5554")
EXPECTED_ABI = "x86_64"
MUTATING = {"pm", "am", "input"}
_guarded = [0.0]

def _resolve_adb():
    """Return verified (adb_path, version_line) or exit non-zero."""
    android_home = os.environ.get("ANDROID_HOME", "").strip()
    path_adb = shutil.which("adb")
    if android_home:
        sdk_adb = Path(android_home) / "platform-tools" / "adb"
        if not (sdk_adb.is_file() and os.access(sdk_adb, os.X_OK)):
            raise SystemExit(f"GUARD: verified SDK adb missing or not executable: {sdk_adb}")
        if path_adb and Path(path_adb).resolve() != sdk_adb.resolve():
            raise SystemExit(f"GUARD: PATH adb ({path_adb}) differs from verified SDK adb ({sdk_adb})")
        adb_bin = str(sdk_adb)
    else:
        if not path_adb:
            raise SystemExit("GUARD: adb not found on PATH and ANDROID_HOME is unset")
        adb_bin = path_adb
    ver = subprocess.run([adb_bin, "version"], capture_output=True, text=True, timeout=30)
    if ver.returncode != 0 or "Android Debug Bridge version" not in ver.stdout:
        raise SystemExit(f"GUARD: adb version failed ({adb_bin}): rc={ver.returncode} {ver.stderr.strip()}")
    return adb_bin, ver.stdout.strip().splitlines()[0]

ADB = ""

class AdbError(Exception):
    """A failed adb call; an Exception (not SystemExit) so poll() can retry transient reads."""

def _raw(*a):
    return subprocess.run([ADB, "-s", SERIAL, *a], capture_output=True, text=True, timeout=120)

def guard():
    """Fail closed unless SERIAL is the single attached device and is a CI emulator."""
    res = subprocess.run([ADB, "devices"], capture_output=True, text=True, timeout=60)
    if res.returncode != 0:
        raise SystemExit(f"GUARD: adb devices failed ({ADB}): rc={res.returncode} {res.stderr.strip()}")
    devs = [l.split()[0] for l in res.stdout.split("\n")[1:] if l.strip() and len(l.split()) >= 2 and l.split()[1] == "device"]
    if devs != [SERIAL] or not SERIAL.startswith("emulator-"):
        raise SystemExit(f"GUARD: expected exactly [{SERIAL}] emulator, got {devs}")
    def prop(k): return _raw("shell", "getprop", k).stdout.strip()
    got = {"ro.kernel.qemu": prop("ro.kernel.qemu"), "ro.product.cpu.abi": prop("ro.product.cpu.abi")}
    if got["ro.kernel.qemu"] != "1" or got["ro.product.cpu.abi"] != EXPECTED_ABI or "sdk" not in prop("ro.product.model").lower() and "emulator" not in prop("ro.product.model").lower() and "pixel" not in prop("ro.product.model").lower():
        raise SystemExit(f"GUARD: not the expected CI emulator: {got} model={prop('ro.product.model')}")
    _guarded[0] = time.time()

def adb(*a, check=True):
    if a[0] == "shell" and a[1] in MUTATING and time.time() - _guarded[0] > 20: guard()
    if a[0] == "shell" and a[1] == "run-as" and a[2] != PKG: raise SystemExit("GUARD: only the fixture package may be touched")
    if a[:3] == ("shell", "pm", "clear") and a[3] != PKG: raise SystemExit("GUARD: pm clear is fixture-only")
    r = _raw(*a)
    if check and r.returncode: raise AdbError(f"adb {a}: rc={r.returncode} {r.stderr}")
    return r.stdout

def dump(tag=None):
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        x = adb("exec-out", "cat", "/sdcard/ui.xml", check=False)
        if "<hierarchy" in x: break
        time.sleep(1)
    if tag: (out / f"{tag}.xml").write_text(x)
    return [(n.get("text"), n.get("bounds")) for n in ET.fromstring(x).iter("node") if n.get("text")]

def center(b):
    l, t, r, bt = map(int, re.findall(r"\d+", b)); return (l + r) // 2, (t + bt) // 2

def find(text, scrolls=12):
    for _ in range(scrolls):
        for t, b in dump():
            if t == text: return b
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
    return None

def top():
    for _ in range(12): adb("shell", "input", "swipe", "540", "600", "540", "1800", "200")

def tap_text(text):
    top(); b = find(text)
    assert b, f"no node {text!r}"
    adb("shell", "input", "tap", *map(str, center(b))); time.sleep(1.5)

def rows_all():
    """Ticket-id -> (header, status), read from the UI: each status line is the text node
    that follows its row's header node (header = '<id> · night ... · provenance')."""
    top(); rows = {}; other = []; expected = set(TICKETS + NEG)
    for _ in range(14):
        nodes = [t for t, _b in dump()]
        for i, t in enumerate(nodes):
            if t.startswith(P) and " · " in t:
                nxt = nodes[i + 1] if i + 1 < len(nodes) else ""
                if nxt.startswith("future="): rows[t.split(" · ")[0]] = (t, nxt)
            else: other.append(t)
        if expected.issubset(rows): break
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
    return rows, other

def texts_all():
    rows, other = rows_all()
    return other + [h for h, _s in rows.values()]

def state():
    raw = adb("shell", "run-as", PKG, "cat", "files/fixture809-timelines.json")
    return json.loads(raw), raw

def attendance(doc, gid):
    if not isinstance(doc, dict):
        return None
    gigs = doc.get("gigs")
    att = doc.get("gigAttendance")
    if not isinstance(gigs, dict) or not isinstance(att, dict):
        return None
    for stable_id, gig in gigs.items():
        if isinstance(gig, dict) and gig.get("setlistId") == gid:
            claim = att.get(stable_id)
            return claim if isinstance(claim, dict) and "provenance" in claim else None
    return None

def poll(name, fn, secs=30, on_timeout=None):
    end = time.time() + secs; last = None
    while time.time() < end:
        try:
            last = fn()
            if last: report["steps"].append({name: "ok"}); return last
        except Exception as e:
            last = repr(e); (out / f"poll-{name}-trace.txt").write_text(traceback.format_exc())
        time.sleep(1.5)
    report["steps"].append({name: f"FAIL {last}"}); (out / "report.json").write_text(json.dumps(report, indent=1))
    if on_timeout:
        try: on_timeout()
        except Exception: pass
    raise SystemExit(f"{name} failed: {last}")

def launch():
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/io.github.magnusencoded.stationtostation.fixture809.Fixture809Activity", "-a", "android.intent.action.MAIN")
    time.sleep(3)

ADB, ADB_VERSION = _resolve_adb()
guard()
report["guard"] = {"serial": SERIAL, "adb": ADB, "adb_version": ADB_VERSION}
adb("shell", "pm", "clear", PKG, check=False)
launch()
def shot(n): (out / f"{n}.png").write_bytes(subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)

tap_text("Seed plans (nights ahead)")
def seeded():
    d, _ = state(); ids = TICKETS + NEG
    a = {i: attendance(d, i) for i in ids}
    return all(a.values()) and all(a[t]["provenance"] == "planned" for t in TICKETS) and a
def _capture_timeout(tag):
    try:
        _, raw = state()
        (out / f"state-{tag}-timeout.json").write_text(raw)
    except Exception:
        pass
    try:
        dump(f"layout-{tag}-timeout")
    except Exception:
        pass
    try:
        shot(f"{tag}-timeout")
    except Exception:
        pass
a0 = poll("seeded", seeded, on_timeout=lambda: _capture_timeout("seeded")); (out / "state-seeded.json").write_text(json.dumps(a0, indent=1))
for t in TICKETS: assert len(a0[t].get("admissions", [])) == 1 and a0[t].get("checkedInAt") is None, a0[t]
assert CTA not in texts_all(), "CTA offered while nights are ahead"
shot("seeded")

tap_text("Age ticket plans (stored dates only)")
poll("aged", lambda: CTA in texts_all())
shot("aged"); dump("layout-aged")
for i in range(2):
    top(); b = find(CTA); assert b, f"CTA {i+1} unreachable"
    adb("shell", "input", "tap", *map(str, center(b))); time.sleep(2)
    try:
        _, raw = state()
        (out / f"state-after-cta-{i+1}.json").write_text(raw)
    except Exception:
        pass
    try:
        shot(f"after-cta-{i+1}")
    except Exception:
        pass
def attended():
    d, _ = state(); a = {t: attendance(d, t) for t in TICKETS}
    return all(v and v["provenance"] == "attended" for v in a.values()) and a
a1 = poll("both-attended", attended, on_timeout=lambda: _capture_timeout("both-attended"))
(out / "state-after.json").write_text(json.dumps(a1, indent=1))
for t in TICKETS:
    assert a1[t]["admissions"] == a0[t]["admissions"], "admissions changed"
    assert a1[t].get("checkedInAt") is None, "checkedInAt set"
tap_text("Reload from storage")
poll("cta-gone", lambda: CTA not in texts_all())
WANT = "future=false media=true admissions=1 checkedInAt=null"
def ui_ok():
    rows, _ = rows_all()
    good = all(t in rows and rows[t][1] == WANT and rows[t][0].endswith("attended") for t in TICKETS)
    if good: (out / "ui-rows.json").write_text(json.dumps(rows, indent=1))
    return good and rows
ts = poll("ui-after-tap", ui_ok, on_timeout=lambda: _capture_timeout("ui-after-tap")); dump("layout-after"); shot("after")
adb("shell", "am", "force-stop", PKG); time.sleep(1); launch()
a2 = poll("persisted-after-relaunch", attended, on_timeout=lambda: _capture_timeout("persisted-after-relaunch"))
poll("ui-after-relaunch", ui_ok, on_timeout=lambda: _capture_timeout("ui-after-relaunch")); dump("layout-relaunch"); shot("relaunch")
(out / "state-relaunch.json").write_text(json.dumps(a2, indent=1))
report["result"] = "PASS"; (out / "report.json").write_text(json.dumps(report, indent=1))
print("PASS")
