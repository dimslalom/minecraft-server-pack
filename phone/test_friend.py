"""A pretend friend on the test copy who answers phone messages and calls, and accepts teleports. In calls it repeats what you say. Leaves 3 minutes after you do, or after 60 minutes."""
import os, random, re, runpy, secrets, sys, time
D, PORT = sys.argv[1], int(sys.argv[2]); src = open(os.path.dirname(os.path.abspath(__file__)) + "/phone_test.py", encoding="utf8").read().split("fails = []; shots = []")[0]
sys.argv = ["x", D, str(PORT), "", ""]; __file__ = os.path.abspath(__file__); exec(src)
f = Player("127.0.0.1", PORT, "TestFriend").start(); time.sleep(1); pw = secrets.token_hex(8); f.cmd(f"register {pw} {pw}"); time.sleep(2); open(D + "/control.txt", "a").write("gamemode creative TestFriend\n"); print("ready", flush=True)
from voice_player import Voice; V = Voice(f, lambda s: threading.Timer(1.5, lambda: V.say(s)).start())      # repeats what it hears 1.5 seconds later
replies = ["hey! got your message", "lol nice", "found diamonds!!", "where are you? send your location", "this phone is pretty cool"]; n = 0; start = time.time(); left = None; seen = len(f.chat)
def until(t, s=4):
    e = time.time() + s
    while time.time() < e and not (f.title and t in f.text()): time.sleep(.05)
    return bool(f.title and t in f.text())
while f.end is None and time.time() - start < 3600:
    time.sleep(.5); log = open(D + "/log.txt", encoding="utf8", errors="ignore").read(); j, l = log.rfind("dimmy joined the game"), log.rfind("dimmy left the game")
    left = None if j < 0 or j > l else left or time.time()
    if left and time.time() - left > 180: break
    new, seen = f.chat[seen:], len(f.chat)
    if any("is calling you" in m for m in new):
        time.sleep(3); f.cmd("phone")
        if until("calling you") or until("invites you", 1): f.click(70); until("Call"); print("picked up", flush=True)
        f.send(19, vi(f.cid)); seen = len(f.chat)
    elif any("to teleport to" in m and "(Shift+F)" in m for m in new):
        time.sleep(2); f.cmd("phone")
        if until("Teleport"): f.click(16)
        if until("Wants"): f.click(16)
        if until("Accept?"): f.click(70); print("said yes to a teleport", flush=True)
        seen = len(f.chat)
    elif any("(Shift+F)" in m for m in new):
        time.sleep(1.5); f.cmd("phone")
        if until("Messages"): f.click(10)
        if until("line"): f.click(10)      # Online or Offline
        if until("Type a"): f.click(67)
        if until("To "): f.send(49, st(replies[n % len(replies)])); time.sleep(.2); f.click(2); n += 1
        until("Type a"); f.send(19, vi(f.cid)); print("answered", n, flush=True); seen = len(f.chat)
print("left", f.end, flush=True); f.close()
