"""Drives the debug app on an emulator and saves screenshots to shots/."""
import datetime as dt, os, re, subprocess, sys, time

PKG = "com.divakar.ritual"
def adb(*a, **k): return subprocess.run(["adb", *a], check=True, capture_output=True, **k).stdout

def seed():
    day = lambda n: (dt.date.fromisoformat(adb("shell", "date +%F").decode().strip()) - dt.timedelta(n)).isoformat()
    # "fresh" marks the one-time wipe as done, otherwise the app clears everything seeded here
    d = {"fresh": "workout1", "start": day(20), "gymDays": "1,2,3,4,5",
         "equip": "legext,legcurl,curlm,chestm,pullup,pecdeck,shoulderm,legpress,calfm,abm,smith,db,bike,treadmill,rower,stepper"}
    # session 0 was done two days ago, so today is session 1; the curls hit the top rep (15), so the app should suggest 22.5 kg
    d[f"done:{day(2)}"] = "0"
    d[f"sets:{day(2)}"] = "\n".join(["Incline_Dumbbell_Press|12.5|10"] * 2 + ["Machine_Bicep_Curl|20|15"] * 2)
    esc = lambda s: s.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "&#10;")
    xml = "<?xml version='1.0' encoding='utf-8'?><map>" + "".join(f'<string name="{esc(k)}">{esc(v)}</string>' for k, v in d.items()) + "</map>"
    adb("shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs && cat > shared_prefs/ritual.xml'", input=xml.encode())

def launch():
    adb("shell", "am", "force-stop", PKG); adb("shell", "am", "start", "-n", PKG + "/.MainActivity"); time.sleep(7)

def shot(name):
    open(f"shots/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))

def find(text):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode()
    for node in re.findall(r"<node [^>]*>", xml):
        if f'text="{text}"' in node or f'content-desc="{text}"' in node:
            return map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())

def tap(text):
    for attempt in range(4):  # scrolls down to reach things below the fold
        box = find(text)
        if box:
            x1, y1, x2, y2 = box
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)); time.sleep(2.5); return True
        if attempt < 3: scroll()
    print("not found:", text); return False

def scroll():
    adb("shell", "input", "swipe", "500", "1800", "500", "600", "500"); time.sleep(2)

def up():
    adb("shell", "input", "swipe", "500", "700", "500", "2000", "200"); time.sleep(2)

os.makedirs("shots", exist_ok=True)
release = len(sys.argv) > 2  # second argument: smoke-test a release APK, which can't be seeded
old = sys.argv[3] if len(sys.argv) > 3 else None  # third: an older APK to install and use first, so the new one updates it in place
if release: subprocess.run(["adb", "uninstall", PKG], capture_output=True)
adb("logcat", "-c")
if old:
    adb("install", "-r", old); launch()
    for label in ("Next", "Next", "Next", "Next", "Start"): tap(label)  # the old build's 5-step setup
    shot("u0-old-app")
adb("install", "-r", sys.argv[2] if release else "app/build/outputs/apk/debug/app-debug.apk")
launch()
if not release: shot("00-onboarding"); seed(); launch()
for line in open(sys.argv[1]).read().split("\n"):
    cmd, _, arg = line.partition(" ")
    if cmd == "tap": tap(arg)
    elif cmd == "shot": shot(arg)
    elif cmd == "scroll": scroll()
    elif cmd == "up": up()
    elif cmd == "back": adb("shell", "input", "keyevent", "4"); time.sleep(1.5)
open("shots/logcat-update.txt" if old else "shots/logcat-release.txt" if release else "shots/logcat.txt", "wb").write(adb("logcat", "-d", "-s", "AndroidRuntime:E"))
