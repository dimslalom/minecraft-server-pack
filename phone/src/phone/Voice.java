package phone;

import java.util.UUID;

/** What calls need from Simple Voice Chat. Without that mod nobody is ready, so calls stay switched off. */
class Voice {
    static Voice now = new Voice();
    /** The player has the voice mod, but it may still be connecting. */
    boolean installed(UUID player) { return false; }
    /** The player can talk and hear right now. */
    boolean ready(UUID player) { return false; }
    void join(UUID call, UUID player) { }
    void leave(UUID player) { }
    void end(UUID call) { }
    void mute(UUID player, boolean muted) { }
    boolean talking(UUID player) { return false; }
}
