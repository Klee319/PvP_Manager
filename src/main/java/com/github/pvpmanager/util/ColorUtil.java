package com.github.pvpmanager.util;

import com.github.pvpmanager.model.TeamColor;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.scoreboard.Team;

import java.util.Arrays;
import java.util.List;

public final class ColorUtil {
    private ColorUtil() {}

    public static NamedTextColor toNamedTextColor(TeamColor color) {
        return (NamedTextColor) color.textColor();
    }

    public static Color toBukkitColor(TeamColor color) {
        return switch (color) {
            case RED -> Color.RED;
            case BLUE -> Color.BLUE;
            case GREEN -> Color.GREEN;
            case YELLOW -> Color.YELLOW;
            case PURPLE -> Color.PURPLE;
            case WHITE -> Color.WHITE;
            case AQUA -> Color.AQUA;
            case ORANGE -> Color.ORANGE;
            case PINK -> Color.FUCHSIA;
            case BLACK -> Color.BLACK;
        };
    }

    public static net.kyori.adventure.text.format.TextColor toScoreboardColor(TeamColor color) {
        return color.textColor();
    }

    public static List<String> colorNames() {
        return Arrays.stream(TeamColor.values())
            .map(c -> c.name().toLowerCase())
            .toList();
    }
}
