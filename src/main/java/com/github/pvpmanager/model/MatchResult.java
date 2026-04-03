package com.github.pvpmanager.model;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record MatchResult(
    String sessionId,
    TeamColor winningColor,
    Map<TeamColor, Set<UUID>> teamMembers,
    Map<UUID, Integer> kills,
    Map<UUID, Integer> deaths,
    long durationMs,
    PvPMode mode,
    boolean rated
) {}
