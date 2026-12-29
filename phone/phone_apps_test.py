"""Tries every app on the test copy with two players without mods. Usage: as phone_test.py, plus the part: calls, places or world. The parts can run at the same time."""
import math, os, re, sys
__file__ = os.path.abspath(__file__); from voice_player import Voice
exec(open(os.path.dirname(__file__) + "/phone_test.py", encoding="utf8").read().split("a = Player(")[0])
slot = lambda col, y: col + 9 * ((y - 18) // 18 if y <= 108 else 9 if y == 198 else 6 + (y - 140) // 18)
def tap(p, col, y): p.click(slot(col, y))
def con(*c): open(D + "/control.txt", "a").write("".join(x + "\n" for x in c))
def die(p, name):      # waits for the real death, because Respawn does nothing before it
    count = lambda: open(D + "/log.txt", encoding="utf8", errors="ignore").read().count(name + " was killed"); n = count(); con("kill " + name); e = time.time() + 6
    while count() == n and time.time() < e: time.sleep(.05)
    time.sleep(.3); p.send(12, vi(0)); time.sleep(1); p.send(44)
def app(p, i, text):
    p.cmd("phone"); e = time.time() + 4
    while not ("Graves" in p.text() and "Claims" in p.text()) and time.time() < e: time.sleep(.02)
    tap(p, (1, 4, 7)[i % 3], (36, 72, 108)[i // 3]); return wait(lambda: text in p.text(), f"app {i} opens: {text}")
def row(p, name):      # finds a friend's line, turning pages if needed
    for _ in range(6):
        for y in (36, 72, 108):
            if any(t.startswith(name) and f == f"phone:y{y}" for t, f, _ in runs(p.title)): return y
        old = p.text(); tap(p, 8, 18); e = time.time() + 1
        while p.text() == old and time.time() < e: time.sleep(.02)
    fails.append("no line for " + name); print("FAIL no line for", name, "|", p.text()[:200]); return 36
PART = sys.argv[5]; NA, NB = {"calls": ("PhoneBotC", "PhoneBotD"), "places": ("PhoneBotF", "PhoneBotG"), "world": ("PhoneBotH", "PhoneBotI")}[PART]
a = Player("127.0.0.1", PORT, NA).start(); b = Player("127.0.0.1", PORT, NB).start(); a.name, b.name = NA, NB; time.sleep(1)
Z = zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(a.pack["url"], timeout=20).read())); pw = secrets.token_hex(8); [p.cmd(f"register {pw} {pw}") for p in (a, b)]; time.sleep(3); said = lambda p, t: any(t in m for m in p.chat)
mode = "creative" if PART == "calls" else "survival"; con(f"gamemode {mode} {NA}", f"gamemode {mode} {NB}")
if PART != "calls":      # so the group call test does not ring here
    for p in (a, b): app(p, 8, "Settings"); tap(p, 7, 36); time.sleep(.2); p.click(slot(6, 198))
if PART == "calls":
    app(b, 8, "Settings"); wait(lambda: "Admin" not in b.text(), "Admin is hidden from normal players"); b.click(slot(1, 108)); time.sleep(.3); wait(lambda: "Kick" not in b.text(), "and can't be opened by tapping its spot"); b.click(slot(6, 198))
    # calls are off without the voice mod
    app(a, 1, "Calls need a voice mod"); shot(a, "No voice mod"); n = a.closes; tap(a, 7, 158); wait(lambda: a.closes > n and said(a, "Simple Voice Chat"), "links are shown in chat")
    app(a, 0, "Online"); tap(a, 7, row(a, "PhoneBotD")); wait(lambda: "Say hi" in a.text(), "chat opens"); tap(a, 7, 18); wait(lambda: "Calls need a voice mod" in a.text(), "the chat's call button explains it too")
    a.cmd("phone"); time.sleep(.3); shot(a, "Home, calls off")
    va = Voice(a); wait(lambda: va.linked, "voice mod connects by itself"); wait(lambda: va.host == "127.0.0.1:27566", "and gets the address from our settings"); wait(lambda: said(a, "Voice chat is connected"), "player is told")
    app(a, 1, "Group"); wait(lambda: "No voice mod" in a.text(), "friends without the mod are marked"); shot(a, "Friends without the mod"); tap(a, 7, row(a, "PhoneBotD")); wait(lambda: "Say hi" in a.text(), "tapping them opens a chat instead"); shot(a, "Chat, can't call"); tap(a, 7, 18); time.sleep(.4); wait(lambda: "Say hi" in a.text() and not said(b, "is calling you"), "and they can't be rung")
    vb = Voice(b); wait(lambda: vb.linked, "friend's voice connects")
    # nearby talking, and impostors
    e = Player("127.0.0.1", PORT, "PhoneBotE").start(); e.name = "PhoneBotE"; ve = Voice(e); wait(lambda: ve.linked, "third voice connects"); con("tp PhoneBotD PhoneBotC", "tp PhoneBotE PhoneBotC"); time.sleep(1.2)
    for _ in range(5): va.say(b"near"); time.sleep(.05)
    ve.say(b"fake"); time.sleep(.6); wait(lambda: vb.heard_from(va, b"near"), "friends nearby hear you"); wait(lambda: not ve.heard_from(va, b"near"), "someone who has not logged in hears nothing"); wait(lambda: not vb.heard_from(ve, b"fake"), "and can't be heard"); e.cmd(f"register {pw} {pw}"); con("gamemode creative PhoneBotE"); time.sleep(2)
    # a call
    app(a, 1, "Ready to talk"); shot(a, "Calls"); tap(a, 7, row(a, "PhoneBotD")); wait(lambda: "Calling" in a.text() and "Ringing" in a.text(), "call starts ringing"); wait(lambda: said(b, "is calling you"), "friend hears it with the phone closed")
    b.cmd("phone"); wait(lambda: "is calling you" in b.text(), "their phone shows the call"); shot(b, "Incoming call"); tap(b, 7, 158); wait(lambda: "Call 0 min" in b.text() and "Call 0 min" in a.text(), "answering connects both"); con("execute in minecraft:overworld run tp PhoneBotD ~3000 200 ~3000"); time.sleep(1.5)
    for _ in range(30): va.say(b"far"); time.sleep(.04)
    wait(lambda: 3 in vb.heard_from(va, b"far"), "heard from 3000 blocks away"); wait(lambda: not ve.heard_from(va, b"far"), "someone standing next to you does not hear the call")
    t = time.time() + 3
    while "Talking" not in b.text() and time.time() < t: va.say(b"far"); time.sleep(.04)
    wait(lambda: "Talking" in b.text(), "phone shows who is talking"); shot(b, "In a call")
    tap(a, 1, 158); wait(lambda: "Muted" in a.text(), "mute"); time.sleep(.3); va.say(b"secret"); time.sleep(.5); wait(lambda: not vb.heard_from(va, b"secret"), "muted voice is not sent"); tap(a, 1, 158); wait(lambda: "Muted" not in a.text(), "unmute"); time.sleep(.2); va.say(b"again"); wait(lambda: vb.heard_from(va, b"again"), "heard again")
    die(b, "PhoneBotD"); time.sleep(.5); va.say(b"alive"); wait(lambda: vb.heard_from(va, b"alive"), "the call survives dying"); b.cmd("phone"); wait(lambda: "Call in progress" in b.text(), "and is still on the phone"); tap(b, 1, 158); wait(lambda: "Call 0 min" in b.text(), "back to the call")
    # group, dropout
    tap(a, 4, 158); wait(lambda: "Add to call" in a.text(), "add a friend"); tap(a, 7, row(a, "PhoneBotE")); wait(lambda: said(e, "is calling you"), "third friend is rung"); e.cmd("phone"); wait(lambda: "invites you" in e.text(), "invited to the call"); tap(e, 7, 158); wait(lambda: "Group call" in a.text() and "Ringing" not in a.text(), "all three are in the call"); shot(a, "Group call"); time.sleep(.3)
    ve.say(b"hi all"); wait(lambda: va.heard_from(ve, b"hi all") and vb.heard_from(ve, b"hi all"), "everyone hears the third friend")
    vb.quiet = True; wait(lambda: "Reconnecting" in a.text(), "a dropped connection is shown", 25); shot(a, "Dropout"); vb.linked = False; vb.quiet = False; wait(lambda: vb.linked, "voice reconnects"); wait(lambda: "Reconnecting" not in a.text(), "and is back in the call"); time.sleep(1.2); va.say(b"back"); wait(lambda: vb.heard_from(va, b"back"), "with sound")
    tap(e, 7, 158); wait(lambda: "PhoneBotE" not in a.text() and "Call 0 min" in a.text(), "one leaves, the call goes on"); time.sleep(.3); va.say(b"without e"); time.sleep(.5); wait(lambda: not [k for k in ve.heard_from(va, b"without e") if k == 3], "and no longer hears it")
    tap(a, 4, 198); wait(lambda: "Call in progress" in a.text(), "home shows the call"); tap(b, 7, 158); wait(lambda: "Call in progress" not in a.text(), "hanging up ends it for both"); b.click(slot(6, 198)); e.close()
    app(a, 1, "Group"); tap(a, 7, row(a, "PhoneBotD")); wait(lambda: "Ringing" in a.text(), "second call rings"); tap(a, 7, 158); time.sleep(.3); b.cmd("phone"); wait(lambda: "(missed call)" in b.text(), "missed call is noted")
    app(b, 8, "Settings"); shot(b, "Settings"); tap(b, 7, 36); time.sleep(.3); app(a, 1, "Calls are off"); app(b, 8, "Settings"); tap(b, 7, 36); tap(b, 4, 72); time.sleep(.3); tap(b, 4, 198); wait(lambda: "Messages" in b.text(), "home again"); shot(b, "Case colour"); b.click(slot(6, 198))
elif PART == "places":
    # homes
    app(a, 3, "No homes yet"); tap(a, 4, 158); wait(lambda: "Name this home" in a.text(), "home name screen"); shot(a, "Name a home", True); a.send(49, st("my base!")); time.sleep(.2); a.click(2); wait(lambda: "my_base" in a.text(), "home is saved and listed"); shot(a, "Homes")
    tap(a, 7, 36); wait(lambda: "Delete" in a.text(), "home page"); shot(a, "One home"); n = a.closes; tap(a, 7, 158); wait(lambda: a.closes > n, "Go closes the phone and teleports"); time.sleep(5.5)
    app(a, 3, "my_base"); tap(a, 1, 36); wait(lambda: "Delete" in a.text(), "home page again"); tap(a, 1, 158); wait(lambda: "Delete my_base?" in a.text(), "asks before deleting"); shot(a, "Confirm"); tap(a, 7, 158); wait(lambda: "No homes yet" in a.text(), "home is deleted", 12)
    # teleport
    app(a, 2, "Spawn"); shot(a, "Teleport"); tap(a, 7, row(a, "PhoneBotG")); wait(lambda: "Go there" in a.text(), "teleport choices"); tap(a, 1, 158); wait(lambda: "Asked PhoneBotG" in a.text(), "request sent"); app(b, 2, "Wants to come"); tap(b, 7, 36); wait(lambda: "Accept?" in b.text(), "request page"); shot(b, "Request"); n = b.closes; m = len(a.chat); tap(b, 7, 158); wait(lambda: b.closes > n, "Yes closes the phone"); wait(lambda: any("accepted" in x for x in a.chat[m:]), "the friend is told"); a.click(slot(6, 198)); time.sleep(1)
    print("   teleport messages:", [re.sub(r'.*?"(?:text|fallback)": "([^"]*)".*', r"\1", m)[:80] for m in a.chat[m:]][:6])
else:
    # map, admin
    con("easyop PhoneBotH"); time.sleep(1); app(a, 6, "Closer"); shot(a, "Map"); print("   map size:", len(json.dumps(a.title)) // 1024, "KB,", len(runs(a.title)), "pieces"); tap(a, 7, 158); time.sleep(.6); shot(a, "Map, further"); app(a, 8, "Settings"); tap(a, 1, 108); wait(lambda: "Invite" in a.text(), "admin page opens"); shot(a, "Admin")
    tap(a, 1, 72); wait(lambda: "It is day now" in a.text(), "day works"); tap(a, 7, 108); wait(lambda: "Running smoothly" in a.text(), "server page"); shot(a, "Server"); app(a, 8, "Settings"); tap(a, 1, 108); wait(lambda: "Invite" in a.text(), "admin page opens"); tap(a, 1, 36); wait(lambda: "Exact Minecraft name" in a.text(), "invite screen"); a.send(49, st("Test_Invite")); time.sleep(.2); a.click(2); wait(lambda: "Test_Invite can join now" in a.text() and any(x["name"] == "Test_Invite" for x in json.load(open(D + "/server/whitelist.json"))), "invite adds to the whitelist"); con("easywhitelist remove Test_Invite")
    # claims
    app(a, 5, "No claims yet"); a.click(slot(6, 198)); con("item replace entity PhoneBotH hotbar.0 with goml:makeshift_claim_anchor", "execute at PhoneBotH run setblock ~2 ~ ~ minecraft:stone", "execute at PhoneBotH run setblock ~2 ~1 ~ minecraft:air"); time.sleep(1.2)
    x, y, z = (math.floor(v) for v in a.pos); x += 2; a.send(66, vi(0) + struct.pack(">Q", (x & 0x3FFFFFF) << 38 | (z & 0x3FFFFFF) << 12 | y & 0xFFF) + vi(1) + struct.pack(">3f", .5, 1, .5) + b"\0\0" + vi(1)); time.sleep(1)
    app(a, 5, "wide"); shot(a, "Claims"); tap(a, 7, 36); wait(lambda: "Nobody else can build" in a.text(), "claim page"); tap(a, 1, 108); wait(lambda: "Trust who?" in a.text(), "pick a friend"); tap(a, 7, row(a, "PhoneBotI")); wait(lambda: "Can build: PhoneBotI" in a.text(), "friend is trusted"); shot(a, "One claim"); n = a.closes; tap(a, 1, 158); wait(lambda: a.closes > n, "Edges closes the phone"); app(a, 5, "wide"); tap(a, 7, 36); wait(lambda: "Can build" in a.text(), "claim page again"); app(b, 5, "PhoneBotH's"); tap(a, 7, 108); wait(lambda: "Untrust who?" in a.text(), "untrust list"); tap(a, 7, 36); wait(lambda: "Nobody else can build" in a.text(), "friend is untrusted")
    # graves
    app(b, 4, "No graves"); b.click(slot(6, 198)); con("give PhoneBotI minecraft:diamond 5"); time.sleep(.8); die(b, "PhoneBotI"); time.sleep(1.5)
    app(b, 4, "item,"); shot(b, "Graves"); tap(b, 7, 36); wait(lambda: "XP" in b.text(), "grave page"); shot(b, "One grave"); n = b.opens; tap(b, 7, 158); wait(lambda: b.opens > n and not b.text().count("XP"), "looking inside opens the grave")
wait(lambda: a.end is None and b.end is None, "both players still connected"); a.close(); b.close(); con(f"easydeop {NA}")
sheet = Image.new("RGB", (8 * 362 + 10, (len(shots) + 7) // 8 * 478 + 10), "#20262e")
for i, (n, im) in enumerate(shots): im = im.resize((352, 468), 0).crop((0, 0, 352, 456)); sheet.paste(im, (10 + i % 8 * 362, 10 + i // 8 * 478), im)
sheet.save(PIC); print("ALL PASSED" if not fails else f"{len(fails)} FAILED: {fails}")
