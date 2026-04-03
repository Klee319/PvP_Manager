package com.github.pvpmanager.gui;

import com.github.pvpmanager.manager.DisplayManager;
import com.github.pvpmanager.manager.SpectateManager;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.Team;
import com.github.pvpmanager.model.TeamColor;
import com.github.pvpmanager.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SpectateGUI implements InventoryHolder {
    public static final int START_SLOT = 3;
    public static final int STOP_SLOT = 5;

    private final Inventory inventory;
    private final PvPSession session;
    private final SpectateManager spectateManager;
    private final DisplayManager displayManager;

    public SpectateGUI(PvPSession session, SpectateManager spectateManager, DisplayManager displayManager) {
        this.session = session;
        this.spectateManager = spectateManager;
        this.displayManager = displayManager;
        this.inventory = Bukkit.createInventory(this, 27,
            Component.text("観戦: " + session.id(), NamedTextColor.GOLD));
        setupItems();
    }

    private void setupItems() {
        // Start spectating button
        ItemStack startItem = new ItemStack(Material.ENDER_EYE);
        startItem.editMeta(meta -> {
            meta.displayName(Component.text("観戦開始", NamedTextColor.GREEN)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("クリックして試合を観戦", NamedTextColor.GRAY)));
        });
        inventory.setItem(START_SLOT, startItem);

        // Stop spectating button
        ItemStack stopItem = new ItemStack(Material.BARRIER);
        stopItem.editMeta(meta -> {
            meta.displayName(Component.text("観戦終了", NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("クリックして元の位置に戻る", NamedTextColor.GRAY)));
        });
        inventory.setItem(STOP_SLOT, stopItem);

        // Team info
        int slot = 9;
        for (var entry : session.teams().entrySet()) {
            if (slot >= 27) break;
            TeamColor color = entry.getKey();
            Team team = entry.getValue();
            if (!team.isEnabled()) continue;

            Material wool = getWoolForColor(color);
            ItemStack teamItem = new ItemStack(wool);
            teamItem.editMeta(meta -> {
                meta.displayName(Component.text(color.name() + " チーム", color.textColor())
                    .decoration(TextDecoration.ITALIC, false));
                List<Component> lore = new ArrayList<>();
                lore.add(Component.text("メンバー: " + team.memberCount(), NamedTextColor.GRAY));
                for (UUID uuid : team.members()) {
                    Player p = Bukkit.getPlayer(uuid);
                    String name = p != null ? p.getName() : uuid.toString().substring(0, 8);
                    lore.add(Component.text("  - " + name, NamedTextColor.WHITE));
                }
                meta.lore(lore);
            });
            inventory.setItem(slot++, teamItem);
        }
    }

    public void startSpectating(Player player) {
        var result = spectateManager.startSpectating(player, session);
        switch (result) {
            case SUCCESS -> {
                MessageUtil.send(player, "<green>観戦を開始しました: " + session.id());
            }
            case ALREADY_SPECTATING -> MessageUtil.send(player, "<red>既に観戦中です。");
            case NO_ACTIVE_MATCH -> MessageUtil.send(player, "<red>観戦できるアクティブな試合がありません。");
        }
    }

    public void stopSpectating(Player player) {
        if (spectateManager.stopSpectating(player)) {
            MessageUtil.send(player, "<yellow>観戦を終了しました。");
        } else {
            MessageUtil.send(player, "<red>観戦していません。");
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    private Material getWoolForColor(TeamColor color) {
        return switch (color) {
            case RED -> Material.RED_WOOL;
            case BLUE -> Material.BLUE_WOOL;
            case GREEN -> Material.GREEN_WOOL;
            case YELLOW -> Material.YELLOW_WOOL;
            case PURPLE -> Material.PURPLE_WOOL;
            case WHITE -> Material.WHITE_WOOL;
            case AQUA -> Material.CYAN_WOOL;
            case ORANGE -> Material.ORANGE_WOOL;
            case PINK -> Material.PINK_WOOL;
            case BLACK -> Material.BLACK_WOOL;
        };
    }
}
