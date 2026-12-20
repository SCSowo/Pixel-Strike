package io.github.scsowo.pixelstrike.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Each opponent has one exchange. The top lane travels from the player to the opponent. */
final class CombatReport {
    private static final int W=222,ROW=54,OUT=0xff9cddff,IN=0xffffa59b;
    private record Damage(WeaponIcon icon,int hits,int hp,int head) {
        static Damage read(CompoundTag tag,String key) {
            int hits=tag.getInt(key+"hits");
            if(hits==0) return null;
            return new Damage(WeaponIcon.read(tag,key,tag.getString(key+"weapon")),
                    hits,tag.getInt(key+"hp"),tag.getInt(key+"headHp"));
        }
    }
    private record Exchange(UUID id,String name,boolean kill,boolean death,Damage out,Damage in) {}
    private final List<Exchange> rows=new ArrayList<>();
    private final boolean previous;

    CombatReport(CompoundTag tag) {
        previous=tag.getBoolean("previous");
        var list=tag.getList("report",Tag.TAG_COMPOUND);
        for(int i=0;i<list.size();i++) {
            var n=list.getCompound(i);
            rows.add(new Exchange(n.hasUUID("id")?n.getUUID("id"):null,n.getString("name"),
                    n.getBoolean("kill"),n.getBoolean("death"),Damage.read(n,"out"),Damage.read(n,"")));
        }
    }
    boolean empty() {return rows.isEmpty();}

    private static Component tr(String key,Object... args) {
        return Component.translatable("pixelstrike.report."+key,args);
    }

    void draw(GuiGraphics g,Minecraft mc,BoardLayout layout) {
        int height=20+rows.size()*ROW;
        float scale=Math.min((layout.sidebar()-11f)/W,(g.guiHeight()-layout.reportY()-6f)/height);
        if(scale<=0) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(5,layout.reportY(),260);
        pose.scale(scale,scale,1);
        g.fillGradient(0,0,W,height,0xfa172132,0xfa0b121d);
        g.fill(0,0,W,18,0xff34314b);
        g.fill(0,0,W,1,ACCENT);
        g.drawString(mc.font,tr("given"),6,5,OUT,false);
        g.drawCenteredString(mc.font,tr(previous?"previous":"title"),W/2,5,WHITE);
        var taken=tr("taken");
        g.drawString(mc.font,taken,W-6-mc.font.width(taken),5,IN,false);
        var painter=new ReviewPainter(g,mc);
        int y=19;
        for(var row:rows) {
            g.fill(1,y,W-1,y+13,0xff243045);
            painter.text(mc.player.getGameProfile().getName(),5,y+3,80,1,false,WHITE);
            String name=mc.font.plainSubstrByWidth(row.name,80);
            g.drawString(mc.font,name,W-5-mc.font.width(name),y+3,WHITE,false);
            if(row.kill || row.death) {
                int color=row.death?IN:OUT;
                g.fill(85,y,137,y+13,0x28000000|(color&0xffffff));
                g.drawCenteredString(mc.font,tr(row.death?"death":"kill"),W/2,y+3,color);
            }
            MatchView.face(g,mc,mc.player.getUUID(),5,y+18,29);
            if(row.id!=null) MatchView.face(g,mc,row.id,W-34,y+18,29);
            g.fill(5,y+48,34,y+49,row.death?IN:ACCENT);
            if(row.id!=null) g.fill(W-34,y+48,W-5,y+49,row.kill?OUT:MUTED);
            boolean both=row.out!=null && row.in!=null;
            if(row.out!=null) lane(g,painter,row.out,y+(both?23:33),true);
            if(row.in!=null) lane(g,painter,row.in,y+(both?43:33),false);
            y+=ROW;
        }
        pose.popPose();
    }

    private static void lane(GuiGraphics g,ReviewPainter painter,Damage d,int y,boolean out) {
        int color=out?OUT:IN;
        g.fill(37,y-9,W-37,y+9,out?0xff1b3044:0xff372633);
        d.icon.draw(g,out?54:W-54,y,!out);
        int x=out?86:W-86;
        // Keep head and non-head damage separate, even if only one bullet was registered.
        g.fill(x-2,y-7,x+2,y-3,d.head>0?color:MUTED);
        int body=d.hp>d.head?color:MUTED;
        g.fill(x-3,y-2,x+3,y+3,body);
        g.fill(x-2,y+3,x+2,y+7,body);
        int values=x+(out?13:-13);
        painter.text(""+d.head,values,y-7,18,.75f,true,d.head>0?WHITE:MUTED);
        painter.text(""+(d.hp-d.head),values,y+1,18,.75f,true,d.hp>d.head?WHITE:MUTED);
        for(int i=0;i<9;i++) {
            int dx=(out?1:-1)*(9-Math.abs(i-4));
            g.fill(W/2+dx-2,y-8+i*2,W/2+dx+2,y-6+i*2,color);
        }
        painter.text(tr("damage",d.hits,d.hp).getString(),out?154:W-154,y-4,60,1f,true,color);
    }
}
