"""Opens every page of the phone's Wiki as a normal player. Usage: python phone_wiki_test.py <copy folder> <port> <client assets folder> <picture.png>"""
import os
H = os.path.dirname(os.path.abspath(__file__)); exec(open(H + "/phone_test.py", encoding="utf8").read().split('a = Player("127.0.0.1"')[0])
raw = []
class P(Player):
    def recv(b): i, g = super().recv(); raw.append((i, g.getvalue())); return i, g
slot = lambda col, y: col + 9 * ((y - 18) // 18 if y <= 108 else 9 if y == 198 else 6 + (y - 140) // 18)
shots = []
def tap(col, y, change=True):
    old = a.text(); a.click(slot(col, y)); e = time.time() + 3
    while change and a.text() == old and time.time() < e: time.sleep(.02)
    time.sleep(.05)
def body(): return [t for t, f, _ in runs(a.title) if f.split(":y")[-1].isdigit() and 36 <= int(f.split(":y")[1]) <= 134]
def shot(): shots.append(draw(a.title, False))
def pick(i):
    for _ in range(i // 9): tap(8, 18)
    tap((1, 4, 7)[i % 3], (36, 72, 108)[i % 9 // 3])
book, now = [], None      # [name, topics or None, words, buttons]
for l in open(H + "/wiki.txt", encoding="utf8").read().splitlines():
    if l[:3] in ("== ", "-- "): now = [l[3:].split("|")[0].strip(), [], "", {}]; (book if l[0] == "=" else book[-1][1]).append(now)
    elif l.startswith("!"): k, v = l[1:].split("=", 1); now[3][k] = v
    elif l and l[0] != "#": now[2] += " " + l.removeprefix("> ")
a = b = P("127.0.0.1", PORT, "Reader_1").start(); time.sleep(3); Z = zipfile.ZipFile(io.BytesIO(urllib.request.urlopen(a.pack["url"], timeout=20).read()))
a.cmd("phone"); wait(lambda: "Wiki" in a.text() and "Settings" in a.text() and "Admin" not in a.text(), "Wiki is on the home screen"); shot(); tap(4, 108); wait(lambda: "Travel" in a.text(), "it opens"); shot()
pages = 0; bad = []
def read(t, path):
    global pages
    words = ""
    while True:
        words += " " + " ".join(body()); pages += 1
        if t[0] in ("Start here", "Claims", "First machine", "Power", "Moving items") and len(shots) < 11: shot()
        m = re.search(r"(\d+)/(\d+)", a.text())
        if not m or m[1] == m[2]: break
        tap(8, 18)
    want = " ".join(t[2].split()); seen = " ".join(words.split())
    for w in want.split():
        if w not in seen.split(): bad.append((path, w))
    if any(x.endswith("..") for x in seen.split()): bad.append((path, "cut off"))
def top():      # by the Home button when possible: typing /phone too often counts as spam
    a.click(slot(4, 198)) if " online" in a.text() else a.cmd("phone"); e = time.time() + 3; [time.sleep(.02) for _ in iter(lambda: "Graves" not in a.text() and time.time() < e, False)]; tap(4, 108)
for i, c in enumerate(book):
    for j, t in enumerate(c[1] or [c]):
        top(); pick(i)
        if c[1]: pick(j)
        read(t, c[0] + " / " + t[0])
        if "recipe" in t[3]:
            n = a.opens; old = a.text(); a.click(slot(1, 158)); time.sleep(.35)
            if a.opens == n or a.text() == old: bad.append((t[0], "recipe did not open"))
        if t[0] == "First machine":
            top(); pick(i); pick(j); raw.clear(); a.click(slot(4, 158)); wait(lambda: any(b"Getting Started" in g for _, g in raw), "the factory guidebook opens at the right page")
        if t[0] == "Cooking":
            top(); pick(i); a.click(slot(7, 158)); wait(lambda: any("FarmersDelight/wiki" in m for m in a.chat), "Website puts a link in the chat")
        if t[0] == "All recipes":
            top(); pick(i); n = a.opens; a.click(slot(4, 158)); wait(lambda: a.opens > n, "Browse opens the item list")
top(); tap(8, 18); old = a.text(); tap(1, 36); tap(2, 198); wait(lambda: a.text() == old, "Back returns to the same list page"); top(); pick(5); shot(); pick(0); tap(2, 198); tap(2, 198); wait(lambda: "Factory" in a.text() and "Travel" in a.text(), "and from a topic to the chapters")
print(pages, "pages read"); wait(lambda: not bad, f"every page shows its whole text and every recipe opens {bad[:12]}", 1)
log = open(D + "/log.txt", encoding="utf8", errors="ignore").read(); wait(lambda: not re.search(r"phone\.\w+.*(Exception|Error)|\tat phone\.", log), "no errors in the log", 1)
im = Image.new("RGBA", (176 * 6 + 50, 234 * 2 + 10), "#777"); [im.alpha_composite(s, (i % 6 * 186, i // 6 * 244)) for i, s in enumerate(shots[:12])]; im.resize((im.width * 2, im.height * 2), 0).save(PIC); print("ALL PASSED" if not fails else f"{len(fails)} FAILED")
