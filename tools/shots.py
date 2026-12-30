"""Drives the debug app on an emulator and saves screenshots to shots/."""
import datetime as dt, os, re, subprocess, sys, time

PKG = "com.divakar.ritual"
def adb(*a, **k): return subprocess.run(["adb", *a], check=True, capture_output=True, **k).stdout

def seed():
    day = lambda n: (dt.date.fromisoformat(adb("shell", "date +%F").decode().strip()) - dt.timedelta(n)).isoformat()
    # "fresh" marks the one-time wipe as done, otherwise the app clears everything seeded here
    d = {"fresh": "workout1", "order": "4day", "start": day(20), "gymDays": "1,2,3,4,5,6",
         "equip": "legext,legcurl,curlm,chestm,pullup,pecdeck,shoulderm,legpress,calfm,abm,smith,db,bike,treadmill,rower,stepper"}
    # Legs and abs (session 2) was done two days ago, so today is Back and cardio, which was last done five days ago
    def log(n, session, *rows):
        d[f"done:{day(n)}"] = str(session)
        d[f"sets:{day(n)}"] = "\n".join(f"{ex}|{kg}|{reps}" for ex, kg, reps in rows for _ in range(2))
    log(5, 3, ("Pullups", 0, 8), ("Bent_Over_Two-Dumbbell_Row", 10, 12), ("One-Arm_Dumbbell_Row", 12.5, 12), ("Dumbbell_Shrug", 15, 12), ("Walking_Treadmill", 0, 20))
    log(4, 0, ("Machine_Bench_Press", 35, 10), ("Dumbbell_Shoulder_Press", 12.5, 10), ("Butterfly", 30, 12), ("Dumbbell_Bicep_Curl", 10, 12), ("Side_Lateral_Raise", 5, 15), ("Tricep_Dumbbell_Kickback", 5, 12))
    log(3, 1, ("One-Arm_Dumbbell_Row", 15, 12), ("Leverage_Incline_Chest_Press", 20, 10), ("Hammer_Curls", 10, 12))
    log(2, 2, ("Smith_Machine_Squat", 40, 10), ("Stiff-Legged_Dumbbell_Deadlift", 15, 10), ("Dumbbell_Lunges", 10, 12), ("Hanging_Leg_Raise", 0, 12))
    for n, w in ((19, 46.5), (12, 46.8), (6, 47.2), (1, 47.6)): d[f"bw:{day(n)}"] = str(w)
    d["bwgoal"] = "52.0"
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
