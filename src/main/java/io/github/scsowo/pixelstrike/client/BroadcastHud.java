package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.UtilityItem;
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
    static final int WIDTH=BoardLayout.CARD_WIDTH;
    private static final UtilityItem.Kind[] TYPES=UtilityItem.Kind.values();
    private static final Map<UtilityItem.Kind,ItemStack> GEAR=new java.util.EnumMap<>(UtilityItem.Kind.class);
    private static final ItemStack VEST=new ItemStack(Items.IRON_CHESTPLATE);
    private final CompoundTag data;
    private final Map<UUID,WeaponIcon> weapons=new HashMap<>();

    final MatchHeader.Timers timers;
    BroadcastHud(CompoundTag data,BroadcastHud previous) {
        this.data=data;
        timers=previous==null?new MatchHeader.Timers():previous.timers;
        timers.sync(boardInfo(),MatchHeader.now());
    }

    CompoundTag boardInfo() {return data.getCompound("board");}

    void draw(GuiGraphics g,Minecraft mc,MatchBoard board,int width,int height,int top) {
        var ui=new ReviewPainter(g,mc);
        boolean aAttacks=!data.getBoolean("swapped");
        int mid=width/2;
        int a=0,b=0;
        for(var row:board.rows()) {
            boolean left=row.attacker()==aAttacks;
            var n=data.getCompound(row.id().toString());
            int index=left?a++:b++;
            if(n.contains("position")) index=n.getInt("position");
            int hp=row.alive()?Math.min(100,Math.max(0,n.getInt("hp"))):0;
            boolean focused=hp>0 && mc.getCameraEntity()!=null && row.id().equals(mc.getCameraEntity().getUUID());
            if(focused && WatchHud.focused(mc)==null) target(ui,row,n,hp,mid,height-85);
            card(g,mc,row,n,hp,focused,left, left?6:width-WIDTH-6,top+index*BoardLayout.CARD_STEP);
        }

        var info=boardInfo();
        double now=MatchHeader.now();
        var pause=timers.status(info,now);
        MatchHeader.draw(ui,board,mid,aAttacks,pause,timers.round.fraction(now,info.getFloat("fuseFraction")));
        String map=info.contains("slot")?ReviewPanel.mapName(ui,info):data.getString("map");
        if(pause==null && !map.isBlank()) {
            int y=board.planted()?46:43;
            g.fill(mid-56,y,mid+56,y+13,0xcc0d1523);
            ui.text(map,mid,y+2,106,.85f,true,MUTED);
        }
    }

    private static void utilities(GuiGraphics g,CompoundTag n,int x,int y,int direction) {
        for(var kind:TYPES) {
            if(n.getBoolean(kind.key)) {
                var pose=g.pose();
                pose.pushPose();
                pose.translate(x,y,0);
                pose.scale(.65f,.65f,1);
                g.renderItem(GEAR.computeIfAbsent(kind,UtilityItem.Kind::stack),-8,-8);
                pose.popPose();
            }
            x+=direction*11;
        }
    }

    private void target(ReviewPainter ui,MatchBoard.Row row,CompoundTag n,int hp,int mid,int y) {
        var g=ui.graphics();
        int ink=row.attacker()?T:CT;
        int x=mid-BoardLayout.TARGET_HALF;
        g.fill(x,y,mid+BoardLayout.TARGET_HALF,y+38,0xf509111d);
        ui.text(row.name(),x+6,y+5,105,1,false,ink);
        ui.text(Integer.toString(hp),mid+62,y+4,32,1.3f,true,healthColor(hp));
        String gun=n.getString("gun");
        if(!gun.isEmpty() && !gun.equals("empty"))
            weapons.computeIfAbsent(row.id(),id->WeaponIcon.read(n,"",gun)).draw(g,x+19,y+24,false);
        if(n.contains("magazine")) {
            int rounds=n.getInt("magazine");
            String ammo=rounds+(n.contains("reserve")?" / "+n.getInt("reserve"):"");
            ui.text(ammo,x+37,y+20,54,1,false,rounds==0?WARNING:WHITE);
        }
        if(n.getInt("armor")>0) {
            g.renderItem(VEST,x+91,y+16);
            ui.text(Integer.toString(n.getInt("armor")),x+106,y+20,18,.85f,false,MUTED);
        }
        utilities(g,n,x+130,y+24,1);
        g.fill(x,y+35,mid+BoardLayout.TARGET_HALF,y+38,0xff343e50);
        g.fill(x,y+35,x+2*BoardLayout.TARGET_HALF*hp/100,y+38,hp<=25?healthColor(hp):ink);
    }

    private void card(GuiGraphics g,Minecraft mc,MatchBoard.Row row,CompoundTag n,int hp,boolean focused,boolean left,int x,int y) {
        int ink=row.attacker()?T:CT;
        boolean alive=hp>0,carrier=alive && n.getBoolean("carrier");
        int face=left?x+5:x+WIDTH-25;
        int health=left?x+WIDTH-17:x+17;
        int hpInk=hp<=25?healthColor(hp):ink;
        if(focused) g.fill(x-1,y-1,x+WIDTH+1,y+35,WHITE);
        g.fill(x,y,x+WIDTH,y+34,focused?0xff26364b:alive?0xef101b2b:0xb4070e18);
        int edge=left?x:x+WIDTH-2;
        g.fill(edge,y,edge+2,y+34,alive?ink:0xff526072);
        MatchView.face(g,mc,row.id(),face,y+5,20);
        var font=mc.font;
        var ui=new ReviewPainter(g,mc);
        String stats=row.kills()+"/"+row.deaths()+"/"+row.assists();
        float size=Math.min(.9f,49f/font.width(stats));
        int span=(int)Math.ceil(font.width(stats)*size);
        int end=carrier?128:149;
        String name=font.plainSubstrByWidth(row.name(),end-34-span);
        int statsCenter=end-(span+1)/2;
        ui.text(stats,left?x+statsCenter:x+WIDTH-statsCenter,y+5,50,size,true,alive?0xffc4d2df:MUTED);
        int text=left?x+30:x+WIDTH-30;
        g.drawString(font,name,left?text:text-font.width(name),y+4,alive?WHITE:MUTED,false);
        if(!alive) {
            g.fill(face,y+5,face+20,y+25,0xb0121c2c);
            g.drawCenteredString(font,"×",health,y+12,MUTED);
            return;
        }

        ui.text(Integer.toString(hp),health,y+2,30,1.35f,true,hpInk);
        if(carrier) RoundBanner.icon(g,left?x+138:x+WIDTH-138,y+8,false,.8f);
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
        utilities(g,n,left?x+114:x+WIDTH-114,y+22,left?1:-1);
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
