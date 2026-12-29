"""Tries every mod in downloads/newmods on a throwaway copy of the server, joining as a player with no mods.
Usage: python tests/mod_trial.py [part of a jar name to skip ...] [--again]"""
import glob, json, os, shutil, subprocess, sys, threading, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); from test_player import Bot
import re, tempfile
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); D = os.path.join(tempfile.gettempdir(), "minecraft-mod-trial"); S = D + r"\server"
shutil.rmtree(D, True); shutil.copytree(R + r"\server", S, ignore=lambda p, n: ["logs"] if p == R + r"\server" else [])
skip = [a for a in sys.argv[1:] if not a.startswith('--')]
for j in glob.glob(R + r"\downloads\newmods\*.jar"):
    if not any(x in os.path.basename(j) for x in skip): shutil.copy(j, S + r"\mods")
def edit(p, *kv):
    s = open(p, encoding="utf8").read()
    for a, b in kv: assert a in s, (p, a); s = s.replace(a, b)
    open(p, "w", encoding="utf8").write(s)
edit(S + r"\server.properties", ("server-port=25570", "server-port=27570"))
A = S + r"\config\polymer\auto-host.json"
if os.path.exists(A):
    j = json.load(open(A, encoding="utf8")); j["enabled"] = True; j["settings"] = {"forced_address": ""}; json.dump(j, open(A, "w", encoding="utf8"))
w = json.load(open(S + r"\whitelist.json")); w.append({"uuid": "00000000-0000-3000-8000-000000000001", "name": "PackBot"}); json.dump(w, open(S + r"\whitelist.json", "w"))
shutil.copy(R + r"\gatekeeper.properties", D); edit(D + r"\gatekeeper.properties", ("listen.port=25565", "listen.port=27565"), ("server.port=25570", "server.port=27570"), ("{root}/runtime", R.replace("\\", "/") + "/runtime"))
log = open(D + r"\log.txt", "w", encoding="utf8"); P = subprocess.Popen([R + r"\runtime\jdk\bin\java.exe", "-Dstdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED", R + r"\launcher\Gatekeeper.java", D + r"\gatekeeper.properties"], stdin=subprocess.PIPE, stdout=log, stderr=log, text=True)
text = lambda: open(D + r"\log.txt", encoding="utf8", errors="ignore").read()
def until(x, s, n=1):
    e = time.time() + s
    while time.time() < e:
        if text().count(x) >= n: return True
        time.sleep(.3)
    return False
def say(x): P.stdin.write(x + "\n"); P.stdin.flush()
try:
    until("listening on", 20); t = time.time(); say("gk start"); up = until("server is RUNNING", 100) and "exited by itself" not in text(); print("server started:", up, round(time.time() - t), "s")
    if up:
        for k in range(12):
            b = Bot("127.0.0.1", 27565, "PackBot", "localhost"); r = b.join(); print("unmodded join:", json.dumps(r)[:1500]); time.sleep(3); b.close()
            if r["world"] or "generat" not in r["error"].lower(): break
            time.sleep(4)
        for c in ("easywhitelist remove PackBot", "datapack list enabled", "locate structure #minecraft:village"): say(c); time.sleep(1)
        t = time.time(); say("gk stop"); print("stopped:", until("server is OFF", 100), round(time.time() - t), "s", "| forced:", "forcing" in text())
except Exception as e: print('TRIAL ERROR', repr(e))
if 'STARTING' in text() and P.poll() is None and not text().rstrip().endswith('server is OFF'): say('gk stop'); until('server is OFF', 60)
first = text(); print('backpack error on first start:', "Server Backpack's" in first)
if '--again' in sys.argv:
    n = first.count('server is RUNNING'); m = len(first); say('gk start'); print('second start:', until('server is RUNNING', 60, n + 1)); print('backpack error on second start:', "Server Backpack's" in text()[m:]); say('gk stop'); until('server is OFF', 40, text().count('server is OFF') + 1)
P.terminate()
print("--- log problems"); seen = set()
for l in text().splitlines():
    k = l.split("]: ", 1)[-1][:120]
    if any(x in l for x in ("ERROR", "FATAL", "Exception", "requires", "Incompatible", "overwrit", "WARN", "exited by itself")) and k not in seen: seen.add(k); print(l[:230])
    if len(seen) > 45: break
