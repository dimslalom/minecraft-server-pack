package phone;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** All phone messages, kept in phone_messages.json inside the world folder so backups include them. */
final class Messages {
    static final int MAX = 50, KEEP = 100;
    record Message(UUID from, String text, long time) { }
    static final class Prefs { boolean sound = true, popups = true, calls = true, place = true; int color; }
    static final class Data {
        Map<String, List<Message>> threads = new HashMap<>();
        Map<String, Integer> unread = new HashMap<>();
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, Prefs> prefs = new HashMap<>();
    }
    private final Gson gson = new Gson();
    private final Path file;
    private final Map<UUID, Long> last = new HashMap<>();
    private Data data = new Data();

    Messages(MinecraftServer s) {
        file = s.getWorldPath(LevelResource.ROOT).resolve("phone_messages.json");
        if (!Files.exists(file)) return;
        try { Data d = gson.fromJson(Files.readString(file), Data.class); if (d != null) data = d; if (data.prefs == null) data.prefs = new HashMap<>(); }
        catch (IOException | RuntimeException e) {
            System.err.println("[phone] could not read " + file + ": " + e);
            try { Files.move(file, file.resolveSibling("phone_messages.broken-" + System.currentTimeMillis() + ".json")); } catch (IOException ignored) { }
        }
    }

    private static String pair(UUID a, UUID b) { return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a; }
    private static String box(UUID me, UUID other) { return me + "<" + other; }
    List<Message> thread(UUID a, UUID b) { return data.threads.getOrDefault(pair(a, b), List.of()); }
    int unread(UUID me, UUID other) { return data.unread.getOrDefault(box(me, other), 0); }
    int unread(UUID me) { return data.unread.entrySet().stream().filter(e -> e.getKey().startsWith(me + "<")).mapToInt(Map.Entry::getValue).sum(); }
    void read(UUID me, UUID other) { if (data.unread.remove(box(me, other)) != null) save(); }
    String name(UUID id) { return data.names.getOrDefault(id, "Unknown"); }
    void seen(UUID id, String name) { if (!name.equals(data.names.put(id, name))) save(); }
    List<UUID> friends(UUID me) { return data.threads.keySet().stream().filter(k -> k.contains(me.toString())).map(k -> { String[] p = k.split("\\|"); return UUID.fromString(p[0].equals(me.toString()) ? p[1] : p[0]); }).toList(); }

    /** The phone's font only has plain ASCII so far; anything else becomes a question mark. */
    static String clean(String t) {
        t = t.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201c', '"').replace('\u201d', '"').replaceAll("[^ -~]", "?").strip();
        return t.length() > MAX ? t.substring(0, MAX) : t;
    }

    boolean add(ServerPlayer from, UUID to, String text) {
        text = clean(text);
        long now = System.currentTimeMillis();
        if (text.isEmpty() || now - last.getOrDefault(from.getUUID(), 0L) < 300) return false;
        last.put(from.getUUID(), now);
        store(from.getUUID(), to, text);
        return true;
    }
    /** Saves a message without the speed limit, for notes such as missed calls. */
    void store(UUID from, UUID to, String text) {
        List<Message> t = data.threads.computeIfAbsent(pair(from, to), k -> new ArrayList<>());
        t.add(new Message(from, text, System.currentTimeMillis()));
        while (t.size() > KEEP) t.removeFirst();
        data.unread.merge(box(to, from), 1, Integer::sum);
        save();
    }

    Prefs prefs(UUID id) { return data.prefs.computeIfAbsent(id, k -> new Prefs()); }
    java.util.Set<UUID> known() { return data.names.keySet(); }

    void save() {
        try {
            Path tmp = file.resolveSibling("phone_messages.tmp");
            Files.writeString(tmp, gson.toJson(data));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { System.err.println("[phone] could not save messages: " + e); }
    }
}
