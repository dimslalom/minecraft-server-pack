package phone;

import com.mojang.brigadier.arguments.StringArgumentType;
import eu.pb4.sgui.api.SguiUtils;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xyz.nikitacartes.easyauth.EasyAuth;
import xyz.nikitacartes.easyauth.config.LangConfigV1.TranslatableText;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;

/** The first page of the phone: make a password, or log in. EasyAuth still does the real work and counts the tries. */
public final class Login extends Screens.Typing {
    private static final int SECONDS = 180;
    private static final Map<UUID, Integer> closed = new HashMap<>();
    private enum Step { LOGIN, MAKE, AGAIN }

    private Login(ServerPlayer p, Step step, String first, boolean show, String typed, String problem) {
        super(p, () -> p.connection.disconnect(Component.literal("See you soon!")));
        String title = switch (step) { case LOGIN -> "Welcome back"; case MAKE -> "Make a password"; case AGAIN -> "Type it again"; };
        List<String> help = switch (step) {
            case LOGIN -> List.of("Type your password", "to start playing.");
            case MAKE -> List.of(EasyAuth.extendedConfig.minPasswordLength + " letters or more.", "Use one you don't", "use anywhere else.");
            case AGAIN -> List.of("Same password again,", "so there are no typos.");
        };
        String ok = step == Step.LOGIN ? "Log in" : step == Step.MAKE ? "Next" : "Done";
        Canvas c = new Canvas(true).background(show ? "login_shown" : "login", Canvas.WHITE).center(title, 88, 33, Canvas.WHITE).text("Type", 20, 52, Canvas.GREY)
            .center("Leave", 35, 96, Canvas.WHITE).center(show ? "Hide" : "Show", 84, 96, Canvas.WHITE).center(ok, 142, 96, Canvas.WHITE);
        if (problem != null) c.center(problem, 88, 116, 0xFF8A80);
        for (int i = 0; i < help.size(); i++) c.center(help.get(i), 88, (problem == null ? 116 : 134) + 18 * i, Canvas.GREY);
        setDefaultInputValue(typed);
        setSlot(1, Screens.tap(Screens.blank(show ? "Hide what you type" : "Show what you type"), p, () -> new Login(p, step, first, !show, getInput(), problem).open()).build());
        setSlot(2, Screens.tap(Screens.blank(ok), p, () -> next(step, first, show, getInput())).build());
        setTitle(c.done());
    }

    /** EasyAuth hides every item before login, but the text box only works with an item in the first slot. So send this page's three. */
    @Override public boolean open() {
        boolean ok = super.open();
        for (int i = 0; ok && i < 3; i++) SguiUtils.sendSlotUpdate(me, getSyncId(), i, getGuiElement(i).getItemStack());
        return ok;
    }
    private void next(Step step, String first, boolean show, String typed) {
        if (PhoneMod.allowed(me)) { close(); return; }
        if (typed.isEmpty()) { again(step, first, show, "Type a password first"); return; }
        switch (step) {
            case LOGIN -> {
                auth("login " + quoted(typed));
                if (PhoneMod.allowed(me)) { close(); return; }
                if (me.hasDisconnected()) return;
                long left = EasyAuth.config.maxLoginTries - entry(me).loginTries;
                again(step, null, show, left > 0 && left < 100 ? "Wrong. " + left + (left == 1 ? " try left" : " tries left") : "Wrong password");
            }
            case MAKE -> {
                if (typed.length() < EasyAuth.extendedConfig.minPasswordLength) again(step, null, show, "That is too short");
                else new Login(me, Step.AGAIN, typed, show, "", null).open();
            }
            case AGAIN -> {
                if (!typed.equals(first)) { again(Step.MAKE, null, show, "They didn't match"); return; }
                auth("register " + quoted(typed) + " " + quoted(typed));
                if (PhoneMod.allowed(me)) Screens.home(me);
                else if (!me.hasDisconnected()) again(Step.MAKE, null, show, "Please try again");
            }
        }
    }
    private void again(Step step, String first, boolean show, String problem) { new Login(me, step, first, show, "", problem).open(); }
    private void auth(String command) { Screens.server(me).getCommands().performPrefixedCommand(me.createCommandSourceStack().withSuppressedOutput(), command); }
    private static String quoted(String s) { return StringArgumentType.escapeIfRequired(s); }
    private static xyz.nikitacartes.easyauth.storage.PlayerEntryV1 entry(ServerPlayer p) { return ((PlayerAuth) p).easyAuth$getPlayerEntryV1(); }

    /** Lets taps and typing through before login, but only for this page. Everything else stays blocked by EasyAuth. */
    public static boolean isOpen(ServerPlayer p, int window) { return p.containerMenu.containerId == window && isOpen(p); }
    public static boolean isOpen(ServerPlayer p) { return SguiUtils.getCurrentGui(p) instanceof Login; }

    /** Opens the page when a player has arrived, and again a moment after they close it. */
    static void check(MinecraftServer s) {
        Set<UUID> waiting = new HashSet<>();
        for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) {
            if (PhoneMod.allowed(p) && isOpen(p)) SguiUtils.getCurrentGui(p).close();      // logged in by typing /login
            if (PhoneMod.allowed(p) || p.hasDisconnected()) continue;
            waiting.add(p.getUUID());
            if (!p.connection.hasClientLoaded() || p.isDeadOrDying() || entry(p) == null) continue;
            if (isOpen(p)) { closed.put(p.getUUID(), 0); continue; }
            Integer n = closed.get(p.getUUID());
            if (n == null) ((PlayerAuth) p).easyAuth$setKickTimer(SECONDS * 20L);      // time to think of a password
            else if (n < 6) { closed.put(p.getUUID(), n + 1); continue; }
            closed.put(p.getUUID(), 0);
            String pw = entry(p).password;
            PhoneMod.guard(p, () -> new Login(p, pw == null || pw.isEmpty() ? Step.MAKE : Step.LOGIN, null, false, "", null).open());
        }
        closed.keySet().retainAll(waiting);
    }
    /** The phone asks for the password, so the chat no longer needs to repeat it. */
    static void quiet() {
        EasyAuth.langConfig.loginRequired = off(EasyAuth.langConfig.loginRequired);
        EasyAuth.langConfig.registerRequired = off(EasyAuth.langConfig.registerRequired);
        EasyAuth.langConfig.validSession = off(EasyAuth.langConfig.validSession);      // shown when no password is needed
    }
    private static TranslatableText off(TranslatableText t) { return new TranslatableText("text.easyauth.phone", t.fallback, false, t.serverSide); }
}
