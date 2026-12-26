package io.github.scsowo.pixelstrike.demo;

import io.github.scsowo.pixelstrike.network.ObjectivePackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;



public final class Defuse {
    private static boolean defused;
    private static final HoldClock clock = new HoldClock();
    private static int generation;
    private static ServerPlayer owner;
    private static ServerLevel level;

    static void begin(ServerLevel world) {
        generation++;
        level = world;
        sync();
    }

    public static final float SIZE = 0.5f;

    // Original item_display sits 0.35 blocks above the floor. Keep the game origin unchanged.
    public static Vec3 modelCenter(Vec3 center) { return center.add(0,(SIZE-1)*.5,0); }

    public static AABB bounds(Vec3 center) {
        return AABB.ofSize(modelCenter(center),SIZE,SIZE,SIZE).inflate(0.08);
    }

    private static boolean valid(ServerPlayer player) {
        return player.serverLevel() == level && player.isAlive() && !player.isRemoved()
                && !player.isSpectator() && !player.isPassenger() && RoundDemo.canDefuse(player)
                && player.getEyePosition().distanceToSqr(modelCenter(DemoC4.center())) <= BotTactics.DEFUSE_REACH*BotTactics.DEFUSE_REACH;
    }

    private static boolean aimed(ServerPlayer player) {
        var eye = player.getEyePosition();
        var box = bounds(DemoC4.center());
        if (box.contains(eye)) return true;
        var hit = box.clip(eye,eye.add(player.getLookAngle().scale(BotTactics.DEFUSE_REACH)));
        if (hit.isEmpty()) return false;
        return level.clip(new ClipContext(eye,hit.get(),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,player)).getType() == HitResult.Type.MISS;
    }

    public static void input(ServerPlayer player, ObjectivePackets.Input message) {
        if (level == null || !DemoC4.isActive() || generation != message.generation()) return;
        if (owner == player) {
            if (message.action() == ObjectivePackets.RELEASE) { release(); sync(); }
            else if (message.action() == ObjectivePackets.HOLD) clock.heartbeat();
            return;
        }
        if (message.action() != ObjectivePackets.PRESS || player.isUsingItem() || owner != null || !valid(player) || !aimed(player)) return;
        owner = player;
        RoundDemo.attempt(player);
        clock.start(player.getOffhandItem().is(Items.SHEARS)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(Items.SHEARS)));
        ObjectiveAction.start(player);
        C4Sound.defuse(level);
        player.setSprinting(false);
        sync();
    }

    static ObjectiveAction action(ServerPlayer p) {
        return working(p)?new ObjectiveAction(clock.duration(),clock.progress()):null;
    }

    static boolean working(ServerPlayer p) { return owner==p && clock.active(); }
    static boolean humanWorking() {return owner!=null && clock.active() && valid(owner);}
    static boolean humanCanFinish(int ticks) {
        return humanWorking() && ticks>clock.duration()-clock.progress();
    }

    private static void release() {
        owner = null;
        clock.release();
    }

    public static void leave(ServerPlayer player) {
        if (owner == player) { release(); sync(); }
    }

    static boolean tick() {
        if(Guards.defuse(owner==null)) return true;
        if (owner != null) {
            boolean done = clock.tick(valid(owner));
            if (!clock.active()) {
                if (done) RoundDemo.defuser(owner);
                release();
                if (!done) sync();
                return done;
            }
            owner.setSprinting(false);
        }
        if (DemoC4.ticksLeft() % 10 == 0) sync();
        return false;
    }

    static void finish() {
        release();
        defused = true;
        broadcast(0);
    }

    static boolean hasModel() {return defused && level!=null;}
    static void refreshModel() {
        if (defused && level.getGameTime()%20==0) broadcast(0);
    }

    public static void clearModel() {
        if (defused) end();
    }

    static void end() {
        defused = false;
        release();
        if (level != null) {
            broadcast(0);
            level = null;
        }
    }

    static int generation() {return generation;}
    static void sync() { broadcast(DemoC4.ticksLeft()); }

    private static void broadcast(int ticks) {
        if (level == null) return;
        for (ServerPlayer p : level.players()) {
            PixelStrikeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                    new ObjectivePackets.State(generation,DemoC4.center(),ticks,
                            owner == null ? -1 : owner.getId(), clock.progress(), clock.duration(),
                            !defused && RoundDemo.canDefuse(p),defused));
        }
    }
}
