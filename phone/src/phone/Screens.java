package phone;

import com.mojang.authlib.GameProfile;
import draylar.goml.api.Claim;
import draylar.goml.api.ClaimUtils;
import eu.pb4.graves.grave.Grave;
import eu.pb4.graves.grave.GraveManager;
import eu.pb4.sgui.api.SguiUtils;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.AnvilInputGui;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import eu.pb4.sgui.api.gui.SimpleGui;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.william278.huskhomes.api.FabricHuskHomesAPI;
import net.william278.huskhomes.position.Home;

public final class Screens {
    public static void home(ServerPlayer p) { PhoneMod.guard(p, () -> { if (Call.ringing(p.getUUID()) != null) new Ringing(p).open(); else new Main(p).open(); }); }
    /** Closes whatever phone page is showing, which may not be the one that made the button. */
    static void shut(ServerPlayer p) { Chest c = open(p); if (c != null) c.close(); }
    static Chest open(ServerPlayer p) { return SguiUtils.getCurrentGui(p) instanceof Chest c ? c : null; }

    private static final Identifier BLANK = Identifier.fromNamespaceAndPath("phone", "blank");
    private static final int[] ROWS = {36, 72, 108}, COLS = {1, 4, 7};
    private static final int YELLOW = 0xFFE066, RED = 0xFF8A80;
    static final String[] CASES = {"Iron", "Redstone", "Diamond", "Grass", "Amethyst", "Netherite"};
    static final int[] CASE_COLORS = {0xFFFFFF, 0xFF6B5E, 0x6FE3DD, 0x8FD14F, 0xB98CF0, 0x6B6068};

    // ---------- small helpers ----------
    static GuiElementBuilder blank(String tip) { return new GuiElementBuilder(Items.PAPER).model(BLANK).setItemName(Component.literal(tip)); }
    static GuiElementBuilder icon(Item i, String tip) { return new GuiElementBuilder(i).setItemName(Component.literal(tip)).hideDefaultTooltip(); }
    static GuiElementBuilder face(UUID id, String tip) { return new GuiElementBuilder(Items.PLAYER_HEAD).setProfile(new GameProfile(id, name(id))).setItemName(Component.literal(tip)); }
    static GuiElementBuilder tap(GuiElementBuilder b, ServerPlayer p, Runnable r) {
        return b.setCallback((i, type, input, gui) -> { if (type.isLeft || type.isRight) { PhoneMod.sound(p, SoundEvents.UI_BUTTON_CLICK, 1f); PhoneMod.guard(p, r); } });
    }
    static String name(UUID id) { return PhoneMod.messages.name(id); }
    static MinecraftServer server(ServerPlayer p) { return p.level().getServer(); }
    static ServerPlayer online(ServerPlayer me, UUID id) { ServerPlayer o = server(me).getPlayerList().getPlayer(id); return o != null && PhoneMod.allowed(o) ? o : null; }
    static boolean admin(ServerPlayer p) { return server(p).getPlayerList().isOp(p.nameAndId()); }
    static String world(String path) { return path.contains("nether") ? "Nether" : path.contains("end") ? "The End" : "Overworld"; }
    static String place(ServerPlayer p) {
        String d = p.level().dimension().identifier().getPath();
        return !PhoneMod.messages.prefs(p.getUUID()).place || d.equals("overworld") ? "Online" : "In the " + world(d).replace("The ", "");
    }
    static String status(ServerPlayer me, UUID f) { ServerPlayer o = online(me, f); return o == null ? "Offline" : place(o); }
    static int statusColor(ServerPlayer me, UUID f) { return online(me, f) == null ? Canvas.GREY : Canvas.GREEN; }
    static String away(ServerPlayer me, String world, BlockPos at) { return me.level().dimension().identifier().getPath().equals(world) ? (int) Math.sqrt(me.blockPosition().distSqr(at)) + " blocks away" : world(world); }
    static String items(Grave g) { return g.getItemCount() + (g.getItemCount() == 1 ? " item" : " items"); }
    static String xyz(BlockPos b) { return b.getX() + " " + b.getY() + " " + b.getZ(); }
    /** Runs a normal command as the player, so every mod's own rules and permissions still apply. */
    static void run(ServerPlayer p, String command) { server(p).getCommands().performPrefixedCommand(p.createCommandSourceStack(), command); }
    static List<UUID> friends(ServerPlayer me, boolean onlineOnly) {
        LinkedHashSet<UUID> set = new LinkedHashSet<>();
        for (ServerPlayer o : server(me).getPlayerList().getPlayers()) if (PhoneMod.allowed(o)) { PhoneMod.messages.seen(o.getUUID(), o.getGameProfile().name()); set.add(o.getUUID()); }
        if (!onlineOnly) set.addAll(PhoneMod.messages.known());
        set.remove(me.getUUID());
        List<UUID> all = new ArrayList<>(set);
        all.sort(Comparator.comparingInt((UUID f) -> PhoneMod.messages.unread(me.getUUID(), f) > 0 ? 0 : 1).thenComparingInt(f -> online(me, f) != null ? 0 : 1).thenComparing(f -> name(f).toLowerCase()));
        return all;
    }

    /** Teleport requests sent from a phone. They last as long as the teleport mod keeps them: 60 seconds. */
    record Request(UUID from, boolean here, long until) { }
    static final Map<UUID, List<Request>> requests = new HashMap<>();
    static List<Request> requests(UUID p) {
        List<Request> l = requests.computeIfAbsent(p, k -> new ArrayList<>());
        l.removeIf(r -> r.until < System.currentTimeMillis());
        return l;
    }

    // ---------- building blocks ----------
    /** A phone screen on the 9 x 10 grid: six chest rows plus the player's own inventory. */
    abstract static class Chest extends SimpleGui {
        final ServerPlayer me;
        private int ticks, shownOnline;
        Chest(ServerPlayer p) { super(MenuType.GENERIC_9x6, p, true); me = p; }
        abstract void draw(Canvas c);
        abstract void back();
        static int slot(int col, int y) { return col + 9 * (y <= 108 ? (y - 18) / 18 : y == 198 ? 9 : 6 + (y - 140) / 18); }
        int color() { return CASE_COLORS[Math.floorMod(PhoneMod.messages.prefs(me.getUUID()).color, CASE_COLORS.length)]; }
        void at(int col, int y, GuiElementBuilder b) { setSlot(slot(col, y), b.build()); }
        void tap(int col, int y, GuiElementBuilder b, Runnable r) { at(col, y, Screens.tap(b, me, r)); }
        /** A coloured tile with a symbol, and a label below it if there is room for one. */
        void button(Canvas c, int col, int y, String tile, String symbol, String label, String tip, Runnable r) {
            int x = 8 + 18 * col;
            c.image("t_" + tile, x - 2, y - 2).image("g_" + symbol, x + 4, y + 4);
            if (label != null) c.center(label, x + 8, y + 21, Canvas.WHITE);
            tap(col, y, blank(tip), r);
        }
        void itemButton(Canvas c, int col, int y, String tile, Item item, String label, String tip, Runnable r) {
            int x = 8 + 18 * col;
            c.image("t_" + tile, x - 2, y - 2).center(label, x + 8, y + 21, Canvas.WHITE);
            tap(col, y, icon(item, tip), r);
        }
        void refresh() {
            for (int i = 0; i < getVirtualSize(); i++) clearSlot(i);
            shownOnline = onlineCount();
            Canvas c = new Canvas(false);
            draw(c);
            long t = server(me).clockManager().getInstance(me.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD)).totalTicks() + 6000;
            c.text(String.format("%02d:%02d", t / 1000 % 24, t % 1000 * 60 / 1000), 10, 5, Canvas.WHITE).right(shownOnline + " online", 166, 5, Canvas.GREEN);
            tap(2, 198, blank("Back"), this::back);
            tap(4, 198, blank("Home"), () -> new Main(me).open());
            tap(6, 198, blank("Close"), this::close);
            setTitle(c.done());
        }
        private int onlineCount() { return (int) server(me).getPlayerList().getPlayers().stream().filter(PhoneMod::allowed).count(); }
        @Override public void beforeOpen() { refresh(); }
        @Override public void onTick() { if (++ticks % 20 == 0) PhoneMod.guard(me, () -> { if (onlineCount() != shownOnline) refresh(); else second(); }); }
        void second() { }
    }

    /** One line in a list. The tile on the right is optional. */
    record Row(GuiElementBuilder icon, String title, String sub, int subColor, String tile, String symbol, int badge, String tip, Runnable go) { }

    abstract static class ListScreen extends Chest {
        private int page;
        ListScreen(ServerPlayer p) { super(p); }
        abstract String title();
        abstract List<Row> rows();
        abstract String[] empty();
        void footer(Canvas c) { }
        @Override void back() { new Main(me).open(); }
        @Override void draw(Canvas c) {
            List<Row> all = rows();
            int pages = Math.max(1, (all.size() + 2) / 3);
            page = Math.clamp(page, 0, pages - 1);
            c.background("list", color()).center(title() + (pages > 1 ? " " + (page + 1) + "/" + pages : ""), 88, 17, Canvas.WHITE);
            if (page > 0) { c.image("g_back", 12, 17); tap(0, 18, blank("Previous page"), () -> { page--; refresh(); }); }
            if (page < pages - 1) { c.image("g_next", 156, 17); tap(8, 18, blank("Next page"), () -> { page++; refresh(); }); }
            if (all.isEmpty()) for (int i = 0; i < empty().length; i++) c.center(empty()[i], 88, 70 + 12 * i, i == 0 ? Canvas.WHITE : Canvas.GREY);
            for (int i = 0; i < 3 && page * 3 + i < all.size(); i++) {
                Row r = all.get(page * 3 + i);
                int y = ROWS[i], room = r.tile == null ? 100 : 76;
                c.image("card", 21, y - 5).text(Canvas.fit(r.title, room), 50, y, Canvas.WHITE).text(Canvas.fit(r.sub, room), 50, y + 10, r.subColor);
                tap(1, y, r.icon, r.go);
                if (r.tile != null) button(c, 7, y, r.tile, r.symbol, null, r.tip, r.go);
                if (r.badge > 0) badge(c, 146, y - 7, r.badge);
            }
            footer(c);
        }
    }
    static void badge(Canvas c, int x, int y, int n) { c.image("badge", x, y).center(n > 9 ? "9" : "" + n, x + 6, y + 2, Canvas.WHITE); }

    record Button(String tile, String symbol, Item item, String label, String tip, Runnable go) {
        Button(String tile, String symbol, String label, String tip, Runnable go) { this(tile, symbol, null, label, tip, go); }
        Button(String tile, Item item, String label, String tip, Runnable go) { this(tile, null, item, label, tip, go); }
    }
    /** A page of text with buttons, or just a grid of buttons when there is no text. */
    static class Page extends Chest {
        private final String title;
        private final List<String> lines;
        private final List<Button> buttons;
        private final Runnable back;
        Page(ServerPlayer p, String title, List<String> lines, Runnable back, Button... buttons) { super(p); this.title = title; this.lines = lines; this.back = back; this.buttons = Arrays.asList(buttons); }
        @Override void back() { back.run(); }
        @Override void draw(Canvas c) {
            c.background("list", color()).center(Canvas.fit(title, 140), 88, 17, Canvas.WHITE);
            int max = buttons.size() > 3 ? 4 : 8;
            for (int i = 0; i < lines.size() && i < max; i++) c.center(Canvas.fit(lines.get(i), 156), 88, 36 + 12 * (i + 1), i == 0 ? Canvas.WHITE : Canvas.GREY);
            for (int i = 0; i < buttons.size(); i++) {
                Button b = buttons.get(i);
                if (b == null) continue;
                int y = lines.isEmpty() ? ROWS[i / 3] : buttons.size() > 3 && i < 3 ? 108 : 158;
                if (b.item == null) button(c, COLS[i % 3], y, b.tile, b.symbol, b.label, b.tip, b.go);
                else itemButton(c, COLS[i % 3], y, b.tile, b.item, b.label, b.tip, b.go);
            }
        }
    }
    static void confirm(ServerPlayer me, String title, List<String> lines, String yes, Runnable no, Runnable go) {
        new Page(me, title, lines, no, new Button("grey", "back", "Cancel", "Cancel", no), null, new Button("red", "check", yes, yes, go)).open();
    }

    /** Picks a player. */
    static final class Pick extends ListScreen {
        private final String title;
        private final List<UUID> people;
        private final Runnable back;
        private final Consumer<UUID> chosen;
        Pick(ServerPlayer p, String title, Collection<UUID> people, Runnable back, Consumer<UUID> chosen) { super(p); this.title = title; this.people = List.copyOf(people); this.back = back; this.chosen = chosen; }
        @Override String title() { return title; }
        @Override String[] empty() { return new String[] {"Nobody to pick", "Nobody fits here right now"}; }
        @Override void back() { back.run(); }
        @Override List<Row> rows() { return people.stream().map(f -> new Row(face(f, name(f)), name(f), status(me, f), statusColor(me, f), "blue", "check", 0, "Pick " + name(f), () -> chosen.accept(f))).toList(); }
    }

    // ---------- home ----------
    static final class Main extends Chest {
        private static final String[] NAMES = {"Messages", "Calls", "Teleport", "Homes", "Graves", "Claims", "Map", "Wiki", "Settings"};
        private static final Item[] ITEMS = {Items.WRITABLE_BOOK, Items.GOAT_HORN, Items.ENDER_PEARL, Items.OAK_DOOR, Items.RECOVERY_COMPASS, Items.GOLDEN_SHOVEL, Items.MAP, Items.KNOWLEDGE_BOOK, Items.COMPARATOR};
        Main(ServerPlayer p) { super(p); }
        @Override void back() { close(); }
        private void launch(int app) {
            switch (app) {
                case 0 -> new Contacts(me).open();
                case 1 -> calls(me);
                case 2 -> new Teleport(me).open();
                case 3 -> new Homes(me).open();
                case 4 -> new Graves(me).open();
                case 5 -> new Claims(me).open();
                case 6 -> new MapScreen(me, 2).open();
                case 7 -> Wiki.open(me);
                default -> settings(me);
            }
        }
        @Override void draw(Canvas c) {
            c.background("home", color());
            for (int i = 0; i < 9; i++) {
                int app = i, col = COLS[i % 3], y = ROWS[i / 3];
                boolean off = i == 1 && !Voice.now.ready(me.getUUID());
                c.center(NAMES[i], 16 + 18 * col, y + 21, off ? 0x8B93A8 : Canvas.WHITE);
                tap(col, y, icon(off ? Items.BARRIER : ITEMS[i], off ? "Calls (needs the voice mod)" : NAMES[i]), () -> launch(app));
            }
            UUID my = me.getUUID();
            int unread = PhoneMod.messages.unread(my), asks = requests(my).size();
            if (unread > 0) badge(c, 38, 29, unread);
            if (asks > 0) badge(c, 146, 29, asks);
            if (Call.of(my) != null) {
                c.image("card", 21, 153).text("Call in progress", 50, 158, Canvas.WHITE).text("Tap to go back to it", 50, 168, Canvas.GREEN);
                tap(1, 158, icon(Items.GOAT_HORN, "Back to the call"), () -> new InCall(me).open());
                return;
            }
            UUID who = null;
            Messages.Message last = null;
            for (UUID f : PhoneMod.messages.friends(my)) {
                Messages.Message m = PhoneMod.messages.thread(my, f).getLast();
                if (last == null || m.time() > last.time()) { last = m; who = f; }
            }
            if (last == null) { c.center("No messages yet", 88, 162, Canvas.GREY); return; }
            UUID f = who;
            c.image("card", 21, 153).text(Canvas.fit(name(f), 100), 50, 158, Canvas.WHITE).text(Canvas.fit((last.from().equals(my) ? "You: " : "") + last.text(), 100), 50, 168, Canvas.GREY);
            tap(1, 158, face(f, "Open chat with " + name(f)), () -> new Thread(me, f).open());
        }
    }

    // ---------- messages ----------
    static final class Contacts extends ListScreen {
        Contacts(ServerPlayer p) { super(p); }
        @Override String title() { return "Messages"; }
        @Override String[] empty() { return new String[] {"Nobody else is here yet", "Friends show up here", "once they have joined"}; }
        @Override List<Row> rows() {
            return friends(me, false).stream().map(f -> new Row(face(f, name(f)), name(f), status(me, f), statusColor(me, f), "blue", "chat", PhoneMod.messages.unread(me.getUUID(), f), "Message " + name(f), () -> new Thread(me, f).open())).toList();
        }
    }

    static final class Thread extends Chest {
        private static final int LINES = 8, MAX_WIDTH = 116;
        private final UUID other;
        Thread(ServerPlayer p, UUID other) { super(p); this.other = other; }
        @Override void back() { new Contacts(me).open(); }
        @Override void draw(Canvas c) {
            PhoneMod.messages.read(me.getUUID(), other);
            String name = name(other);
            c.background("thread", color()).text(Canvas.fit(name, 76), 50, 18, Canvas.WHITE).text(status(me, other), 50, 28, statusColor(me, other));
            at(1, 18, face(other, name));
            boolean myVoice = Voice.now.ready(me.getUUID()), can = myVoice && Voice.now.ready(other);
            c.image(can ? "s_green" : "s_grey", 133, 17).image(can ? "g_call" : "g_mute", 138, 22);
            tap(7, 18, blank(can ? "Call " + name : myVoice ? name + " can't take calls: no voice mod" : "Calls need the voice mod"), () -> { if (can) call(me, List.of(other)); else if (!myVoice) voiceHelp(me, () -> new Thread(me, other).open()); });
            List<Messages.Message> all = PhoneMod.messages.thread(me.getUUID(), other);
            if (all.isEmpty()) c.center("Say hi to " + Canvas.fit(name, 90) + "!", 88, 94, Canvas.GREY);
            // newest messages that fit, drawn from the bottom up
            int line = LINES;
            for (Messages.Message m : all.reversed()) {
                List<String> rows = wrap(m.text());
                if (rows.size() > line) break;
                line -= rows.size();
                boolean mine = m.from().equals(me.getUUID());
                int w = rows.stream().mapToInt(Canvas::width).max().orElse(0) + 10, x = mine ? 164 - w : 12, color = mine ? 0x1C5A96 : 0x343B4D;
                for (int i = 0; i < rows.size(); i++) {
                    int y = 46 + 12 * (line + i);
                    c.rect(x, y, w, i == rows.size() - 1 ? 10 : 12, color);
                    if (i == 0) c.rect(x, y, w, 1, mine ? 0x2882D9 : 0x4B556F);
                    c.text(rows.get(i), x + 5, y + 2, Canvas.WHITE);
                }
            }
            c.text("Type a message...", 28, 162, Canvas.GREY);
            for (int col = 1; col <= 7; col++) tap(col, 158, blank("Type a message"), () -> write(me, other));
        }
        static List<String> wrap(String t) {
            List<String> out = new ArrayList<>();
            StringBuilder row = new StringBuilder();
            for (String word : t.split(" +")) {
                while (Canvas.width(word) > MAX_WIDTH) {            // one very long word
                    if (!row.isEmpty()) { out.add(row.toString()); row.setLength(0); }
                    int n = word.length();
                    while (Canvas.width(word.substring(0, n)) > MAX_WIDTH) n--;
                    out.add(word.substring(0, n));
                    word = word.substring(n);
                }
                if (!row.isEmpty() && Canvas.width(row + " " + word) > MAX_WIDTH) { out.add(row.toString()); row.setLength(0); }
                if (!row.isEmpty()) row.append(' ');
                row.append(word);
            }
            if (!row.isEmpty()) out.add(row.toString());
            return out;
        }
    }
    static void write(ServerPlayer me, UUID other) {
        new Input(me, true, "To " + name(other), "Message", () -> new Thread(me, other).open(), text -> { PhoneMod.send(me, other, text); new Thread(me, other).open(); }).open();
    }

    /** Typing uses the anvil window, because its text box is the only one the server can place inside our picture. */
    abstract static class Typing extends AnvilInputGui {
        final ServerPlayer me;
        private final Runnable back;
        Typing(ServerPlayer p, Runnable back) { super(p, true); me = p; this.back = back; }
        /** Minecraft shows "Enchantment Cost" while typing, except for an item that can't hold enchantments. */
        @Override public ItemStack createInputItem(String text) {
            ItemStack item = super.createInputItem(text);
            item.remove(DataComponents.ENCHANTMENTS);
            return item;
        }
        /** The first anvil slot must hold an item named like the text in the box, so it doubles as the Back button. */
        @Override public void updateDefaultInputItem(String text) {
            setSlot(0, tap(new GuiElementBuilder(createInputItem(text)).model(BLANK).hideTooltip(), getPlayer(), () -> back.run()).build());
        }
    }
    static final class Input extends Typing {
        Input(ServerPlayer p, boolean chat, String title, String hint, Runnable back, Consumer<String> done) {
            super(p, back);
            Canvas c = new Canvas(true).background(chat ? "typing" : "input", CASE_COLORS[Math.floorMod(PhoneMod.messages.prefs(p.getUUID()).color, CASE_COLORS.length)])
                .center(title, 88, 33, Canvas.WHITE).text(hint, 12, 52, Canvas.GREY).center("Back", 35, 96, Canvas.WHITE).center(chat ? "Send" : "OK", 142, 96, Canvas.WHITE);
            setSlot(2, tap(blank(chat ? "Send" : "OK"), p, () -> done.accept(getInput())).build());
            if (chat) {
                c.center("Location", 84, 96, Canvas.WHITE);
                setSlot(1, tap(icon(Items.COMPASS, "Send where I am"), p, () -> {
                    String d = p.level().dimension().identifier().getPath();
                    done.accept("I'm at " + xyz(p.blockPosition()) + (d.equals("overworld") ? "" : " (" + world(d) + ")"));
                }).build());
                String[] quick = {"omw", "need help!", "come to me"};
                Item[] items = {Items.FEATHER, Items.BELL, Items.ENDER_PEARL};
                for (int i = 0; i < 3; i++) {
                    String q = quick[i];
                    c.text(q, 48, 116 + 18 * i, Canvas.WHITE);
                    setSlot(3 + 9 * i + 1, tap(icon(items[i], "Send: " + q), p, () -> done.accept(q)).build());
                }
                c.center("Quick replies: one tap", 88, 172, Canvas.GREY);
            }
            setTitle(c.done());
        }
    }

    // ---------- calls ----------
    static void calls(ServerPlayer me) {
        if (Call.of(me.getUUID()) != null) new InCall(me).open();
        else if (Voice.now.ready(me.getUUID())) new Calls(me).open();
        else voiceHelp(me, () -> new Main(me).open());
    }
    static void call(ServerPlayer me, List<UUID> who) {
        String note = Call.ring(me, who);
        if (Call.of(me.getUUID()) != null) new InCall(me).open();
        else new Page(me, "Calls", List.of(note.isEmpty() ? "Nobody to call" : note), () -> calls(me), new Button("grey", "back", "Back", "Back", () -> calls(me))).open();
    }
    /** Shown instead of Calls to anyone who has no working voice mod, and as the voice page in Settings. */
    static void voiceHelp(ServerPlayer me, Runnable back) {
        UUID my = me.getUUID();
        Button ret = new Button("grey", "back", "Back", "Back", back);
        if (Voice.now.ready(my)) new Page(me, "Voice", List.of("Voice is on", "Friends near you can hear", "you. Use Calls to talk", "over any distance."), back, ret).open();
        else if (Voice.now.installed(my)) new Page(me, "Calls are off", List.of("Voice is not connected", "Your voice mod is here but", "can't connect yet. Wait a", "moment and try again."), back, ret, null, new Button("blue", "check", "Try again", "Check again", () -> { if (Voice.now.ready(my)) calls(me); else voiceHelp(me, back); })).open();
        else new Page(me, "Calls are off", List.of("Calls need a voice mod", "Minecraft has no microphone,", "so install Fabric and", "Simple Voice Chat first.", "", "Messages work without it."), back, ret, null, new Button("green", "next", "Get it", "Show the download links in chat", () -> { shut(me); Brand.voiceLinks(me); })).open();
    }
    static final class Calls extends ListScreen {
        Calls(ServerPlayer p) { super(p); }
        @Override String title() { return "Calls"; }
        @Override String[] empty() { return new String[] {"Nobody else is here yet", "Friends show up here", "once they have joined"}; }
        @Override List<Row> rows() {
            return friends(me, false).stream().map(f -> {
                boolean on = online(me, f) != null, voice = on && Voice.now.ready(f), off = voice && !PhoneMod.messages.prefs(f).calls;
                return new Row(face(f, name(f)), name(f), !on ? "Offline" : off ? "Calls are off" : voice ? "Ready to talk" : "No voice mod", voice && !off ? Canvas.GREEN : Canvas.GREY, voice && !off ? "green" : "blue", voice && !off ? "call" : "chat", 0, (voice && !off ? "Call " : "Message ") + name(f), voice && !off ? () -> call(me, List.of(f)) : (Runnable) () -> new Thread(me, f).open());
            }).toList();
        }
        @Override void footer(Canvas c) {
            button(c, 1, 158, "green", "plus", "Group", "Call everyone who can talk", () -> call(me, friends(me, true).stream().filter(Voice.now::ready).toList()));
        }
    }
    static final class Ringing extends Chest {
        Ringing(ServerPlayer p) { super(p); }
        @Override void back() { new Main(me).open(); }
        @Override void refresh() {
            if (Call.ringing(me.getUUID()) != null) super.refresh();
            else if (isOpen()) { if (Call.of(me.getUUID()) != null) new InCall(me).open(); else new Main(me).open(); }
        }
        @Override void draw(Canvas c) {
            Call call = Call.ringing(me.getUUID());
            UUID who = call.caller(me.getUUID());
            c.background("ringing", color()).center(name(who), 88, 103, Canvas.WHITE).center(call.members.size() > 1 ? "invites you to a call" : "is calling you", 88, 117, Canvas.GREY);
            at(4, 54, face(who, name(who)));
            button(c, 1, 158, "red", "close", "Decline", "Decline", () -> { call.decline(server(me), me.getUUID()); refresh(); });
            button(c, 4, 158, "blue", "chat", "Text", "Decline and send a message", () -> { call.decline(server(me), me.getUUID()); write(me, who); });
            button(c, 7, 158, "green", "call", "Answer", "Answer", () -> { call.answer(me); refresh(); });
        }
    }
    static final class InCall extends ListScreen {
        private String shown = "";
        InCall(ServerPlayer p) { super(p); }
        private Call call() { return Call.of(me.getUUID()); }
        private String state() { Call c = call(); return c == null ? "" : minutes(c) + " " + c.members.stream().map(m -> Voice.now.talking(m) ? "1" : Voice.now.ready(m) ? "2" : "3").toList(); }
        private static long minutes(Call c) { return c.connected == 0 ? 0 : (System.currentTimeMillis() - c.connected) / 60000; }
        @Override void refresh() {
            if (call() != null) { shown = state(); super.refresh(); }
            else if (isOpen()) new Page(me, "Calls", List.of("Call ended"), () -> calls(me), new Button("grey", "back", "Back", "Back", () -> calls(me))).open();
        }
        @Override void second() { if (!state().equals(shown)) refresh(); }
        @Override String title() { Call c = call(); return c.members.size() < 2 ? "Calling..." : (c.members.size() > 2 ? "Group call " : "Call ") + minutes(c) + " min"; }
        @Override String[] empty() { return new String[] {""}; }
        @Override List<Row> rows() {
            Call c = call();
            List<Row> out = new ArrayList<>();
            for (UUID m : c.members) {
                boolean self = m.equals(me.getUUID()), voice = Voice.now.ready(m), talk = Voice.now.talking(m);
                String sub = c.muted.contains(m) ? "Muted" : talk ? "Talking" : voice ? "Listening" : "Reconnecting...";
                out.add(new Row(face(m, name(m)), self ? "You" : name(m), sub, talk ? Canvas.GREEN : Canvas.GREY, self ? null : "blue", "chat", 0, "Message " + name(m), self ? () -> { } : (Runnable) () -> new Thread(me, m).open()));
            }
            for (UUID r : c.ringing.keySet()) out.add(new Row(face(r, name(r)), name(r), "Ringing...", YELLOW, null, null, 0, "", () -> { }));
            return out;
        }
        @Override void footer(Canvas c) {
            Call call = call();
            UUID my = me.getUUID();
            boolean voice = Voice.now.ready(my), muted = call.muted.contains(my);
            if (voice) button(c, 1, 158, muted ? "red" : "grey", muted ? "mute" : "mic", muted ? "Unmute" : "Mute", muted ? "Let them hear you" : "Mute yourself", () -> { call.toggleMute(my); refresh(); });
            else button(c, 1, 158, "grey", "mute", "No voice", "Your voice dropped out, reconnecting", () -> refresh());
            button(c, 4, 158, "blue", "plus", "Add", "Add a friend to this call", () -> new Pick(me, "Add to call", friends(me, true).stream().filter(f -> Voice.now.ready(f) && !call.members.contains(f) && !call.ringing.containsKey(f)).toList(), () -> calls(me), f -> Screens.call(me, List.of(f))).open());
            button(c, 7, 158, "red", "close", "Leave", "Leave the call", () -> { call.leave(server(me), my); calls(me); });
        }
    }

    // ---------- teleport ----------
    static final class Teleport extends ListScreen {
        Teleport(ServerPlayer p) { super(p); }
        @Override String title() { return "Teleport"; }
        @Override String[] empty() { return new String[] {"No friends online", "You can still use the", "buttons below"}; }
        @Override List<Row> rows() {
            List<Row> out = new ArrayList<>();
            for (Request r : requests(me.getUUID())) {
                String n = name(r.from);
                Runnable go = () -> new Page(me, n, List.of(r.here ? "Wants you to come over" : "Wants to come to you", "", "Accept?"), () -> new Teleport(me).open(),
                    new Button("red", "close", "No", "Say no", () -> answer(r, false)), null, new Button("green", "check", "Yes", "Say yes", () -> answer(r, true))).open();
                out.add(new Row(face(r.from, n), n, r.here ? "Wants you there" : "Wants to come", YELLOW, "green", "check", 1, "Answer " + n, go));
            }
            for (UUID f : friends(me, true)) {
                String n = name(f);
                out.add(new Row(face(f, n), n, status(me, f), Canvas.GREEN, "blue", "next", 0, "Teleport with " + n, () -> new Page(me, n, List.of("They have to say yes.", "Stand still for 5 seconds", "when it starts."), () -> new Teleport(me).open(),
                    new Button("green", Items.ENDER_PEARL, "Go there", "Ask to teleport to " + n, () -> ask(f, false)), null, new Button("blue", Items.LEAD, "Bring here", "Ask " + n + " to teleport to you", () -> ask(f, true))).open()));
            }
            return out;
        }
        private void ask(UUID f, boolean here) {
            ServerPlayer o = online(me, f);
            String n = name(f);
            if (o == null) { new Teleport(me).open(); return; }
            run(me, (here ? "tpahere " : "tpa ") + n);
            List<Request> l = requests(f);
            l.removeIf(r -> r.from.equals(me.getUUID()));
            l.add(new Request(me.getUUID(), here, System.currentTimeMillis() + 60_000));
            PhoneMod.alert(o, me.getGameProfile().name() + (here ? " wants you to teleport to them" : " wants to teleport to you"));
            new Page(me, "Teleport", List.of("Asked " + n, "They have 60 seconds", "to answer."), () -> new Teleport(me).open(), new Button("grey", "back", "Back", "Back", () -> new Teleport(me).open())).open();
        }
        private void answer(Request r, boolean yes) {
            boolean valid = requests(me.getUUID()).remove(r);
            shut(me);
            if (valid) run(me, (yes ? "tpaccept " : "tpdecline ") + name(r.from));
        }
        @Override void footer(Canvas c) {
            itemButton(c, 1, 158, "item", Items.COMPASS, "Spawn", "Teleport to spawn", () -> { shut(me); run(me, "spawn"); });
            itemButton(c, 4, 158, "item", Items.CLOCK, "Go back", "Back to where you were or died", () -> { shut(me); run(me, "back"); });
            itemButton(c, 7, 158, "item", Items.FIREWORK_ROCKET, "Random", "Teleport somewhere random (every 10 minutes)", () -> { shut(me); run(me, "rtp"); });
        }
    }

    // ---------- homes ----------
    static final class Homes extends ListScreen {
        private List<Home> homes;
        private int seconds;
        Homes(ServerPlayer p) { super(p); load(); }
        /** The homes mod reads its database in the background, so the list arrives a moment later. */
        private void load() {
            FabricHuskHomesAPI api = FabricHuskHomesAPI.getInstance();
            api.getUserHomes(api.adaptUser(me)).thenAccept(l -> server(me).execute(() -> {
                List<Home> now = l.stream().sorted(Comparator.comparing(h -> h.getName().toLowerCase())).toList();
                boolean same = homes != null && now.stream().map(Home::getName).toList().equals(homes.stream().map(Home::getName).toList());
                homes = now;
                if (!same && isOpen()) refresh();
            }));
        }
        @Override void second() { if (++seconds <= 4 || seconds % 5 == 0) load(); }       // picks up a home that was just saved or deleted
        @Override String title() { return "Homes"; }
        @Override String[] empty() { return homes == null ? new String[] {"Loading..."} : new String[] {"No homes yet", "Stand where you want one", "and tap Save here"}; }
        @Override List<Row> rows() {
            if (homes == null) return List.of();
            return homes.stream().map(h -> {
                String w = world(h.getWorld().getName());
                BlockPos at = BlockPos.containing(h.getX(), h.getY(), h.getZ());
                Runnable go = () -> new Page(me, h.getName(), List.of(xyz(at), w, "", "Stand still for 5 seconds", "when it starts."), () -> new Homes(me).open(),
                    new Button("red", "bin", "Delete", "Delete this home", () -> confirm(me, "Delete " + h.getName() + "?", List.of("This home will be gone.", "Your base stays as it is."), "Delete", () -> new Homes(me).open(), () -> { run(me, "delhome " + h.getName()); new Homes(me).open(); })),
                    new Button("blue", "chat", "Share", "Send the location to a friend", () -> share(me, h.getName() + " is at " + xyz(at), () -> new Homes(me).open())),
                    new Button("green", Items.ENDER_PEARL, "Go", "Teleport to " + h.getName(), () -> { shut(me); run(me, "home " + h.getName()); })).open();
                return new Row(icon(Items.OAK_DOOR, h.getName()), h.getName(), w.equals("Overworld") ? xyz(at) : w, Canvas.GREY, "green", "next", 0, "Open " + h.getName(), go);
            }).toList();
        }
        @Override void footer(Canvas c) {
            button(c, 4, 158, "green", "plus", "Save here", "Save this spot as a home", () -> new Input(me, false, "Name this home", "Name", () -> new Homes(me).open(), t -> {
                String n = Messages.clean(t).replace(' ', '_').replaceAll("[^a-zA-Z0-9_-]", "");
                if (n.length() > 16) n = n.substring(0, 16);
                if (!n.isEmpty()) run(me, "sethome " + n);
                new Homes(me).open();
            }).open());
        }
    }
    static void share(ServerPlayer me, String text, Runnable back) {
        new Pick(me, "Send to", friends(me, false), back, f -> { PhoneMod.send(me, f, text); new Thread(me, f).open(); }).open();
    }

    // ---------- graves ----------
    static final class Graves extends ListScreen {
        Graves(ServerPlayer p) { super(p); }
        @Override String title() { return "Graves"; }
        @Override String[] empty() { return new String[] {"No graves", "If you die, your items", "wait for you here"}; }
        @Override List<Row> rows() {
            return GraveManager.INSTANCE.getByUuid(me.getUUID()).stream().filter(g -> !g.isRemoved()).sorted(Comparator.comparingLong(Grave::getCreationTime).reversed()).map(g -> {
                BlockPos at = g.getLocation().blockPos();
                String w = g.getLocation().world().getPath();
                Runnable go = () -> new Page(me, "Grave", List.of(xyz(at), world(w) + ", " + (away(me, w, at).endsWith("away") ? away(me, w, at) : "not here"), Messages.clean(g.getDeathCause().getString()), items(g) + ", " + g.getXp() + " XP"), () -> new Graves(me).open(),
                    new Button("blue", "chat", "Share", "Send the location to a friend", () -> share(me, "My grave is at " + xyz(at), () -> new Graves(me).open())), null,
                    new Button("green", Items.CHEST, "Open", "See what is in this grave", () -> g.openUi(me, false, false))).open();
                return new Row(icon(Items.RECOVERY_COMPASS, xyz(at)), xyz(at), items(g) + ", " + away(me, w, at).replace(" blocks", ""), Canvas.GREY, "blue", "eye", 0, "Open this grave", go);
            }).toList();
        }
    }

    // ---------- claims ----------
    static final class Claims extends ListScreen {
        Claims(ServerPlayer p) { super(p); }
        @Override String title() { return "Claims"; }
        @Override String[] empty() { return new String[] {"No claims yet", "Craft a claim anchor and", "place it to protect a base"}; }
        @Override List<Row> rows() {
            List<Claim> all = new ArrayList<>();
            for (ServerLevel l : server(me).getAllLevels()) ClaimUtils.getClaimsWithAccess(l, me.getUUID()).forEach(e -> { if (!e.getValue().isDestroyed() && !all.contains(e.getValue())) all.add(e.getValue()); });
            all.sort(Comparator.comparing((Claim x) -> !x.isOwner(me.getUUID())).thenComparing(x -> x.getOrigin()));
            return all.stream().map(x -> new Row(icon(Items.GOLDEN_SHOVEL, xyz(x.getOrigin())), x.isOwner(me.getUUID()) ? xyz(x.getOrigin()) : owner(x) + "'s claim", (2 * x.getRadius() + 1) + " wide, " + away(me, x.getWorld().getPath(), x.getOrigin()).replace(" blocks", ""), Canvas.GREY, "blue", "eye", 0, "Open this claim", () -> claim(x))).toList();
        }
        private static String owner(Claim x) { return x.getOwners().stream().findFirst().map(Screens::name).orElse("Unknown"); }
        private void claim(Claim x) {
            Runnable list = () -> new Claims(me).open(), self = () -> claim(x);
            if (x.isDestroyed()) { list.run(); return; }
            boolean mine = x.isOwner(me.getUUID());
            List<UUID> trusted = List.copyOf(x.getTrusted());
            Button edges = new Button("item", Items.GLOWSTONE_DUST, "Edges", "Show the edges in the world", () -> { shut(me); ClaimUtils.drawClaimInWorld(me, x); });
            List<String> text = List.of(xyz(x.getOrigin()) + ", " + world(x.getWorld().getPath()), (2 * x.getRadius() + 1) + " blocks wide", mine ? trusted.isEmpty() ? "Nobody else can build" : "Can build: " + String.join(", ", trusted.stream().map(Screens::name).toList()) : "Owner: " + owner(x));
            if (!mine) { new Page(me, "Claim", text, list, new Button("grey", "back", "Back", "Back", list), null, edges).open(); return; }
            new Page(me, "Claim", text, list,
                new Button("green", "plus", "Trust", "Let a friend build here", () -> new Pick(me, "Trust who?", friends(me, false).stream().filter(f -> !trusted.contains(f)).toList(), self, f -> { if (x.isOwner(me.getUUID())) x.trust(f); self.run(); }).open()), null,
                new Button("red", "minus", "Untrust", "Stop a friend building here", () -> new Pick(me, "Untrust who?", trusted, self, f -> { if (x.isOwner(me.getUUID())) x.untrust(f); self.run(); }).open()),
                edges, null, new Button("item", Items.COMPARATOR, "More", "Open the claim's own settings", () -> x.openUi(me))).open();
        }
    }

    // ---------- map ----------
    static final class MapScreen extends Chest {
        private static final int WIDE = 41, HIGH = 30;
        private final int zoom;                                      // blocks per square
        MapScreen(ServerPlayer p, int zoom) { super(p); this.zoom = zoom; }
        @Override void back() { new Main(me).open(); }
        @Override void draw(Canvas c) {
            c.background("list", color()).center("Map", 88, 17, Canvas.WHITE);
            ServerLevel l = me.level();
            int x0 = me.getBlockX() - WIDE / 2 * zoom, z0 = me.getBlockZ() - HIGH / 2 * zoom;
            int[] above = new int[WIDE];
            for (int i = 0; i < WIDE; i++) above[i] = height(l, x0 + i * zoom, z0 - zoom);
            for (int j = 0; j < HIGH; j++) {
                int start = 0, last = -1;
                for (int i = 0; i <= WIDE; i++) {
                    int color = -2;
                    if (i < WIDE) {
                        int x = x0 + i * zoom, z = z0 + j * zoom, h = height(l, x, z);
                        color = color(l, x, h, z, above[i]);
                        above[i] = h;
                    }
                    if (color != last) { if (i > 0) c.rect(6 + 4 * start, 27 + 4 * j, 4 * (i - start), 4, last); start = i; last = color; }
                }
            }
            String here = l.dimension().identifier().getPath();
            for (Grave g : GraveManager.INSTANCE.getByUuid(me.getUUID())) if (!g.isRemoved() && g.getLocation().world().getPath().equals(here)) dot(c, g.getLocation().blockPos(), x0, z0, RED);
            for (UUID f : friends(me, true)) { ServerPlayer o = online(me, f); if (o != null && o.level() == l && PhoneMod.messages.prefs(f).place) dot(c, o.blockPosition(), x0, z0, 0x55FF55); }
            dot(c, me.blockPosition(), x0, z0, Canvas.WHITE);
            if (zoom > 1) button(c, 1, 158, "grey", "plus", "Closer", "Zoom in", () -> new MapScreen(me, zoom / 2).open());
            if (zoom < 8) button(c, 7, 158, "grey", "minus", "Further", "Zoom out", () -> new MapScreen(me, zoom * 2).open());
            c.center(xyz(me.blockPosition()), 88, 162, Canvas.WHITE);
        }
        private void dot(Canvas c, BlockPos p, int x0, int z0, int color) {
            int i = Math.floorDiv(p.getX() - x0, zoom), j = Math.floorDiv(p.getZ() - z0, zoom);
            if (i >= 0 && j >= 0 && i < WIDE && j < HIGH) c.image("dot", 5 + 4 * i, 27 + 4 * j, color);
        }
        /** Top block, or in the Nether the floor around the player. Land that is not loaded gives the lowest number. */
        private int height(ServerLevel l, int x, int z) {
            LevelChunk k = l.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (k == null) return Integer.MIN_VALUE;
            if (!l.dimensionType().hasCeiling()) return k.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, me.getBlockY() + 12, z);
            boolean air = false;
            for (int i = 0; i < 48; i++, p.move(0, -1, 0)) { boolean now = k.getBlockState(p).isAir(); if (air && !now) return p.getY(); air |= now; }
            return me.getBlockY() + 12;
        }
        private static int color(ServerLevel l, int x, int h, int z, int north) {
            LevelChunk k = l.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (k == null) return 0x1B1F2A;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, h, z);
            BlockState s = k.getBlockState(p);
            for (int i = 0; i < 6 && s.getMapColor(l, p) == MapColor.NONE; i++) s = k.getBlockState(p.move(0, -1, 0));
            int c = s.getMapColor(l, p).col, shade = north == Integer.MIN_VALUE || h == north ? 220 : h > north ? 255 : 180;
            return (c >> 16 & 255) * shade / 255 << 16 | (c >> 8 & 255) * shade / 255 << 8 | (c & 255) * shade / 255;
        }
    }

    // ---------- settings ----------
    static void settings(ServerPlayer me) {
        Messages.Prefs p = PhoneMod.messages.prefs(me.getUUID());
        new Page(me, "Settings", List.of(), () -> new Main(me).open(),
            toggle(me, p.sound, "Sounds", "Message and call sounds", () -> p.sound ^= true), toggle(me, p.popups, "Pop-ups", "Show messages while the phone is closed", () -> p.popups ^= true), toggle(me, p.calls, "Calls", "Let friends call you", () -> p.calls ^= true),
            toggle(me, p.place, "Location", "Show friends which world you are in and where you are on the map", () -> p.place ^= true),
            new Button("item", Items.PAINTING, "Case", "Case colour: " + CASES[p.color % CASES.length] + ". Tap for the next one", () -> { p.color = (p.color + 1) % CASES.length; PhoneMod.messages.save(); settings(me); }),
            new Button("grey", "mic", "Voice", "How to get voice calls", () -> voiceHelp(me, () -> settings(me))),
            admin(me) ? new Button("item", Items.NETHER_STAR, "Admin", "Run the server", () -> admin(me, "")) : null).open();
    }
    private static Button toggle(ServerPlayer me, boolean on, String label, String tip, Runnable flip) {
        return new Button(on ? "green" : "red", on ? "check" : "close", label, tip + ": " + (on ? "on" : "off"), () -> { flip.run(); PhoneMod.messages.save(); settings(me); });
    }

    // ---------- admin ----------
    static void admin(ServerPlayer me, String note) {
        if (!admin(me)) { new Main(me).open(); return; }
        Runnable back = () -> admin(me, "");
        Button[] all = {
            new Button("green", "plus", "Invite", "Let a new friend join", () -> new Input(me, false, "Exact Minecraft name", "Name", back, t -> {
                String n = t.strip();
                if (!n.matches("[A-Za-z0-9_]{3,16}")) { admin(me, "That is not a valid name"); return; }
                adminRun(me, "easywhitelist add " + n, n + " can join now");
            }).open()),
            new Button("red", "minus", "Remove", "Stop someone from joining", () -> {
                Map<UUID, String> names = new HashMap<>();
                for (UUID f : PhoneMod.messages.known()) names.put(f, name(f));
                List<String> listed = Arrays.asList(server(me).getPlayerList().getWhiteListNames());
                new Pick(me, "Remove who?", names.keySet().stream().filter(f -> !f.equals(me.getUUID()) && listed.stream().anyMatch(w -> w.equalsIgnoreCase(names.get(f)))).toList(), back,
                    f -> confirm(me, "Remove " + name(f) + "?", List.of("They can't join again", "until you invite them."), "Remove", back, () -> adminRun(me, "easywhitelist remove " + name(f), name(f) + " removed"))).open();
            }),
            new Button("red", "close", "Kick", "Send someone out for now", () -> new Pick(me, "Kick who?", friends(me, true), back, f -> confirm(me, "Kick " + name(f) + "?", List.of("They can join again", "straight away."), "Kick", back, () -> adminRun(me, "kick " + name(f), name(f) + " kicked"))).open()),
            new Button("item", Items.SUNFLOWER, "Day", "Make it day", () -> adminRun(me, "time set day", "It is day now")),
            new Button("item", Items.CLOCK, "Night", "Make it night", () -> adminRun(me, "time set night", "It is night now")),
            new Button("item", Items.FEATHER, "Clear", "Stop the rain", () -> adminRun(me, "weather clear", "Clear sky")),
            new Button("item", Items.WATER_BUCKET, "Rain", "Start rain", () -> adminRun(me, "weather rain", "It is raining")),
            new Button("blue", "chat", "Announce", "Tell everyone something", () -> new Input(me, false, "Tell everyone", "Text", back, t -> { String m = Messages.clean(t); if (m.isEmpty()) back.run(); else adminRun(me, "say " + m, "Sent to everyone"); }).open()),
            new Button("grey", "gear", "Server", "How the server is doing", () -> {
                Runtime r = Runtime.getRuntime();
                double ms = server(me).getAverageTickTimeNanos() / 1e6;
                new Page(me, "Server", List.of(ms < 40 ? "Running smoothly" : ms < 50 ? "A bit busy" : "Struggling", String.format(java.util.Locale.ROOT, "%.1f ms per tick (limit 50)", ms), String.format("%.0f of 20 ticks a second", Math.min(20, 1000 / Math.max(ms, 1))),
                    (r.totalMemory() - r.freeMemory() >> 20) + " of " + (r.maxMemory() >> 20) + " MB memory", server(me).getPlayerList().getPlayerCount() + " players online"), back, new Button("grey", "back", "Back", "Back", back)).open();
            })};
        // With the whitelist off anyone can join, so Invite and Remove would do nothing.
        if (!server(me).getPlayerList().isUsingWhitelist()) all = Arrays.copyOfRange(all, 2, all.length);
        new Page(me, note.isEmpty() ? "Admin" : note, List.of(), () -> settings(me), all).open();
    }
    private static void adminRun(ServerPlayer me, String command, String done) { if (admin(me)) run(me, command); admin(me, done); }
}
