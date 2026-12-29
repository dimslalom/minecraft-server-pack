package phone;

import eu.pb4.booklet.impl.BookletImplUtil;
import eu.pb4.booklet.impl.BookletOpenState;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The guide to the server's features. The text itself is in wiki.txt, where its format is explained. */
final class Wiki {
    static final int WIDTH = 156, LINES = 9;
    record Line(String text, boolean heading) { }
    static final class Topic {
        final String name, label;
        final Item icon;
        final List<Topic> topics = new ArrayList<>();
        final List<List<Line>> leaves = new ArrayList<>();
        final List<List<Line>> parts = new ArrayList<>();
        String recipe, guide, run, web;
        Topic(String[] f) { name = f[0].strip(); icon = item(f[1].strip()); label = f[2].strip(); }
    }
    static final List<Topic> CHAPTERS = read();

    private static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)); }
    private static List<Topic> read() {
        List<Topic> all = new ArrayList<>();
        try (var in = Wiki.class.getResourceAsStream("/wiki.txt")) {
            Topic now = null;
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip).toList()) {
                if (l.isEmpty() || l.startsWith("#")) continue;
                if (l.startsWith("== ")) all.add(now = new Topic(l.substring(3).split("\\|")));
                else if (l.startsWith("-- ")) all.getLast().topics.add(now = new Topic(l.substring(3).split("\\|")));
                else if (l.startsWith("!")) {
                    String v = l.substring(l.indexOf('=') + 1);
                    switch (l.substring(1, l.indexOf('='))) { case "recipe" -> now.recipe = v; case "guide" -> now.guide = v; case "run" -> now.run = v; default -> now.web = v; }
                }
                else if (l.startsWith("> ")) now.parts.add(new ArrayList<>(List.of(new Line(l.substring(2), true))));
                else wrap(now.parts.getLast(), l);
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        for (Topic c : all) { pages(c); c.topics.forEach(Wiki::pages); }
        return all;
    }
    /** Splits a text into lines that fit the screen. */
    private static void wrap(List<Line> to, String text) {
        String line = "";
        for (String w : text.split(" ")) {
            String more = line.isEmpty() ? w : line + " " + w;
            if (Canvas.width(more) > WIDTH) { to.add(new Line(line, false)); line = w; } else line = more;
        }
        to.add(new Line(line, false));
    }
    /** Puts as many whole parts on each page as fit, with an empty line between them. */
    private static void pages(Topic t) {
        List<Line> page = null;
        for (List<Line> part : t.parts) {
            if (part.size() > LINES) throw new IllegalStateException("too long for one page: " + part.getFirst().text);
            if (page != null && page.size() + 1 + part.size() <= LINES) { page.add(new Line("", false)); page.addAll(part); }
            else t.leaves.add(page = new ArrayList<>(part));
        }
    }

    static void open(ServerPlayer me) { new Index(me, "Wiki", CHAPTERS, () -> new Screens.Main(me).open()).open(); }
    private static void go(ServerPlayer me, Topic t, Runnable back) {
        if (t.topics.isEmpty()) new Text(me, t, 0, back).open(); else new Index(me, t.name, t.topics, back).open();
    }

    /** Topics as pictures, nine to a screen. */
    static final class Index extends Screens.Chest {
        private final String title;
        private final List<Topic> topics;
        private final Runnable back;
        private int page;
        Index(ServerPlayer p, String title, List<Topic> topics, Runnable back) { super(p); this.title = title; this.topics = topics; this.back = back; }
        @Override void back() { back.run(); }
        @Override void draw(Canvas c) {
            int pages = (topics.size() + 8) / 9;
            c.background("list", color()).center(title + (pages > 1 ? " " + (page + 1) + "/" + pages : ""), 88, 17, Canvas.WHITE);
            arrows(this, c, page, pages, d -> page += d);
            for (int i = 0; i < 9 && page * 9 + i < topics.size(); i++) {
                Topic t = topics.get(page * 9 + i);
                itemButton(c, 1 + 3 * (i % 3), 36 * (i / 3 + 1), "item", t.icon, t.label, t.name, () -> go(me, t, this::open));
            }
        }
    }
    private static void arrows(Screens.Chest s, Canvas c, int page, int pages, IntConsumer turn) {
        if (page > 0) { c.image("g_back", 12, 17); s.tap(0, 18, Screens.blank("Previous page"), () -> { turn.accept(-1); s.refresh(); }); }
        if (page < pages - 1) { c.image("g_next", 156, 17); s.tap(8, 18, Screens.blank("Next page"), () -> { turn.accept(1); s.refresh(); }); }
    }

    static final class Text extends Screens.Chest {
        private final Topic topic;
        private final Runnable back;
        private int leaf;
        Text(ServerPlayer p, Topic topic, int leaf, Runnable back) { super(p); this.topic = topic; this.leaf = leaf; this.back = back; }
        @Override void back() { back.run(); }
        @Override void draw(Canvas c) {
            int n = topic.leaves.size();
            List<Line> l = topic.leaves.get(leaf);
            c.background("list", color()).center(topic.name + (n > 1 ? " " + (leaf + 1) + "/" + n : ""), 88, 17, Canvas.WHITE);
            for (int i = 0; i < l.size(); i++) if (!l.get(i).text.isEmpty()) c.center(l.get(i).text, 88, 36 + 12 * i, l.get(i).heading ? Canvas.WHITE : Canvas.GREY);
            arrows(this, c, leaf, n, d -> leaf += d);
            Runnable again = () -> PhoneMod.guard(me, () -> new Text(me, topic, leaf, back).open());
            if (topic.recipe != null) itemButton(c, 1, 158, "item", Items.CRAFTING_TABLE, "Recipe", "How to make: " + new ItemStack(item(topic.recipe)).getHoverName().getString(), () -> PolydexPageUtils.openRecipeListUi(me, new ItemStack(item(topic.recipe)), again));
            if (topic.guide != null) itemButton(c, 4, 158, "item", Items.BOOK, "Guide", "The full factory guidebook", () -> { close(); BookletImplUtil.openPage(me, Identifier.parse("polyfactory:" + topic.guide), BookletOpenState.DEFAULT); });
            if (topic.run != null) itemButton(c, 4, 158, "item", Items.CRAFTING_TABLE, "Browse", "Every item and recipe", () -> { close(); Screens.run(me, topic.run); });
            if (topic.web != null) button(c, 7, 158, "blue", "next", "Website", "Puts a link in the chat", () -> { close(); Brand.wikiLink(me, topic.name, URI.create(topic.web)); });
        }
    }
}
