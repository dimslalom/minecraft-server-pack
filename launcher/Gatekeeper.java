import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.stream.Stream;
import java.util.zip.*;

/**
 * Sits on the public Minecraft port. Starts the real server when an allowed player joins, stops it when
 * it has been empty for a while, and keeps out of the way while a listed game is running.
 */
public class Gatekeeper {
    enum State { OFF, STARTING, RUNNING, STOPPING }

    static final Properties cfg = new Properties();
    static Path root, serverDir;
    static volatile State state = State.OFF;
    static volatile Process server;
    static volatile boolean gaming, exiting, backupDue, bringBack;
    static volatile int players;
    static volatile long emptySince = System.nanoTime(), stateSince = System.nanoTime();
    static volatile long lastAnswer = System.nanoTime(), lastRescue = System.nanoTime() - 3_600_000_000_000L;
    static String icon = "";
    static final Object lock = new Object();
    static final Semaphore slots = new Semaphore(200);

    static String get(String k) {
        String v = cfg.getProperty(k);
        if (v == null) throw new IllegalStateException("Missing setting: " + k);
        return v.trim();
    }
    static int num(String k) { return Integer.parseInt(get(k)); }
    static void log(String s) {
        System.out.println("[" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + " gatekeeper] " + s);
    }
    static void set(State s) { state = s; stateSince = System.nanoTime(); log("server is " + s); }
    static long secondsSince(long t) { return (System.nanoTime() - t) / 1_000_000_000L; }

    public static void main(String[] a) throws Exception {
        Path conf = Path.of(a.length > 0 ? a[0] : "gatekeeper.properties").toAbsolutePath();
        try (Reader r = Files.newBufferedReader(conf)) { cfg.load(r); }
        root = conf.getParent();
        Path own = root.resolve("private.properties");      // this server's own values, never uploaded
        if (Files.exists(own)) try (Reader r = Files.newBufferedReader(own)) { cfg.load(r); }
        serverDir = root.resolve(get("server.dir")).normalize();
        gaming = Win.anyRunning(games());

        ServerSocket ss = new ServerSocket();
        try { ss.bind(new InetSocketAddress(get("listen.host"), num("listen.port"))); }
        catch (BindException e) { log("port " + num("listen.port") + " is already in use. Is another launcher window open? Close it first."); System.exit(1); }
        loadIcon();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { exiting = true; stopServer("launcher closing"); }));
        Thread.ofPlatform().daemon().start(Gatekeeper::monitor);
        Thread.ofPlatform().daemon().start(Gatekeeper::console);
        log("listening on " + get("listen.host") + ":" + num("listen.port") + ". Commands: gk status | gk start | gk stop");
        if (!eulaAccepted()) log("NOTE: eula.txt is not accepted yet, so the server will not start.");
        while (true) {
            Socket s = ss.accept();
            if (!slots.tryAcquire()) { s.close(); continue; }
            Thread.ofPlatform().daemon().start(() -> { try { handle(s); } catch (Exception ignored) { } finally { quiet(s); slots.release(); } });
        }
    }

    static Set<String> games() {
        Set<String> out = new HashSet<>();
        for (String g : get("game.processes").split(",")) out.add(g.trim().toLowerCase(Locale.ROOT));
        return out;
    }
    static boolean eulaAccepted() {
        if (!Boolean.parseBoolean(get("require.eula"))) return true;
        try { return Files.readAllLines(serverDir.resolve("eula.txt")).stream().anyMatch(l -> l.trim().equalsIgnoreCase("eula=true")); }
        catch (IOException e) { return false; }
    }

    static String text(String k) { return get(k).replace("{name}", get("server.name")); }

    /** server-icon.png (64x64) next to the settings is shown in the server list, also while the server sleeps. */
    static void loadIcon() {
        Path f = root.resolve("server-icon.png");
        try {
            if (!Files.exists(f)) return;
            byte[] b = Files.readAllBytes(f);
            if (b.length > 20_000 || b.length < 24 || ByteBuffer.wrap(b).getInt(16) != 64 || ByteBuffer.wrap(b).getInt(20) != 64) { log("server-icon.png must be a 64x64 PNG under 20 KB, so it is not shown"); return; }
            icon = "data:image/png;base64," + Base64.getEncoder().encodeToString(b);
        } catch (IOException e) { log("could not read server-icon.png: " + e.getMessage()); }
    }
    /** Copies the name, description and icon to where Minecraft looks for them. */
    static void applyLook() {
        try {
            Path f = serverDir.resolve("server.properties");
            if (Files.exists(f)) {
                StringBuilder m = new StringBuilder();
                for (char ch : ("\u00a7b\u00a7l" + get("server.name") + "\u00a7r\u00a77  " + get("server.tagline") + "\n\u00a7a" + get("motd.running")).toCharArray())
                    m.append(ch == '\n' ? "\\n" : ch == '\\' ? "\\\\" : ch > 126 ? String.format("\\u%04x", (int) ch) : "" + ch);
                List<String> out = new ArrayList<>(Files.readAllLines(f).stream().filter(l -> !l.startsWith("motd=")).toList());
                out.add("motd=" + m);
                Path tmp = serverDir.resolve("server.properties.new");
                Files.write(tmp, out);
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!icon.isEmpty()) Files.copy(root.resolve("server-icon.png"), serverDir.resolve("server-icon.png"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { log("could not apply the server name and icon: " + e); }
    }

    // ---------- connections ----------
    static void handle(Socket c) throws Exception {
        c.setTcpNoDelay(true);
        c.setSoTimeout(10_000);
        ByteArrayOutputStream seen = new ByteArrayOutputStream();
        InputStream in = new BufferedInputStream(c.getInputStream());
        // Players download the shared resource pack over HTTP from this same address. A real handshake never has 'E' second.
        in.mark(2);
        int b1 = in.read(), b2 = in.read();
        in.reset();
        if (b1 == 'G' && b2 == 'E') { if (state == State.RUNNING) relay(c, in, seen); return; }
        DataInputStream hs = packet(in, seen);
        if (varint(hs) != 0) return;
        varint(hs); string(hs, 1024); hs.readUnsignedShort();
        int next = varint(hs);
        if (next == 1) {
            if (state == State.RUNNING) { relay(c, in, seen); return; }
            status(c, in);
        } else if (next == 2 || next == 3) {
            DataInputStream ls = packet(in, seen);
            if (varint(ls) != 0) return;
            login(c, in, seen, string(ls, 64));
        }
    }

    static void login(Socket c, InputStream in, ByteArrayOutputStream seen, String name) throws Exception {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) { kick(c, "That player name is not allowed here."); return; }
        if (!whitelisted(name)) { log("refused " + name + " (not on whitelist)"); kick(c, "You are not on the whitelist. Ask the owner to add this exact name: " + name); return; }
        if (state != State.RUNNING) {
            if (gaming && state != State.STARTING) { kick(c, text("message.gaming")); return; }
            if (!eulaAccepted()) { kick(c, "The server is not set up yet."); return; }
            log(name + " is waking the server");
            long until = System.nanoTime() + num("hold.seconds") * 1_000_000_000L;
            while (state != State.RUNNING && System.nanoTime() < until) { startServer(); Thread.sleep(200); }   // asks again, in case a backup or shutdown was still finishing
            if (state != State.RUNNING) { kick(c, text("message.starting")); return; }
        }
        relay(c, in, seen);
    }

    static boolean whitelisted(String name) {
        if (!Boolean.parseBoolean(get("whitelist.check"))) return true;
        try {
            Matcher m = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(Files.readString(serverDir.resolve("whitelist.json")));
            while (m.find()) if (m.group(1).equals(name)) return true;
        } catch (IOException ignored) { }
        return false;
    }

    // Normal threads on purpose: on Windows, a virtual thread waiting to write to a socket that another one is reading never wakes up,
    // which froze every slower player's join and texture download.
    static void relay(Socket c, InputStream in, ByteArrayOutputStream seen) throws Exception {
        try (Socket b = new Socket()) {
            b.connect(new InetSocketAddress("127.0.0.1", num("server.port")), 3000);
            b.setTcpNoDelay(true);
            c.setSoTimeout(0);
            b.getOutputStream().write(seen.toByteArray());
            Thread up = Thread.ofPlatform().daemon().start(() -> { try { pump(in, b.getOutputStream()); } catch (IOException ignored) { } finally { quiet(b); quiet(c); } });
            try { pump(b.getInputStream(), c.getOutputStream()); } catch (IOException ignored) { } finally { quiet(b); quiet(c); }
            up.join();
        }
    }
    static void pump(InputStream i, OutputStream o) throws IOException {
        byte[] buf = new byte[32768]; int n;
        while ((n = i.read(buf)) >= 0) { o.write(buf, 0, n); o.flush(); }
    }

    static void status(Socket c, InputStream in) throws IOException {
        String motd = gaming && state == State.OFF ? get("motd.gaming") : state == State.STARTING ? get("motd.starting") : get("motd.sleeping");
        String json = "{\"version\":{\"name\":" + q(get("version.name")) + ",\"protocol\":" + num("version.protocol")
                + "},\"players\":{\"max\":" + num("max.players") + ",\"online\":0},\"description\":{\"text\":\"\",\"extra\":[{\"text\":" + q(get("server.name")) + ",\"color\":\"aqua\",\"bold\":true},{\"text\":" + q("  " + get("server.tagline") + "\n")
                + ",\"color\":\"gray\"},{\"text\":" + q(motd) + ",\"color\":\"yellow\"}]}" + (icon.isEmpty() ? "" : ",\"favicon\":" + q(icon)) + "}";
        for (int i = 0; i < 2; i++) {
            DataInputStream p = packet(in, null);
            int id = varint(p);
            if (id == 0) send(c.getOutputStream(), 0, str(json));
            else if (id == 1) { send(c.getOutputStream(), 1, p.readNBytes(8)); return; }
        }
    }
    static void kick(Socket c, String msg) throws IOException {
        send(c.getOutputStream(), 0, str("{\"text\":" + q(msg) + "}"));
        c.shutdownOutput();
        try { Thread.sleep(300); } catch (InterruptedException ignored) { }
    }

    // ---------- protocol helpers ----------
    static int varint(InputStream in) throws IOException {
        int v = 0;
        for (int i = 0; i < 5; i++) { int b = in.read(); if (b < 0) throw new EOFException(); v |= (b & 127) << (7 * i); if ((b & 128) == 0) return v; }
        throw new IOException("bad varint");
    }
    static DataInputStream packet(InputStream in, ByteArrayOutputStream copy) throws IOException {
        int len = varint(in);
        if (len < 1 || len > 4096) throw new IOException("bad packet");
        byte[] d = in.readNBytes(len);
        if (d.length != len) throw new EOFException();
        if (copy != null) { putVarint(copy, len); copy.write(d); }
        return new DataInputStream(new ByteArrayInputStream(d));
    }
    static String string(DataInputStream in, int max) throws IOException {
        int n = varint(in);
        if (n < 0 || n > max) throw new IOException("bad string");
        byte[] b = in.readNBytes(n);
        if (b.length != n) throw new EOFException();
        return new String(b, StandardCharsets.UTF_8);
    }
    static void putVarint(OutputStream o, int v) throws IOException {
        while ((v & ~127) != 0) { o.write(v & 127 | 128); v >>>= 7; }
        o.write(v);
    }
    static byte[] str(String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        putVarint(o, b.length); o.write(b);
        return o.toByteArray();
    }
    static void send(OutputStream o, int id, byte[] body) throws IOException {
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        putVarint(p, body.length + 1); p.write(id); p.write(body);
        o.write(p.toByteArray()); o.flush();
    }
    static String q(String s) { return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""; }
    static void quiet(Closeable c) { try { c.close(); } catch (IOException ignored) { } }

    /** Asks the real server for its player count. Returns -1 when it is not answering. */
    static int ping() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", num("server.port")), 1000);
            s.setSoTimeout(5000);
            ByteArrayOutputStream h = new ByteArrayOutputStream();
            putVarint(h, num("version.protocol")); h.write(str("localhost")); h.write(num("server.port") >> 8); h.write(num("server.port")); putVarint(h, 1);
            send(s.getOutputStream(), 0, h.toByteArray());
            send(s.getOutputStream(), 0, new byte[0]);
            InputStream in = new BufferedInputStream(s.getInputStream());
            int len = varint(in);
            if (len < 1 || len > 2_000_000) return -1;
            String json = new String(in.readNBytes(len), StandardCharsets.UTF_8);
            Matcher m = Pattern.compile("\"online\"\\s*:\\s*(\\d+)").matcher(json);
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (IOException e) { return -1; }
    }

    // ---------- server lifecycle ----------
    static void startServer() {
        synchronized (lock) {
            if (state != State.OFF || exiting) return;
            if (!eulaAccepted()) { log("cannot start: accept eula.txt first"); return; }
            if (ping() >= 0) { if (secondsSince(stateSince) > 10) { stateSince = System.nanoTime(); log("waiting: a server from an earlier launcher is still closing"); } return; }
            applyLook();
            try {
                List<String> cmd = new ArrayList<>();
                for (String p : get("server.command").split("\\s+")) cmd.add(p.replace("{root}", root.toString()));
                ProcessBuilder b = new ProcessBuilder(cmd).directory(serverDir.toFile()).redirectErrorStream(true);
                // Read by the phone mod
                b.environment().putAll(Map.of("SERVER_NAME", get("server.name"), "SERVER_TAGLINE", get("server.tagline"), "VOICE_ADDRESS", get("voice.address"), "LAUNCHER_PID", "" + ProcessHandle.current().pid()));
                Process p = b.start();
                bringBack = false;
                server = p; players = 0; emptySince = System.nanoTime();
                set(State.STARTING);
                applyPower();
                Thread.ofPlatform().daemon().start(() -> {
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                        for (String l; (l = r.readLine()) != null; ) System.out.println(l);
                    } catch (IOException ignored) { }
                });
                p.onExit().thenAccept(x -> {
                    boolean expected = state == State.STOPPING;
                    if (!expected) log("server exited by itself, code " + x.exitValue() + ". See server/logs/latest.log");
                    boolean rescue = bringBack || !expected && players > 0;
                    server = null; players = 0;
                    if (expected && !bringBack) backupDue = true;
                    if (backupDue && expected && !rescue && !gaming && !exiting) backup();
                    set(State.OFF);
                    // Friends were on when it broke, so bring it back once. Not twice in ten minutes, so a broken server does not loop.
                    if (rescue && !exiting && !gaming && secondsSince(lastRescue) > 600) { lastRescue = System.nanoTime(); log("starting it again for the players who were on"); startServer(); }
                });
            } catch (IOException e) { log("could not start server: " + e.getMessage()); }
        }
    }

    static void stopServer(String why) {
        Process p;
        synchronized (lock) {
            p = server;
            if (p == null || !p.isAlive()) return;
            if (state != State.STOPPING) { log("stopping: " + why); set(State.STOPPING); command("stop"); }
        }
        try {
            if (!p.waitFor(num("stop.timeout.seconds"), TimeUnit.SECONDS)) { log("server did not stop in time, forcing it"); p.destroyForcibly(); }
        } catch (InterruptedException ignored) { }
    }
    static void command(String c) {
        Process p = server;
        if (p == null) { log("server is not running"); return; }
        try { OutputStream o = p.getOutputStream(); o.write((c + "\n").getBytes(StandardCharsets.UTF_8)); o.flush(); }
        catch (IOException e) { log("could not send command: " + e.getMessage()); }
    }
    static void applyPower() {
        Process p = server;
        if (p == null) return;
        boolean ok = Win.power(p.pid(), gaming, Long.decode(get("gaming.affinity")));
        log((gaming ? "low-power mode" : "normal power mode") + (ok ? "" : " could NOT be applied"));
    }

    static void monitor() {
        Set<String> games = games();
        while (!exiting) {
            try {
                Thread.sleep(num("poll.seconds") * 1000L);
                boolean g = Win.anyRunning(games);
                if (g != gaming) { gaming = g; log(g ? "game detected" : "game closed"); applyPower(); }
                stayAwake();
                if (state == State.OFF && backupDue && !gaming) {        // a backup skipped because of a game is made up later
                    synchronized (lock) { if (state != State.OFF) continue; set(State.STOPPING); }
                    try { backup(); } finally { set(State.OFF); }
                } else if (state == State.STARTING) {
                    if (ping() >= 0) { emptySince = lastAnswer = System.nanoTime(); set(State.RUNNING); }
                    else if (secondsSince(stateSince) > num("start.timeout.seconds")) stopServer("start took too long");
                } else if (state == State.RUNNING) {
                    int n = ping();
                    if (n >= 0) { players = n; lastAnswer = System.nanoTime(); }
                    if (secondsSince(lastAnswer) > num("frozen.seconds")) { bringBack = players > 0; stopServer("it has not answered for " + num("frozen.seconds") + " seconds"); continue; }
                    if (n != 0) emptySince = System.nanoTime();
                    else if (secondsSince(emptySince) >= num(gaming ? "gaming.empty.seconds" : "idle.empty.seconds"))
                        stopServer(gaming ? "empty while a game is running" : "empty");
                }
            } catch (InterruptedException e) { return; }
            catch (Exception e) { log("monitor problem: " + e); }
        }
    }

    static int awake = -1;
    /** Windows does not count players as activity, so without this the laptop falls asleep under them. The screen may still turn off. */
    static void stayAwake() {
        int want = state != State.OFF && players > 0 || Boolean.parseBoolean(get("stay.awake.plugged.in")) && Win.pluggedIn() ? 1 : 0;
        if (want == awake) return;
        awake = want;
        if (!Win.awake(want == 1)) log("could not change the sleep setting"); else log(want == 1 ? "keeping the laptop awake" : "the laptop may sleep now");
    }

    static void console() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(System.in))) {
            for (String l; (l = r.readLine()) != null; ) {
                switch (l.trim()) {
                    case "" -> { }
                    case "gk status" -> log(state + ", players " + players + ", game running: " + gaming);
                    case "gk start" -> startServer();
                    case "gk stop" -> stopServer("asked in console");
                    default -> command(l);
                }
            }
        } catch (IOException ignored) { }
    }

    // ---------- backups (only while the server is off, so files are consistent) ----------
    static void backup() {
        backupDue = false;
        Path world = serverDir.resolve("world"), dir = root.resolve(get("backup.dir"));
        if (!Files.isDirectory(world)) return;
        Path tmp = null;
        try {
            Files.createDirectories(dir);
            List<Path> old = backups(dir);
            if (!old.isEmpty() && Duration.between(Files.getLastModifiedTime(old.getLast()).toInstant(), Instant.now()).toMinutes() < num("backup.min.minutes")) return;
            Path out = dir.resolve("world-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".zip");
            tmp = dir.resolve("incomplete.tmp");
            log("backing up world");
            try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp))); Stream<Path> w = Files.walk(serverDir)) {
                z.setLevel(Deflater.BEST_SPEED);
                for (Path f : (Iterable<Path>) w.filter(Files::isRegularFile).filter(Gatekeeper::worthSaving)::iterator) {
                    z.putNextEntry(new ZipEntry(serverDir.relativize(f).toString().replace('\\', '/')));
                    Files.copy(f, z); z.closeEntry();
                }
            }
            try (ZipFile z = new ZipFile(tmp.toFile())) { if (z.getEntry("world/level.dat") == null) throw new IOException("the backup has no world in it"); }
            Files.move(tmp, out);
            old = backups(dir);
            for (int i = 0; i < old.size() - num("backup.keep"); i++) Files.delete(old.get(i));
            log("backup saved: " + out.getFileName());
        } catch (Exception e) { log("BACKUP FAILED: " + e); if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { } }
    }
    static boolean worthSaving(Path f) {
        String r = serverDir.relativize(f).toString().replace('\\', '/');
        return !r.endsWith("session.lock") && (r.startsWith("world/") || r.startsWith("config/") || r.startsWith("EasyAuth/") || (!r.contains("/") && (r.endsWith(".json") || r.endsWith(".properties"))));
    }
    static List<Path> backups(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) { return s.filter(p -> p.getFileName().toString().matches("world-\\d{8}-\\d{6}\\.zip")).sorted().toList(); }
    }

    /** The few Windows calls Java has no built-in equivalent for. */
    static class Win {
        static final Linker L = Linker.nativeLinker();
        static final SymbolLookup K = SymbolLookup.libraryLookup("kernel32", Arena.global());
        static final ValueLayout.OfInt I = ValueLayout.JAVA_INT;
        static final ValueLayout.OfLong J = ValueLayout.JAVA_LONG;
        static final AddressLayout P = ValueLayout.ADDRESS;
        static MethodHandle h(String n, FunctionDescriptor d) { return L.downcallHandle(K.find(n).orElseThrow(), d); }
        static final MethodHandle SNAP = h("CreateToolhelp32Snapshot", FunctionDescriptor.of(J, I, I));
        static final MethodHandle FIRST = h("Process32FirstW", FunctionDescriptor.of(I, J, P));
        static final MethodHandle NEXT = h("Process32NextW", FunctionDescriptor.of(I, J, P));
        static final MethodHandle CLOSE = h("CloseHandle", FunctionDescriptor.of(I, J));
        static final MethodHandle OPEN = h("OpenProcess", FunctionDescriptor.of(J, I, I, I));
        static final MethodHandle PRIO = h("SetPriorityClass", FunctionDescriptor.of(I, J, I));
        static final MethodHandle AFF = h("SetProcessAffinityMask", FunctionDescriptor.of(I, J, J));

        static final MethodHandle AWAKE = h("SetThreadExecutionState", FunctionDescriptor.of(I, I));
        static final MethodHandle POWER = h("GetSystemPowerStatus", FunctionDescriptor.of(I, P));

        static boolean awake(boolean on) { try { return (int) AWAKE.invokeExact(0x80000000 | (on ? 1 : 0)) != 0; } catch (Throwable t) { return false; } }
        static boolean pluggedIn() {
            try (Arena a = Arena.ofConfined()) { MemorySegment m = a.allocate(12, 4); return (int) POWER.invokeExact(m) != 0 && m.get(ValueLayout.JAVA_BYTE, 0) != 0; } catch (Throwable t) { return true; }
        }
        static boolean anyRunning(Set<String> names) {
            try (Arena a = Arena.ofConfined()) {
                long snap = (long) SNAP.invokeExact(2, 0);
                if (snap == -1L) return gaming;
                try {
                    MemorySegment e = a.allocate(568, 8);
                    e.set(I, 0, 568);
                    int ok = (int) FIRST.invokeExact(snap, e);
                    while (ok != 0) {
                        if (names.contains(e.getString(44, StandardCharsets.UTF_16LE).toLowerCase(Locale.ROOT))) return true;
                        ok = (int) NEXT.invokeExact(snap, e);
                    }
                    return false;
                } finally { int ignored = (int) CLOSE.invokeExact(snap); }
            } catch (Throwable t) { log("process check failed: " + t); return gaming; }
        }
        static boolean power(long pid, boolean low, long lowMask) {
            try {
                long p = (long) OPEN.invokeExact(0x0600, 0, (int) pid);
                if (p == 0) return false;
                try {
                    int cpus = Runtime.getRuntime().availableProcessors();
                    long all = cpus >= 64 ? -1L : (1L << cpus) - 1;
                    long mask = low && (lowMask & all) != 0 ? lowMask & all : all;
                    int x = (int) PRIO.invokeExact(p, low ? 0x4000 : 0x20);
                    int y = (int) AFF.invokeExact(p, mask);
                    return x != 0 && y != 0;
                } finally { int ignored = (int) CLOSE.invokeExact(p); }
            } catch (Throwable t) { return false; }
        }
    }
}
