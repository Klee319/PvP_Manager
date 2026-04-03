package com.github.pvpmanager.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class MessageUtil {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static String prefix = "<dark_red>[PvP]</dark_red> ";

    private MessageUtil() {}

    public static void setPrefix(String p) {
        prefix = p;
    }

    public static Component parse(String miniMessage, TagResolver... resolvers) {
        return MINI.deserialize(miniMessage, resolvers);
    }

    public static void send(CommandSender sender, String miniMessage, TagResolver... resolvers) {
        Component msg = MINI.deserialize(prefix + miniMessage, resolvers);
        sender.sendMessage(msg);
        // If sent from a command block, also notify the nearest player
        if (sender instanceof BlockCommandSender blockSender) {
            Player nearest = blockSender.getBlock().getWorld()
                .getNearbyPlayers(blockSender.getBlock().getLocation(), 64).stream()
                .min((a, b) -> Double.compare(
                    a.getLocation().distanceSquared(blockSender.getBlock().getLocation()),
                    b.getLocation().distanceSquared(blockSender.getBlock().getLocation())))
                .orElse(null);
            if (nearest != null) {
                nearest.sendMessage(msg);
            }
        }
    }

    public static void sendRaw(CommandSender sender, String miniMessage, TagResolver... resolvers) {
        sender.sendMessage(MINI.deserialize(miniMessage, resolvers));
    }

    public static TagResolver placeholder(String key, String value) {
        return Placeholder.parsed(key, value);
    }

    public static Component prefixed(String miniMessage, TagResolver... resolvers) {
        return MINI.deserialize(prefix + miniMessage, resolvers);
    }

    /**
     * Escapes MiniMessage tags in user input to prevent injection.
     */
    public static String escape(String input) {
        if (input == null) return "";
        return MINI.escapeTags(input);
    }
}
