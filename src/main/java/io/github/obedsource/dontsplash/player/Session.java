package io.github.obedsource.dontsplash.player;

import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.setup.SetupSession;

import java.util.UUID;

/**
 * Where a player is in DontSplash. Everything (protection rules, items, chat, tab list, visibility,
 * scoreboard) is decided from this state, never from the world the player stands in.
 */
public final class Session {
    private final UUID id;
    private volatile PlayerState state = PlayerState.LOBBY;
    private volatile Match match;
    private volatile SetupSession setup;
    volatile boolean bypass;
    /** The lobby title is only for arriving on the server, not for coming back from a match. */
    volatile boolean greeted;
    /** Joined and still loading the resource pack: the greeting waits for it. */
    public volatile boolean awaitingPack;
    /** The join line meant for the player themself, shown once the pack screen is gone. */
    public volatile net.kyori.adventure.text.Component pendingJoinLine;
    public volatile long lastGoal, lastFeather, lastPush;
    public volatile int spectateIndex;

    public Session(UUID id) {
        this.id = id;
    }

    public UUID id() {
        return id;
    }

    public PlayerState state() {
        return state;
    }

    public void state(PlayerState s) {
        this.state = s;
    }

    public Match match() {
        return match;
    }

    public void match(Match m) {
        this.match = m;
    }

    public SetupSession setup() {
        return setup;
    }

    public void setup(SetupSession s) {
        this.setup = s;
    }

    public boolean bypass() {
        return bypass;
    }

    public void bypass(boolean on) {
        this.bypass = on;
    }

    public boolean greeted() {
        return greeted;
    }

    public void greeted(boolean on) {
        this.greeted = on;
    }

    /** Lobby or waiting room: the lobby rules apply. */
    public boolean lobbyRules() {
        return state == PlayerState.LOBBY || state == PlayerState.WAITING;
    }

    public boolean inMatch() {
        return match != null && (state == PlayerState.WAITING || state == PlayerState.PLAYING || state == PlayerState.SPECTATING);
    }

    /**
     * Players see each other only inside the same context: the lobby, one match, or setup.
     */
    public String context() {
        Match m = match;
        return switch (state) {
            case LOBBY -> "lobby";
            case SETUP -> "setup";
            default -> m == null ? "lobby" : "match:" + m.id();
        };
    }
}
