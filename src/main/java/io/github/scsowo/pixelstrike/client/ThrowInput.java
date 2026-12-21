package io.github.scsowo.pixelstrike.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.ThrowPower;
import io.github.scsowo.pixelstrike.demo.UtilityItem;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ThrowInput implements IClientItemExtensions {
    public static final ThrowInput INSTANCE=new ThrowInput();
    private static Gesture gesture;
    private static ItemStack held;
    private static int slot,slotAtStart;
    private static boolean downLastTick;
    private static final int GUIDE_DELAY=40;
    private static int guideTicks,guideSlot;
    private static ItemStack guideStack;

    private ThrowInput() {}

    // Key events preserve taps shorter than a tick. Poll both bindings for holds and releases.
    static final class Gesture {
        private static final int RELEASE_GRACE=2;
        private boolean attackClick,useClick;
        private int singleTicks;
        private ThrowPower power;

        void click(boolean attack) {
            if(attack) attackClick=true;
            else useClick=true;
        }

        ThrowPower tick(boolean attack,boolean use) {
            boolean left=attack || attackClick, right=use || useClick;
            attackClick=useClick=false;
            if(left && right) {
                power=ThrowPower.MEDIUM;
                singleTicks=0;
            } else if(left || right) {
                if(power!=ThrowPower.MEDIUM || ++singleTicks>RELEASE_GRACE)
                    power=left?ThrowPower.HIGH:ThrowPower.LOW;
            }
            if(attack || use) return null;
            var released=power;
            power=null;
            return released;
        }
    }

    static boolean aiming() { return gesture!=null; }

    static ThrowPower guidePower(Minecraft mc) {
        if(guideTicks<GUIDE_DELAY || !ready(mc) || mc.player.getInventory().selected!=guideSlot
                || mc.player.getMainHandItem()!=guideStack || mc.getCameraEntity()!=mc.player
                || mc.options.hideGui || ShopScreen.paused()) return null;
        return gesture==null || gesture.power==null?ThrowPower.HIGH:gesture.power;
    }

    private static void updateGuide(Minecraft mc) {
        var p=mc.player;
        if(p==null || !(p.getMainHandItem().getItem() instanceof UtilityItem) || !ready(mc)
                || ShopScreen.paused() || mc.getCameraEntity()!=p) {
            resetGuide();
            return;
        }
        if(guideStack!=p.getMainHandItem() || guideSlot!=p.getInventory().selected) {
            guideStack=p.getMainHandItem();
            guideSlot=p.getInventory().selected;
            guideTicks=0;
        }
        if(guideTicks<GUIDE_DELAY) guideTicks++;
    }

    private static void resetGuide() {
        guideStack=null;
        guideTicks=0;
    }

    private static void cancel() {
        if(!aiming()) return;
        // Don't carry a held use/attack into the item selected to cancel this throw.
        var options=Minecraft.getInstance().options;
        options.keyAttack.setDown(false);
        options.keyUse.setDown(false);
        gesture=null;
        held=null;
    }

    private static boolean ready(Minecraft mc) {
        var p=mc.player;
        return p!=null && p.isAlive() && !p.isSpectator() && !p.isUsingItem()
                && mc.screen==null && mc.isWindowActive() && ShopScreen.canThrow()
                && !p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem());
    }

    // ObjectiveView gets first refusal on a fresh right click on the C4 or a ground weapon.
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void interact(InputEvent.InteractionKeyMappingTriggered e) {
        if(!e.isAttack() && !e.isUseItem()) return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if(!aiming() && (p==null || p.isSpectator() || !ShopScreen.enrolled()
                || !(p.getMainHandItem().getItem() instanceof UtilityItem))) return;
        e.setSwingHand(false);
        e.setCanceled(true);
        if(!aiming()) {
            if(downLastTick || !ready(mc)) return;
            held=p.getMainHandItem();
            slot=p.getInventory().selected;
            gesture=new Gesture();
        }
        gesture.click(e.isAttack());
    }

    @SubscribeEvent public static void screen(ScreenEvent.Opening e) { resetGuide();cancel(); }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc=Minecraft.getInstance();
        if(e.phase==TickEvent.Phase.START) {
            slotAtStart=mc.player==null?-1:mc.player.getInventory().selected;
            return;
        }
        boolean attack=mc.options.keyAttack.isDown(),use=mc.options.keyUse.isDown();
        downLastTick=attack || use;
        updateGuide(mc);
        if(!aiming()) return;
        if(!ready(mc) || mc.player.getInventory().selected!=slot || mc.player.getMainHandItem()!=held
                || !(held.getItem() instanceof UtilityItem item)) {
            cancel();
            return;
        }
        var power=gesture.tick(attack,use);
        if(power==null) return;
        // Vanilla syncs the held slot before handling number keys. A tap can finish in that same tick.
        if(slot!=slotAtStart) mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
        // LocalPlayer has already sent the movement/rotation for the release tick.
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("throw",slot,item.request(power)));
        resetGuide();
        cancel();
    }

    @Override public boolean applyForgeHandTransform(PoseStack pose,LocalPlayer player,HumanoidArm arm,
            ItemStack stack,float partialTick,float equip,float swing) {
        if(aiming() && gesture.power!=null && arm==player.getMainArm() && stack==held)
            pose.translate(arm==HumanoidArm.RIGHT?.06:-.06,.30*gesture.power.strength-.14,.12);
        return false;
    }
}
