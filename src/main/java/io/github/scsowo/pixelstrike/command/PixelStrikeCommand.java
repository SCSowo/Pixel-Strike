package io.github.scsowo.pixelstrike.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.scsowo.pixelstrike.demo.BlockSnapshot;
import io.github.scsowo.pixelstrike.demo.GunCatalog;
import io.github.scsowo.pixelstrike.demo.Shop;
import io.github.scsowo.pixelstrike.demo.DemoC4;
import io.github.scsowo.pixelstrike.demo.RoundDemo;
import io.github.scsowo.pixelstrike.demo.Rooms;
import io.github.scsowo.pixelstrike.demo.MusicKit;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.demo.KitScore;
import net.minecraft.commands.arguments.EntityArgument;
import io.github.scsowo.pixelstrike.demo.ExplosionEngine;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * demo 调试命令。正式命令后面重新设计。
 */
public final class PixelStrikeCommand {

    private PixelStrikeCommand() {
    }

    private static com.mojang.brigadier.Command<CommandSourceStack> scoped(
            com.mojang.brigadier.Command<CommandSourceStack> command) {
        return ctx->{
            var source=ctx.getSource();
            try(var binding=source.getEntity() instanceof ServerPlayer p?Rooms.bind(p):Rooms.bindLevel(source.getLevel())) {
                return command.run(ctx);
            }
        };
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var rooms=Commands.literal("psroom");
        var actions=new java.util.ArrayList<>(java.util.List.of("list","create","leave","t","ct","ready","unready"));
        actions.addAll(Rooms.presets());
        for(String action:actions)
            rooms.then(Commands.literal(action).executes(c->Rooms.command(
                    c.getSource().getPlayerOrException(),action,0)));
        for(String action:java.util.List.of("join","bot","remove","watch","stop"))
            rooms.then(Commands.literal(action).then(Commands.argument("id",IntegerArgumentType.integer(1))
                    .executes(c->Rooms.command(c.getSource().getPlayerOrException(),
                            action,IntegerArgumentType.getInteger(c,"id")))));
        rooms.then(Commands.literal("ffa").then(Commands.argument("minutes",IntegerArgumentType.integer(1,30))
                .then(Commands.argument("kills",IntegerArgumentType.integer(1,200)).executes(c->Rooms.command(
                        c.getSource().getPlayerOrException(),"ffaLimits",1000*IntegerArgumentType.getInteger(c,"minutes")
                                +IntegerArgumentType.getInteger(c,"kills"))))));
        var start=Commands.argument("map",IntegerArgumentType.integer(1))
                .executes(c->Rooms.command(c.getSource().getPlayerOrException(),"start",IntegerArgumentType.getInteger(c,"map")));
        for(String preset:Rooms.presets())
            start.then(Commands.literal(preset).executes(c->Rooms.command(c.getSource().getPlayerOrException(),
                    "start:"+preset,IntegerArgumentType.getInteger(c,"map"))));
        rooms.then(Commands.literal("start").then(start));
        dispatcher.register(rooms);
        var record=Commands.literal("psrecord").executes(c ->
                io.github.scsowo.pixelstrike.demo.BehaviorLog.command(c.getSource().getPlayerOrException(),"status"));
        for(String action:java.util.List.of("on","off","status"))
            record.then(Commands.literal(action).executes(c ->
                    io.github.scsowo.pixelstrike.demo.BehaviorLog.command(c.getSource().getPlayerOrException(),action)));
        dispatcher.register(record);
        var music=Commands.literal("psmusic").executes(c ->
                MusicKit.preview(c.getSource().getPlayerOrException(),KitScore.Cue.MVP))
                .then(Commands.literal("mvp2").executes(c -> MusicKit.second(c.getSource().getPlayerOrException())))
                .then(Commands.literal("stop").executes(c -> MusicKit.preview(c.getSource().getPlayerOrException(),null)));
        for(var kit:Soundtrack.ALL)
            music.then(Commands.literal(kit.id).executes(c -> MusicKit.select(c.getSource().getPlayerOrException(),kit)));
        for(var cue:KitScore.Cue.values())
            music.then(Commands.literal(cue.name().toLowerCase(java.util.Locale.ROOT))
                    .executes(c -> MusicKit.preview(c.getSource().getPlayerOrException(),cue)));
        dispatcher.register(music);
        dispatcher.register(Commands.literal("psmenu").executes(c ->
                io.github.scsowo.pixelstrike.network.ArenaPackets.open(c.getSource().getPlayerOrException(),"")));
        var add=Commands.literal("add");
        for(String team:java.util.List.of("CT","T","")) {
            String side=team.isEmpty()?"all":team.toLowerCase(java.util.Locale.ROOT);
            add.then(Commands.literal(side)
                    .then(Commands.argument("price",IntegerArgumentType.integer(1,GunCatalog.MAX_PRICE))
                            .then(Commands.argument("reserve",IntegerArgumentType.integer(0,GunCatalog.MAX_RESERVE))
                                    .executes(scoped(c->Shop.addHeld(c.getSource().getPlayerOrException(),team,
                                            IntegerArgumentType.getInteger(c,"price"),IntegerArgumentType.getInteger(c,"reserve"))))
                                    .then(Commands.argument("reward",IntegerArgumentType.integer(0,GunCatalog.MAX_REWARD))
                                            .executes(scoped(c->Shop.addHeld(c.getSource().getPlayerOrException(),team,
                                                    IntegerArgumentType.getInteger(c,"price"),IntegerArgumentType.getInteger(c,"reserve"),
                                                    IntegerArgumentType.getInteger(c,"reward"))))))));
        }
        dispatcher.register(Commands.literal("pixelstrike")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("weapon").then(add))
                .then(Commands.literal("round")
                        .then(Commands.literal("t").then(Commands.argument("player",EntityArgument.player())
                                .executes(scoped(c -> RoundDemo.assign(EntityArgument.getPlayer(c,"player"),true)))))
                        .then(Commands.literal("ct").then(Commands.argument("player",EntityArgument.player())
                                .executes(scoped(c -> RoundDemo.assign(EntityArgument.getPlayer(c,"player"),false)))))
                        .then(Commands.literal("start").executes(scoped(c -> RoundDemo.start(c.getSource().getPlayerOrException()))))
                        .then(Commands.literal("stop").executes(scoped(c -> RoundDemo.stop())))
                        .then(Commands.literal("status").executes(scoped(c -> {
                            c.getSource().sendSuccess(() -> Component.literal(RoundDemo.status()),false);
                            return 1;
                        }))))
                .then(Commands.literal("c4")
                        .then(Commands.literal("plant")
                                .executes(scoped(ctx -> plant(ctx, DemoC4.DEFAULT_SECONDS)))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 300))
                                        .executes(scoped(ctx -> plant(ctx, IntegerArgumentType.getInteger(ctx, "seconds"))))))
                        .then(Commands.literal("status").executes(scoped(PixelStrikeCommand::status)))
                        .then(Commands.literal("cancel").executes(scoped(PixelStrikeCommand::cancel)))
                        .then(Commands.literal("test").executes(scoped(PixelStrikeCommand::test)))
                        .then(Commands.literal("restore").executes(scoped(PixelStrikeCommand::restore)))));
    }

    private static int plant(CommandContext<CommandSourceStack> ctx, int seconds) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!RoundDemo.canPlant(player)) return 0;
            // 抬高半格，避免爆炸中心正好贴在地面方块顶面上
            if (!RoundDemo.atSite(player.blockPosition())) return 0;
            DemoC4.plant(player, player.position().add(0.0, 0.5, 0.0), seconds);
            return 1;
        } catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("这个命令需要玩家执行"));
            return 0;
        }
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendSuccess(() -> Component.literal(DemoC4.status()), false);
        return 1;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) {
        if (RoundDemo.running()) return RoundDemo.stop();
        DemoC4.cancel();
        ctx.getSource().sendSuccess(() -> Component.literal("C4 已取消"), false);
        return 1;
    }

    private static int test(CommandContext<CommandSourceStack> ctx) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (RoundDemo.running()) return 0;
            java.util.List<String> log = ExplosionEngine.newLog();
            ExplosionEngine.explode(player.serverLevel(), player.position(), log);
            for (String line : log) {
                ctx.getSource().sendSuccess(() -> Component.literal(line), false);
            }
            return 1;
        } catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("这个命令需要玩家执行"));
            return 0;
        }
    }

    private static int restore(CommandContext<CommandSourceStack> ctx) {
        if (RoundDemo.running()) return RoundDemo.stop();
        ServerLevel level = ctx.getSource().getLevel();
        io.github.scsowo.pixelstrike.demo.Defuse.clearModel();
        int cleared = ExplosionEngine.clearFlyingDisplays(level);
        int count = BlockSnapshot.restore(level);
        ctx.getSource().sendSuccess(
                () -> Component.literal("恢复了 " + count + " 个方块，清理了 " + cleared + " 个飞散实体"),
                false);
        return count;
    }
}
