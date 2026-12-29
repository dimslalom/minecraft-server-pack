package phone;

import java.net.URI;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.ClientboundServerLinksPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.ServerLinks;
import net.minecraft.server.level.ServerPlayer;

/** The server's name and look inside the game. The name itself comes from gatekeeper.properties, through the launcher. */
final class Brand {
    static final String NAME = env("SERVER_NAME", "Minecraft server"), TAGLINE = env("SERVER_TAGLINE", "");
    static final URI VOICE = URI.create("https://modrinth.com/plugin/simple-voice-chat"), FABRIC = URI.create("https://fabricmc.net/use/installer/");

    static String env(String key, String otherwise) { String v = System.getenv(key); return v == null || v.isBlank() ? otherwise : v; }
    private static MutableComponent text(String s, ChatFormatting... f) { return Component.literal(s).withStyle(f); }

    /** Buttons under "Server Links" in the pause menu. */
    static void links(ServerPlayer p) {
        p.connection.send(new ClientboundServerLinksPacket(new ServerLinks(List.of(ServerLinks.Entry.custom(Component.literal("Voice chat mod"), VOICE), ServerLinks.Entry.custom(Component.literal("Fabric installer"), FABRIC))).untrust()));
    }
    /** The list shown while holding Tab. */
    static void playerList(ServerPlayer p, int online) {
        p.connection.send(new ClientboundTabListPacket(text("\n  " + NAME + "  ", ChatFormatting.AQUA, ChatFormatting.BOLD).append(text("\n" + TAGLINE + "\n", ChatFormatting.GRAY).withStyle(s -> s.withBold(false))),
            text("\n" + online + " online", ChatFormatting.GREEN).append(text("\nShift+F opens your phone\n", ChatFormatting.GRAY))));
    }
    /** A short guide in the chat, only the first time someone joins. */
    static void welcome(ServerPlayer p) {
        p.sendSystemMessage(text("Welcome to " + NAME + "! ", ChatFormatting.AQUA).append(text("Press ", ChatFormatting.WHITE)).append(text("Shift+F", ChatFormatting.YELLOW)).append(text(" or type ", ChatFormatting.WHITE)).append(text("/phone", ChatFormatting.YELLOW))
            .append(text(" to open your phone: messages, teleport, homes, graves, claims, a map and a wiki that explains everything.", ChatFormatting.WHITE)));
    }
    static void voiceLinks(ServerPlayer p) {
        p.sendSystemMessage(text("To make calls, install these on your computer:", ChatFormatting.AQUA));
        p.sendSystemMessage(link("1. Fabric for Minecraft 26.4.1", FABRIC));
        p.sendSystemMessage(link("2. Simple Voice Chat (Fabric, 26.4.1) and Fabric API, into your mods folder", VOICE));
        p.sendSystemMessage(text("Then join again. It connects by itself. Click a line to open its page.", ChatFormatting.GRAY));
    }
    static void wikiLink(ServerPlayer p, String about, URI to) { p.sendSystemMessage(link("Open the full wiki: " + about, to)); }
    private static Component link(String s, URI to) { return text(s, ChatFormatting.YELLOW, ChatFormatting.UNDERLINE).withStyle(x -> x.withClickEvent(new ClickEvent.OpenUrl(to))); }
}
