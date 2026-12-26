package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.ObjectivePackets.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Short-lived notices leave the centre reticle and the boss bar clear. */
final class RoundBanner {
    private static final ItemStack KIT=new ItemStack(Items.SHEARS), C4=new ItemStack(Items.REDSTONE_BLOCK);
    private RoundBanner() {}

    static void icon(GuiGraphics g,int x,int y,boolean kit,float scale) {
        outcome(g,x,y,kit ? 'D' : 'B',scale);
    }
    private static final ItemStack CLOCK=new ItemStack(Items.CLOCK), BARRIER=new ItemStack(Items.BARRIER);
    static void outcome(GuiGraphics g,int x,int y,char reason,float scale) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.scale(scale,scale,1);
        g.renderItem(switch(reason) {
            case 'H' -> CLOCK;
            case 'C','T' -> BARRIER;
            case 'D' -> KIT;
            default -> C4;
        },-8,-8);
        pose.popPose();
    }

    private static int tint(Team team) {
        return switch(team) {
            case CT -> 0xff9cddff;
            case T -> 0xffff9bbf;
            case NONE -> 0xffebf2fa;
        };
    }

    private static float ease(float t) {
        float u=1-Mth.clamp(t,0,1);
        return 1-u*u*u;
    }

    static void draw(GuiGraphics g,Minecraft mc,Notice n,float age) {
        boolean objective=n.kind()==Kind.OBJECTIVE;
        // A drawn match has no winning team. Its MVP still belongs to the last round's winner.
        boolean draw=n.kind()==Kind.PHASE && n.team()==Team.NONE && n.reason()!='-';
        boolean result=!objective && (n.kind()!=Kind.PHASE || draw);
        boolean hasDetail=!n.detail().getString().isEmpty();
        int h=result ? (hasDetail ? 50 : 40) : hasDetail ? 35 : 25;
        float titleScale=result ? 2.4f : 1;
        var heading=result ? n.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD) : n.title();
        int w=Math.max(result ? 252 : 190,Math.max((int)(mc.font.width(heading)*titleScale)+96,
                mc.font.width(n.detail())+68));
        int awardWidth=n.mvp()==null ? w : Math.max(370,w+108);
        float scale=Math.min(1f,(g.guiWidth()-16f)/awardWidth);
        int headerBottom=Math.max(29,g.guiHeight()/7);
        if(ShopScreen.enrolled()) headerBottom=Math.max(headerBottom,(int)Math.ceil(ShopScreen.headerHeight()*BoardLayout.playerScale(g.guiWidth(),g.guiHeight()))+4);
        var tv=MatchView.broadcastLayout(g);
        if(tv!=null) headerBottom=Math.max(headerBottom,(int)Math.ceil(64*tv.scale())+4);
        if (result) scale=Math.min(scale,(g.guiHeight()/2f-headerBottom-8)/(h+64));
        int top=objective ? Math.min(g.guiHeight()-h-58,g.guiHeight()/2+30)
                : headerBottom;
        float open=ease(age/6)*ease((n.duration()-age)/7);
        int left=(int)((g.guiWidth()-w*scale)/2);
        int y=top+Math.round((objective ? 10 : -8)*(1-open));
        int col=draw?UiStyle.ACCENT:tint(n.team());
        var pose=g.pose();
        pose.pushPose();
        pose.translate(left,y,0);
        pose.scale(scale,scale,1);
        int clip=(int)((1-open)*w/2);
        if (clip*2<w) {
            g.enableScissor(left+Math.round(clip*scale),y,left+Math.round((w-clip)*scale),
                    y+Math.round(h*scale));
            panel(g,w,h,col);
            if (result) {
                int dx=9+Math.round(3*(float)Math.sin(age*0.25));
                arrows(g,dx,h/2,1,col);
                arrows(g,w-dx,h/2,-1,col);
            }
            if (!result && n.team()!=Team.NONE) icon(g,20,h/2,n.team()==Team.CT,1);
            int center=w/2+(result || n.team()==Team.NONE ? 0 : 7);
            pose.pushPose();
            pose.translate(center,result ? 10 : 8,0);
            pose.scale(titleScale,titleScale,1);
            if (result) {
                g.drawString(mc.font,heading,-mc.font.width(heading)/2,0,col,false);
            } else g.drawCenteredString(mc.font,n.title(),0,0,col);
            pose.popPose();
            if (hasDetail)
                g.drawCenteredString(mc.font,n.detail(),center,h-13,0xffedf2fb);
            g.flush();
            g.disableScissor();
        }
        if (n.mvp()!=null && age>14) {
            float reveal=ease((age-14)/8)*ease((n.duration()-age)/7);
            int winner=draw?tint(ReviewStats.attackWon(n.reason())?Team.T:Team.CT)
                    :n.kind()==Kind.LOSS ? tint(n.team()==Team.CT ? Team.T : Team.CT) : col;
            pose.pushPose();
            int offset=(w-awardWidth)/2;
            pose.translate(offset,h+8,0);
            g.enableScissor(left+Math.round(offset*scale),y+Math.round((h+8)*scale),
                    left+Math.round((offset+awardWidth)*scale),y+Math.round((h+64)*scale));
            pose.translate(0,(1-reveal)*-56,0);
            award(g,mc,n.mvp(),winner,awardWidth,age);
            g.flush();
            g.disableScissor();
            pose.popPose();
        }
        pose.popPose();
    }

    private static void panel(GuiGraphics g,int w,int h,int color) {
        int rgb=color&0xffffff;
        g.fillGradient(1,0,w-1,h,0xec181e28,0xe60d1019);
        g.fillGradient(1,0,w-1,h,0x2b000000|rgb,0x09000000|rgb);
        g.fill(0,1,2,h-1,color);
        g.fill(w-2,1,w,h-1,color);
    }

    private static void arrows(GuiGraphics g,int x,int y,int dir,int color) {
        for (int i=-3;i<=3;i++) for (int j=0;j<2;j++) {
            int px=x+dir*(3-Math.abs(i)+j*4);
            g.fill(px,y+i,px+2,y+i+1,color);
        }
    }

    private static void award(GuiGraphics g,Minecraft mc,Mvp m,int color,int w,float age) {
        var tiles=g.bufferSource().getBuffer(RenderType.gui());
        var matrix=g.pose().last().pose();
        int rgb=color&0xffffff;
        int base=color==tint(Team.CT) ? 0x0d354d : 0x4a2037;
        // A soft, stepped edge keeps the local team colour visible on bright maps.
        for (int x=0;x<w;x+=2) {
            float edge=Math.min(1f,Math.min(x+1,w-x-1)/52f);
            int shade=((int)(edge*228)<<24)|base;
            tiles.vertex(matrix,x+2,56,0).color(shade).endVertex();
            tiles.vertex(matrix,x+2,0,0).color(shade).endVertex();
            tiles.vertex(matrix,x,0,0).color(shade).endVertex();
            tiles.vertex(matrix,x,56,0).color(shade).endVertex();
        }
        for(int x=5;x<w-10;x+=11) for(int y=0;y<55;y+=11) {
            int distance=Math.min(x,w-x-10);
            float edge=Math.min(1f,distance/44f);
            float brightness=(float)(.55+.45*Math.sin(x*3+y*7+age*.055));
            int alpha=(int)(edge*brightness*(distance<90 ? 55 : 10));
            int shade=(alpha<<24)|rgb;
            tiles.vertex(matrix,x+10,y+10,0).color(shade).endVertex();
            tiles.vertex(matrix,x+10,y,0).color(shade).endVertex();
            tiles.vertex(matrix,x,y,0).color(shade).endVertex();
            tiles.vertex(matrix,x,y+10,0).color(shade).endVertex();
        }
        g.flush();
        var info=mc.getConnection()==null ? null : mc.getConnection().getPlayerInfo(m.id());
        var skin=info==null ? DefaultPlayerSkin.getDefaultSkin(m.id()) : info.getSkinLocation();
        PlayerFaceRenderer.draw(g,skin,54,6,44);
        int x=105;
        long count=m.total()>0 ? m.total() : MatchView.awards(m.id());
        var lines=new java.util.ArrayList<Component>(2);
        lines.add(UiStyle.music(m.kit()));
        if (count>0) lines.add(Component.translatable("pixelstrike.award.encore",
                Component.translatable("pixelstrike.ui.mvp_count"),count).withStyle(s->s.withColor(UiStyle.ACCENT & 0xffffff)));
        var name=Component.literal(m.name()).withStyle(net.minecraft.ChatFormatting.BOLD);
        float nameScale=Math.min(1.75f,(w-x-47f)/Math.max(1,mc.font.width(name)));
        int nameHeight=Math.round(mc.font.lineHeight*nameScale);
        int top=(56-(15+nameHeight+lines.size()*11))/2;
        int badgeWidth=mc.font.width(m.feat())+10;
        g.fill(x,top,x+badgeWidth,top+12,color);
        g.drawString(mc.font,m.feat(),x+5,top+2,0xff101e2a,false);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,top+15,0);
        pose.scale(nameScale,nameScale,1);
        g.drawString(mc.font,name,0,0,color,true);
        pose.popPose();
        int lineY=top+15+nameHeight+2;
        for (var line:lines) {
            g.drawString(mc.font,line,x,lineY,0xffdceaf4,false);
            lineY+=11;
        }
    }
}
