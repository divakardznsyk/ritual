"""Drives the debug app on an emulator and saves screenshots to shots/."""
import datetime as dt, os, re, subprocess, sys, time

PKG = "com.divakar.ritual"
def adb(*a, **k): return subprocess.run(["adb", *a], check=True, capture_output=True, **k).stdout

def seed():
    day = lambda n: (dt.date.fromisoformat(adb("shell", "date +%F").decode().strip()) - dt.timedelta(n)).isoformat()
    d = {"start": day(20), "kcal": "2550", "protein": "90", "carbs": "390", "fat": "70",
         "equip": "db,bench,incline,cable,latpd,row,legpress", f"water:{day(0)}": "1250", f"steps:{day(0)}": "5230",
         f"done:{day(0)}": "Creatine, 3–5 g",
         f"food:{day(0)}": "Muesli, 50 g|190|5|33|4|Breakfast\nMilk, 250 ml|160|8|12|8|Breakfast\nEgg, 1 boiled|72|6|0|5|Breakfast\nEgg, 1 boiled|72|6|0|5|Breakfast\nRoti, 1|110|3|20|2|Lunch\nDal, 1 katori|150|8|20|4|Lunch\nRice, 1 katori|195|4|43|0|Lunch"}
    d.update({"quiz": "55,60,50,45", "committed": day(20), "tone": "Off",
              "pledges": f"H|Read 10 pages|{day(8)}|0\nV|Doomscrolling|{day(12)}|0\nB|Sketching|{day(5)}|0\nC|21-day reader|{day(3)}|0\nH|Make your bed|{day(9)}|1",
              "tasks": "Creatine, 3–5 g\nStretch, 5 min\nSleep 7 hours or more\nRead 10 pages",
              f"journal:{day(1)}": "Good session, ate well", f"did:{day(1)}": "Q|Take the stairs all day\nC|21-day reader", f"sleep:{day(1)}": "440"})
    for i, kg in enumerate([49.2, 49.4, 49.3, 49.7, 49.9, 50.0]):
        d[f"bw:{day((5 - i) * 4)}"] = str(kg)
    for n in (1, 2, 4, 5, 8, 9, 11, 12): d[f"slide:{day(n)}"] = "1"
    for n, extra in ((1, 3), (2, 1), (3, 4), (4, 2), (5, 3), (6, 1)):
        d[f"food:{day(n)}"] = "\n".join(["Rice, 1 katori|195|4|43|0|Lunch"] * (6 + extra))
    for n in (7, 3):
        d[f"sets:{day(n)}"] = "\n".join(f"Incline_Dumbbell_Press|{10 if n == 7 else 12.5}|10" for _ in range(3))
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
if release: subprocess.run(["adb", "uninstall", PKG], capture_output=True)
adb("logcat", "-c")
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
open("shots/logcat-release.txt" if release else "shots/logcat.txt", "wb").write(adb("logcat", "-d", "-s", "AndroidRuntime:E"))
