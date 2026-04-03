package com.github.pvpmanager.model;

import java.util.UUID;

public record Bet(
    UUID playerId,
    TeamColor teamColor,
    double amount,
    String sessionId,
    long timestamp
) {}
