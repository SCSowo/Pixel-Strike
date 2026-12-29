package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.*;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ClientMovement {
    private ClientMovement() {}
    private static final MovementRules.Jump jump=new MovementRules.Jump();
    private static LocalPlayer actor;
    private static int session,sequence,previous=-1;
    private static MovementRules rules=MovementRules.LEGACY;
    private static float lastYaw=Float.NaN;

    public static MovementRules rules() {return rules;}

    private static void resetInput() {
        jump.reset();
        lastYaw=Float.NaN;
    }

    static void accept(CompoundTag tag) {
        var p=Minecraft.getInstance().player;
        if(p==null || p.getId()!=tag.getInt("actor")) return;
        session=tag.getInt("token");
        rules=tag.getBoolean("airStrafe")?MovementRules.CURRENT:MovementRules.LEGACY;
        actor=session==0?null:p;
        sequence=0;
        previous=-1;
        resetInput();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        RifleCamera.clear();
        actor=null;
        resetInput();
    }

    @SubscribeEvent public static void respawn(ClientPlayerNetworkEvent.Clone event) {
        RifleCamera.clear();
        actor=null;
        resetInput();
    }

    @SubscribeEvent public static void opening(ScreenEvent.Opening event) {
        if(actor!=null) resetInput();
    }

    public static boolean active(Player p) {
        return p==actor && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && !ShopScreen.paused() && !MatchView.halftime();
    }

    private static void send(int buttons) {
        if(buttons==previous) return;
        previous=buttons;
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.MotionKeys(session,++sequence,buttons));
    }

    // LocalPlayer.serverAiStep copies the final input, after Forge, item slowdowns and auto-jump.
    public static void input(LocalPlayer p) {
        if(p!=actor) return;
        if(!active(p) || !MatchMovement.walking(p)) {
            resetInput();
            send(MovementGuard.RESET);
            return;
        }
        if(p.isSprinting()) p.setSprinting(false);
        var mc=Minecraft.getInstance();
        boolean enabled=mc.screen==null && mc.isWindowActive() && !ObjectiveView.locked();
        boolean down=mc.options.keyJump.isDown();
        boolean takeoff=false;
        if(!enabled) {
            resetInput();
            send(MovementGuard.RESET);
        } else {
            boolean moving=p.input.forwardImpulse!=0 || p.input.leftImpulse!=0;
            send((moving?MovementGuard.MOVING:0)|(down?MovementGuard.JUMP:0));
            if(!p.onGround() && (down || jump.buffered()) && p.getDeltaMovement().y<=0 && TeamStack.onHead(p))
                p.setOnGround(true);
            takeoff=jump.sample(down,p.onGround());
        }
        p.setJumping(takeoff);
    }

    public static boolean accelerate(LocalPlayer p,Vec3 input) {
        if(!active(p) || !MatchMovement.walking(p)) return false;
        var v=p.getDeltaMovement();
        if(p.isUsingItem() || ObjectiveView.locked()) {
            lastYaw=Float.NaN;
            // Return to vanilla's use-item motion with the normal ground drag, so the
            // last full running tick cannot carry a planter beyond the half-block leash.
            if(p.onGround() && v.horizontalDistanceSqr()>.01 && p.hurtTime==0)
                p.setDeltaMovement(v.x*.546,v.y,v.z*.546);
            return false;
        }
        float yaw=p.getYRot();
        float turn=Float.isFinite(lastYaw)?yaw-lastYaw:0;
        lastYaw=previous==MovementGuard.RESET?Float.NaN:yaw;
        p.setDeltaMovement(rules.step(v,previous==MovementGuard.RESET?Vec3.ZERO:input,yaw,turn,MatchMovement.limit(p,rules),
                p.onGround(),p.onGround() && v.y>0));
        return true;
    }
}
