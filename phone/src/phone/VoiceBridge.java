package phone;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerConnectedEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.VoiceHostEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Loaded only by Simple Voice Chat. A phone call is a hidden, locked voice group, so distance does not matter. */
public final class VoiceBridge implements VoicechatPlugin {
    @Override public String getPluginId() { return "phone"; }
    @Override public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> Voice.now = new Live(e.getVoicechat()));
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> Voice.now = new Voice());
        // Tells each voice mod where to connect, so nobody types an address.
        r.registerEvent(VoiceHostEvent.class, e -> { String a = Brand.env("VOICE_ADDRESS", ""); if (!a.isBlank()) e.setVoiceHost(a); });
        r.registerEvent(PlayerConnectedEvent.class, e -> {
            if (!(e.getConnection().getPlayer().getPlayer() instanceof ServerPlayer p)) return;
            p.level().getServer().execute(() -> {
                Call c = Call.of(p.getUUID());
                if (c != null) Voice.now.join(c.id, p.getUUID());
                if (PhoneMod.allowed(p)) p.sendOverlayMessage(Component.literal("Voice chat is connected"));
            });
        });
        // Names can be faked until the player logs in, so before that they can neither talk nor listen.
        r.registerEvent(MicrophonePacketEvent.class, e -> {
            if (!(Voice.now instanceof Live v) || e.getSenderConnection() == null) return;
            UUID id = e.getSenderConnection().getPlayer().getUuid();
            if (v.muted.contains(id) || !loggedIn(e.getSenderConnection())) e.cancel();
            else v.spoke.put(id, System.currentTimeMillis());
        });
        r.registerEvent(EntitySoundPacketEvent.class, VoiceBridge::hear);
        r.registerEvent(LocationalSoundPacketEvent.class, VoiceBridge::hear);
        r.registerEvent(StaticSoundPacketEvent.class, VoiceBridge::hear);
    }
    private static void hear(SoundPacketEvent<?> e) { if (e.getReceiverConnection() != null && !loggedIn(e.getReceiverConnection())) e.cancel(); }
    private static boolean loggedIn(VoicechatConnection c) { return c.getPlayer().getPlayer() instanceof ServerPlayer p && PhoneMod.allowed(p); }

    private static final class Live extends Voice {
        final Set<UUID> muted = ConcurrentHashMap.newKeySet();
        final Map<UUID, Long> spoke = new ConcurrentHashMap<>();
        private final Map<UUID, UUID> before = new ConcurrentHashMap<>();     // the voice group someone was in before the call
        private final VoicechatServerApi api;
        Live(VoicechatServerApi api) { this.api = api; }
        @Override boolean installed(UUID p) { VoicechatConnection c = api.getConnectionOf(p); return c != null && c.isInstalled(); }
        @Override boolean ready(UUID p) { VoicechatConnection c = api.getConnectionOf(p); return c != null && c.isInstalled() && c.isConnected() && !c.isDisabled(); }
        @Override void join(UUID call, UUID p) {
            if (!ready(p)) return;
            VoicechatConnection c = api.getConnectionOf(p);
            Group old = c.getGroup(), g = api.getGroup(call);
            if (old != null && old.getId().equals(call)) return;
            if (old != null) before.put(p, old.getId());
            if (g == null) g = api.groupBuilder().setId(call).setName("Phone call").setPassword(UUID.randomUUID().toString()).setHidden(true).setPersistent(true).setType(Group.Type.NORMAL).build();
            c.setGroup(g);
        }
        @Override void leave(UUID p) {
            muted.remove(p);
            spoke.remove(p);
            UUID old = before.remove(p);
            VoicechatConnection c = api.getConnectionOf(p);
            if (c != null && c.isInGroup()) c.setGroup(old == null ? null : api.getGroup(old));
        }
        @Override void end(UUID call) { if (api.getGroup(call) != null) api.removeGroup(call); }
        @Override void mute(UUID p, boolean on) { if (on) muted.add(p); else muted.remove(p); }
        @Override boolean talking(UUID p) { return System.currentTimeMillis() - spoke.getOrDefault(p, 0L) < 400; }
    }
}
