package com.github.pvpmanager.command;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.gui.SpectateGUI;
import com.github.pvpmanager.manager.*;
import com.github.pvpmanager.model.*;
import com.github.pvpmanager.util.ColorUtil;
import com.github.pvpmanager.util.MessageUtil;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import org.bukkit.entity.Player;

import java.util.List;

import static com.mojang.brigadier.arguments.StringArgumentType.word;

@SuppressWarnings("UnstableApiUsage")
public final class PlayerCommands {
    private PlayerCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> rate(SessionManager sm, StatsManager statsm) {
        return Commands.literal("rate")
            .then(Commands.argument("target", ArgumentTypes.players())
                .executes(ctx -> {
                    var targets = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                        .resolve(ctx.getSource());
                    for (Player target : targets) {
                        PlayerStats stats = statsm.getStats(target.getUniqueId(), target.getName());
                        sendStatsMessage(ctx.getSource().getSender(), target.getName(), stats);
                    }
                    return 1;
                })
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .executes(ctx -> {
                        var targets = ctx.getArgument("target", PlayerSelectorArgumentResolver.class)
                            .resolve(ctx.getSource());
                        String id = StringArgumentType.getString(ctx, "id");
                        for (Player target : targets) {
                            PlayerStats stats = statsm.getSessionStats(target.getUniqueId(), id);
                            if (stats == null) stats = PlayerStats.empty(target.getUniqueId(), target.getName());
                            sendStatsMessage(ctx.getSource().getSender(), target.getName() + " [" + id + "]", stats);
                        }
                        return 1;
                    })
                )
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> join(SessionManager sm, TeamManager tm, PluginConfig config) {
        return Commands.literal("join")
            .then(Commands.argument("color", word())
                .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                .executes(ctx -> joinExec(ctx, sm, tm, config, null))
                .then(Commands.argument("targets", ArgumentTypes.players())
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> joinTargets(ctx, sm, tm, config, null))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .executes(ctx -> joinTargets(ctx, sm, tm, config, StringArgumentType.getString(ctx, "id")))
                    )
                )
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .executes(ctx -> joinExec(ctx, sm, tm, config, StringArgumentType.getString(ctx, "id")))
                )
            );
    }

    private static int joinTargets(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                    SessionManager sm, TeamManager tm, PluginConfig config, String id) {
        String colorStr = StringArgumentType.getString(ctx, "color");
        TeamColor color = TeamColor.fromString(colorStr);
        if (color == null) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラー: " + MessageUtil.escape(colorStr));
            return 0;
        }
        PvPSession session = sm.resolveSession(id);
        if (session == null) {
            MessageUtil.send(ctx.getSource().getSender(), config.message("session-not-found"));
            return 0;
        }
        if (session.matchState() == com.github.pvpmanager.model.MatchState.ACTIVE
            || session.matchState() == com.github.pvpmanager.model.MatchState.COUNTDOWN) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>試合中は参加できません！");
            return 0;
        }
        try {
            var targets = ctx.getArgument("targets", PlayerSelectorArgumentResolver.class)
                .resolve(ctx.getSource());
            int count = 0;
            for (Player target : targets) {
                if (tm.joinTeam(target, session.id(), color)) {
                    MessageUtil.send(target, config.message("team-join").replace("<color>", MessageUtil.escape(colorStr)));
                    count++;
                }
            }
            MessageUtil.send(ctx.getSource().getSender(), "<green>" + count + "人がチームに参加しました: " + MessageUtil.escape(colorStr));
            return count > 0 ? 1 : 0;
        } catch (Exception e) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤーの解決に失敗しました。");
            return 0;
        }
    }

    private static int joinExec(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                 SessionManager sm, TeamManager tm, PluginConfig config, String id) {
        String colorStr = StringArgumentType.getString(ctx, "color");
        TeamColor color = TeamColor.fromString(colorStr);
        if (color == null) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>無効なカラー: " + MessageUtil.escape(colorStr));
            return 0;
        }

        PvPSession session = sm.resolveSession(id);
        if (session != null && (session.matchState() == MatchState.ACTIVE || session.matchState() == MatchState.COUNTDOWN)) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>試合中は参加できません！");
            return 0;
        }
        if (session == null) {
            MessageUtil.send(ctx.getSource().getSender(), config.message("session-not-found"));
            return 0;
        }

        // Handle selector targets or single player
        if (ctx.getSource().getSender() instanceof Player player) {
            if (session.maxPlayersPerTeam() > 0) {
                Team team = session.getTeam(color);
                if (team != null && team.memberCount() >= session.maxPlayersPerTeam()) {
                    MessageUtil.send(player, config.message("team-full")
                        .replace("<max>", String.valueOf(session.maxPlayersPerTeam())));
                    return 0;
                }
            }
            if (tm.joinTeam(player, session.id(), color)) {
                MessageUtil.send(player, config.message("team-join").replace("<color>", MessageUtil.escape(colorStr)));
                return 1;
            }
            MessageUtil.send(player, "<red>チームへの参加に失敗しました。");
            return 0;
        }
        return 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> exit(SessionManager sm, TeamManager tm, PluginConfig config) {
        return Commands.literal("exit")
            .executes(ctx -> {
                if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                for (PvPSession session : sm.allSessions()) {
                    if (session.matchState() == MatchState.ACTIVE || session.matchState() == MatchState.COUNTDOWN) {
                        if (session.findPlayerTeam(player.getUniqueId()) != null) {
                            MessageUtil.send(player, "<red>試合中は脱退できません！");
                            return 0;
                        }
                    }
                    if (tm.exitTeam(player, session.id())) {
                        MessageUtil.send(player, config.message("team-exit"));
                        return 1;
                    }
                }
                MessageUtil.send(player, "<red>どのチームにも所属していません。");
                return 0;
            })
            .then(Commands.argument("targets", ArgumentTypes.players())
                .requires(src -> src.getSender().isOp())
                .executes(ctx -> exitTargets(ctx, sm, tm, config, null))
                .then(Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .executes(ctx -> exitTargets(ctx, sm, tm, config, StringArgumentType.getString(ctx, "id")))
                )
            )
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                    String id = StringArgumentType.getString(ctx, "id");
                    PvPSession session = sm.getSession(id);
                    if (session != null && (session.matchState() == MatchState.ACTIVE || session.matchState() == MatchState.COUNTDOWN)) {
                        MessageUtil.send(player, "<red>試合中は脱退できません！");
                        return 0;
                    }
                    if (tm.exitTeam(player, id)) {
                        MessageUtil.send(player, config.message("team-exit"));
                        return 1;
                    }
                    MessageUtil.send(player, "<red>どのチームにも所属していません。");
                    return 0;
                })
            );
    }

    private static int exitTargets(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                    SessionManager sm, TeamManager tm, PluginConfig config, String id) {
        try {
            var targets = ctx.getArgument("targets", PlayerSelectorArgumentResolver.class)
                .resolve(ctx.getSource());
            int count = 0;
            for (Player target : targets) {
                if (id != null) {
                    if (tm.exitTeam(target, id)) count++;
                } else {
                    for (PvPSession session : sm.allSessions()) {
                        if (tm.exitTeam(target, session.id())) { count++; break; }
                    }
                }
            }
            MessageUtil.send(ctx.getSource().getSender(), "<green>" + count + "人をチームから除去しました。");
            return count > 0 ? 1 : 0;
        } catch (Exception e) {
            MessageUtil.send(ctx.getSource().getSender(), "<red>プレイヤーの解決に失敗しました。");
            return 0;
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> rank(SessionManager sm, StatsManager statsm) {
        return Commands.literal("rank")
            .executes(ctx -> {
                List<PlayerStats> top = statsm.getTopRankings(10);
                sendRankings(ctx.getSource().getSender(), "Global", top);
                return 1;
            })
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .executes(ctx -> {
                    String id = StringArgumentType.getString(ctx, "id");
                    List<PlayerStats> top = statsm.getSessionRankings(id, 10);
                    sendRankings(ctx.getSource().getSender(), id, top);
                    return 1;
                })
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> bet(SessionManager sm, BetManager bm, PluginConfig config) {
        return Commands.literal("bet")
            .then(Commands.literal("cancel")
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                    Bet cancelled = bm.cancelBet(player);
                    if (cancelled != null) {
                        MessageUtil.send(player, config.message("bet-cancelled")
                            .replace("<amount>", String.format("%.0f", cancelled.amount())));
                        return 1;
                    }
                    MessageUtil.send(player, "<red>キャンセルする賭けがありません。");
                    return 0;
                })
            )
            .then(Commands.argument("color", word())
                .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                .then(Commands.argument("money", DoubleArgumentType.doubleArg(0))
                    .executes(ctx -> betExec(ctx, sm, bm, config, null))
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .executes(ctx -> betExec(ctx, sm, bm, config, StringArgumentType.getString(ctx, "id")))
                    )
                )
            );
    }

    private static int betExec(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
                                SessionManager sm, BetManager bm, PluginConfig config, String id) {
        if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
        String colorStr = StringArgumentType.getString(ctx, "color");
        double money = DoubleArgumentType.getDouble(ctx, "money");
        TeamColor color = TeamColor.fromString(colorStr);
        if (color == null) { MessageUtil.send(player, "<red>無効なカラー。"); return 0; }

        PvPSession session = sm.resolveSession(id);
        if (session == null) { MessageUtil.send(player, config.message("session-not-found")); return 0; }

        if (session.getTeam(color) == null || !session.getTeam(color).isEnabled()) {
            MessageUtil.send(player, "<red>チーム " + MessageUtil.escape(colorStr) + " は存在しません。");
            return 0;
        }

        if (session.findPlayerTeam(player.getUniqueId()) != null) {
            MessageUtil.send(player, "<red>試合参加者は賭けることができません。");
            return 0;
        }

        BetManager.BetResult result = bm.placeBet(player, session.id(), color, money);
        switch (result) {
            case SUCCESS -> MessageUtil.send(player, config.message("bet-placed")
                .replace("<amount>", String.format("%.0f", money))
                .replace("<color>", MessageUtil.escape(colorStr)));
            case NO_ECONOMY, BETTING_DISABLED -> MessageUtil.send(player, "<red>賭けは無効です。");
            case ALREADY_BET -> MessageUtil.send(player, "<red>既に賭けています。先にキャンセルしてください。");
            case INSUFFICIENT_FUNDS -> MessageUtil.send(player, "<red>所持金が足りません。");
            case BELOW_MINIMUM -> MessageUtil.send(player, "<red>最低賭け金: " + config.minBet());
            case ABOVE_MAXIMUM -> MessageUtil.send(player, "<red>最高賭け金: " + config.maxBet());
            case POOL_LOCKED -> MessageUtil.send(player, "<red>賭けはロックされています（試合進行中）。");
            default -> MessageUtil.send(player, "<red>賭けを配置できません。");
        }
        return result == BetManager.BetResult.SUCCESS ? 1 : 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> status(SessionManager sm) {
        return Commands.literal("status")
            .executes(ctx -> showStatus(ctx.getSource().getSender(), sm.resolveSession(null)))
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .executes(ctx -> showStatus(ctx.getSource().getSender(),
                    sm.getSession(StringArgumentType.getString(ctx, "id"))))
            );
    }

    public static LiteralArgumentBuilder<CommandSourceStack> toggle(DisplayManager dm) {
        return Commands.literal("toggle")
            .executes(ctx -> {
                if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                dm.toggleScoreboard(player.getUniqueId());
                boolean enabled = dm.isScoreboardEnabled(player.getUniqueId());
                MessageUtil.send(player, "<green>スコアボード: " + (enabled ? "ON" : "OFF"));
                return 1;
            });
    }

    public static LiteralArgumentBuilder<CommandSourceStack> spectate(SessionManager sm, SpectateManager specm, DisplayManager dm) {
        return Commands.literal("spectate")
            .executes(ctx -> {
                if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                if (specm.isSpectating(player.getUniqueId())) {
                    dm.hideBossBars(player);
                    specm.stopSpectating(player);
                    MessageUtil.send(player, "<yellow>観戦を終了しました。");
                    return 1;
                }
                PvPSession session = sm.resolveSession(null);
                if (session == null) { MessageUtil.send(player, "<red>セッションが見つかりません。"); return 0; }
                player.openInventory(new SpectateGUI(session, specm, dm).getInventory());
                return 1;
            })
            .then(Commands.argument("id", word())
                .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                .executes(ctx -> {
                    if (!(ctx.getSource().getSender() instanceof Player player)) return 0;
                    String id = StringArgumentType.getString(ctx, "id");
                    PvPSession session = sm.getSession(id);
                    if (session == null) { MessageUtil.send(player, "<red>セッションが見つかりません。"); return 0; }
                    player.openInventory(new SpectateGUI(session, specm, dm).getInventory());
                    return 1;
                })
            );
    }

    private static void sendStatsMessage(org.bukkit.command.CommandSender sender, String name, PlayerStats stats) {
        MessageUtil.send(sender, "<gold>=== " + MessageUtil.escape(name) + " の戦績 ===");
        MessageUtil.send(sender, "<gray>キル: <white>" + stats.kills() + " <gray>デス: <white>" + stats.deaths());
        MessageUtil.send(sender, "<gray>K/D比: <white>" + String.format("%.2f", stats.kdr()));
        MessageUtil.send(sender, "<gray>勝利: <green>" + stats.wins() + " <gray>敗北: <red>" + stats.losses());
        MessageUtil.send(sender, "<gray>勝率: <yellow>" + String.format("%.1f%%", stats.winRate()));
        MessageUtil.send(sender, "<gray>レート: <gold>" + String.format("%.0f", stats.rating()));
    }

    private static void sendRankings(org.bukkit.command.CommandSender sender, String label, List<PlayerStats> rankings) {
        MessageUtil.send(sender, "<gold>=== " + MessageUtil.escape(label) + " ランキング ===");
        if (rankings.isEmpty()) {
            MessageUtil.send(sender, "<gray>データがありません。");
            return;
        }
        for (int i = 0; i < rankings.size(); i++) {
            PlayerStats s = rankings.get(i);
            MessageUtil.send(sender, "<yellow>#" + (i + 1) + " <white>" + MessageUtil.escape(s.name()) +
                " <gray>| 勝:" + s.wins() + " 敗:" + s.losses() + " キル:" + s.kills() +
                " デス:" + s.deaths() + " レート:" + String.format("%.0f", s.rating()));
        }
    }

    private static int showStatus(org.bukkit.command.CommandSender sender, PvPSession session) {
        if (session == null) { MessageUtil.send(sender, "<red>セッションが見つかりません。"); return 0; }
        MessageUtil.send(sender, "<gold>=== セッション: " + MessageUtil.escape(session.id()) + " ===");
        MessageUtil.send(sender, "<gray>モード: <white>" + session.pvpMode() + " <gray>ライフ: <white>" + session.lifeCount());
        if (session.pvpMode() == PvPMode.TIME) {
            int mins = session.timeLimitSeconds() / 60;
            int secs = session.timeLimitSeconds() % 60;
            MessageUtil.send(sender, "<gray>制限時間: <white>" + String.format("%d分%02d秒", mins, secs));
        }
        if (session.extraHealth() > 0) {
            MessageUtil.send(sender, "<gray>追加体力: <white>" + session.extraHealth() + " HP（ハート" + String.format("%.1f", session.extraHealth() / 2) + "個）");
        }
        MessageUtil.send(sender, "<gray>状態: <white>" + session.matchState() + " <gray>レート対象: <white>" + session.isRatedMode());
        MessageUtil.send(sender, "<gray>耐久値: <white>" + session.isDurabilityLoss() + " <gray>ペナルティ: <white>" + session.isPenaltyEnabled());
        MessageUtil.send(sender, "<gray>賭け: <white>" + session.betMode() + " (" + session.betFeePercent() + "% 手数料)");
        if (session.maxPlayersPerTeam() > 0) {
            MessageUtil.send(sender, "<gray>チーム上限: <white>" + session.maxPlayersPerTeam());
        }
        MessageUtil.send(sender, "<gray>リージョン: <white>" + String.join(", ", session.regionIds()));
        for (var entry : session.teams().entrySet()) {
            Team team = entry.getValue();
            String status = team.isEnabled() ? "<green>有効" : "<red>無効";
            MessageUtil.send(sender, "<" + entry.getKey().name().toLowerCase() + ">" + entry.getKey().name() +
                " [" + status + "<" + entry.getKey().name().toLowerCase() + ">] " +
                "<white>" + team.memberCount() + " 人");
        }
        return 1;
    }
}
