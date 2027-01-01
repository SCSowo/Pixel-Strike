package io.github.scsowo.pixelstrike.client;

import java.util.*;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraftforge.client.event.RenderNameTagEvent;

/** Extra feedback for deathmatch only. All durations come from the server in ticks. */
final class FfaHud {
    private static final ItemStack SHIELD=new ItemStack(Items.SHIELD);
    private static final Map<UUID,Integer> deaths=new HashMap<>();
    private static Component toast;
    private static long until;

    static void clear() {deaths.clear();toast=null;until=0;}
    static boolean frag(CompoundTag tag,long now) {
        UUID victim=tag.getUUID("victimId");
        int count=tag.getInt("ffaDeath");
        if(deaths.getOrDefault(victim,0)>=count) return false;
        deaths.put(victim,count);
        var self=Minecraft.getInstance().player;
        if(self==null || !tag.hasUUID("killerId") || !self.getUUID().equals(tag.getUUID("killerId"))) return true;
        int streak=tag.getInt("ffaStreak"),ended=tag.getInt("ffaEnded");
        var labels=new ArrayList<Component>();
        if(streak>=2) labels.add(Component.translatableWithFallback("pixelstrike.ffa.streak","%s 连杀",streak));
        if(tag.getBoolean("ffaRevenge")) labels.add(Component.translatableWithFallback("pixelstrike.ffa.revenge","复仇"));
        if(ended>=3) labels.add(Component.translatableWithFallback("pixelstrike.ffa.ended","终结 %s 连杀",ended));
        if(!labels.isEmpty()) {
            var line=Component.empty();
            for(var label:labels) {
                if(!line.getSiblings().isEmpty()) line.append("  ·  ");
                line.append(label);
            }
            toast=line;
            until=now+1750;
        }
        return true;
    }

    static void status(GuiGraphics g,Minecraft mc,CompoundTag info,long elapsed) {
        if(info.contains("ffaRespawn")) return;
        int left=info.getInt("ffaShield")-(int)elapsed;
        int rotation=info.getInt("ffaRotate")-(int)elapsed;
        if(left>0) {
            int total=Math.max(left,info.getInt("ffaShieldTotal"));
            g.fill(-162,23,-162+324*left/total,26,UiStyle.CT);
            g.renderItem(SHIELD,54,5);
        }
        boolean award=toast!=null && net.minecraft.Util.getMillis()<until;
        if(!award && rotation<=0) return;
        var line=Component.empty();
        if(award) line.append(toast);
        if(rotation>0) {
            String key=info.getString("ffaNext");
            String gun=key.substring(key.indexOf(':')+1).replace('_',' ').toUpperCase(Locale.ROOT);
            if(award) line.append("   ");
            line.append(Component.translatableWithFallback("pixelstrike.ffa.next","%s 秒后  →  %s",(rotation+19)/20,gun));
        }
        String text=mc.font.plainSubstrByWidth(line.getString(),264);
        int half=mc.font.width(text)/2+6;
        g.fill(-half,27,half,41,0xdc101621);
        g.drawCenteredString(mc.font,text,0,30,award?UiStyle.T:UiStyle.CT);
    }

    /** Only the victim receives these numbers. Avoid the crosshair and the kill feed. */
    static void recap(GuiGraphics g,Minecraft mc,CompoundTag info,MatchBoard.Row killer,float elapsed) {
        float left=info.getInt("ffaRespawn")-elapsed;
        int total=info.getInt("ffaRespawnTotal");
        if(left<=0 || total<=0) return;
        int x=g.guiWidth()/2,y=g.guiHeight()/2+18;
        var font=mc.font;
        if(killer!=null) {
            g.fill(x-112,y,x+112,y+36,0xef101521);
            MatchView.face(g,mc,killer.id(),x-104,y+7,22);
            g.drawString(font,Component.translatable("pixelstrike.report.death"),x-75,y+7,UiStyle.MUTED,false);
            g.drawString(font,font.plainSubstrByWidth(killer.name(),82),x-75,y+20,UiStyle.WHITE,false);
            g.fill(x+14,y+6,x+15,y+30,0xff353d51);
            g.drawCenteredString(font,Component.translatable("pixelstrike.report.given"),x+40,y+7,UiStyle.CT);
            g.drawCenteredString(font,""+info.getInt("ffaGiven"),x+40,y+20,UiStyle.WHITE);
            g.drawCenteredString(font,Component.translatable("pixelstrike.report.taken"),x+86,y+7,UiStyle.T);
            g.drawCenteredString(font,""+info.getInt("ffaTaken"),x+86,y+20,UiStyle.WHITE);
            y+=36;
        }
        g.fill(x-112,y,x+112,y+2,0xe4212537);
        g.fill(x-112,y,x-112+Math.round(224*Math.min(1,left/total)),y+2,UiStyle.ACCENT);
    }

    /** The normal world depth test and a line-of-sight check keep the icon out of cover. */
    static void marker(RenderNameTagEvent event,LivingEntity target,CompoundTag info,long elapsed) {
        var mc=Minecraft.getInstance();
        if(mc.options.hideGui || mc.player==null || target==mc.getCameraEntity() || !target.isAlive()
                || target.isInvisibleTo(mc.player) || target.distanceToSqr(mc.player)>48*48
                || info.getCompound("ffaShields").getByte(target.getStringUUID())<=elapsed
                || !mc.player.hasLineOfSight(target)) return;
        var pose=event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(0,target.getBbHeight()+.32,0);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.scale(.43f,.43f,.43f);
            mc.getItemRenderer().renderStatic(SHIELD,ItemDisplayContext.GUI,LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,pose,event.getMultiBufferSource(),mc.level,0);
        } finally {pose.popPose();}
    }
}
