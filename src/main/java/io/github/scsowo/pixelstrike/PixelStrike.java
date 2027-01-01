package io.github.scsowo.pixelstrike;

import com.mojang.logging.LogUtils;
import io.github.scsowo.pixelstrike.command.PixelStrikeCommand;
import io.github.scsowo.pixelstrike.demo.DemoC4;
import io.github.scsowo.pixelstrike.demo.ObjectiveAction;
import io.github.scsowo.pixelstrike.demo.MatchMovement;
import io.github.scsowo.pixelstrike.demo.GlassRound;
import io.github.scsowo.pixelstrike.demo.RoundDemo;
import io.github.scsowo.pixelstrike.demo.FfaMatch;
import io.github.scsowo.pixelstrike.demo.RoundLoot;
import io.github.scsowo.pixelstrike.demo.RadarPreviews;
import io.github.scsowo.pixelstrike.demo.RoundUtility;
import io.github.scsowo.pixelstrike.demo.PixelStrikeItems;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import io.github.scsowo.pixelstrike.demo.Rooms;
import org.slf4j.Logger;

/**
 * Pixel Strike 主类。
 *
 * <p>阶段 1b：C4 物品、方块快照恢复、爆炸动画、力度调整。</p>
 */
@Mod(PixelStrike.MOD_ID)
public final class PixelStrike {

    public static final String MOD_ID = "pixelstrike";

    public static final Logger LOGGER = LogUtils.getLogger();

    public static final String BUILD = java.util.Objects.requireNonNullElse(
            PixelStrike.class.getPackage().getImplementationVersion(), "dev");

    public PixelStrike(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        // After parallel mod construction, before TaCZ's first resource discovery.
        modEventBus.addListener((FMLConstructModEvent event) ->
                event.enqueueWork(io.github.scsowo.pixelstrike.demo.CompetitiveGuns::register));
        modEventBus.addListener(this::commonSetup);
        io.github.scsowo.pixelstrike.demo.Guards.register(modEventBus);
        io.github.scsowo.pixelstrike.demo.C4Sound.register(modEventBus);
        PixelStrikeItems.ITEMS.register(modEventBus);
        PixelStrikeNetwork.register();
        MinecraftForge.EVENT_BUS.register(this);

        context.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(io.github.scsowo.pixelstrike.demo.Shop::registerPauseHook);
        LOGGER.info("[Pixel Strike] common setup done build={}",BUILD);
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        PixelStrikeCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer player) {
                Rooms.recover(player);
                ArenaPackets.offerCompact(player);
                RoundLoot.restore(player);
                GlassRound.sync(player);
                RoundDemo.reconnect(player);
            }
        }
    }

    @SubscribeEvent
    public void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer player) {
                if(Rooms.transferring(player)) return;
                RoundDemo.exitWatch(player);
                RoundLoot.disconnect(player);
                RoundDemo.leave(player);
                GlassRound.sync(player);
            }
        }
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer player) { Rooms.recover(player); RoundLoot.restore(player); GlassRound.sync(player); RoundDemo.reconnect(player); }
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer player) {
                ArenaPackets.forget(player);
                MatchMovement.disconnect(player);
                RoundDemo.disconnect(player);
                Rooms.logout(player);
            }
        }
    }

    @SubscribeEvent
    public void onGameMode(PlayerEvent.PlayerChangeGameModeEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getNewGameMode()==net.minecraft.world.level.GameType.SPECTATOR
                    && event.getEntity() instanceof ServerPlayer p && RoundDemo.blockManualSpectator(p))
                event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public void onMelee(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getEntity() instanceof ServerPlayer p && ObjectiveAction.busy(p)) event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public void onInteract(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.isCancelable() && event.getEntity() instanceof ServerPlayer actor && ObjectiveAction.busy(actor)) {
                event.setCanceled(true);
                return;
            }
            if(event instanceof net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock click
                    && click.getEntity() instanceof ServerPlayer player && RoundDemo.protectedAt(player,click.getPos()))
            {
                click.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
                // Adventure mode checks CanPlaceOn before dispatching Item.useOn.
                if(RoundDemo.participant(player) && !player.isSpectator() && !RoundDemo.halftime()
                        && !RoundDemo.paused() && click.getItemStack().getItem() instanceof io.github.scsowo.pixelstrike.demo.C4Item bomb) {
                    click.setCancellationResult(bomb.useOn(new net.minecraft.world.item.context.UseOnContext(
                            player,click.getHand(),click.getHitVec())));
                    click.setCanceled(true);
                    return;
                }
            }
            if (event.isCancelable() && event.getEntity() instanceof ServerPlayer p
                    && (RoundDemo.paused() || RoundDemo.halftime() || p.isSpectator())
                    && RoundDemo.participant(p)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onHeal(net.minecraftforge.event.entity.living.LivingHealEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getEntity() instanceof ServerPlayer p && RoundDemo.participant(p)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        try(var roomBinding=Rooms.bind(event.getPlayer())) {
            if(event.getPlayer() instanceof ServerPlayer p && RoundDemo.protectedAt(p,event.getPos())) event.setCanceled(true);
        }
    }
    @SubscribeEvent
    public void onPlace(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getEntity() instanceof ServerPlayer p && RoundDemo.protectedAt(p,event.getPos())) event.setCanceled(true);
        }
    }
    @SubscribeEvent
    public void onTravel(net.minecraftforge.event.entity.EntityTravelToDimensionEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(event.getEntity() instanceof ServerPlayer p && !Rooms.transferring(p)
                    && (RoundDemo.participant(p) || Rooms.watching(p) || Rooms.reserved(event.getDimension())))
                event.setCanceled(true);
        }
    }
    @SubscribeEvent
    public void onStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        Rooms.shutdown();
    }

    @SubscribeEvent
    public void onAttack(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (!RoundDemo.running()) return;
            if(RoundDemo.ffa()) {FfaMatch.attack(event);return;}
            if(event.getSource().getEntity() instanceof io.github.scsowo.pixelstrike.demo.Guards.Guard bot
                    && !bot.canHit(event.getEntity())) {event.setCanceled(true);return;}
            if(event.getEntity() instanceof ServerPlayer target && event.getSource().getEntity() instanceof ServerPlayer shooter
                    && RoundDemo.participant(target)!=RoundDemo.participant(shooter)) {
                event.setCanceled(true);
                return;
            }
            if ((event.getEntity() instanceof ServerPlayer victim && RoundDemo.isolated(victim))
                    || (event.getSource().getEntity() instanceof ServerPlayer source && RoundDemo.isolated(source)
                    && !(event.getSource() instanceof RoundUtility.Damage)))
                event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(FfaMatch.death(event)) return;
            if (event.getEntity() instanceof ServerPlayer player) {
                RoundLoot.snapshot(player);
                RoundDemo.deathView(player);
                RoundDemo.elimination(event.getSource().getEntity(),player);
                RoundDemo.leave(player);
            }
        }
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public void onDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if(FfaMatch.damage(event)) return;
            if(event.getEntity() instanceof io.github.scsowo.pixelstrike.demo.Guards.Guard bot)
                RoundDemo.recordBotDamage(bot,event.getSource(),event.getAmount());
            if (!(event.getEntity() instanceof ServerPlayer victim)) return;
            float amount=Math.min(event.getAmount(),victim.getHealth());
            RoundDemo.recordHit(victim,event.getSource(),amount);
            if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FALL))
                RoundDemo.fall(victim,amount);
            if (event.getSource().getEntity() instanceof ServerPlayer source)
                RoundDemo.damage(source,victim,amount);
        }
    }

    @SubscribeEvent
    public void onJump(net.minecraftforge.event.entity.living.LivingEvent.LivingJumpEvent event) {
        try(var roomBinding=Rooms.bind(event.getEntity())) {
            if (event.getEntity() instanceof ServerPlayer p && MatchMovement.countsJump(p)) RoundDemo.jump(p);
        }
    }

    @SubscribeEvent
    public void onStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        io.github.scsowo.pixelstrike.demo.BehaviorLog.shutdown();
        io.github.scsowo.pixelstrike.demo.MusicKit.clear();
        RadarPreviews.clear();
        DemoC4.reset();
        Rooms.reset();
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        try(var roomBinding=Rooms.bind(event.player)) {
            if(event.phase==TickEvent.Phase.END && event.player instanceof ServerPlayer player)
                ObjectiveAction.updatePose(player);
        }
    }

    private Rooms.Binding tickingLevel;

    @SubscribeEvent
    public void onLevelTick(TickEvent.LevelTickEvent event) {
        if(event.level.isClientSide()) return;
        if(event.phase==TickEvent.Phase.START) tickingLevel=Rooms.bindLevel(event.level);
        else if(tickingLevel!=null) {
            tickingLevel.close();
            tickingLevel=null;
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            GlassRound.tick();
            Rooms.tick(event.getServer());
            io.github.scsowo.pixelstrike.demo.MusicKit.tick();
            RadarPreviews.tick();
        }
    }
}
