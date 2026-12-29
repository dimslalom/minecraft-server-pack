"""Joins like an unmodded 26.4.1 client, up to entering the world, and downloads the server resource pack."""
import hashlib, io, socket, time, urllib.request, uuid, zipfile, zlib
def vi(n):
    o = b""
    while n & ~127: o += bytes([n & 127 | 128]); n >>= 7
    return o + bytes([n])
def st(s): b = s.encode(); return vi(len(b)) + b
def rv(f):
    n = s = 0
    while True:
        c = f.read(1)
        if not c: raise EOFError("server closed the connection")
        n |= (c[0] & 127) << s; s += 7
        if not c[0] & 128: return n
def rs(f): return f.read(rv(f)).decode("utf8", "replace")
class Bot:
    def __init__(b, host, port, name, vhost=None):
        b.c = socket.create_connection((host, port), 10); b.c.settimeout(45); b.f = b.c.makefile("rb"); b.z = -1
        b.send(0, vi(779) + st(vhost or host) + port.to_bytes(2, "big") + vi(2)); b.send(0, st(name) + b"\0" * 16)
    def send(b, i, d=b""):
        p = vi(i) + d
        if b.z >= 0: p = vi(0) + p if len(p) < b.z else vi(len(p)) + zlib.compress(p)
        b.c.sendall(vi(len(p)) + p)
    def recv(b):
        d = b.f.read(rv(b.f))
        if b.z >= 0:
            g = io.BytesIO(d); n = rv(g); d = g.read(); d = zlib.decompress(d) if n else d
        g = io.BytesIO(d); return rv(g), g
    def join(b, download=True):
        """returns dict(world=bool, packs=[...], error=str)"""
        r = dict(world=False, packs=[], error="", registries=0); t = -1
        while True:
            i, g = b.recv()
            if i == 0: r["error"] = "login refused: " + rs(g); return r
            if i == 1: r["error"] = "server asked for a paid-account check"; return r
            if i == 3: t = rv(g)
            elif i == 6: b.send(5)
            elif i == 4: b.send(2, vi(rv(g)) + b"\0")
            elif i == 2: b.send(3); b.z = t; break
        b.send(0, st("en_us") + bytes([8]) + vi(0) + b"\1" + b"\x7f" + vi(1) + b"\0\1" + vi(0))
        while True:
            i, g = b.recv()
            if i == 2: r["error"] = "refused while joining: " + g.read().decode("utf8", "replace")[:600]; return r
            if i == 7: r["registries"] += 1
            elif i == 15: b.send(7, vi(0))
            elif i == 4: b.send(4, g.read(8))
            elif i == 5: b.send(5, g.read(4))
            elif i == 20: b.send(9)
            elif i == 9:
                u = g.read(16); url = rs(g); sha = rs(g); req = g.read(1) == b"\1"; p = dict(url=url, required=req)
                if download:
                    try:
                        t = time.time(); d = urllib.request.urlopen(url, timeout=60).read(); z = zipfile.ZipFile(io.BytesIO(d))
                        p.update(mb=round(len(d) / 1e6, 2), secs=round(time.time() - t, 1), sha_ok=hashlib.sha1(d).hexdigest() == sha, files=len(z.namelist()), damaged=z.testzip(),
                                 spaces=sorted({n.split("/")[1] for n in z.namelist() if n.startswith("assets/") and n.count("/") > 1}))
                    except Exception as e: p["download_error"] = repr(e)
                r["packs"].append(p); b.send(6, u + vi(3)); b.send(6, u + vi(0))
            elif i == 3: b.send(3); break
        while True:
            i, g = b.recv()
            if i == 51: r["world"] = True; return r
            if i == 33: r["error"] = "kicked entering world: " + g.read().decode("utf8", "replace")[:300]; return r
    def close(b):
        try: b.c.shutdown(socket.SHUT_RDWR)      # really leaves, even while another thread is still reading
        except OSError: pass
        b.c.close()
