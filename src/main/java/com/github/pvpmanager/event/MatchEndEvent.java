package com.github.pvpmanager.event;

import com.github.pvpmanager.model.MatchResult;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class MatchEndEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final MatchResult result;

    public MatchEndEvent(MatchResult result) {
        this.result = result;
    }

    public MatchResult result() { return result; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
