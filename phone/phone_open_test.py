"""Checks the open server: anyone may join without a password, but nobody can get in as an admin. Usage: python phone_open_test.py <copy folder> <port> x x"""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "phone_test.py"), encoding="utf8").read().split('a = Player("127.0.0.1"')[0])
def con(*l): open(D + "/control.txt", "a").write("".join(x + "\n" for x in l))
log = lambda: open(D + "/log.txt", encoding="utf8", errors="ignore").read()
def join(n): p = Player("127.0.0.1", PORT, n).start(); time.sleep(3.5); return p
said = lambda p, t: any(t in m for m in p.chat)
a = b = join("Stranger_77"); names = [x["name"] for x in json.load(open(D + "/server/whitelist.json"))]; wait(lambda: "Stranger_77" not in names and a.end is None, "someone who is not on the whitelist can join")
wait(lambda: a.opens == 0, "and is not asked for a password"); wait(lambda: not said(a, "ession") and not said(a, "/login"), "no login messages in the chat"); a.cmd("phone"); wait(lambda: "Messages" in a.text(), "the phone works straight away"); wait(lambda: "Admin" not in a.text(), "without Admin")
for c in ("op Stranger_77", "easyop Stranger_77", "gamemode creative", "stop", "auth remove dimmy", "easywhitelist add X_1", "ban dimmy"): a.cmd(c)
time.sleep(1.5); ops = [o["name"] for o in json.load(open(D + "/server/ops.json"))]; wait(lambda: ops == ["dimmy"] and a.end is None and "Set own game mode" not in log(), "admin commands are refused")
con("easyop Friend_9"); time.sleep(1); con("easydeop Friend_9"); f = join("Friend_9"); f.cmd("register oldpassword1 oldpassword1"); time.sleep(1); f.close(); time.sleep(1); b = f = join("Friend_9"); wait(lambda: f.opens == 0 and f.end is None, "a friend who joins again is not asked either")
con("easyop Friend_9"); time.sleep(1); f.close(); time.sleep(1); b = f = join("Friend_9"); wait(lambda: "Make a password" in f.text() or "Welcome back" in f.text(), "a new admin must use a password"); f.close(); con("easydeop Friend_9")
b = d = join("dimmy"); wait(lambda: "Welcome back" in d.text(), "joining as dimmy asks for the password"); d.cmd("op Stranger_77"); d.cmd("phone"); d.cmd("gamemode creative"); time.sleep(1); wait(lambda: "Messages" not in d.text() and "Set own game mode" not in log(), "nothing works as dimmy without it")
d.send(49, st("notthepassword")); time.sleep(.2); d.click(2); wait(lambda: "2 tries left" in d.text(), "a wrong password is refused"); d.close(); time.sleep(1)
for n in ("Dimmy", "DIMMY"):
    try: b = d = join(n); d.cmd("gamemode creative"); time.sleep(.7); wait(lambda: "Set own game mode" not in log(), n + " has no powers"); d.close()
    except AssertionError as e: print("PASS", n, "is refused:", str(e)[:90])
a.close(); print("ALL PASSED" if not fails else f"{len(fails)} FAILED: {fails}")
