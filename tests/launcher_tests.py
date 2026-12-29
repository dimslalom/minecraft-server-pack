"""Tests the launcher with a pretend Minecraft server. Takes about a minute: python tests/launcher_tests.py"""
import json, os, shutil, socket, subprocess, sys, threading, time, glob
PY = getattr(sys, "_base_executable", sys.executable)
import tempfile
HERE = os.path.join(tempfile.gettempdir(), "gatekeeper-tests"); os.makedirs(HERE, exist_ok=True)
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def vi(n):
    o = b""
    while n & ~127: o += bytes([n & 127 | 128]); n >>= 7
    return o + bytes([n])
def st(s): b = s.encode(); return vi(len(b)) + b
def pk(i, b): return vi(len(b) + 1) + bytes([i]) + b
def rx(f):
    n = s = 0
    while True:
        c = f.read(1)
        if not c: raise EOFError
        n |= (c[0] & 127) << s; s += 7
        if not c[0] & 128: break
    d = f.read(n)
    return d[0], d[1:]

def fake(port, delay):
    time.sleep(delay); online = [0]
    l = socket.create_server(("127.0.0.1", port))
    def serve(c):
        f = c.makefile("rb")
        try:
            if f.peek(2)[:2] == b"GE": c.sendall(b"HTTP/1.1 200 OK\r\n\r\n" + b"x" * 6_000_000); c.close(); return
            _, h = rx(f); nxt = h[-1]
            if nxt == 1:
                rx(f); c.sendall(pk(0, st(json.dumps({"players": {"max": 10, "online": online[0]}, "description": "REAL"}))))
            else:
                _, b = rx(f); online[0] += 1
                try:
                    c.sendall(pk(2, b)); f.read(1)
                finally: online[0] -= 1
        except Exception: pass
        c.close()
    def acc():
        while True: threading.Thread(target=serve, args=(l.accept()[0],), daemon=True).start()
    threading.Thread(target=acc, daemon=True).start()
    for line in sys.stdin:
        if line.strip() == "stop": print("saved", flush=True); os._exit(0)
        if line.strip() == "crash": os._exit(7)
        if line.strip() == "freeze": l.close(); time.sleep(999)

def conn(port, nxt):
    c = socket.create_connection(("127.0.0.1", port), 5); c.settimeout(40)
    c.sendall(pk(0, vi(779) + st("localhost") + port.to_bytes(2, "big") + vi(nxt))); return c, c.makefile("rb")
def status(port):
    c, f = conn(port, 1); c.sendall(pk(0, b"")); r = rx(f)[1].decode("utf8", "ignore"); c.close(); return r
def join(port, name):
    c, f = conn(port, 2); c.sendall(pk(0, st(name) + b"\0" * 16)); i, d = rx(f); return c, i, d.decode("utf8", "ignore")

def web(port):
    c = socket.create_connection(("127.0.0.1", port), 5); c.settimeout(3); c.sendall(b"GET /x HTTP/1.1\r\n\r\n")
    try: return c.makefile("rb").read(4)
    except OSError: return b""
    finally: c.close()

def slow_download(port):
    """A player whose connection is slower than the server: reads 6 MB in small gulps."""
    c = socket.socket(); c.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 65536); c.connect(("127.0.0.1", port)); c.settimeout(5); c.sendall(b"GET /x HTTP/1.1\r\n\r\n"); n = 0
    try:
        while True:
            d = c.recv(65536)
            if not d: break
            n += len(d); time.sleep(.01)
    except OSError: pass
    c.close(); return n

results = []
def ok(n, v, extra=""): results.append(bool(v)); print(("PASS " if v else "FAIL ") + n, "" if v else extra, flush=True)

class GK:
    def __init__(s, name, port, delay, **over):
        s.d = os.path.join(HERE, "gk_" + name); shutil.rmtree(s.d, True); os.makedirs(s.d + "/server/world")
        open(s.d + "/server/world/level.dat", "w").write("x"); shutil.copy(R + "/server-icon.png", s.d); open(s.d + "/server/server.properties", "w").write("a=1\nmotd=old\nb=2\n"); open(s.d + "/server/eula.txt", "w").write("eula=true")
        open(s.d + "/server/whitelist.json", "w").write('[{"uuid":"0","name":"Friend_1"}]')
        p = dict(l.rstrip("\n").split("=", 1) for l in open(R + "/gatekeeper.properties") if "=" in l and l[0] != "#")
        p.update({"listen.port": port, "server.port": port + 1, "server.command": f"{PY} {__file__} fake {port+1} {delay}".replace("\\", "/"),
                  "poll.seconds": 1, "idle.empty.seconds": 4, "gaming.empty.seconds": 2, "game.processes": f"gkgame_{name}.exe"}); p.update(over)
        open(s.d + "/g.properties", "w").write("\n".join(f"{k}={v}" for k, v in p.items()))
        s.port = port; s.log = open(s.d + "/log.txt", "w")
        s.p = subprocess.Popen([R + "/runtime/jdk/bin/java.exe", "--enable-native-access=ALL-UNNAMED", os.environ.get("GATEKEEPER", R + "/launcher/Gatekeeper.java"), s.d + "/g.properties"], stdin=subprocess.PIPE, stdout=s.log, stderr=s.log, text=True)
        s.until("listening on", 30)
    def text(s): return open(s.d + "/log.txt", errors="ignore").read()
    def until(s, t, sec, n=1):
        e = time.time() + sec
        while time.time() < e:
            if s.text().count(t) >= n: return True
            time.sleep(.2)
        return False
    def say(s, t): s.p.stdin.write(t + "\n"); s.p.stdin.flush()
    def end(s):
        s.p.terminate(); s.p.wait(10)
def game(name):
    e = os.path.join(HERE, f"gkgame_{name}.exe"); shutil.copy(r"C:\Windows\System32\PING.EXE", e)
    return subprocess.Popen([e, "-n", "60", "127.0.0.1"], stdout=subprocess.DEVNULL)

def normal():
    g = GK("normal", 27100, 2)
    try:
        ok("sleeping status shown", "Sleeping" in status(g.port))
        j = json.loads((lambda t: t[t.index("{"):])(status(g.port))); ok("name, description and icon shown while asleep", "orang" in json.dumps(j["description"]) and "Survival" in json.dumps(j["description"]) and j["favicon"].startswith("data:image/png;base64,iVBOR"), str(j)[:300])
        ok("status ping does not wake server", "STARTING" not in g.text())
        ok("web download does not wake server", web(g.port) == b"" and "STARTING" not in g.text())
        c, i, d = join(g.port, "Stranger"); ok("stranger refused", i == 0 and "whitelist" in d, d)
        ok("stranger does not wake server", "STARTING" not in g.text())
        c, i, d = join(g.port, "friend_1"); ok("wrong capitals refused without waking", i == 0 and "STARTING" not in g.text(), d)
        c, i, d = join(g.port, "Friend_1"); ok("friend held then connected", i == 2 and "Friend_1" in d, d)
        w = open(g.d + "/server/server.properties").read(); ok("name written for Minecraft", "a=1" in w and "b=2" in w and w.count("motd=") == 1 and "orang" in w and "\\u00a7b" in w and os.path.exists(g.d + "/server/server-icon.png"), w)
        ok("laptop kept awake", "keeping the laptop awake" in g.text())
        ok("real status passes through", "REAL" in status(g.port)); time.sleep(6)
        ok("stays up while friend is on", "stopping" not in g.text()); c.close()
        ok("stops when empty", g.until("server is OFF", 15)); ok("backup made", len(glob.glob(g.d + "/backups/world-*.zip")) == 1, g.text())
        c, i, d = join(g.port, "Friend_1"); ok("wakes a second time", i == 2); c.close()
        n = slow_download(g.port); ok("slow connection gets the whole download", n > 6_000_000, f"stopped at {n} bytes")
        ok("texture download reaches the running server", web(g.port) == b"HTTP", g.text())
        s = socket.create_connection(("127.0.0.1", g.port)); s.sendall(b"\xfe\x01\xff\xff\xff\xff\xff"); s.close()
        ok("survives junk data", "REAL" in status(g.port) or "Sleeping" in status(g.port))
    finally: g.end()
def gaming():
    g = GK("gaming", 27200, 1); p = None
    try:
        c, i, d = join(g.port, "Friend_1"); ok("friend joins before game", i == 2)
        p = game("gaming"); ok("game detected", g.until("game detected", 10)); ok("low power applied", g.until("low-power mode", 5) and "could NOT" not in g.text(), g.text())
        q = subprocess.run(["powershell", "-NoProfile", "-Command", "Get-CimInstance Win32_Process | ? { $_.CommandLine -like '*fake 27201*' } | % { $x=Get-Process -Id $_.ProcessId; \"$($x.ProcessorAffinity) $($x.PriorityClass)\" }"], capture_output=True, text=True).stdout
        ok("Windows confirms E-cores + low priority", str(0xFF000) in q and "BelowNormal" in q, q)
        ok("friend is not kicked by game", "stopping" not in g.text()); c.close()
        ok("stops once friend leaves", g.until("server is OFF", 12)); ok("no backup during game", not glob.glob(g.d + "/backups/world-*.zip"))
        c, i, d = join(g.port, "Friend_1"); ok("join blocked during game", i == 0 and "in a game" in d, d); ok("status says closed", "Closed" in status(g.port))
        p.kill(); p = None; ok("game close noticed", g.until("game closed", 10)); ok("skipped backup is made after the game", g.until("backup saved", 10), g.text())
        c, i, d = join(g.port, "Friend_1"); ok("join works after game", i == 2, d); c.close()
    finally:
        if p: p.kill()
        g.end()
def slow():
    g = GK("slow", 27300, 6, **{"hold.seconds": 2})
    try:
        c, i, d = join(g.port, "Friend_1"); ok("slow start asks to rejoin", i == 0 and "waking" in d, d)
        ok("starting status shown", "Starting" in status(g.port)); ok("then becomes ready", g.until("server is RUNNING", 15))
        c, i, d = join(g.port, "Friend_1"); ok("rejoin works", i == 2); g.say("crash")
        ok("crash noticed", g.until("exited by itself, code 7", 10)); ok("off after crash", g.until("server is OFF", 5))
        c, i, d = join(g.port, "Friend_1"); ok("restarts after crash", i == 0 and g.until("server is RUNNING", 15, 2))
        g.say("gk stop"); ok("manual stop", g.until("server is OFF", 10, 2))
    finally: g.end()
def broken():
    g = GK("broken", 27400, 1, **{"frozen.seconds": 3, "stop.timeout.seconds": 2, "idle.empty.seconds": 60})
    try:
        c, i, d = join(g.port, "Friend_1"); time.sleep(2.5); g.say("crash"); ok("comes back by itself after a crash with players on", g.until("server is RUNNING", 15, 2), g.text()); c.close()
        time.sleep(2); g.say("freeze"); ok("frozen server is noticed", g.until("has not answered", 20), g.text()); ok("and closed by force", g.until("forcing it", 10)); ok("then it is off", g.until("server is OFF", 10, 2), g.text())
        c, i, d = join(g.port, "Friend_1"); ok("friend can wake it again", i == 2, d); c.close()
        q = subprocess.run([R + "/runtime/jdk/bin/java.exe", "--enable-native-access=ALL-UNNAMED", R + "/launcher/Gatekeeper.java", g.d + "/g.properties"], capture_output=True, text=True, timeout=30); ok("second launcher refuses politely", "already in use" in q.stdout, q.stdout + q.stderr)
    finally: g.end()

if len(sys.argv) > 1 and sys.argv[1] == "fake": fake(int(sys.argv[2]), float(sys.argv[3]))
else:
    def run(f):
        try: f()
        except Exception as e: ok(f.__name__ + " crashed", False, repr(e))
    ts = [threading.Thread(target=run, args=(f,)) for f in (normal, gaming, slow, broken)]
    [t.start() for t in ts]; [t.join() for t in ts]
    print(f"{sum(results)}/{len(results)} passed"); sys.exit(0 if all(results) else 1)
