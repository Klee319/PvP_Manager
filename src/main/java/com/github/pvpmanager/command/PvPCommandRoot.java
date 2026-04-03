package com.github.pvpmanager.command;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.manager.*;
import com.github.pvpmanager.util.ColorUtil;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

import static com.mojang.brigadier.arguments.StringArgumentType.word;

@SuppressWarnings("UnstableApiUsage")
public final class PvPCommandRoot {
    private PvPCommandRoot() {}

    public static void register(
            Commands registrar,
            Plugin plugin,
            SessionManager sm, TeamManager tm, MatchManager mm,
            BetManager bm, StatsManager statsm, DisplayManager dm,
            RegionManager rm, TerrainManager terrain,
            SpectateManager specm, PluginConfig config) {

        // Build a single "set" node combining id, panel, joinpanel
        var setNode = Commands.literal("set")
            .then(Commands.literal("id").then(
                Commands.argument("name", word())
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> {
                        String name = StringArgumentType.getString(ctx, "name");
                        var session = sm.createSession(name);
                        if (session == null) {
                            com.github.pvpmanager.util.MessageUtil.send(ctx.getSource().getSender(), "<red>そのセッションは既に存在します。");
                            return 0;
                        }
                        com.github.pvpmanager.util.MessageUtil.send(ctx.getSource().getSender(), "<green>セッション '" + com.github.pvpmanager.util.MessageUtil.escape(name) + "' を作成しました。");
                        return 1;
                    })
            ))
            .then(Commands.literal("panel").then(
                Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("color", word())
                        .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> src.getSender().isOp())
                        .executes(ctx -> AdminCommands.setPanelExec(ctx, sm, tm, false))
                    )
            ))
            .then(Commands.literal("joinpanel").then(
                Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("color", word())
                        .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> src.getSender().isOp())
                        .executes(ctx -> AdminCommands.setPanelExec(ctx, sm, tm, true))
                    )
            ))
            .then(Commands.literal("leavepanel").then(
                Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .then(Commands.argument("color", word())
                        .suggests((ctx, builder) -> { ColorUtil.colorNames().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> src.getSender().isOp())
                        .executes(ctx -> AdminCommands.setLeavePanelExec(ctx, sm, tm))
                    )
            ))
            .then(Commands.literal("spectatepanel").then(
                Commands.argument("id", word())
                    .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                    .requires(src -> src.getSender().isOp())
                    .executes(ctx -> AdminCommands.setSpectatePanelExec(ctx, sm))
            ))
            .then(AdminCommands.lobby(sm));

        // Build a single "bet" node combining player bet + admin betMode
        var betNode = PlayerCommands.bet(sm, bm, config)
            .then(Commands.literal("mode").then(
                Commands.argument("mode", word())
                    .suggests((ctx, builder) -> { builder.suggest("share"); builder.suggest("odds"); return builder.buildFuture(); })
                    .then(Commands.argument("id", word())
                        .suggests((ctx, builder) -> { sm.sessionIds().forEach(builder::suggest); return builder.buildFuture(); })
                        .requires(src -> !(src.getSender() instanceof org.bukkit.entity.Player) || src.getSender().isOp())
                        .executes(ctx -> AdminCommands.betModeExec(ctx, sm, -1))
                        .then(Commands.argument("fee", IntegerArgumentType.integer(0, 100))
                            .executes(ctx -> AdminCommands.betModeExec(ctx, sm, IntegerArgumentType.getInteger(ctx, "fee")))
                        )
                    )
            ));

        registrar.register(
            Commands.literal("pvp")
                .then(PlayerCommands.rate(sm, statsm))
                .then(PlayerCommands.join(sm, tm, config))
                .then(PlayerCommands.exit(sm, tm, config))
                .then(PlayerCommands.rank(sm, statsm))
                .then(betNode)
                .then(PlayerCommands.status(sm))
                .then(PlayerCommands.toggle(dm))
                .then(PlayerCommands.spectate(sm, specm, dm))
                .then(setNode)
                .then(AdminCommands.deleteId(sm))
                .then(AdminCommands.list(sm))
                .then(AdminCommands.group(sm, tm))
                .then(AdminCommands.finish(sm, mm))
                .then(AdminCommands.mode(sm, config))
                .then(AdminCommands.area(sm, rm))
                .then(AdminCommands.respawn(sm, tm))
                .then(AdminCommands.penalty(sm))
                .then(AdminCommands.restore(sm, terrain, rm))
                .then(AdminCommands.defaultSession(sm))
                .build(),
            "PvP Arena Manager",
            List.of()
        );
    }
}
