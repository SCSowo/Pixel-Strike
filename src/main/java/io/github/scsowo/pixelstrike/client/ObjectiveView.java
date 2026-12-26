package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.Defuse;
import io.github.scsowo.pixelstrike.network.ObjectivePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RenderGuiEvent;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID, value=Dist.CLIENT)
public final class ObjectiveView {
    private static ObjectivePackets.Notice notice;
    private static ClientLevel noticeLevel,panelWorld;
    private static long expires;

    public static void show(ObjectivePackets.Notice next) {
        noticeLevel = Minecraft.getInstance().level;
        if (noticeLevel == null) return;
        notice = next;
        expires = noticeLevel.getGameTime() + next.duration();
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level==null || mc.player==null || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        ShopScreen.armor(g,mc);
        int x = g.guiWidth()/2;
        boolean planting=mc.player.getUseItem().getItem() instanceof io.github.scsowo.pixelstrike.demo.C4Item
                && mc.screen==null && !ShopScreen.paused();
        int plantTicks=io.github.scsowo.pixelstrike.demo.C4Item.PLANT_TICKS;
        int plantMs=Math.max(0,(int)Math.ceil((plantTicks-mc.player.getTicksUsingItem()-mc.getFrameTime())*50));
        boolean available=state!=null && level==mc.level && mc.screen==null
                && mc.player.isAlive() && !mc.player.isSpectator();
        boolean active=available && holding && confirmed && state.owner()==mc.player.getId();
        if (active) {
            float ticks=state.progress()+(ShopScreen.paused()?0:Math.max(0,level.getGameTime()-received
                    +mc.getFrameTime()-receivedPartial));
            int remaining=Math.max(1,(int)Math.ceil((state.duration()-ticks)*50.0));
            lastMs=ShopScreen.paused()?remaining:Math.min(lastMs,remaining);
        }
        boolean observed=WatchHud.focused(mc)!=null;
        int duration=planting?plantTicks:active?state.duration():0;
        int remaining=planting?plantMs:lastMs;
        if(observed && mc.screen==null) {
            duration=WatchHud.duration();
            planting=duration==plantTicks;
            remaining=WatchHud.remaining(mc);
        }
        boolean panel=DefusePanel.draw(g,mc.font,duration,remaining,
                (available || observed && state!=null && level==mc.level) && state.defused(),planting);
        boolean lowerNotice=false;
        if (active && notice!=null && notice.kind()==ObjectivePackets.Kind.OBJECTIVE) notice=null;
        if (notice!=null && noticeLevel==mc.level && mc.level.getGameTime()<expires) {
            lowerNotice=notice.kind()==ObjectivePackets.Kind.OBJECTIVE;
            if ((!panel || !lowerNotice) && !MatchView.held(mc) && !MatchView.forced())
                RoundBanner.draw(g,mc,notice,notice.duration()-(expires-mc.level.getGameTime())+mc.getFrameTime());
        } else {
            notice=null;
            noticeLevel=null;
        }
        if(mc.player.isSpectator()) return;
        if (available && !panel && !holding && !waitForRelease && aimed(mc)) {
            int y=g.guiHeight()/2+(lowerNotice ? 14 : 32);
            var hint = Component.literal("[").append(mc.options.keyUse.getTranslatedKeyMessage())
                    .append("] ").append(Component.translatable("pixelstrike.ui.hold"));
            int half=mc.font.width(hint)/2+5;
            g.fill(x-half,y-4,x+half,y+13,0xb0121821);
            g.drawCenteredString(mc.font,hint,x,y,0xffffff);
        } else if (!panel && !holding && !waitForRelease && !MatchView.held(mc)) {
            var item=RadarView.target(mc);
            if(item==null || !io.github.scsowo.pixelstrike.demo.RoundLoot.physical(item.getItem())) return;
            var key=mc.options.keyUse.getTranslatedKeyMessage().copy().withStyle(s->s.withColor(0x9cddff));
            var name=item.getItem().getHoverName().copy().withStyle(s->s.withColor(0xffdc84));
            var hint=io.github.scsowo.pixelstrike.demo.RoundLoot.gun(item.getItem())
                    ?Component.translatable("pixelstrike.hint.swap",key,name)
                    :Component.literal("[").append(key).append("] ").append(name);
            int y=g.guiHeight()/2+16;
            int half=Math.min(mc.font.width(hint)/2+5,x-2);
            g.fill(x-half,y-3,x+half,y+11,0xb0121821);
            g.drawCenteredString(mc.font,net.minecraft.locale.Language.getInstance().getVisualOrder(mc.font.substrByWidth(hint,2*half-8)),x,y,0xffffff);
        }
    }

    private static ObjectivePackets.State state;
    private static ClientLevel level;
    private static boolean holding, waitForRelease;
    private static long received,landed;
    private static float receivedPartial;
    private static int lastMs;
    private static int heartbeat;
    private static int capturedButton = -1;
    private static boolean confirmed;
    static ObjectivePackets.State objective() {
        return level==Minecraft.getInstance().level?state:null;
    }

    public static void accept(ObjectivePackets.State packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (state == null || level != mc.level || packet.generation() != state.generation()) {
            ObjectiveLight.clear();
            landed=mc.level.getGameTime();
            DefusePanel.reset();
            holding = false;
            capturedButton = -1;
            waitForRelease = mc.options.keyUse.isDown();
        }
        if (packet.ticks() <= 0 && !packet.defused()) { clear(); return; }
        if (packet.defused()) {
            ObjectiveLight.clear();
            holding = confirmed = false;
            capturedButton = -1;
            waitForRelease = false;
        }
        receivedPartial = mc.getFrameTime();
        level = mc.level;
        received = level.getGameTime();
        state = packet;
        if (holding && mc.player != null && packet.owner() == mc.player.getId()) confirmed = true;
        if (holding && mc.player != null && packet.owner() != mc.player.getId()
                && (confirmed || packet.owner()!=-1 || heartbeat>15)) {
            holding = false;
            waitForRelease = true;
        }
    }

    private static void clear() {
        ObjectiveLight.clear();
        state = null;
        level = null;
        capturedButton = -1;
        holding = false;
    }

    private static boolean aimed(Minecraft mc) {
        if (!state.eligible() || state.owner()!=-1 || mc.player.isPassenger()) return false;
        var eye = mc.player.getEyePosition();
        var box = Defuse.bounds(state.center());
        if (eye.distanceToSqr(Defuse.modelCenter(state.center())) > 4.5*4.5) return false;
        if (box.contains(eye)) return true;
        var hit = box.clip(eye,eye.add(mc.player.getLookAngle().scale(4.5)));
        return hit.isPresent() && (mc.hitResult == null || mc.hitResult.getType()==HitResult.Type.MISS
                || eye.distanceToSqr(mc.hitResult.getLocation()) + 0.001 >= eye.distanceToSqr(hit.get()));
    }

    static boolean locked() {
        var mc=Minecraft.getInstance();
        return mc.player!=null && !mc.player.isSpectator() && (holding ||
                mc.player.getUseItem().getItem() instanceof io.github.scsowo.pixelstrike.demo.C4Item);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent e) {
        if(locked()) e.setCanceled(true);
    }

    private static void press() {
        var player=Minecraft.getInstance().player;
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(),player.getXRot(),player.onGround()));
        holding = true;
        confirmed = false;
        lastMs = Integer.MAX_VALUE;
        heartbeat = 0;
        ObjectivePackets.send(state.generation(), ObjectivePackets.PRESS);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (ShopScreen.paused() || MatchView.halftime()) { event.setCanceled(true); return; }
        if(locked() && (event.isAttack() || event.isPickBlock())) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (ThrowInput.aiming()) return;
        if (!holding && event.isUseItem() && !(state!=null && level==mc.level && mc.player!=null && aimed(mc))
                && RadarView.take(mc)) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (state==null || level!=mc.level || mc.player==null || mc.player.isSpectator()) return;
        if (ShopScreen.paused() || MatchView.halftime()) { event.setCanceled(true); return; }
        if (!holding && event.isUseItem() && !waitForRelease && aimed(mc)) {
            press();
        }
        if ((holding && (event.isUseItem() || event.isAttack())) || (waitForRelease && event.isUseItem())) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    private static void release() {
        if (holding && state!=null) ObjectivePackets.send(state.generation(), ObjectivePackets.RELEASE);
        holding = false;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mouse(InputEvent.MouseButton.Pre event) {
        var mc = Minecraft.getInstance();
        if(event.getAction()==1 && locked() && mc.options.keyAttack.matchesMouse(event.getButton())) {
            event.setCanceled(true);
            return;
        }
        if (event.getAction()==1 && ThrowInput.aiming()) return;
        if (event.getAction()==1 && !holding && mc.options.keyUse.matchesMouse(event.getButton())
                && !(state!=null && level==mc.level && mc.player!=null && aimed(mc)) && RadarView.take(mc)) {
            event.setCanceled(true);
            return;
        }
        if (event.getAction()==0 && (capturedButton==event.getButton() || mc.options.keyUse.matchesMouse(event.getButton()))) {
            release();
            capturedButton = -1;
            waitForRelease = false;
        } else if (event.getAction()==1 && state!=null && level==mc.level && mc.screen==null
                && mc.player!=null && mc.player.isAlive() && !mc.player.isSpectator()
                && mc.options.keyUse.matchesMouse(event.getButton()) && !holding && !waitForRelease && aimed(mc)) {
            // Capture the initial click before other item actions. Subsequent ticks only poll the button.
            capturedButton = event.getButton();
            press();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (panelWorld!=Minecraft.getInstance().level) {
            panelWorld=Minecraft.getInstance().level;
            DefusePanel.reset();
        }
        if (noticeLevel != Minecraft.getInstance().level) {
            noticeLevel = null;
            notice = null;
        }
        if (state == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level || mc.player == null || level.getGameTime()-received > 40) {
            clear();
            return;
        }
        if (state.defused()) return;
        ObjectiveLight.tick(level,Defuse.modelCenter(state.center()));
        boolean down = capturedButton < 0 ? mc.options.keyUse.isDown()
                : org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),capturedButton)==1;
        if (!down) capturedButton = -1;
        if (!down || mc.screen!=null || !mc.isWindowActive() || !mc.player.isAlive() || mc.player.isSpectator()) {
            release();
            waitForRelease = down;
        } else if (holding && ++heartbeat%3 == 0) {
            ObjectivePackets.send(state.generation(),ObjectivePackets.HOLD);
        }
    }

    @SubscribeEvent
    public static void move(MovementInputUpdateEvent e) {
        if (ShopScreen.paused() || MatchView.halftime()) {
            e.getInput().forwardImpulse=e.getInput().leftImpulse=0;
            e.getInput().jumping=false;
            return;
        }
        boolean defusing=holding && confirmed && state!=null && state.owner()==e.getEntity().getId();
        if(defusing || e.getEntity().getUseItem().getItem() instanceof io.github.scsowo.pixelstrike.demo.C4Item) {
            // Only the input for this tick is changed. The player's key and toggle state stay intact.
            e.getInput().shiftKeyDown=true;
            e.getInput().jumping=false;
            e.getEntity().setSprinting(false);
        }
        if (defusing) {
            // Keep the movement attribute intact: vanilla uses it for dynamic FOV.
            e.getInput().forwardImpulse *= 0.05f;
            e.getInput().leftImpulse *= 0.05f;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (state==null || mc.level!=level) return;
        boolean composite=event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (composite || event.getStage()==RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            if (state.defused() || composite!=ObjectiveLight.shaders()) return;
            var delta=Defuse.modelCenter(state.center()).subtract(event.getCamera().getPosition());
            if (delta.lengthSqr()<48*48) {
                var pose=event.getPoseStack();
                pose.pushPose();
                try {
                    pose.translate(delta.x,delta.y,delta.z);
                    float left=ShopScreen.paused()?state.ticks():Math.max(0,state.ticks()-(level.getGameTime()-received)-event.getPartialTick());
                    ObjectiveLight.draw(pose.last().pose(),left,composite);
                } finally { pose.popPose(); }
            }
            return;
        }
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
        var relative = Defuse.modelCenter(state.center()).subtract(event.getCamera().getPosition());
        if (relative.lengthSqr()>128*128) return;
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource out = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(relative.x,relative.y,relative.z);
        ObjectiveDisplay.draw(pose,out,state.defused(),mc.level.getGameTime()-landed+event.getPartialTick(),event.getPartialTick());
        out.endBatch();
        pose.popPose();
    }
}
