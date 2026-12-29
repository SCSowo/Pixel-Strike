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

/** Show the saved zone until the first wand hit, then preview the second corner. */
@Mod.EventBusSubscriber(modid=PixelStrike.MOD_ID,value=Dist.CLIENT)
public final class ZonePreview {
    private static ManagementScreen editor;
    private static ClientLevel world;
    private static int age;
    private static boolean quick;

    static boolean accept(Minecraft mc,CompoundTag n) {
        String msg=n.getString("msg");
        if(msg.equals("zoneWalk")) {
            if(mc.screen instanceof ManagementScreen menu && menu.page==RoomPage.MAP && menu.slot==n.getInt("slot")
                    && n.getBoolean("editSpawns") && n.contains("corner")) {
                n.putString("msg","");
                menu.n=n;
                walk(menu);
            }
            return true;
        }
        if(editor!=null && world==mc.level && msg.equals("saved") && n.getBoolean("editSpawns")
                && n.getInt("slot")==editor.slot && mc.screen==null) {
            editor.n=n;
            editor.pointsChanged("saved");
            if(mc.player!=null) mc.player.displayClientMessage(ArenaScreen.tr("saved"),true);
            return true;
        }
        if(editor!=null && msg.equals("poll")) {
            if(!n.getBoolean("editSpawns") || n.getInt("slot")!=editor.slot || (n.contains("corner") && !Arena.KEYS[editor.selectedZone()].equals(n.getString("cornerKey")))) clear();
            else editor.refresh(n);
            return mc.screen==null;
        }
        return false;
    }

    static void quick(ManagementScreen menu) {
        walk(menu);
        quick=true;
    }

    static void walk(ManagementScreen menu) {
        quick=false;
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
        else mc.options.keyUse.setDown(false);
        if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || Arena.wandPoint(mc.player)==null) return;
        if(points!=null) {
            if(e.isUseItem()) points.addWithWand(mc);
            return;
        }
        var menu=editor;
        String key=Arena.KEYS[menu.selectedZone()];
        if(quick) {
            if(e.isUseItem()) menu.request("wandQuick",key);
        } else if(e.isAttack()) menu.request("wandFirst",key);
        else if(menu.n.contains("corner")) menu.request("wandFinish",key);
    }

    private static int[] box(Minecraft mc) {
        if(editor==null || world!=mc.level || mc.player==null || mc.options.hideGui || mc.screen!=null) return null;
        var pointed=Arena.wandPoint(mc.player);
        if(quick && pointed!=null) return Arena.zone(pointed.offset(-3,-1,-3),pointed.offset(3,3,3));
        if(!editor.n.contains("corner")) return editor.n.getIntArray(Arena.KEYS[editor.selectedZone()]);
        return Arena.zone(BlockPos.of(editor.n.getLong("corner")),pointed==null?mc.player.blockPosition():pointed);
    }

    private static int color(int[] q) {
        return Arena.valid(q,editor.selectedZone()==4)?ZoneMap.color(editor.selectedZone()):0xffff5353;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        int[] q=box(mc);
        if(q==null || q.length!=6) return;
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
        if(editor.n.contains("corner"))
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
        String dims=q.length==6?ZoneMap.dims(q):"";
        int ink=q.length==6?color(q):ZoneMap.color(editor.selectedZone());
        var action=quick || editor.n.contains("corner")?mc.options.keyUse:mc.options.keyAttack;
        String hint=mc.player.getMainHandItem().is(net.minecraft.world.item.Items.STICK)?
                action.getTranslatedKeyMessage().getString()+(quick?"":editor.n.contains("corner")?"  2":"  1"):
                net.minecraft.world.item.Items.STICK.getDescription().getString();
        int w=mc.font.width(label)+mc.font.width(dims)+mc.font.width(hint)+mc.font.width(key)+58;
        int x=(g.guiWidth()-w)/2;
        g.fill(x,9,x+w,33,0xee101624);
        g.fill(x,9,x+2,33,ink);
        g.drawString(mc.font,label,x+8,17,ink,false);
        int left=x+mc.font.width(label)+17;
        g.drawString(mc.font,hint,left,17,ACCENT,false);
        g.drawString(mc.font,dims,left+mc.font.width(hint)+9,17,WHITE,false);
        g.fill(x+w-mc.font.width(key)-18,13,x+w-6,29,ACCENT);
        g.drawString(mc.font,key,x+w-mc.font.width(key)-12,17,0xff131c30,false);
    }
}
