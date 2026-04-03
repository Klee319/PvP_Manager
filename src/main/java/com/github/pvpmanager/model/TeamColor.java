package com.github.pvpmanager.model;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

public enum TeamColor {
    RED(NamedTextColor.RED, BossBar.Color.RED),
    BLUE(NamedTextColor.BLUE, BossBar.Color.BLUE),
    GREEN(NamedTextColor.GREEN, BossBar.Color.GREEN),
    YELLOW(NamedTextColor.YELLOW, BossBar.Color.YELLOW),
    PURPLE(NamedTextColor.DARK_PURPLE, BossBar.Color.PURPLE),
    WHITE(NamedTextColor.WHITE, BossBar.Color.WHITE),
    AQUA(NamedTextColor.AQUA, BossBar.Color.BLUE),
    ORANGE(NamedTextColor.GOLD, BossBar.Color.YELLOW),
    PINK(NamedTextColor.LIGHT_PURPLE, BossBar.Color.PINK),
    BLACK(NamedTextColor.DARK_GRAY, BossBar.Color.WHITE);

    private final TextColor textColor;
    private final BossBar.Color bossBarColor;

    TeamColor(TextColor textColor, BossBar.Color bossBarColor) {
        this.textColor = textColor;
        this.bossBarColor = bossBarColor;
    }

    public TextColor textColor() {
        return textColor;
    }

    public BossBar.Color bossBarColor() {
        return bossBarColor;
    }

    public static TeamColor fromString(String name) {
        try {
            return valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
