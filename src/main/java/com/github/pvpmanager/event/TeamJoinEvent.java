package com.github.pvpmanager.event;

import com.github.pvpmanager.model.TeamColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class TeamJoinEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String sessionId;
    private final TeamColor color;
    private boolean cancelled = false;

    public TeamJoinEvent(Player player, String sessionId, TeamColor color) {
        this.player = player;
        this.sessionId = sessionId;
        this.color = color;
    }

    public Player player() { return player; }
    public String sessionId() { return sessionId; }
    public TeamColor color() { return color; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
