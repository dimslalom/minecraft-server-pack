package phone;

import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;

public final class PhoneMod implements ModInitializer {
    static Messages messages;
    private final Set<UUID> greeted = new HashSet<>(), seen = new HashSet<>();
    private int shownOnline;
    private final java.util.Optional<ProcessHandle> launcher = java.util.Optional.of(Brand.env("LAUNCHER_PID", "")).filter(s -> !s.isEmpty()).flatMap(s -> ProcessHandle.of(Long.parseLong(s)));
    private final boolean launched = !Brand.env("LAUNCHER_PID", "").isEmpty();

    @Override public void onInitialize() {
        PolymerResourcePackUtils.addModAssets("phone");
        PolymerResourcePackUtils.markAsRequired();
        // HuskHomes crashes the shutdown, before the world is saved, if someone is still online. So log everyone out before it closes.
        var early = net.minecraft.resources.Identifier.fromNamespaceAndPath("phone", "early");
        ServerLifecycleEvents.SERVER_STOPPING.addPhaseOrdering(early, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STOPPING.register(early, s -> s.getPlayerList().removeAllForShutdown());
        ServerLifecycleEvents.SERVER_STARTED.register(s -> Login.quiet());
        ServerLifecycleEvents.SERVER_STARTING.register(s -> { messages = new Messages(s); Call.reset(); Screens.requests.clear(); });
        CommandRegistrationCallback.EVENT.register((d, access, env) -> d.register(Commands.literal("phone").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (!allowed(p)) return 0;
            Screens.home(p);
            return 1;
        })));
        ServerTickEvents.END_SERVER_TICK.register(s -> { try { tick(s); } catch (RuntimeException | LinkageError e) { problem(e); } });
    }

    /** Names can be faked on this server, so nothing on the phone works until the player has logged in. */
    public static boolean allowed(ServerPlayer p) { return ((PlayerAuth) p).easyAuth$isAuthenticated(); }

    /** A mistake in the phone must never take the server down with it. */
    static void problem(Throwable e) { System.err.println("[phone] something went wrong:"); e.printStackTrace(); }
    static void guard(ServerPlayer p, Runnable r) {
        try { r.run(); }
        catch (RuntimeException | LinkageError e) {
            problem(e);
            try { Screens.shut(p); } catch (RuntimeException again) { problem(again); }
            p.sendSystemMessage(Component.literal("Your phone had a problem and closed. Please try again."));
        }
    }

    private void tick(MinecraftServer s) {
        if (s.getTickCount() % 20 == 0) Call.second(s);
        if (s.getTickCount() % 10 == 0) Login.check(s);
        if (s.getTickCount() % 40 != 0) return;
        // The launcher is gone (window closed, crash): save and close, so the world is never left running unattended.
        if (launched && s.isRunning() && !launcher.map(ProcessHandle::isAlive).orElse(false)) { System.out.println("[phone] the launcher has closed, so the server saves and stops"); s.halt(false); return; }
        Set<UUID> here = new HashSet<>(), all = new HashSet<>();
        int online = s.getPlayerList().getPlayerCount();
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            all.add(p.getUUID());
            boolean fresh = seen.add(p.getUUID());
            if (fresh) Brand.links(p);
            if (fresh || online != shownOnline) Brand.playerList(p, online);
        }
        shownOnline = online;
        seen.retainAll(all);
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (!allowed(p)) continue;
            here.add(p.getUUID());
            boolean first = !messages.known().contains(p.getUUID());
            messages.seen(p.getUUID(), p.getGameProfile().name());
            if (greeted.add(p.getUUID())) {
                if (first) Brand.welcome(p);
                int n = messages.unread(p.getUUID());
                if (n > 0) p.sendSystemMessage(Component.literal("You have " + n + " unread message" + (n == 1 ? "" : "s") + ". Press Shift+F to open your phone."));
            }
        }
        greeted.retainAll(here);
    }

    static void send(ServerPlayer from, UUID to, String text) {
        if (!allowed(from) || !messages.add(from, to, text)) return;
        ServerPlayer p = from.level().getServer().getPlayerList().getPlayer(to);
        if (p == null || !allowed(p)) return;
        alert(p, from.getGameProfile().name() + ": " + Messages.clean(text));
    }

    /** Updates an open phone, or shows a pop-up above the hotbar if it is closed. */
    static void alert(ServerPlayer p, String text) {
        Messages.Prefs prefs = messages.prefs(p.getUUID());
        if (prefs.sound) sound(p, SoundEvents.NOTE_BLOCK_PLING, 1.6f);
        Screens.Chest open = Screens.open(p);
        if (open != null) open.refresh();
        else if (prefs.popups) p.sendOverlayMessage(Component.literal(text + "  (Shift+F)"));
    }

    static void sound(ServerPlayer p, Holder<SoundEvent> s, float pitch) {
        p.connection.send(new ClientboundSoundPacket(s, SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), 0.4f, pitch, 0));
    }
}
