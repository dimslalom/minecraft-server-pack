"""Registers and logs in with the phone, and tries to get around it. Usage: python phone_login_test.py <copy folder> <port> <client assets folder> <picture.png>"""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "phone_test.py"), encoding="utf8").read().split('a = Player("127.0.0.1"')[0])
def con(*l): open(D + "/control.txt", "a").write("".join(x + "\n" for x in l))
log = lambda: open(D + "/log.txt", encoding="utf8", errors="ignore").read()
def join(n): global a; a = Player("127.0.0.1", PORT, n).start(); return a
def typed(t): a.send(49, st(t)); time.sleep(.15); a.click(2)
def leave(): a.close(); time.sleep(1.2)
def page(t, what): return wait(lambda: t in a.text(), what)
def shot2(n, t):      # adds typed letters behind the picture, as the game does
    im = draw(a.title, True); under = Image.new("RGBA", im.size); x = 60; y = 6 + 52
    for ch in t:
        g = Image.open(f"{ART}/assets/minecraft/textures/font/ascii.png").convert("RGBA").crop((ord(ch) % 16 * 8, ord(ch) // 16 * 8, ord(ch) % 16 * 8 + 8, ord(ch) // 16 * 8 + 8)); under.paste(g, (x, y), g); x += g.getchannel("A").getbbox()[2] + 1
    back = Image.new("RGBA", im.size, "#000000"); back.alpha_composite(under); back.alpha_composite(im); shots.append((n, back))
b = join("PhoneBotJ"); Z = zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(a.pack["url"], timeout=20).read()))
PW = 'P@ss "w\\x' + secrets.token_hex(4); BAD = "wrong" + secrets.token_hex(4)
page("Make a password", "a new player is asked for a password, without typing a command"); wait(lambda: all(a.items.get(i) for i in (0, 1, 2)), "the text box can be typed in"); shot2("New player", "")
a.click(2); page("Type a password first", "empty password is refused"); typed("abc"); page("too short", "short password is refused"); shot2("Too short", "")
a.send(49, st(PW)); time.sleep(.2); shot2("Hidden", "mypassword12"); a.click(1); page("Hide", "Show works"); shot2("Shown", "mypassword12"); a.click(2); page("Type it again", "and keeps what was typed"); shot2("Again", "")
typed(BAD); page("didn't match", "a typo is caught"); typed(PW); page("Type it again", "second try"); typed(PW); page("Messages", "registered, and the phone's home opens")
wait(lambda: not any(PW in m or "/register" in m or "/login" in m for m in a.chat), "chat never mentions commands or the password"); wait(lambda: 117 not in a.got, "no name pops up"); con("give PhoneBotJ diamond 5"); time.sleep(.8); leave()
join("PhoneBotJ"); page("Welcome back", "next time it asks to log in"); shot2("Log in", "")
# getting around it
a.send(18, vi(0) + vi(0) + struct.pack(">hb", 36, 1) + vi(4) + vi(0) + b"\0"); a.send(41, vi(3) + b"\0" * 9 + vi(0)); a.cmd("phone"); a.cmd("home"); time.sleep(1); wait(lambda: "Welcome back" in a.text() and "Messages" not in a.text(), "nothing else opens before login")
n = a.opens; a.send(19, vi(a.cid)); time.sleep(.5); a.send(18, vi(0) + vi(0) + struct.pack(">hb", 36, 1) + vi(4) + vi(0) + b"\0"); wait(lambda: a.opens > n, "the page comes back if it is closed")
typed(BAD); page("2 tries left", "wrong password"); shot2("Wrong", ""); typed(BAD); page("1 try left", "wrong again"); typed(PW); wait(lambda: a.title is None, "right password closes the page"); a.cmd("phone"); page("Messages", "and the phone works")
con("clear PhoneBotJ diamond 0"); wait(lambda: "Found 5 matching item" in log(), "no items could be dropped before login"); leave()
join("PhoneBotJ"); page("Welcome back", "log in again"); a.click(0); wait(lambda: a.end is not None and b"See you soon" in bytes(a.end) if isinstance(a.end, bytes) else False, "Leave works"); leave()
join("PhoneBotJ"); page("Welcome back", "log in again")
for _ in range(3): typed(BAD); time.sleep(.7)
wait(lambda: a.end is not None, "three wrong passwords and you are out"); leave()
try: join("PhoneBotJ"); fails.append("let back in"); print("FAIL let back in too soon"); leave()
except AssertionError as e: wait(lambda e=e: "loginTriesExceeded" in str(e), "and must wait before trying again")
join("PhoneBotK"); page("Make a password", "another new player"); a.cmd(f"register {BAD} {BAD}"); wait(lambda: a.title is None, "typing /register still works"); leave(); join("PhoneBotK"); page("Welcome back", "asked again"); a.cmd(f"login {BAD}"); wait(lambda: a.title is None, "typing /login still works"); wait(lambda: a.end is None, "still connected"); a.close()
wait(lambda: PW not in log() and BAD not in log(), "passwords are never written to the log")
sheet = Image.new("RGB", (len(shots) * 362 + 10, 476), "#20262e")
for i, (n, im) in enumerate(shots): im = im.resize((352, 468), 0).crop((0, 0, 352, 456)); sheet.paste(im, (10 + i * 362, 10), im)
sheet.save(PIC); print("ALL PASSED" if not fails else f"{len(fails)} FAILED: {fails}")
