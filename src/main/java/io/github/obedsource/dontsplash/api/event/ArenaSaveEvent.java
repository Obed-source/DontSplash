package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.ArenaInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** An arena was saved from the setup mode. */
public final class ArenaSaveEvent extends DontSplashEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player editor;
    private final ArenaInfo arena;

    public ArenaSaveEvent(Player editor, ArenaInfo arena) {
        this.editor = editor;
        this.arena = arena;
    }

    public Player editor() {
        return editor;
    }

    public ArenaInfo arena() {
        return arena;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
