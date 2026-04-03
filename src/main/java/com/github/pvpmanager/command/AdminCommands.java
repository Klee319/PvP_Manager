package com.github.pvpmanager.command;

import com.github.pvpmanager.manager.*;
import com.github.pvpmanager.model.*;
import com.github.pvpmanager.util.ColorUtil;
import com.github.pvpmanager.util.MessageUtil;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.regions.Region;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.List;

import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;

@SuppressWarnings("UnstableApiUsage")
public final class AdminCommands {
    private AdminCommands() {}

    public static int setSpectatePanelExec(CommandContext<CommandSourceStack> ctx, SessionManager sm) {
        if (!(ctx.getSource().getSender() instanceof Player player)) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤー専用コマンドです。");
            return 0;
        }
        String id = StringArgumentType.getString(ctx, "id");
        PvPSession session = sm.getSession(id);
        if (session == null) { MessageUtil.send(player, "<red>セッションが見つかりません。"); return 0; }
        try {
            var wePlayer = BukkitAdapter.adapt(player);
            var selection = WorldEdit.getInstance().getSessionManager()
                .get(wePlayer).getSelection(wePlayer.getWorld());
            var min = selection.getMinimumPoint();
            var max = selection.getMaximumPoint();
            Location minLoc = new Location(player.getWorld(), min.x(), min.y(), min.z());
            Location maxLoc = new Location(player.getWorld(), max.x(), max.y(), max.z());
            session.setSpectatePanel(minLoc, maxLoc);
            sm.saveSession(session);
            MessageUtil.send(player, "<green>観戦パネルを設定しました: " + MessageUtil.escape(id));
            return 1;
        } catch (IncompleteRegionException e) {
            MessageUtil.send(player, "<red>先にWorldEditで範囲を選択してください！");
            return 0;
        }
    }

    public static int setLeavePanelExec(CommandContext<CommandSourceStack> ctx, SessionManager sm, TeamManager tm) {
        if (!(ctx.getSource().getSender() instanceof Player player)) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤー専用コマンドです。");
            return 0;
        }
        String id = StringArgumentType.getString(ctx, "id");
        String colorStr = StringArgumentType.getString(ctx, "color");
        TeamColor color = TeamColor.fromString(colorStr);
        if (color == null) {
            MessageUtil.send(player, "<red>無効なカラー: " + MessageUtil.escape(colorStr));
            return 0;
        }
        try {
            var wePlayer = BukkitAdapter.adapt(player);
            Region selection = WorldEdit.getInstance().getSessionManager()
                .get(wePlayer).getSelection(wePlayer.getWorld());
            var min = selection.getMinimumPoint();
            var max = selection.getMaximumPoint();
            Location minLoc = new Location(player.getWorld(), min.x(), min.y(), min.z());
            Location maxLoc = new Location(player.getWorld(), max.x(), max.y(), max.z());
            tm.setLeavePanel(id, color, minLoc, maxLoc);
            MessageUtil.send(player, "<green>脱退パネルを設定しました: " + MessageUtil.escape(colorStr) + " セッション: " + MessageUtil.escape(id));
            return 1;
        } catch (IncompleteRegionException e) {
            MessageUtil.send(player, "<red>先にWorldEditで範囲を選択してください！");
            return 0;
        }
    }

    public static int setPanelExec(CommandContext<CommandSourceStack> ctx, SessionManager sm, TeamManager tm, boolean isJoinPanel) {
        if (!(ctx.getSource().getSender() instanceof Player player)) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤー専用コマンドです。");
            return 0;
        }
        String id = StringArgumentType.getString(ctx, "id");
        String colorStr = StringArgumentType.getString(ctx, "color");
        TeamColor color = TeamColor.fromString(colorStr);
        if (color == null) {
            MessageUtil.send(player, "<red>無効なカラー: " + MessageUtil.escape(colorStr));
            return 0;
        }

        try {
            var wePlayer = BukkitAdapter.adapt(player);
            Region selection = WorldEdit.getInstance().getSessionManager()
                .get(wePlayer).getSelection(wePlayer.getWorld());
            var min = selection.getMinimumPoint();
            var max = selection.getMaximumPoint();
            Location minLoc = new Location(player.getWorld(), min.x(), min.y(), min.z());
            Location maxLoc = new Location(player.getWorld(), max.x(), max.y(), max.z());

            if (isJoinPanel) {
                tm.setJoinPanel(id, color, minLoc, maxLoc);
                MessageUtil.send(player, "<green>参加パネルを設定しました: " + MessageUtil.escape(colorStr) + " セッション: " + MessageUtil.escape(id));
            } else {
                tm.setPanel(id, color, minLoc, maxLoc);
                MessageUtil.send(player, "<green>開始パネルを設定しました: " + MessageUtil.escape(colorStr) + " セッション: " + MessageUtil.escape(id));
            }
            return 1;
        } catch (IncompleteRegionException e) {
            MessageUtil.send(player, "<red>先にWorldEditで範囲を選択してください！");
            return 0;
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> deleteId(SessionManager sm) {
        return Commands.literal("delete").then(
            Commands.literal("id").then(
                Commands.argument("name", word())
                    .suggests((ctx, builder) -> {
                        sm.sessionIds().forEach(builder::suggest);
                        return builder.buildFuture();
                    })
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> {
                        String name = StringArgumentType.getString(ctx, "name");
                        if (sm.deleteSession(name)) {
                            MessageUtil.send(ctx.getSource().getSender(), "<green>セッション '" + MessageUtil.escape(name) + "' を削除しました。");
                            return 1;
                        }
                        MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。");
                        return 0;
                    })
            )
        );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> list(SessionManager sm) {
        return Commands.literal("list")
            .requires(src -> src.getSender().isOp())
            .executes(ctx -> {
                var sessions = sm.allSessions();
                if (sessions.isEmpty()) {
                    MessageUtil.send(ctx.getSource().getSender(), "<yellow>セッションがありません。");
                    return 0;
                }
                MessageUtil.send(ctx.getSource().getSender(), "<gold>セッション一覧:");
                String defaultId = sm.defaultSessionId();
                for (PvPSession s : sessions) {
                    String marker = s.id().equals(defaultId) ? " <green>[default]" : "";
                    MessageUtil.send(ctx.getSource().getSender(),
                        "<gray>- <white>" + MessageUtil.escape(s.id()) + " <gray>(" + s.matchState() + ")" + marker);
                }
                return 1;
            });
    }

    public static LiteralArgumentBuilder<CommandSourceStack> group(SessionManager sm, TeamManager tm) {
        return Commands.literal("group")
            .then(Commands.literal("create")
                .then(Commands.argument("color", word())
                    .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> src.getSender().isOp())
                        .executes(ctx -> {
                            String colorStr = StringArgumentType.getString(ctx, "color");
                            String id = StringArgumentType.getString(ctx, "id");
                            TeamColor color = TeamColor.fromString(colorStr);
                            if (color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラーです。"); return 0; }
                            Team team = tm.createTeam(id, color);
                            if (team == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>チームが既に存在するか、セッションが見つかりません。"); return 0; }
                            MessageUtil.send(ctx.getSource().getSender(), "<green>チーム " + MessageUtil.escape(colorStr) + " を作成しました: " + MessageUtil.escape(id));
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("delete")
                .then(Commands.argument("color", word())
                    .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> src.getSender().isOp())
                        .executes(ctx -> {
                            String colorStr = StringArgumentType.getString(ctx, "color");
                            String id = StringArgumentType.getString(ctx, "id");
                            TeamColor color = TeamColor.fromString(colorStr);
                            if (color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラーです。"); return 0; }
                            if (tm.deleteTeam(id, color)) {
                                MessageUtil.send(ctx.getSource().getSender(), "<green>チーム " + MessageUtil.escape(colorStr) + " を削除しました。");
                                return 1;
                            }
                            MessageUtil.send(ctx.getSource().getSender(), "<red>チームが見つかりません。");
                            return 0;
                        })
                    )
                )
            )
            .then(Commands.literal("list")
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "id");
                        PvPSession session = sm.getSession(id);
                        if (session == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                        MessageUtil.send(ctx.getSource().getSender(), "<gold>チーム一覧: " + MessageUtil.escape(id) + ":");
                        for (var entry : session.teams().entrySet()) {
                            Team team = entry.getValue();
                            String status = team.isEnabled() ? "<green>有効" : "<red>無効";
                            MessageUtil.send(ctx.getSource().getSender(),
                                "<" + entry.getKey().name().toLowerCase() + ">" + entry.getKey().name() +
                                " <gray>[" + status + "<gray>] <white>メンバー: " + team.memberCount());
                            for (var uuid : team.members()) {
                                var p = org.bukkit.Bukkit.getPlayer(uuid);
                                String name = p != null ? p.getName() : uuid.toString();
                                MessageUtil.send(ctx.getSource().getSender(), "  <gray>- <white>" + MessageUtil.escape(name));
                            }
                        }
                        return 1;
                    })
                )
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> finish(SessionManager sm, MatchManager mm) {
        return Commands.literal("finish")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                .executes(ctx -> {
                    String id = StringArgumentType.getString(ctx, "id");
                    mm.forceEnd(id);
                    MessageUtil.send(ctx.getSource().getSender(), "<yellow>試合を強制終了しました。");
                    return 1;
                })
            );
    }

    public static int betModeExec(CommandContext<CommandSourceStack> ctx, SessionManager sm, int feeOverride) {
        String modeStr = StringArgumentType.getString(ctx, "mode");
        String id = StringArgumentType.getString(ctx, "id");
        BetMode mode = modeStr.equalsIgnoreCase("share") ? BetMode.SHARE : BetMode.ODDS;
        PvPSession session = sm.getSession(id);
        if (session == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
        session.setBetMode(mode);
        if (feeOverride >= 0) session.setBetFeePercent(feeOverride);
        sm.saveSession(session);
        MessageUtil.send(ctx.getSource().getSender(), "<green>賭けモード: " + mode.name() +
            (feeOverride >= 0 ? ", 手数料: " + feeOverride + "%" : ""));
        return 1;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> mode(SessionManager sm, com.github.pvpmanager.config.PluginConfig config) {
        return Commands.literal("mode")
            .then(Commands.literal("rate")
                .then(Commands.argument("value", BoolArgumentType.bool())
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            boolean val = BoolArgumentType.getBool(ctx, "value");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setRatedMode(val);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>レートモード: " + val);
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("time")
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "id");
                        PvPSession s = sm.getSession(id);
                        if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                        s.setPvpMode(PvPMode.TIME);
                        s.setTimeLimitSeconds(config.timeModeDuration());
                        sm.saveSession(s);
                        MessageUtil.send(ctx.getSource().getSender(), "<green>PvPモード: TIME (" + s.timeLimitSeconds() + "s)");
                        return 1;
                    })
                )
                .then(Commands.argument("seconds", IntegerArgumentType.integer(10))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setPvpMode(PvPMode.TIME);
                            s.setTimeLimitSeconds(seconds);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>PvPモード: TIME (" + seconds + "s)");
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("death")
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "id");
                        PvPSession s = sm.getSession(id);
                        if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                        s.setPvpMode(PvPMode.DEATH);
                        sm.saveSession(s);
                        MessageUtil.send(ctx.getSource().getSender(), "<green>PvPモード: DEATH");
                        return 1;
                    })
                )
            )
            .then(Commands.literal("durability")
                .then(Commands.argument("value", BoolArgumentType.bool())
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            boolean val = BoolArgumentType.getBool(ctx, "value");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setDurabilityLoss(val);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>耐久値消費: " + val);
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("group")
                .then(Commands.argument("color", word())
                    .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            String colorStr = StringArgumentType.getString(ctx, "color");
                            String id = StringArgumentType.getString(ctx, "id");
                            TeamColor color = TeamColor.fromString(colorStr);
                            PvPSession s = sm.getSession(id);
                            if (s == null || color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>見つかりません。"); return 0; }
                            Team team = s.getTeam(color);
                            if (team == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>チームが見つかりません。"); return 0; }
                            team.setEnabled(!team.isEnabled());
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>" + MessageUtil.escape(colorStr) + " を切り替えました: " + (team.isEnabled() ? "有効" : "無効"));
                            return 1;
                        })
                        .then(Commands.argument("toggle", BoolArgumentType.bool())
                            .executes(ctx -> {
                                String colorStr = StringArgumentType.getString(ctx, "color");
                                String id = StringArgumentType.getString(ctx, "id");
                                boolean val = BoolArgumentType.getBool(ctx, "toggle");
                                TeamColor color = TeamColor.fromString(colorStr);
                                PvPSession s = sm.getSession(id);
                                if (s == null || color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>見つかりません。"); return 0; }
                                Team team = s.getTeam(color);
                                if (team == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>チームが見つかりません。"); return 0; }
                                team.setEnabled(val);
                                sm.saveSession(s);
                                MessageUtil.send(ctx.getSource().getSender(), "<green>" + MessageUtil.escape(colorStr) + ": " + (val ? "有効" : "無効"));
                                return 1;
                            })
                        )
                    )
                )
            )
            .then(Commands.literal("maxplayers")
                .then(Commands.argument("max", IntegerArgumentType.integer(1))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            int max = IntegerArgumentType.getInteger(ctx, "max");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setMaxPlayersPerTeam(max);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>チーム最大人数: " + max);
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("invincibility")
                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            int seconds = IntegerArgumentType.getInteger(ctx, "seconds");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setInvincibilityTicks(seconds * 20);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>無敵時間: " + seconds + "秒");
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("extrahealth")
                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            double amount = DoubleArgumentType.getDouble(ctx, "amount");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setExtraHealth(amount);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>追加体力: " + amount + " HP（ハート" + (amount / 2) + "個）");
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.literal("clearteams")
                .then(Commands.argument("value", BoolArgumentType.bool())
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                        .executes(ctx -> {
                            boolean val = BoolArgumentType.getBool(ctx, "value");
                            String id = StringArgumentType.getString(ctx, "id");
                            PvPSession s = sm.getSession(id);
                            if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                            s.setClearTeamsOnEnd(val);
                            sm.saveSession(s);
                            MessageUtil.send(ctx.getSource().getSender(), "<green>試合終了時チーム脱退: " + (val ? "有効" : "無効"));
                            return 1;
                        })
                    )
                )
            )
            .then(Commands.argument("life", IntegerArgumentType.integer(1))
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> !(src.getSender() instanceof Player) || src.getSender().isOp())
                    .executes(ctx -> {
                        int life = IntegerArgumentType.getInteger(ctx, "life");
                        String id = StringArgumentType.getString(ctx, "id");
                        PvPSession s = sm.getSession(id);
                        if (s == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                        s.setLifeCount(life);
                        sm.saveSession(s);
                        MessageUtil.send(ctx.getSource().getSender(), "<green>ライフ数: " + life);
                        return 1;
                    })
                )
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> area(SessionManager sm, RegionManager rm) {
        return Commands.literal("area")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .then(Commands.argument("regions", greedyString())
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "id");
                        String regionsStr = StringArgumentType.getString(ctx, "regions");
                        PvPSession session = sm.getSession(id);
                        if (session == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }

                        List<String> regions = List.of(regionsStr.split("\\s+"));
                        if (ctx.getSource().getSender() instanceof Player player) {
                            World world = player.getWorld();
                            session.setWorldName(world.getName());
                            for (String r : regions) {
                                if (!rm.regionExists(world, r)) {
                                    MessageUtil.send(player, "<red>リージョン '" + MessageUtil.escape(r) + "' がこのワールドに見つかりません。");
                                    return 0;
                                }
                            }
                        }
                        session.setRegionIds(regions);
                        sm.saveSession(session);
                        MessageUtil.send(ctx.getSource().getSender(), "<green>リージョンを設定しました: " + String.join(", ", regions));
                        return 1;
                    })
                )
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> respawn(SessionManager sm, TeamManager tm) {
        return Commands.literal("respawn")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .then(Commands.argument("color", word())
                    .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> {
                        // No time/xyz - use command location, instant respawn
                        String id = StringArgumentType.getString(ctx, "id");
                        String colorStr = StringArgumentType.getString(ctx, "color");
                        TeamColor color = TeamColor.fromString(colorStr);
                        if (color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラーです。"); return 0; }
                        Location loc;
                        if (ctx.getSource().getSender() instanceof Player p) {
                            loc = p.getLocation();
                        } else {
                            MessageUtil.send(ctx.getSource().getSender(), "<red>コンソールからは座標を指定してください。");
                            return 0;
                        }
                        tm.setRespawn(id, color, loc, 0);
                        MessageUtil.send(ctx.getSource().getSender(), "<green>リスポーン地点を設定しました: " + MessageUtil.escape(colorStr));
                        return 1;
                    })
                    .then(Commands.argument("time", IntegerArgumentType.integer(0))
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                            .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                    .executes(ctx -> {
                                        String id = StringArgumentType.getString(ctx, "id");
                                        String colorStr = StringArgumentType.getString(ctx, "color");
                                        TeamColor color = TeamColor.fromString(colorStr);
                                        if (color == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラーです。"); return 0; }
                                        int time = IntegerArgumentType.getInteger(ctx, "time");
                                        double x = DoubleArgumentType.getDouble(ctx, "x");
                                        double y = DoubleArgumentType.getDouble(ctx, "y");
                                        double z = DoubleArgumentType.getDouble(ctx, "z");
                                        PvPSession session = sm.getSession(id);
                                        if (session == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                                        World world = session.worldName() != null ? org.bukkit.Bukkit.getWorld(session.worldName()) : null;
                                        if (world == null && ctx.getSource().getSender() instanceof Player p) world = p.getWorld();
                                        if (world == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>ワールドが設定されていません。"); return 0; }
                                        Location loc = new Location(world, x, y, z);
                                        if (ctx.getSource().getSender() instanceof Player sender) {
                                            loc.setYaw(sender.getLocation().getYaw());
                                            loc.setPitch(sender.getLocation().getPitch());
                                        }
                                        tm.setRespawn(id, color, loc, time * 20);
                                        MessageUtil.send(ctx.getSource().getSender(), "<green>リスポーン地点を設定しました: " + MessageUtil.escape(colorStr) + "（遅延: " + time + "秒）");
                                        return 1;
                                    })
                                )
                            )
                        )
                    )
                )
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> penalty(SessionManager sm) {
        return Commands.literal("penalty")
            .then(Commands.argument("value", BoolArgumentType.bool())
                .requires(src -> src.getSender().isOp())
                .executes(ctx -> {
                    boolean val = BoolArgumentType.getBool(ctx, "value");
                    // Apply to all sessions or default
                    for (PvPSession s : sm.allSessions()) {
                        s.setPenaltyEnabled(val);
                        sm.saveSession(s);
                    }
                    MessageUtil.send(ctx.getSource().getSender(), "<green>ペナルティ: " + val);
                    return 1;
                })
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> restore(SessionManager sm, TerrainManager tm, RegionManager rm) {
        return Commands.literal("restore")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .requires(src -> src.getSender().isOp())
                .executes(ctx -> {
                    String id = StringArgumentType.getString(ctx, "id");
                    PvPSession session = sm.getSession(id);
                    if (session == null) { MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。"); return 0; }
                    if (tm.saveRegion(session, rm)) {
                        MessageUtil.send(ctx.getSource().getSender(), "<green>地形を保存しました: " + MessageUtil.escape(id));
                        return 1;
                    }
                    MessageUtil.send(ctx.getSource().getSender(), "<red>地形の保存に失敗しました。");
                    return 0;
                })
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> lobby(SessionManager sm) {
        return Commands.literal("lobby")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .requires(src -> src.getSender().isOp())
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) {
                        MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤー専用コマンドです。");
                        return 0;
                    }
                    String id = StringArgumentType.getString(ctx, "id");
                    PvPSession session = sm.getSession(id);
                    if (session == null) { MessageUtil.send(player, "<red>セッションが見つかりません。"); return 0; }
                    session.setLobbyLocation(player.getLocation().clone());
                    sm.saveSession(session);
                    MessageUtil.send(player, "<green>ロビー地点を設定しました: " + MessageUtil.escape(id));
                    return 1;
                })
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> defaultSession(SessionManager sm) {
        return Commands.literal("default")
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .requires(src -> src.getSender().isOp())
                .executes(ctx -> {
                    String id = StringArgumentType.getString(ctx, "id");
                    if (sm.setDefaultSession(id)) {
                        MessageUtil.send(ctx.getSource().getSender(), "<green>デフォルトセッション: " + MessageUtil.escape(id));
                        return 1;
                    }
                    MessageUtil.send(ctx.getSource().getSender(), "<red>セッションが見つかりません。");
                    return 0;
                })
            );
    }
}
