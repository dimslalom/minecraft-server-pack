"""Runs a throwaway copy of the server with the phone in it, on port 27565. Type commands into control.txt in the copy's folder; 'quit' ends it.
For now anyone can join without a password, except admins. With the word strict, the whitelist and login are on for everyone.
With the word keep, it starts the copy from last time again."""
import json, os, shutil, subprocess, sys, tempfile, time
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); D = os.path.join(tempfile.gettempdir(), "minecraft-phone-test"); S = D + "/server"
def edit(p, *kv):
    s = open(p, encoding="utf8").read()
    for a, b in kv: assert a in s or b in s, (p, a); s = s.replace(a, b)
    open(p, "w", encoding="utf8").write(s)
if "keep" not in sys.argv:
    shutil.rmtree(D, True); shutil.copytree(R + "/server", S, ignore=lambda p, n: ["logs", "session.lock"] if os.path.basename(p) in ("server", "world") else [])
    edit(S + "/server.properties", ("server-port=25570", "server-port=27570"), ("motd=Friends server", "motd=PHONE TEST COPY"))
    shutil.copy(R + "/settings/EasyAuth/extended.conf", S + "/config/EasyAuth/extended.conf")
    A = S + "/config/polymer/auto-host.json"; j = json.load(open(A, encoding="utf8")); j["enabled"] = True; j["settings"] = {"forced_address": ""}; json.dump(j, open(A, "w", encoding="utf8"))
    w = json.load(open(S + "/whitelist.json")); w += [{"uuid": f"00000000-0000-3000-8000-{i:012d}", "name": n} for i, n in enumerate(("PhoneBotA", "PhoneBotB", "TestFriend", "PhoneBotC", "PhoneBotD", "PhoneBotE", "PhoneBotF", "PhoneBotG", "PhoneBotH", "PhoneBotI", "PhoneBotJ", "PhoneBotK", "PhoneBotL"))]; json.dump(w, open(S + "/whitelist.json", "w"))
    shutil.copy(R + "/phone/phone.jar", S + "/mods/phone.jar")
    [shutil.copy(R + "/downloads/voice/" + f, S + "/mods/" + f) for f in os.listdir(R + "/downloads/voice") if f.startswith("voicechat")]
    os.makedirs(S + "/config/voicechat", exist_ok=True); open(S + "/config/voicechat/voicechat-server.properties", "w").write("port=27566\nbind_address=127.0.0.1\n")
    shutil.copy(R + "/gatekeeper.properties", D); shutil.copy(R + "/server-icon.png", D); edit(D + "/gatekeeper.properties", ("listen.port=25565", "listen.port=27565"), ("server.port=25570", "server.port=27570"), ("{root}/runtime", R.replace("\\", "/") + "/runtime"), ("backup.min.minutes=360", "backup.min.minutes=999999"), ("idle.empty.seconds=600", "idle.empty.seconds=1800"), ("voice.address=\n", "voice.address=127.0.0.1:27566\n"))
    if "strict" in sys.argv:
        edit(S + "/server.properties", ("white-list=false", "white-list=true"), ("enforce-whitelist=false", "enforce-whitelist=true")); edit(D + "/gatekeeper.properties", ("whitelist.check=false", "whitelist.check=true"))
    else:
        edit(S + "/server.properties", ("white-list=true", "white-list=false"), ("enforce-whitelist=true", "enforce-whitelist=false")); edit(D + "/gatekeeper.properties", ("whitelist.check=true", "whitelist.check=false"))
        edit(S + "/config/EasyAuth/extended.conf", ("skip-all-auth-checks=false", "skip-all-auth-checks=true"), ("skip-all-auth-checks-not-for-registered-players=true", "skip-all-auth-checks-not-for-registered-players=false"))
C = D + "/control.txt"; open(C, "w").close(); log = open(D + "/log.txt", "w", encoding="utf8")
P = subprocess.Popen([R + "/runtime/jdk/bin/java.exe", "-Dstdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED", R + "/launcher/Gatekeeper.java", D + "/gatekeeper.properties"], stdin=subprocess.PIPE, stdout=log, stderr=log, text=True)
print("copy in", D, flush=True); n = 0
while P.poll() is None:
    L = open(C, encoding="utf8").read().splitlines()
    for l in L[n:]:
        if l == "quit": 
            P.stdin.write("gk stop\n"); P.stdin.flush(); e = time.time() + 60
            while time.time() < e and not open(D + "/log.txt", encoding="utf8", errors="ignore").read().rstrip().endswith("server is OFF"): time.sleep(.5)
            P.terminate(); break
        P.stdin.write(l + "\n"); P.stdin.flush()
    n = len(L); time.sleep(.5)
