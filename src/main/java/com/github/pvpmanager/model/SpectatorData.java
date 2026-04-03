package com.github.pvpmanager.model;

import org.bukkit.GameMode;
import org.bukkit.Location;

import java.util.UUID;

public record SpectatorData(
    UUID playerId,
    String sessionId,
    GameMode previousGameMode,
    Location previousLocation
) {}
