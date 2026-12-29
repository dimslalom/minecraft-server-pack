package phone;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/** Draws pictures and text into a window title. x and y are pixels inside the chest window, as in the design. */
final class Canvas {
    static final class Layout { Set<Integer> ys; Map<String, String> chars; Map<String, Integer> imageWidths; List<Integer> ascii; }
    static final Layout L = new Gson().fromJson(new InputStreamReader(Canvas.class.getResourceAsStream("/phone_layout.json"), StandardCharsets.UTF_8), Layout.class);
    static final int WHITE = 0xFFFFFF, GREY = 0xB8C0D4, GREEN = 0x7EE07E;
    private final MutableComponent out = Component.empty();
    private final int shiftY;
    private MutableComponent line;
    private String lineFont = "";
    private int x;

    /** Titles start at x 8 in a chest and x 60 in an anvil, and the anvil window sits 28 pixels lower. */
    Canvas(boolean anvil) { x = anvil ? 60 : 8; shiftY = anvil ? 28 : 0; }

    static int width(String s) { int w = 0; for (char c : s.toCharArray()) w += L.ascii.get(c - 32); return Math.max(0, w - 1); }
    static String fit(String s, int max) { if (width(s) <= max) return s; while (width(s + "..") > max) s = s.substring(0, s.length() - 1); return s + ".."; }

    private void put(String font, String s, int color, int advance, int atX) {
        StringBuilder b = new StringBuilder();
        int d = atX - x;
        for (int k = 8; k >= 0; k--) while (Math.abs(d) >= 1 << k) { b.append((char) ((d < 0 ? 0xE000 : 0xE010) + k)); d -= Integer.signum(d) << k; }
        if (!font.equals(lineFont)) {      // pieces on the same line share their font, which keeps the map small
            lineFont = font;
            line = Component.empty().withStyle(st -> st.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("phone", font))).withoutShadow());
            out.append(line);
        }
        line.append(Component.literal(b + s).withColor(color));
        x = atX + advance;
    }
    private String font(int y) {
        y -= shiftY;
        if (!L.ys.contains(y)) throw new IllegalStateException("phone has no text line at " + y);
        return "y" + y;
    }
    /** Case and screen are separate pictures, so only the case takes the player's colour. */
    Canvas background(String n, int caseColor) { return big(n.equals("typing") || n.equals("input") || n.startsWith("login") ? "case_typing" : "case", caseColor).big(n, WHITE); }
    private Canvas big(String n, int color) { put("ui", L.chars.get(n), color, L.imageWidths.get(n) + 1, 0); return this; }
    Canvas image(String n, int atX, int y) { return image(n, atX, y, WHITE); }
    Canvas image(String n, int atX, int y, int color) { put(font(y), L.chars.get(n), color, L.imageWidths.get(n) + 1, atX); return this; }
    Canvas text(String s, int atX, int y, int color) { put(font(y), s, color, width(s) + 1, atX); return this; }
    Canvas center(String s, int mid, int y, int color) { return text(s, mid - width(s) / 2, y, color); }
    Canvas right(String s, int end, int y, int color) { return text(s, end - width(s), y, color); }
    Canvas rect(int atX, int y, int w, int h, int color) {
        for (int k = 7; k >= 0; k--) while (w >= 1 << k) { put(font(y), L.chars.get("r" + h + "_" + (1 << k)), color, (1 << k) + 1, atX); atX += 1 << k; w -= 1 << k; }
        return this;
    }
    Component done() { return out; }
}
