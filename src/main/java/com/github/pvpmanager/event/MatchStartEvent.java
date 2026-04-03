package com.github.pvpmanager.event;

import com.github.pvpmanager.model.PvPSession;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class MatchStartEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final PvPSession session;

    public MatchStartEvent(PvPSession session) {
        this.session = session;
    }

    public PvPSession session() { return session; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
