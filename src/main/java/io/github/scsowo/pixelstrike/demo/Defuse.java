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
    static final class State {
        int generation;
        boolean defused;
        final HoldClock clock = new HoldClock();
        ServerPlayer owner;
        ServerLevel level;
    }
    private static final RoomScope.Local<State> LOCAL=new RoomScope.Local<>(State::new);
    static State state() {return LOCAL.get();}

    private static int nextGeneration;

    static void begin(ServerLevel world) {
        state().generation=++nextGeneration;
        state().level = world;
        sync();
    }

    public static final float SIZE = 0.5f;

    // Original item_display sits 0.35 blocks above the floor. Keep the game origin unchanged.
    public static Vec3 modelCenter(Vec3 center) { return center.add(0,(SIZE-1)*.5,0); }

    public static AABB bounds(Vec3 center) {
        return AABB.ofSize(modelCenter(center),SIZE,SIZE,SIZE).inflate(0.08);
    }

    private static boolean valid(ServerPlayer player) {
        return player.serverLevel() == state().level && player.isAlive() && !player.isRemoved()
                && !player.isSpectator() && !player.isPassenger() && RoundDemo.canDefuse(player)
                && player.getEyePosition().distanceToSqr(modelCenter(DemoC4.center())) <= BotTactics.DEFUSE_REACH*BotTactics.DEFUSE_REACH;
    }

    private static boolean aimed(ServerPlayer player) {
        var eye = player.getEyePosition();
        var box = bounds(DemoC4.center());
        if (box.contains(eye)) return true;
        var hit = box.clip(eye,eye.add(player.getLookAngle().scale(BotTactics.DEFUSE_REACH)));
        if (hit.isEmpty()) return false;
        return state().level.clip(new ClipContext(eye,hit.get(),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,player)).getType() == HitResult.Type.MISS;
    }

    public static void input(ServerPlayer player, ObjectivePackets.Input message) {
        var roomState=state();
        if (roomState.level == null || !DemoC4.isActive() || roomState.generation != message.generation()) return;
        if (roomState.owner == player) {
            if (message.action() == ObjectivePackets.RELEASE) { release(); sync(); }
            else if (message.action() == ObjectivePackets.HOLD) roomState.clock.heartbeat();
            return;
        }
        if (message.action() != ObjectivePackets.PRESS || player.isUsingItem() || roomState.owner != null || !valid(player) || !aimed(player)) return;
        roomState.owner = player;
        RoundDemo.attempt(player);
        roomState.clock.start(player.getOffhandItem().is(Items.SHEARS)
                || player.getInventory().items.stream().anyMatch(stack -> stack.is(Items.SHEARS)));
        ObjectiveAction.start(player);
        C4Sound.defuse(roomState.level);
        player.setSprinting(false);
        sync();
    }

    static ObjectiveAction action(ServerPlayer p) {
        return working(p)?new ObjectiveAction(state().clock.duration(),state().clock.progress()):null;
    }

    static boolean working(ServerPlayer p) { return state().owner==p && state().clock.active(); }
    static boolean humanWorking() {return state().owner!=null && state().clock.active() && valid(state().owner);}
    static boolean humanCanFinish(int ticks) {
        return humanWorking() && ticks>state().clock.duration()-state().clock.progress();
    }

    private static void release() {
        state().owner = null;
        state().clock.release();
    }

    public static void leave(ServerPlayer player) {
        if (state().owner == player) { release(); sync(); }
    }

    static boolean tick() {
        var roomState=state();
        if(Guards.defuse(roomState.owner==null)) return true;
        if (roomState.owner != null) {
            boolean done = roomState.clock.tick(valid(roomState.owner));
            if (!roomState.clock.active()) {
                if (done) RoundDemo.defuser(roomState.owner);
                release();
                if (!done) sync();
                return done;
            }
            roomState.owner.setSprinting(false);
        }
        if (DemoC4.ticksLeft() % 10 == 0) sync();
        return false;
    }

    static void finish() {
        release();
        state().defused = true;
        broadcast(0);
    }

    static boolean hasModel() {return state().defused && state().level!=null;}
    static void refreshModel() {
        if (state().defused && state().level.getGameTime()%20==0) broadcast(0);
    }

    public static void clearModel() {
        if (state().defused) end();
    }

    static void end() {
        state().defused = false;
        release();
        if (state().level != null) {
            broadcast(0);
            state().level = null;
        }
    }

    static int generation() {return state().generation;}
    static void sync() { broadcast(DemoC4.ticksLeft()); }

    private static void broadcast(int ticks) {
        var roomState=state();
        if (roomState.level == null) return;
        for (ServerPlayer p : roomState.level.players()) {
            PixelStrikeNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                    new ObjectivePackets.State(roomState.generation,DemoC4.center(),ticks,
                            roomState.owner == null ? -1 : roomState.owner.getId(), roomState.clock.progress(), roomState.clock.duration(),
                            !roomState.defused && RoundDemo.canDefuse(p),roomState.defused));
        }
    }
}
