package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.Arena;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** While walking, the first corner comes from the server. The other follows the player's feet. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ZonePreview {
    private static ManagementScreen editor;
    private static ClientLevel world;
    private static int age;

    static boolean accept(Minecraft mc,CompoundTag n) {
        String msg=n.getString("msg");
        if(msg.equals("zoneWalk")) {
            if(mc.screen instanceof ManagementScreen menu && menu.mapSettings && menu.slot==n.getInt("slot")
                    && n.getBoolean("editSpawns") && n.contains("corner")) {
                n.putString("msg","");
                menu.n=n;
                walk(menu);
            }
            return true;
        }
        if(editor!=null && msg.equals("poll")) {
            if(!n.getBoolean("editSpawns") || n.getInt("slot")!=editor.slot || !n.contains("corner")) clear();
            else editor.refresh(n);
            return mc.screen==null;
        }
        return false;
    }

    static void walk(ManagementScreen menu) {
        var mc=Minecraft.getInstance();
        editor=menu;
        world=mc.level;
        age=0;
        mc.setScreen(null);
    }

    private static void clear() {editor=null;world=null;}

    static void tick(Minecraft mc) {
        if(editor==null) return;
        if(world!=mc.level || mc.player==null || !mc.player.hasPermissions(2) || ShopScreen.enrolled()
                || mc.screen instanceof MenuPage) clear();
        else if(++age%20==0) editor.request("poll","");
    }

    static boolean resume(Minecraft mc) {
        if(editor==null || world!=mc.level) return false;
        var menu=editor;
        clear();
        mc.setScreen(menu);
        return true;
    }

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void wand(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered e) {
        var mc=Minecraft.getInstance();
        if(mc.screen!=null || mc.player==null || !mc.player.hasPermissions(2) || ShopScreen.enrolled()
                || !mc.player.getMainHandItem().is(net.minecraft.world.item.Items.STICK)
                || !(e.isAttack() || e.isUseItem())) return;
        var points=SpawnPanel.preview(mc);
        if(points==null && (editor==null || world!=mc.level)) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if(e.isAttack()) mc.options.keyAttack.setDown(false);
        if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || Arena.wandPoint(mc.player)==null) return;
        if(points!=null) {
            if(e.isUseItem()) points.addWithWand(mc);
            return;
        }
        var menu=editor;
        String key=Arena.KEYS[menu.selectedZone()];
        if(e.isAttack()) menu.request("wandFirst",key);
        else if(resume(mc)) menu.request("wandFinish",key);
    }

    private static int[] box(Minecraft mc) {
        if(editor==null || world!=mc.level || mc.player==null || mc.options.hideGui || mc.screen!=null) return null;
        var pointed=Arena.wandPoint(mc.player);
        return Arena.zone(BlockPos.of(editor.n.getLong("corner")),pointed==null?mc.player.blockPosition():pointed);
    }

    private static int color(int[] q) {
        return Arena.valid(q,editor.selectedZone()==4)?ZoneMap.color(editor.selectedZone()):0xffff5353;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        int[] q=box(mc);
        if(q==null) return;
        var eye=e.getCamera().getPosition();
        var stack=e.getPoseStack();
        var source=mc.renderBuffers().bufferSource();
        var lines=source.getBuffer(RenderType.lines());
        stack.pushPose();
        stack.translate(-eye.x,-eye.y,-eye.z);
        int ink=color(q);
        var volume=new AABB(q[0],q[2],q[4],q[1]+1,q[3]+1,q[5]+1);
        LevelRenderer.renderLineBox(stack,lines,volume.inflate(.006),
                (ink>>16&255)/255f,(ink>>8&255)/255f,(ink&255)/255f,1f);
        LevelRenderer.renderLineBox(stack,lines,new AABB(BlockPos.of(editor.n.getLong("corner"))).deflate(.04),1,1,1,1);
        stack.popPose();
        source.endBatch(RenderType.lines());
    }

    @SubscribeEvent public static void hint(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        int[] q=box(mc);
        if(q==null) return;
        var g=e.getGuiGraphics();
        var key=ArenaKeys.MENU.getTranslatedKeyMessage();
        String label=ArenaScreen.tr(Arena.KEYS[editor.selectedZone()]).getString();
        String dims=ZoneMap.dims(q);
        int w=mc.font.width(label)+mc.font.width(dims)+mc.font.width(key)+92;
        int x=(g.guiWidth()-w)/2;
        g.fill(x,9,x+w,33,0xee101624);
        g.fill(x,9,x+2,33,color(q));
        g.drawString(mc.font,label,x+8,17,color(q),false);
        int left=x+mc.font.width(label)+17;
        g.drawString(mc.font,"1  >  2",left,17,ACCENT,false);
        g.drawString(mc.font,dims,left+44,17,WHITE,false);
        g.fill(x+w-mc.font.width(key)-18,13,x+w-6,29,ACCENT);
        g.drawString(mc.font,key,x+w-mc.font.width(key)-12,17,0xff131c30,false);
    }
}
