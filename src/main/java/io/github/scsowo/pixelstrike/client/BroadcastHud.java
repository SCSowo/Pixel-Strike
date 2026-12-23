package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.ObjectiveTime;
import io.github.scsowo.pixelstrike.network.MatchBoard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Full information for a free camera. Participant and elimination cameras never use this snapshot. */
final class BroadcastHud {
    private static final int WIDTH=150;
    private static final ItemStack VEST=new ItemStack(Items.IRON_CHESTPLATE);
    private final CompoundTag data;
    private final Map<UUID,WeaponIcon> weapons=new HashMap<>();

    BroadcastHud(CompoundTag data) {this.data=data;}

    CompoundTag boardInfo() {return data.getCompound("board");}

    void draw(GuiGraphics g,Minecraft mc,MatchBoard board,int width,int top) {
        var ui=new ReviewPainter(g,mc);
        boolean aAttacks=!data.getBoolean("swapped");
        int mid=width/2;
        int a=0,b=0,aliveA=0,aliveB=0;
        for(var row:board.rows()) {
            boolean left=row.attacker()==aAttacks;
            var n=data.getCompound(row.id().toString());
            int index=left?a++:b++;
            if(n.contains("position")) index=n.getInt("position");
            int hp=row.alive()?Math.min(100,Math.max(0,n.getInt("hp"))):0;
            if(hp>0) {
                if(left) aliveA++;
                else aliveB++;
            }
            card(g,mc,row,n,hp,left, left?6:width-WIDTH-6,top+index*BoardLayout.CARD_STEP);
        }

        int half=BoardLayout.HEADER_HALF;
        g.fill(mid-half,5,mid+half,43,0xf509111d);
        team(ui,mid,true,aAttacks,aAttacks?board.t():board.ct(),aliveA,a);
        team(ui,mid,false,!aAttacks,aAttacks?board.ct():board.t(),aliveB,b);
        boolean paused=data.getBoolean("paused");
        boolean planted=board.planted() && !paused;
        int seconds=board.seconds();
        int tint=paused?ACCENT:planted && seconds<=10?healthColor(1):planted?T:WHITE;
        String timer=paused?ui.tr("shop.pause"):planted?"C4 "+seconds:ObjectiveTime.display(seconds);
        if(planted) {
            g.fill(mid-33,5,mid+33,43,0xff48202d);
            int fuse=data.getInt("fuseSeconds");
            if(fuse>0) {
                g.fill(mid-half,43,mid+half,46,0xff382733);
                g.fill(mid-half,43,mid-half+Math.round(2f*half*Math.min(fuse,seconds)/fuse),46,tint);
            }
        }
        ui.text(timer,mid,10,64,paused?1f:1.45f,true,tint);
        int round=board.t()+board.ct()+(board.result()?0:1);
        ui.text(ui.tr("tab.round",round),mid,28,64,.9f,true,MUTED);
        var info=boardInfo();
        String map=info.contains("slot")?ReviewPanel.mapName(ui,info):data.getString("map");
        if(!map.isBlank()) {
            int y=planted?46:43;
            g.fill(mid-56,y,mid+56,y+13,0xcc0d1523);
            ui.text(map,mid,y+2,106,.85f,true,MUTED);
        }
    }

    private static void team(ReviewPainter ui,int mid,boolean left,boolean attack,int score,int alive,int total) {
        int side=left?-1:1,ink=attack?T:CT;
        int x=mid+side*99;
        ui.fill(x-35,5,x+35,43,0x25000000|(ink&0xffffff));
        RoundBanner.icon(ui.graphics(),x+side*25,15,!attack,.85f);
        ui.text((left?ReviewStats.Team.A:ReviewStats.Team.B).label(),x-side*8,11,46,1,true,WHITE);
        ui.text(ui.tr("tab.alive",alive,total),x,24,66,1,true,ink);
        ui.text(Integer.toString(score),mid+side*49,16,28,1.9f,true,ink);
        // One segment per seat, filled from the score outwards on both teams.
        for(int i=0;i<total;i++) {
            int start=mid+side*(66+i*66/total);
            int end=mid+side*(65+(i+1)*66/total);
            ui.fill(Math.min(start,end),37,Math.max(start,end),41,i<alive?ink:0xff394351);
        }
    }

    private void card(GuiGraphics g,Minecraft mc,MatchBoard.Row row,CompoundTag n,int hp,boolean left,int x,int y) {
        int ink=row.attacker()?T:CT;
        boolean alive=hp>0,carrier=alive && n.getBoolean("carrier");
        boolean focused=alive && mc.getCameraEntity()!=null && row.id().equals(mc.getCameraEntity().getUUID());
        int face=left?x+5:x+WIDTH-25;
        int health=left?x+WIDTH-17:x+17;
        int hpInk=hp<=25?healthColor(hp):ink;
        if(focused) g.fill(x-1,y-1,x+WIDTH+1,y+35,WHITE);
        g.fill(x,y,x+WIDTH,y+34,focused?0xff26364b:alive?0xef101b2b:0xb4070e18);
        int edge=left?x:x+WIDTH-2;
        g.fill(edge,y,edge+2,y+34,alive?ink:0xff526072);
        MatchView.face(g,mc,row.id(),face,y+5,20);
        var font=mc.font;
        String name=font.plainSubstrByWidth(row.name(),carrier?69:84);
        int text=left?x+30:x+WIDTH-30;
        g.drawString(font,name,left?text:text-font.width(name),y+4,alive?WHITE:MUTED,false);
        if(!alive) {
            g.fill(face,y+5,face+20,y+25,0xb0121c2c);
            g.drawCenteredString(font,"×",health,y+12,MUTED);
            String stats=row.kills()+" / "+row.deaths()+" / "+row.assists();
            g.drawString(font,stats,left?text:text-font.width(stats),y+18,MUTED,false);
            return;
        }

        var ui=new ReviewPainter(g,mc);
        ui.text(Integer.toString(hp),health,y+2,30,1.35f,true,hpInk);
        g.fill(face,y+19,face+20,y+29,0xf008101a);
        ui.text(Integer.toString(row.kills()),face+10,y+20,20,.9f,true,MUTED);
        if(carrier) RoundBanner.icon(g,left?x+108:x+WIDTH-108,y+8,false,.8f);
        ui.text("$"+n.getInt("cash"),left?x+51:x+WIDTH-51,y+18,43,.9f,true,0xffa1cebb);
        int armor=n.getInt("armor");
        if(armor>0) {
            int center=left?x+92:x+WIDTH-92;
            var pose=g.pose();
            pose.pushPose();
            pose.translate(center-10,y+21,0);
            pose.scale(.7f,.7f,1);
            g.renderItem(VEST,-8,-8);
            pose.popPose();
            ui.text(Integer.toString(armor),center+6,y+18,20,.9f,true,MUTED);
        }
        String gun=n.getString("gun");
        if(!gun.isEmpty() && !gun.equals("empty")) {
            var icon=weapons.computeIfAbsent(row.id(),id->WeaponIcon.read(n,"",gun));
            icon.draw(g,health,y+22,!left);
        }
        g.fill(x,y+30,x+WIDTH,y+34,0xff343e50);
        int fill=WIDTH*hp/100;
        g.fill(left?x:x+WIDTH-fill,y+30,left?x+fill:x+WIDTH,y+34,hpInk);
    }
}
