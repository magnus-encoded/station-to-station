#!/usr/bin/env python3
"""Drives the fixture809 UI on an emulator and asserts persisted + displayed state.
Usage: fixture809_drive.py <outdir>. Needs adb on PATH and one booted emulator."""
import json, re, subprocess, sys, time, xml.etree.ElementTree as ET
from pathlib import Path

PKG = "io.github.magnusencoded.stationtostation.fixture809"
P = "SYNTHETIC-809-"
TICKETS = [P + "matched-catalogue", P + "unmatched-local"]
NEG = [P + r for r in ("day-of", "future", "undated", "attended", "checked-in")]
CTA = "I was there — record it"
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
report = {"steps": [], "limits": [
    "Fixture UI prints a media-eligibility boolean (media=), not the Shared/Private controls.",
    "Translated (libndk) x86_64 emulator, not native ARM64."]}

def adb(*a, check=True):
    r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=120)
    if check and r.returncode: raise SystemExit(f"adb {a}: {r.stderr}")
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

def texts_all():
    top(); seen = []
    for _ in range(14):
        for t, _b in dump():
            if t not in seen: seen.append(t)
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "300")
    return seen

def state():
    raw = adb("shell", "run-as", PKG, "cat", "files/fixture809-timelines.json")
    return json.loads(raw), raw

def attendance(doc, gid):
    hits = []
    def walk(o):
        if isinstance(o, dict):
            if gid in o and isinstance(o[gid], dict) and "provenance" in o[gid]: hits.append(o[gid])
            for v in o.values(): walk(v)
        elif isinstance(o, list):
            for v in o: walk(v)
    walk(doc); return hits[0] if hits else None

def poll(name, fn, secs=30):
    end = time.time() + secs; last = None
    while time.time() < end:
        try:
            last = fn()
            if last: report["steps"].append({name: "ok"}); return last
        except Exception as e: last = repr(e)
        time.sleep(1.5)
    report["steps"].append({name: f"FAIL {last}"}); (out / "report.json").write_text(json.dumps(report, indent=1))
    raise SystemExit(f"{name} failed: {last}")

def launch():
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/.fixture809.Fixture809Activity", "-a", "android.intent.action.MAIN")
    time.sleep(3)

adb("shell", "pm", "clear", PKG, check=False)
launch()
def shot(n): (out / f"{n}.png").write_bytes(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)

tap_text("Seed plans (nights ahead)")
def seeded():
    d, _ = state(); ids = TICKETS + NEG
    a = {i: attendance(d, i) for i in ids}
    return all(a.values()) and all(a[t]["provenance"] == "planned" for t in TICKETS) and a
a0 = poll("seeded", seeded); (out / "state-seeded.json").write_text(json.dumps(a0, indent=1))
for t in TICKETS: assert len(a0[t].get("admissions", [])) == 1 and a0[t].get("checkedInAt") is None, a0[t]
assert CTA not in texts_all(), "CTA offered while nights are ahead"
shot("seeded")

tap_text("Age ticket plans (stored dates only)")
poll("aged", lambda: CTA in texts_all())
shot("aged"); dump("layout-aged")
for i in range(2):
    top(); b = find(CTA); assert b, f"CTA {i+1} unreachable"
    adb("shell", "input", "tap", *map(str, center(b))); time.sleep(2)
def attended():
    d, _ = state(); a = {t: attendance(d, t) for t in TICKETS}
    return all(v and v["provenance"] == "attended" for v in a.values()) and a
a1 = poll("both-attended", attended)
(out / "state-after.json").write_text(json.dumps(a1, indent=1))
for t in TICKETS:
    assert a1[t]["admissions"] == a0[t]["admissions"], "admissions changed"
    assert a1[t].get("checkedInAt") is None, "checkedInAt set"
poll("cta-gone", lambda: CTA not in texts_all())
def ui_ok():
    ts = texts_all()
    return sum(1 for t in ts if "future=false media=true admissions=1 checkedInAt=null" in t) >= 2 and ts
ts = poll("ui-after-tap", ui_ok); shot("after")
adb("shell", "am", "force-stop", PKG); time.sleep(1); launch()
a2 = poll("persisted-after-relaunch", attended)
poll("ui-after-relaunch", ui_ok); shot("relaunch")
(out / "state-relaunch.json").write_text(json.dumps(a2, indent=1))
report["result"] = "PASS"; (out / "report.json").write_text(json.dumps(report, indent=1))
print("PASS")
