"""Speaks Simple Voice Chat's own protocol, so voice can be tested without the real mod. Needs: pip install cryptography"""
import io, os, socket, struct, sys, threading, time, uuid
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + "/tests"); from test_player import vi, st, rv, rs
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
class Voice:
    """p is a phone_test Player that has already joined. heard = [(kind, sender uuid, sound bytes)]"""
    def __init__(v, p, on_sound=None):
        v.p, v.heard, v.on, v.host, v.linked, v.seq, v.quiet, v.live = p, [], on_sound, None, False, 0, False, True
        p.on_payload = v.payload; p.send(22, st("voicechat:request_secret") + struct.pack(">i", 20)); p.send(22, st("voicechat:update_state") + b"\0")
        threading.Thread(target=v.keep, daemon=True).start()
    def payload(v, name, g):
        if name != "voicechat:secret": return
        v.key = AESGCM(g.read(16)); g.seek(-16, 1); v.secret = g.read(16); port = struct.unpack(">i", g.read(4))[0]; v.id = g.read(16); g.read(1 + 4 + 8 + 4 + 1); v.host = rs(g)
        h, _, q = v.host.partition(":"); v.to = (h or "127.0.0.1", int(q or port)); v.u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); v.u.settimeout(1); threading.Thread(target=v.read, daemon=True).start()
    def raw(v, kind, body=b""):
        iv = os.urandom(12); d = iv + v.key.encrypt(iv, bytes([kind]) + body, None); v.u.sendto(b"\xff" + v.id + vi(len(d)) + d, v.to)
    def keep(v):
        while v.live and v.p.end is None:
            if v.host is not None and not v.quiet:
                if not v.linked: v.raw(5, v.id + v.secret)
                else: v.raw(9); v.raw(8)
            time.sleep(.5)
    def read(v):
        while v.live and v.p.end is None:
            try: g = io.BytesIO(v.u.recv(4096))
            except OSError: continue
            if v.quiet: continue
            g.read(1); d = g.read(rv(g)); g = io.BytesIO(v.key.decrypt(d[:12], d[12:], None)); k = g.read(1)[0]
            if k == 6: v.linked = True
            elif k == 7: v.raw(7, g.read())
            elif k in (2, 3): g.read(16); who = g.read(16); s = g.read(rv(g)); v.heard.append((k, who, s)); v.on and v.on(s)
    def say(v, sound): v.seq += 1; v.raw(1, vi(len(sound)) + sound + struct.pack(">q", v.seq) + b"\0")
    def heard_from(v, w, sound): return [k for k, who, s in list(v.heard) if who == w.id and s == sound]
