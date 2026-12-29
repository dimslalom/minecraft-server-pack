package phone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/** One phone call: the people in it and the people whose phone is still ringing. Runs on the server thread only. */
final class Call {
    private static final List<Call> ALL = new ArrayList<>();
    static final int RING_SECONDS = 30;
    final UUID id = UUID.randomUUID();
    final Set<UUID> members = new LinkedHashSet<>();
    final Map<UUID, Integer> ringing = new LinkedHashMap<>();       // seconds left
    final Set<UUID> muted = new HashSet<>();
    private final Map<UUID, UUID> invitedBy = new HashMap<>();
    private final Map<UUID, Integer> silent = new HashMap<>();       // seconds since a member lost voice
    long connected;                                                  // when the second person joined

    static Call of(UUID p) { return ALL.stream().filter(c -> c.members.contains(p)).findFirst().orElse(null); }
    static Call ringing(UUID p) { return ALL.stream().filter(c -> c.ringing.containsKey(p)).findFirst().orElse(null); }
    UUID caller(UUID invited) { return invitedBy.getOrDefault(invited, members.stream().findFirst().orElse(invited)); }

    /** Rings these friends, starting a call first if needed. Returns a note about anyone who could not be reached. */
    static String ring(ServerPlayer me, List<UUID> friends) {
        MinecraftServer s = me.level().getServer();
        String note = "";
        if (!Voice.now.ready(me.getUUID())) return "You need the voice mod";      // calls are voice only
        Call c = of(me.getUUID());
        for (UUID f : friends) {
            String name = PhoneMod.messages.name(f);
            ServerPlayer p = Screens.online(me, f);
            if (f.equals(me.getUUID()) || c != null && (c.members.contains(f) || c.ringing.containsKey(f))) continue;
            if (p == null) { note = name + " is offline"; continue; }
            if (!Voice.now.ready(f)) { note = name + " has no voice mod"; continue; }
            if (!PhoneMod.messages.prefs(f).calls) { note = name + ": calls are off"; continue; }
            if (of(f) != null || ringing(f) != null) { note = name + " is on another call"; continue; }
            if (c == null) {
                c = new Call();
                ALL.add(c);
                Call other = ringing(me.getUUID());
                if (other != null) other.decline(s, me.getUUID());
                c.ringing.put(f, RING_SECONDS);      // first, because a call with nobody else in it ends
                c.join(s, me.getUUID());
            }
            c.ringing.put(f, RING_SECONDS);
            c.invitedBy.put(f, me.getUUID());
            if (Screens.open(p) != null) new Screens.Ringing(p).open();
            c.ringOnce(p);
        }
        if (c != null) c.changed(s);
        return note;
    }

    private void ringOnce(ServerPlayer p) {
        if (PhoneMod.messages.prefs(p.getUUID()).sound) { PhoneMod.sound(p, SoundEvents.NOTE_BLOCK_BELL, 1.2f); PhoneMod.sound(p, SoundEvents.NOTE_BLOCK_CHIME, 1.5f); }
        if (Screens.open(p) == null) p.sendOverlayMessage(Component.literal(PhoneMod.messages.name(caller(p.getUUID())) + " is calling you. Press Shift+F to answer."));
    }
    private void join(MinecraftServer s, UUID p) {
        ringing.remove(p);
        members.add(p);
        if (members.size() == 2 && connected == 0) connected = System.currentTimeMillis();
        Voice.now.join(id, p);
        changed(s);
    }
    void answer(ServerPlayer p) {
        if (!ringing.containsKey(p.getUUID())) return;
        if (!Voice.now.ready(p.getUUID())) { decline(p.level().getServer(), p.getUUID()); return; }
        Call old = of(p.getUUID());
        if (old != null) old.leave(p.level().getServer(), p.getUUID());
        join(p.level().getServer(), p.getUUID());
    }
    void decline(MinecraftServer s, UUID p) { if (ringing.remove(p) != null) { tell(s, p, "declined"); changed(s); } }
    void leave(MinecraftServer s, UUID p) {
        if (!members.remove(p)) return;
        Voice.now.leave(p);
        muted.remove(p);
        changed(s);
    }
    void toggleMute(UUID p) { boolean on = muted.add(p) || !muted.remove(p); Voice.now.mute(p, on); }
    private void tell(MinecraftServer s, UUID who, String what) {
        for (UUID m : members) { ServerPlayer p = s.getPlayerList().getPlayer(m); if (p != null) p.sendOverlayMessage(Component.literal(PhoneMod.messages.name(who) + " " + what)); }
    }

    /** Ends the call when nobody is left to talk to, then redraws every open phone that shows it. */
    private void changed(MinecraftServer s) {
        Set<UUID> show = new LinkedHashSet<>(members);
        show.addAll(ringing.keySet());
        if (members.isEmpty() || members.size() == 1 && ringing.isEmpty()) {
            for (UUID r : List.copyOf(ringing.keySet())) missed(r);
            ringing.clear();
            for (UUID m : List.copyOf(members)) { Voice.now.leave(m); members.remove(m); }
            Voice.now.end(id);
            ALL.remove(this);
        }
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            Screens.Chest g = Screens.open(p);
            if (g instanceof Screens.InCall || g instanceof Screens.Ringing || g != null && show.contains(p.getUUID())) g.refresh();
        }
    }
    private void missed(UUID who) { PhoneMod.messages.store(caller(who), who, "(missed call)"); }

    static void second(MinecraftServer s) {
        for (Call c : List.copyOf(ALL)) {
            for (UUID m : List.copyOf(c.members)) if (s.getPlayerList().getPlayer(m) == null) c.leave(s, m);
            for (UUID m : List.copyOf(c.members)) {
                if (Voice.now.ready(m)) { c.silent.remove(m); Voice.now.join(c.id, m); }      // also puts them back after a short dropout
                else if (c.silent.merge(m, 1, Integer::sum) > 15) { c.tell(s, m, "lost their voice connection"); c.leave(s, m); }
            }
            boolean stopped = false;
            for (UUID r : List.copyOf(c.ringing.keySet())) {
                ServerPlayer p = s.getPlayerList().getPlayer(r);
                int left = c.ringing.getOrDefault(r, 0) - 1;
                if (left == -1) continue;
                c.ringing.put(r, left);
                if (p == null || left <= 0 || !Voice.now.ready(r)) { c.ringing.remove(r); c.missed(r); c.tell(s, r, "did not answer"); stopped = true; }
                else if (left % 2 == 0) c.ringOnce(p);
            }
            if (stopped) c.changed(s);
        }
    }
    static void reset() { ALL.clear(); }
}
