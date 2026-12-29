"""Two players without mods use the phone on the test copy. Usage: python phone_test.py <copy folder> <port> <client assets folder> <picture.png>"""
import io, json, os, re, secrets, struct, sys, threading, time, urllib.request, zipfile
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + "/tests"); from test_player import Bot, vi, st, rv, rs
from PIL import Image
D, PORT, ART, PIC = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4]
def nbt(f, t=None):
    if t is None: t = f.read(1)[0]
    u = lambda c, n: struct.unpack(">" + c, f.read(n))[0]; s = lambda: f.read(u("H", 2)).decode("utf-8", "surrogatepass")
    if t == 0: return None
    if t in (1, 2, 3, 4, 5, 6): return u("bhiqfd"[t - 1], (1, 2, 4, 8, 4, 8)[t - 1])
    if t == 8: return s()
    if t == 9: k = f.read(1)[0]; return [nbt(f, k) for _ in range(u("i", 4))]
    if t == 10:
        o = {}
        while (k := f.read(1)[0]): n = s(); o[n] = nbt(f, k)
        return o
    if t in (7, 11, 12): return [u({7: "b", 11: "i", 12: "q"}[t], {7: 1, 11: 4, 12: 8}[t]) for _ in range(u("i", 4))]
class Player(Bot):
    def start(b):
        r = b.join(); assert r["world"], r["error"]; b.pack = r["packs"][0]; b.title = b.kind = None; b.cid = b.state = 0; b.opens = b.closes = 0; b.items = {}; b.chat = []; b.end = None; b.got = {}; b.on_payload = getattr(b, 'on_payload', None); b.lock = threading.Lock(); b.send(44); threading.Thread(target=b.loop, daemon=True).start(); return b
    def loop(b):
        try:
            while True:
                i, g = b.recv()
                if i == 46: b.send(28, g.read(8))
                elif i == 74: n = rv(g); at = g.read(24); b.pos = struct.unpack('>3d', at); g.read(24); b.send(0, vi(n) + at + g.read(8))
                elif i == 61: b.cid = rv(g); b.kind = rv(g); b.title = nbt(g); b.opens += 1
                elif i == 19: c = rv(g); b.state = rv(g); b.slots = rv(g); b.items = {0: rv(g)} if b.slots else {}
                elif i == 21:
                    w = rv(g); rv(g); n = struct.unpack('>h', g.read(2))[0]
                    if w == b.cid: b.items[n] = rv(g)
                elif i == 18: b.closes += 1; b.title = None
                elif i == 125: b.chat.append(json.dumps(nbt(g)))
                elif i == 25: n = rs(g); b.on_payload and b.on_payload(n, g)
                elif i in (115, 117, 126, 141): b.got[i] = g.read()
                elif i == 33: b.end = g.read(); return
        except Exception as e: b.end = repr(e)
    def cmd(b, c): b.send(7, st(c))
    def click(b, slot): b.send(18, vi(b.cid) + vi(b.state) + struct.pack(">hb", slot, 0) + vi(0) + vi(0) + b"\0")
    def text(b): return " | ".join(t for t, _, _ in runs(b.title) if re.search(r"[!-~]", t)) if b.title else ""
def runs(c, font="minecraft:default", color=0x404040, out=None):
    out = [] if out is None else out
    if isinstance(c, str): c = {"text": c}
    font = c.get("font", font); k = c.get("color", color); color = int(k[1:], 16) if isinstance(k, str) and k[0] == "#" else {"white": 0xFFFFFF}.get(k, k)
    t = "".join(ch for ch in c.get("text", "") if not 0xE000 <= ord(ch) < 0xF900); t and out.append((t, font, color)); [runs(e, font, color, out) for e in c.get("extra", [])]; return out
def wait(f, what, secs=6):
    e = time.time() + secs
    while time.time() < e:
        try:
            if f(): print("PASS", what, flush=True); return True
        except Exception: pass
        time.sleep(.05)
    print("FAIL", what, "| A:", a.text()[:200], a.end, "| B:", b.text()[:200], b.end, "| chat:", [re.sub(r'.*?"(?:text|fallback)": "([^"]*)".*', r"\1", m)[:60] for m in a.chat[-3:]], flush=True); fails.append(what)
def draw(title, anvil):   # Minecraft's own text rules, using only the files from the downloaded pack
    im = Image.new("RGBA", (176, 234)); x = 60 if anvil else 8; base = (6 + 28 if anvil else 6) + 6
    def go(c, font="", color=0):
        nonlocal x
        if isinstance(c, str): c = {"text": c}
        font = c.get("font", font); k = c.get("color", color); color = int(k[1:], 16) if isinstance(k, str) and k[0] == "#" else 0xFFFFFF if k == "white" else k
        for ch in c.get("text", ""): 
            kind, *v = FONTS(font)[ch]
            if kind == "s": x += v[0]
            else:
                g, asc, adv = v; tint = Image.new("RGBA", g.size, tuple(color.to_bytes(3, "big")) + (255,)); px = Image.composite(Image.merge("RGBA", [*[q.point(lambda z, t=t: z * t // 255) for q, t in zip(g.split()[:3], color.to_bytes(3, "big"))], g.getchannel("A")]), Image.new("RGBA", g.size), g.getchannel("A")); y = base + 7 - asc
                full = Image.new("RGBA", im.size); full.paste(px, (x, y)); im.alpha_composite(full); x += adv
        for e in c.get("extra", []): go(e, font, color)
    go(title); return im
cache = {}
def FONTS(n):
    if n not in cache:
        m = {}
        for p in json.loads(Z.read("assets/phone/font/%s.json" % n.split(":")[1]))["providers"]:
            if p["type"] == "space": m.update({k: ("s", v) for k, v in p["advances"].items()}); continue
            ns, f = p["file"].split(":"); img = Image.open(io.BytesIO(Z.read(f"assets/{ns}/textures/{f}")) if ns == "phone" else f"{ART}/assets/{ns}/textures/{f}").convert("RGBA"); rows = p["chars"]; cw, chh = img.width // len(rows[0]), img.height // len(rows)
            assert p["ascent"] <= p["height"], p
            for j, r in enumerate(rows):
                for i, ch in enumerate(r):
                    if ch != "\0" and ch not in m: g = img.crop((i * cw, j * chh, i * cw + cw, j * chh + chh)); bb = g.getchannel("A").getbbox(); m[ch] = ("g", g, p["ascent"], (bb[2] if bb else 0) + 1)
        cache[n] = m
    return cache[n]
fails = []; shots = []
def shot(p, n, anvil=False): shots.append((n, draw(p.title, anvil)))
a = Player("127.0.0.1", PORT, "PhoneBotA").start(); b = Player("127.0.0.1", PORT, "PhoneBotB").start(); time.sleep(1)
Z = zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(a.pack["url"], timeout=20).read())); names = set(Z.namelist())
for f in ("assets/phone/font/ui.json", "assets/phone/items/blank.json", "assets/minecraft/lang/id_id.json", "assets/minecraft/textures/gui/sprites/container/anvil/text_field.png"):
    if f not in names: fails.append(f); print("FAIL missing from the texture pack:", f)
def shiftF(p): p.send(43, b"\x20"); time.sleep(.15); p.send(41, vi(8) + b"\0" * 8 + b"\0" + vi(0)); p.send(43, b"\0")
wait(lambda: b"orang" in a.got[126] and b"Survival" in a.got[126], "server name in the player list"); wait(lambda: b"modrinth.com" in a.got[141], "voice mod link in the pause menu")
wait(lambda: "Make a password" in a.text(), "login page opens by itself"); shiftF(a); a.cmd("phone"); time.sleep(1); wait(lambda: "Messages" not in a.text(), "phone stays shut before logging in")
PWF = D + "/bots.txt"; again = os.path.exists(PWF); pw = open(PWF).read() if again else secrets.token_hex(8); open(PWF, "w").write(pw); [p.cmd(f"login {pw}" if again else f"register {pw} {pw}") for p in (a, b)]; time.sleep(3)
if again:   # second run, after a restart
    b.cmd("phone"); wait(lambda: "PhoneBotA" in b.text() and "No messages" not in b.text(), "messages survived the restart"); a.close(); b.close(); print("ALL PASSED" if not fails else f"FAILED {fails}"); sys.exit()
wait(lambda: 117 not in a.got and 115 not in a.got, "no text pops up after login"); wait(lambda: a.title is None, "login page closes after /register"); wait(lambda: any("Welcome to" in m for m in a.chat), "new player gets the short guide")
o = a.opens; closed = a.closes; shiftF(a); wait(lambda: a.opens > o and "Messages" in a.text(), "Shift+F opens the phone"); wait(lambda: "2 online" in a.text(), "home shows 2 online"); shot(a, "Home, new")
a.click(1 + 9); wait(lambda: "PhoneBotB" in a.text(), "Messages lists the other player"); shot(a, "Contacts")
a.click(7 + 9); wait(lambda: "Say hi to" in a.text(), "tapping a friend opens the chat")
a.click(4 + 9 * 7); wait(lambda: "To PhoneBotB" in a.text(), "typing screen opens"); shot(a, "Typing", True)
for t in ("h", "he", "hello from a player with no mods, long enough"): a.send(49, st(t)); time.sleep(.1)
a.click(2); wait(lambda: "hello from a player" in a.text(), "typed message is sent and shown")
wait(lambda: any("Shift+F" in m and "hello" in m for m in b.chat), "friend gets a pop-up"); b.cmd("phone"); wait(lambda: "hello" in b.text() and "Messages" in b.text(), "friend sees it on their home screen"); shot(b, "Home, unread")
b.click(1 + 9); wait(lambda: "Online" in b.text(), "friend's contact list"); shot(b, "Contacts, unread"); b.click(1 + 9); wait(lambda: "hello from" in b.text(), "friend opens the chat")
b.click(4 + 9 * 7); wait(lambda: "To PhoneBotA" in b.text(), "friend opens typing"); b.click(3 + 9 + 1); wait(lambda: "need help!" in b.text(), "quick reply is sent"); wait(lambda: "need help!" in a.text(), "reply appears live on the open phone")
a.click(4 + 9 * 7); wait(lambda: "To PhoneBotB" in a.text(), "typing again"); a.click(1); wait(lambda: "I'm at" in a.text(), "location is sent")
a.click(4 + 9 * 7); wait(lambda: "To PhoneBotB" in a.text(), "typing again"); a.send(49, st("y" * 300)); time.sleep(.3); a.click(2); wait(lambda: a.text().count("y") - a.text().count("Type") - a.text().count("player") == 50 and a.end is None, "impossible 300-letter text is cut to 50")
a.click(4 + 9 * 7); wait(lambda: "To PhoneBotB" in a.text(), "typing again"); a.send(49, st("x" * 49 + "\u00e9")); time.sleep(.3); a.click(2); wait(lambda: a.text().count("xxxxx") >= 2 and "x?" in a.text(), "longest message with an accent wraps to more lines"); shot(a, "Chat")
a.click(2 + 81); wait(lambda: "PhoneBotB" in a.text() and "Type a" not in a.text(), "Back works"); a.click(4 + 81); wait(lambda: "Teleport" in a.text(), "Home works")
wait(lambda: a.closes == closed, "switching screens never closes the window"); a.click(6 + 81); wait(lambda: a.closes > closed, "Close works")
j = json.load(open(D + "/server/world/phone_messages.json")); wait(lambda: sum(len(t) for t in j["threads"].values()) == 5, "5 messages saved in the world folder")
time.sleep(.3); wait(lambda: a.end is None and b.end is None, "both players still connected"); a.close(); b.close()
sheet = Image.new("RGB", (len(shots[:4]) * 546 + 18, (len(shots) + 3) // 4 * 720 + 18), "#20262e")
for i, (n, im) in enumerate(shots): im = im.resize((528, 702), 0); im = im.crop((0, 0, 528, 684)); sheet.paste(im, (18 + i % 4 * 546, 18 + i // 4 * 720), im)
sheet.save(PIC); print("ALL PASSED" if not fails else f"{len(fails)} FAILED: {fails}")
