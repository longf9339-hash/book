import json, subprocess, time, re, pathlib, xml.etree.ElementTree as ET
from xml.sax.saxutils import escape
P="io.leafbooks.reader"
OUT=pathlib.Path("screenshots"); OUT.mkdir(exist_ok=True)
def adb(*args, data=None):
    return subprocess.run(["adb", *args], input=data, stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=True).stdout
def sh(*args): return adb("shell",*args)
def seed(path, data):
    adb("shell","-T",f"run-as {P} sh -c 'cat > {path}'",data=data)
def screenshot(name):
    time.sleep(2)
    data=adb("exec-out","screencap","-p")
    if not data.startswith(b"\x89PNG"): raise RuntimeError("Not PNG")
    (OUT/(name+".png")).write_bytes(data)
def tree():
    sh("uiautomator","dump","/sdcard/leaf-window.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/leaf-window.xml"))
def tap_text(label):
    for n in tree().iter("node"):
        if " ".join(n.get("text","").split())==" ".join(label.split()) or " ".join(n.get("content-desc","").split())==" ".join(label.split()):
            x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds","")))
            sh("input","tap",str((x+r)//2),str((y+b)//2));time.sleep(1.5);return
    raise RuntimeError("Missing actual UI element: "+label)
def has_text(label):
    return any(n.get("text","")==label for n in tree().iter("node"))
def center():
    raw=sh("wm","size").decode()
    w,h=map(int,re.findall(r"(\d+)x(\d+)",raw)[-1])
    sh("input","tap",str(w//2),str(h//2));time.sleep(1)
sh("settings","put","system","screen_off_timeout","600000")
sh("wm","size","1080x1920")
sh("wm","density","420")
adb("install","-r","apk/app-debug.apk")
sh("am","start","-n",P+"/.MainActivity");time.sleep(4)
screenshot("01-empty-library")
sh("am","force-stop",P)
sh("run-as",P,"mkdir","-p","files","shared_prefs")
titles=["山间来信","海边的书店","冬日札记","城市漫步"]
body=("第一章　山间来信\n\n清晨，窗外的山脊渐渐显露。远处的树木在薄雾中静静站立，"
      "鸟鸣从山谷深处传来。她打开书页，记下今天的第一句话。\n\n"
      "阅读是一段安静的旅程。我们在陌生的文字里发现熟悉的心情，也在日常的片刻重新认识自己。\n\n")
books=[]
for i,title in enumerate(titles):
    bid="00000000-0000-4000-8000-"+str(i+1).zfill(12)
    seed("files/"+bid+".txt",(body*18).encode())
    books.append({"id":bid,"title":title,"author":"演示书籍","type":"txt","page":0,"offset":0,"opened":1700000000000 if i==0 else 0})
prefs='<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><string name="books">'+escape(json.dumps(books,ensure_ascii=False))+'</string><int name="lang" value="0" /><int name="theme" value="0" /></map>'
seed("shared_prefs/MainActivity.xml",prefs.encode())
sh("am","start","-n",P+"/.MainActivity");time.sleep(3)
if not has_text("山间来信"): raise RuntimeError("Seeded library did not load")
screenshot("02-library")
tap_text("◷  最近阅读")
screenshot("03-recent")
tap_text("◎  书源")
screenshot("04-sources")
tap_text("‹ 书库")
tap_text("▤  书库")
tap_text("山间来信")
screenshot("05-immersive-reading")
center()
screenshot("06-reader-controls")
tap_text("Aa")
screenshot("07-reading-settings")
sh("input","keyevent","4")
tap_text("⋯")
screenshot("08-reader-tools")
(OUT/"README.txt").write_text("Actual Android emulator screenshots of signed LeafBooks v0.5.0 from Actions run 49828671960. Demo book data; not a redesign or real personal library.\n",encoding="utf-8")
