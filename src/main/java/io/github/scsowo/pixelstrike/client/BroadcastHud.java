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
    private static final int WIDTH=142;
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

        g.fill(mid-126,5,mid+126,39,0xf20d1523);
        team(ui,mid,true,aAttacks,aAttacks?board.t():board.ct(),aliveA,a);
        team(ui,mid,false,!aAttacks,aAttacks?board.ct():board.t(),aliveB,b);
        boolean paused=data.getBoolean("paused");
        String timer=paused?ui.tr("shop.pause"):board.planted()?"C4 "+board.seconds():ObjectiveTime.display(board.seconds());
        ui.text(timer,mid,11,64,paused?.92f:1.22f,true,paused?ACCENT:board.planted()?T:WHITE);
        int round=board.t()+board.ct()+(board.result()?0:1);
        ui.text(ui.tr("tab.round",round),mid,26,64,.9f,true,MUTED);
        var info=boardInfo();
        String map=info.contains("slot")?ReviewPanel.mapName(ui,info):data.getString("map");
        if(!map.isBlank()) {
            g.fill(mid-56,39,mid+56,52,0xcc0d1523);
            ui.text(map,mid,42,106,.85f,true,MUTED);
        }
    }

    private static void team(ReviewPainter ui,int mid,boolean left,boolean attack,int score,int alive,int total) {
        int side=left?-1:1,ink=attack?T:CT;
        int x=mid+side*80;
        ui.fill(x-46,5,x+46,39,0x23000000|(ink&0xffffff));
        ui.fill(x-46,5,x+46,7,ink);
        RoundBanner.icon(ui.graphics(),x+side*35,22,!attack,.9f);
        ui.text((left?ReviewStats.Team.A:ReviewStats.Team.B).label(),x+side*5,11,48,1,true,WHITE);
        ui.text(ui.tr("tab.alive",alive,total),x+side*5,26,48,.8f,true,ink);
        ui.text(Integer.toString(score),x-side*30,15,28,1.65f,true,ink);
    }

    private void card(GuiGraphics g,Minecraft mc,MatchBoard.Row row,CompoundTag n,int hp,boolean left,int x,int y) {
        int ink=row.attacker()?T:CT;
        boolean alive=hp>0,carrier=alive && n.getBoolean("carrier");
        int face=left?x+5:x+WIDTH-25;
        int health=left?x+WIDTH-18:x+18;
        g.fill(x,y,x+WIDTH,y+32,alive?0xe1121c2c:0xa408101a);
        int edge=left?x:x+WIDTH-2;
        g.fill(edge,y,edge+2,y+30,alive?ink:0x88778798);
        MatchView.face(g,mc,row.id(),face,y+5,20);
        var font=mc.font;
        String name=font.plainSubstrByWidth(row.name(),carrier?67:80);
        g.drawString(font,name,left?x+30:x+WIDTH-30-font.width(name),y+4,alive?WHITE:MUTED,false);
        g.drawCenteredString(font,alive?Integer.toString(hp):"×",health,y+4,alive?ink:MUTED);
        if(!alive) {
            g.fill(face,y+5,face+20,y+25,0x99121c2c);
            String stats=row.kills()+" / "+row.deaths()+" / "+row.assists();
            g.drawString(font,stats,left?x+30:x+WIDTH-30-font.width(stats),y+17,MUTED,false);
            return;
        }

        g.fill(face,y+19,face+20,y+29,0xe008101a);
        g.drawCenteredString(font,Integer.toString(row.kills()),face+10,y+20,ink);
        if(carrier) RoundBanner.icon(g,left?x+104:x+WIDTH-104,y+8,false,.8f);
        var cash="$"+n.getInt("cash");
        g.drawString(font,cash,left?x+30:x+WIDTH-30-font.width(cash),y+17,0xffa1e5b2,false);
        int armor=n.getInt("armor");
        if(armor>0) {
            int center=left?x+84:x+WIDTH-84;
            var pose=g.pose();
            pose.pushPose();
            pose.translate(center-11,y+21,0);
            pose.scale(.7f,.7f,1);
            g.renderItem(VEST,-8,-8);
            pose.popPose();
            g.drawString(font,Integer.toString(armor),center-4,y+17,MUTED,false);
        }
        String gun=n.getString("gun");
        if(!gun.isEmpty() && !gun.equals("empty")) {
            var icon=weapons.computeIfAbsent(row.id(),id->WeaponIcon.read(n,"",gun));
            icon.draw(g,health,y+21,!left);
        }
        g.fill(x,y+30,x+WIDTH,y+32,0xff343e50);
        int fill=WIDTH*hp/100;
        g.fill(left?x:x+WIDTH-fill,y+30,left?x+fill:x+WIDTH,y+32,ink);
    }
}
