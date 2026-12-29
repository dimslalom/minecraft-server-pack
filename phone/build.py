"""Builds the phone mod: draws its textures, compiles the code, and writes phone/phone.jar.
Usage: python phone/build.py      (needs the server folder set up by setup.ps1)"""
import glob, io, json, math, os, shutil, subprocess, sys, zipfile
from PIL import Image, ImageDraw
H = os.path.dirname(os.path.abspath(__file__)); R = os.path.dirname(H); O = H + "/out"; shutil.rmtree(O, True); W, HT, OY = 176, 228, 6
RES = O + "/classes"; A = RES + "/assets/phone"; FD = A + "/textures/font"
for d in (FD, A + "/font", A + "/items", RES + "/assets/minecraft/lang", RES + "/assets/minecraft/textures/gui/sprites/container/anvil", RES + "/data/phone/dialog", RES + "/data/minecraft/tags/dialog", O + "/lib"): os.makedirs(d)
C = lambda c: 8 + 18 * c
rgb = lambda c: tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))
GL = dict(lock="..####..|.##..##.|.##..##.|########|###..###|###..###|########|........", back="....#...|...##...|..######|.#######|..######|...##...|....#...", home="...##...|..####..|.######.|########|.######.|.##..##.|.##..##.", close="##....##|.##..##.|..####..|...##...|..####..|.##..##.|##....##",
          call="##......|###.....|###.....|.##.....|.###.##.|..######|...####.|....##..", chat=".######.|########|#.#.#.##|########|.######.|.##.....|.#......", next="...#....|...##...|######..|#######.|######..|...##...|...#....", plus="...##...|...##...|...##...|########|########|...##...|...##...", minus="........|........|........|########|########|........|........", check=".......#|......##|.....##.|#...##..|##.##...|.####...|..##....", mic="...##...|..####..|..####..|..####..|.#.##.#.|..####..|...##...", mute="#..##...|.#.##...|..###..#|.#.##.#.|.#..#...|..###.#.|...#...#", bin="...##...|########|........|.######.|.#.##.#.|.#.##.#.|.######.", pin="..####..|.##..##.|.##..##.|..####..|...##...|...##...|...##...", eye="..####..|.#....#.|#..##..#|#..##..#|.#....#.|..####..|........", gear="#..##..#|.######.|.##..##.|##....##|.##..##.|.######.|#..##..#", send="#.......|####....|#######.|########|#######.|####....|#.......")
class Art:
    def __init__(s, w, h, oy=0): s.im = Image.new("RGBA", (w, h)); s.d = ImageDraw.Draw(s.im); s.oy = oy
    def r(s, x, y, w, h, c): y += s.oy; s.d.rectangle((x, y, x + w - 1, y + h - 1), fill=c)
    def box(s, x, y, w, h, c, k=1):
        for i in range(k): s.r(x + k - i, y + i, w - 2 * (k - i), 1, c); s.r(x + k - i, y + h - 1 - i, w - 2 * (k - i), 1, c)
        s.r(x, y + k, w, h - 2 * k, c)
    def panel(s, x, y, w, h, c="#262b38"): s.box(x, y, w, h, c); s.r(x + 1, y, w - 2, 1, "#%02x%02x%02x" % tuple(min(255, int(v * 1.45)) for v in rgb(c)))
    def tile(s, x, y, c="#56607a"): s.box(x - 2, y - 2, 20, 20, "#000000"); s.panel(x - 1, y - 1, 18, 18, c)      # 2 pixels around the 16 pixel item
    def glyph(s, x, y, n, c="#ffffff"):
        for j, l in enumerate(GL[n].split("|")):
            for i, q in enumerate(l):
                if q == "#": s.r(x + 4 + i, y + 4 + j, 1, 1, c)
    def btn(s, x, y, g, c): s.tile(x, y, c); s.glyph(x, y, g)
def case(nav=True):      # drawn in greys so the player's case colour can tint it
    s = Art(W, HT, OY)
    for m, c in ((0, "#000000"), (1, "#ffffff"), (2, "#c6c6c6")): s.box(m, m - OY, W - 2 * m, HT - 2 * m, c, 3 - min(m, 1))
    s.r(3, HT - 9, W - 6, 2, "#555555"); s.r(W - 3, -3, 2, HT - 6, "#555555"); s.r(5, 1, 166, 191, "#373737"); s.r(6, 2, 165, 190, "#ffffff"); s.r(76, -2, 24, 2, "#555555"); s.im.paste((0, 0, 0, 0), (6, 2 + OY, 170, 191 + OY))
    if nav:
        for c, n in ((2, "back"), (4, "home"), (6, "close")): s.btn(C(c), 198, n, "#8b8b8b")
    return s
def phone(wall=False):
    s = Art(W, HT, OY); s.r(6, 2, 164, 189, "#12141c")
    if wall:
        a, b = rgb("#171a35"), rgb("#5a3b68")
        for y in range(189): s.r(6, 2 + y, 164, 1, "#%02x%02x%02x" % tuple(int(p + (q - p) * (y // 9 * 9) / 189) for p, q in zip(a, b)))
        for i in range(40):
            x, y = 8 + i * 61 % 160, 16 + i * 37 % 84
            if not 54 < y < 68 and not 90 < y < 104: s.r(x, y, 1, 1, "#aab0dd")      # none behind the app names
        for base, amp, per, col in ((142, 9, 23, "#2c2445"), (158, 7, 17, "#1f1a33"), (173, 4, 29, "#141222")):
            for x in range(0, 164, 2): h = base + int(amp * math.sin(x / per + base) / 2) * 2; s.r(6 + x, h, 2, 191 - h, col)
    s.r(6, 2, 164, 12, "#000000"); return s
# ---- images. name -> (picture, character)
IM = {}; code = [0xE100]
def add(n, im): IM[n] = (im, chr(code[0])); code[0] += 1; im.save(f"{FD}/{n}.png")
widths = json.load(open(H + "/widths.json"))["ascii"]; tw = lambda t: sum(widths[ord(c) - 32] for c in t) - 1
add("case", case().im); add("case_typing", case(False).im); p = phone(wall=True)
for i in range(9): p.tile(C((1, 4, 7)[i % 3]), 36 * (i // 3 + 1))
p.panel(21, 153, 134, 26, "#10131c"); add("home", p.im)
p = phone(); p.r(6, 14, 164, 13, "#262b38"); add("list", p.im)
p = phone(); p.r(6, 14, 164, 24, "#262b38"); p.panel(21, 153, 134, 26); p.btn(C(7), 158, "chat", "#1c5a96"); add("thread", p.im)
p = phone(wall=True); p.box(38, 97, 100, 34, "#0c0e16", 2); p.r(6, 148, 164, 43, "#0c0e16"); p.box(66, 38, 44, 44, "#000000", 2); p.box(68, 40, 40, 40, "#56607a"); add("ringing", p.im)
for n, full in (("typing", True), ("input", False)):
    p = phone(); p.r(6, 14, 164, 30, "#262b38"); p.glyph(80, 15, "chat"); p.r(59, 48, 110, 16, "#8b93a8"); p.im.paste((0, 0, 0, 0), (60, 49 + OY, 168, 63 + OY))   # hole: the real text box shows through
    p.btn(27, 75, "back", "#555d70"); p.btn(134, 75, "send", "#23702a")
    if full:
        p.tile(76, 75)
        p.panel(21, 110, 134, 56)
    add(n, p.im)
for n, hidden in (("login", True), ("login_shown", False)):      # hidden: only a thin strip of the typed letters shows, so nobody can read them
    p = phone(); p.r(6, 14, 164, 30, "#262b38"); p.glyph(80, 15, "lock"); p.r(59, 48, 110, 16, "#8b93a8"); p.r(60, 49, 108, 14, "#000000"); p.im.paste((0, 0, 0, 0), (60, (58 if hidden else 49) + OY, 168, (59 if hidden else 63) + OY))
    p.btn(27, 75, "back", "#555d70"); p.btn(76, 75, "eye", "#1c5a96"); p.btn(134, 75, "next", "#23702a"); add(n, p.im)
s = Art(134, 26); s.panel(0, 0, 134, 26); s.tile(5, 5); add("card", s.im)
for n, c in (("t_grey", "#555d70"), ("t_blue", "#1c5a96"), ("t_green", "#23702a"), ("t_red", "#a8201a"), ("t_item", "#56607a")): s = Art(20, 20); s.tile(2, 2, c); add(n, s.im); s = Art(18, 18); s.panel(0, 0, 18, 18, c); add("s" + n[1:], s.im)
for n in GL: s = Art(8, 8); s.glyph(-4, -4, n); add("g_" + n, s.im)
s = Art(6, 6); s.box(0, 0, 6, 6, "#000000"); s.r(1, 1, 4, 4, "#ffffff"); add("dot", s.im)
s = Art(11, 11); s.box(0, 0, 11, 11, "#c62828", 2); add("badge", s.im)
for h in (1, 4, 10, 12):
    for k in range(8): add(f"r{h}_{1 << k}", Image.new("RGBA", (1 << k, h), "#ffffff"))
# ---- fonts: one per text height, because a window title can only be drawn on its own line
big = {n: IM.pop(n) for n in ("case", "case_typing", "home", "list", "thread", "ringing", "typing", "input", "login", "login_shown")}
bit = lambda n, im, ch, asc: {"type": "bitmap", "file": f"phone:font/{n}.png", "height": im.height, "ascent": asc, "chars": [ch]}
space = {"type": "space", "advances": {" ": 4, **{chr(0xE000 + k): -(1 << k) for k in range(9)}, **{chr(0xE010 + k): 1 << k for k in range(9)}}}
dump = lambda path, o: json.dump(o, open(path, "w", encoding="utf8"))
dump(A + "/font/ui.json", {"providers": [space] + [bit(n, im, ch, 47 if n in ("typing", "input", "case_typing", "login", "login_shown") else 19) for n, (im, ch) in big.items()]})
MAP = {27 + 4 * j for j in range(30)}       # rows of the map
YS = {5, 16, 17, 68, 142, 18, 22, 28, 24, 70, 88, 103, 106, 117, 124, 144, 78, 92, 94, 130, 162, 182} | {b + d for b in (36, 72, 108, 158) for d in (-7, -5, -2, 0, 4, 10, 21)} | {46 + 12 * i + d for i in range(8) for d in (0, 2)}
ONLY_MAP = MAP - YS; YS = sorted(YS | MAP)
ascii_rows = ["".join(chr(c) if 32 < c < 127 else "\0" for c in range(r * 16, r * 16 + 16)) for r in range(16)]
for y in YS:
    a = 13 - y; pr = [space] + [bit(n, im, ch, a) for n, (im, ch) in IM.items() if a <= im.height and (y not in ONLY_MAP or n == "dot" or n.startswith("r4_"))]
    if a <= 8 and y not in ONLY_MAP: pr.append({"type": "bitmap", "file": "minecraft:font/ascii.png", "height": 8, "ascent": a, "chars": ascii_rows})
    dump(f"{A}/font/y{y}.json", {"providers": pr})
json.dump(dict(ys=YS, chars={n: ch for n, (_, ch) in {**big, **IM}.items()}, imageWidths={n: im.getchannel("A").getbbox()[2] for n, (im, _) in {**big, **IM}.items()}, ascii=widths), open(RES + "/phone_layout.json", "w"))
dump(A + "/items/blank.json", {"model": {"type": "minecraft:empty"}})
for n in ("text_field", "text_field_disabled"): Image.new("RGBA", (110, 16), "#000000").save(f"{RES}/assets/minecraft/textures/gui/sprites/container/anvil/{n}.png")
langs = "af_za ar_sa ast_es az_az ba_ru bar be_by be_latn bg_bg br_fr brb bs_ba ca_es cs_cz cy_gb da_dk de_at de_ch de_de el_gr en_au en_ca en_gb en_nz en_pt en_ud en_us enp enws eo_uy es_ar es_cl es_ec es_es es_mx es_uy es_ve esan et_ee eu_es fa_ir fi_fi fil_ph fo_fo fr_ca fr_ch fr_fr fra_de fur_it fy_nl ga_ie gd_gb gl_es hal_ua haw_us he_il hi_in hn_no hr_hr hu_hu hy_am id_id ig_ng io_en is_is isv it_it ja_jp jbo_en ka_ge kk_kz kn_in ko_kr ksh kw_gb ky_kg la_la lb_lu li_li lmo lo_la lol_us lt_lt lv_lv lzh mk_mk mn_mn ms_my mt_mt nah nds_de nl_be nl_nl nn_no no_no oc_fr ovd pl_pl pls pt_br pt_pt qya_aa ro_ro rpr ru_ru ry_ua sah_sah se_no sk_sk sl_si so_so sq_al sr_cs sr_sp sv_se sxu szl ta_in th_th tl_ph tlh_aa tok tr_tr tt_ru tzo_mx uk_ua val_es vec_it vi_vn vp_vl yi_de yo_ng zh_cn zh_hk zh_tw zlm_arab"
for l in langs.split(): dump(f"{RES}/assets/minecraft/lang/{l}.json", {"container.inventory": ""})
dump(RES + "/data/phone/dialog/open.json", {"type": "minecraft:multi_action", "title": "Phone", "columns": 1, "actions": [{"label": "Open phone", "width": 150, "action": {"type": "minecraft:run_command", "command": "phone"}}]})
dump(RES + "/data/minecraft/tags/dialog/quick_actions.json", {"values": ["phone:open"]})
dump(RES + "/fabric.mod.json", {"schemaVersion": 1, "id": "phone", "version": "0.2.0", "name": "Phone", "environment": "server", "entrypoints": {"main": ["phone.PhoneMod"], "voicechat": ["phone.VoiceBridge"]}, "mixins": ["phone.mixins.json"], "depends": {"minecraft": "26.4.1", "fabric-api": "*", "polymer-resource-pack": "*", "sgui": "*", "easyauth": "*", "huskhomes": "*", "universal-graves": "*", "goml": "*"}, "suggests": {"voicechat": ">=2.6.28"}})
dump(RES + "/phone.mixins.json", {"required": True, "package": "phone.mixin", "compatibilityLevel": "JAVA_25", "server": ["SneakSwapMixin", "LoginPacketMixin"], "injectors": {"defaultRequire": 1}})
shutil.copy(H + "/wiki.txt", RES)
# ---- code
SV = R + "/server"; want = ("sgui", "polymer-resource-pack-0", "fabric-command-api-v2", "fabric-lifecycle-events-v1", "fabric-api-base", "fabric-networking-api-v1", "HuskHomes-Common", "rtree-3i", "cardinal-components-base", "booklet-"); cp = glob.glob(SV + "/versions/*/server-*.jar") + glob.glob(SV + "/libraries/**/*.jar", recursive=True) + [f for k in ("easyauth", "HuskHomes", "graves", "goml", "polydex") for f in glob.glob(f"{SV}/mods/{k}*.jar")] + glob.glob(R + "/downloads/voice/voicechat-*.jar"); seen = set()
for j in glob.glob(SV + "/mods/*.jar"):
    z = zipfile.ZipFile(j)
    for n in z.namelist():
        b = n.split("/")[-1]; k = next((w for w in want if b.startswith(w)), None)
        if n.endswith(".jar") and k and k not in seen: seen.add(k); open(f"{O}/lib/{b}", "wb").write(z.read(n)); cp.append(f"{O}/lib/{b}")
assert len(seen) == len(want), set(want) - seen
open(O + "/args", "w").write("-proc:none -encoding UTF-8 -Xlint:-options -d \"%s\" -cp \"%s\" %s" % (RES.replace("\\", "/"), ";".join(cp).replace("\\", "/"), " ".join('"%s"' % f.replace("\\", "/") for f in glob.glob(H + "/src/**/*.java", recursive=True))))
if subprocess.run([R + "/runtime/jdk/bin/javac.exe", "@" + O + "/args"]).returncode: sys.exit("the code did not compile")
assert os.path.exists(RES + "/phone/mixin/SneakSwapMixin.class"), "no compiled classes"
with zipfile.ZipFile(H + "/phone.jar", "w", zipfile.ZIP_DEFLATED) as z:
    for d, _, fs in os.walk(RES):
        for f in fs: q = os.path.join(d, f); z.write(q, os.path.relpath(q, RES).replace("\\", "/"))
print("built phone.jar", os.path.getsize(H + "/phone.jar") // 1024, "KB,", len(YS), "text lines")
