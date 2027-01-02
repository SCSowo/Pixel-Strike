package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.PixelStrike;
import io.github.scsowo.pixelstrike.demo.BotRoster;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.UUID;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.RoomChrome.*;
import static io.github.scsowo.pixelstrike.client.VanillaIcons.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Hit targets are rebuilt from the same server snapshot as the visible seats. */
final class RoomLobby {
    private static final int LEFT=74, RIGHT=231, WIDTH=118, TOP=63, ROW=25, VISIBLE=5, BENCH=226;
    private static final int DIM=0xffb0afc6, LILAC=0xffbfb0ff;
    private final ArenaScreen room;
    private final Minecraft mc=Minecraft.getInstance();
    private final MapRadar radar=new MapRadar();
    private final int[] offset=new int[2];
    private int bench,mouseX,mouseY,menuSeat,menuX,menuY;
    private UUID menuBot;
    private record Hit(int x,int y,int w,int h,Runnable action) {
        boolean covers(double u,double v) {return u>=x && u<x+w && v>=y && v<y+h;}
    }
    private final ArrayList<Hit> hits=new ArrayList<>();

    RoomLobby(ArenaScreen room) {
        this.room=room;
        int seat=room.n.getInt("seat");
        if(seat>=MatchSeats.PAGE) offset[MatchSeats.attacker(seat)?0:1]=MatchSeats.number(seat)-VISIBLE;
    }
    void copyScroll(RoomLobby from) {
        System.arraycopy(from.offset,0,offset,0,2);
        bench=from.bench;
        refresh();
    }
    void reset() {
        closeMenu();
        offset[0]=offset[1]=bench=0;
        radar.clear();
        refresh();
    }
    void refresh() {
        hits.clear();
        if(menuBot!=null && (!room.edit() || !room.n.getBoolean("bot"+menuSeat)
                || !room.n.hasUUID("u"+menuSeat) || !menuBot.equals(room.n.getUUID("u"+menuSeat)))) closeMenu();
        for(int side=0;side<2;side++) offset[side]=Math.min(offset[side],last(side));
        bench=Math.min(bench,benchLast());
    }
    private int last(int side) {return Math.max(0,room.limit(side)-VISIBLE);}
    private int benchLast() {return Math.max(0,(room.n.getList("bench",Tag.TAG_STRING).size()-1)/3);}
    private int side(int column) {return room.n.getBoolean("swapped")?1-column:column;}
    private void shift(int side,int steps) {
        offset[side]=Math.max(0,Math.min(last(side),offset[side]+steps));
        hits.clear();
    }
    boolean scroll(double x,double y,double amount) {
        if(menuBot!=null || amount==0) return false;
        int step=amount<0?1:-1;
        if(x>=LEFT && x<RIGHT+WIDTH && y>=BENCH && y<BENCH+23) {
            bench=Math.max(0,Math.min(benchLast(),bench+step));
            hits.clear();
            return true;
        }
        if(y<TOP || y>=TOP+30+VISIBLE*ROW) return false;
        if(x>=LEFT && x<LEFT+WIDTH) shift(side(0),step);
        else if(x>=RIGHT && x<RIGHT+WIDTH) shift(side(1),step);
        else return false;
        return true;
    }
    boolean closeMenu() {
        if(menuBot==null) return false;
        menuBot=null;
        hits.clear();
        return true;
    }
    boolean click(double x,double y) {
        for(var h:hits) if(h.covers(x,y)) {
            closeMenu();
            h.action.run();
            return true;
        }
        return closeMenu();
    }
    private boolean hot(int x,int y,int w,int h,Runnable action) {
        if(action==null) return false;
        var hit=new Hit(x,y,w,h,action);
        hits.add(hit);
        return hit.covers(mouseX,mouseY);
    }
    private ListTag maps() {return room.n.getList("maps",Tag.TAG_COMPOUND);}
    private CompoundTag selected() {
        var rows=maps();
        int active=room.n.getInt("matchMap");
        if(active==0 && room.n.getBoolean("roomActions")) return null;
        for(int i=0;i<rows.size();i++) if(rows.getCompound(i).getInt("slot")==(active>0?active:room.slot)) return rows.getCompound(i);
        return null;
    }
    void tick() {
        var row=selected();
        if(row!=null) radar.tick(row);
    }
    void accept(CompoundTag data) {radar.accept(data,maps());}
    void release() {radar.clear();}
    static String mapName(CompoundTag menu) {
        if(menu.getInt("matchMap")>0) {
            var rows=menu.getList("maps",Tag.TAG_COMPOUND);
            for(int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                if(row.getInt("slot")==menu.getInt("matchMap"))
                    return row.getString("name").isBlank()?tr("slot",menu.getInt("matchMap")).getString():row.getString("name");
            }
        }
        var name=menu.getString("name");
        return name.isBlank()?tr(menu.getInt("slot")==0?"test":"unnamed").getString():name;
    }

    void draw(GuiGraphics g,int mx,int my) {
        var n=room.n;
        hits.clear();
        mouseX=menuBot==null?mx:-1;
        mouseY=menuBot==null?my:-1;
        boolean active=n.getBoolean("active");
        RoomChrome.draw(g,mouseX,mouseY,RoomPage.Tab.BATTLE,room);
        team(g,0,LEFT);
        team(g,1,RIGHT);
        if(RoomPage.defusal(n)) versus(g,199,134);
        viewers(g);
        matchCard(g);
        footer(g,active);
        String msg=n.getString("msg");
        if(room.homeError()!=null) g.drawCenteredString(mc.font,room.homeError(),275,295,WARNING);
        else if(!msg.isEmpty()) g.drawCenteredString(mc.font,tr(msg),275,295,0xffffd895);
        String remote=n.getString("serverBuild");
        if(!remote.isBlank() && !remote.equals(PixelStrike.BUILD)) {
            g.drawString(mc.font,"CLIENT  "+PixelStrike.BUILD,10,47,WARNING,false);
            g.drawString(mc.font,"SERVER  "+remote,290,47,WARNING,false);
        }
        if(menuBot!=null) {
            hits.clear();
            mouseX=mx;
            mouseY=my;
            botMenu(g);
        }
    }

    private boolean naming() {return room.edit() && room.n.contains("lineups",Tag.TAG_LIST);}
    private void team(GuiGraphics g,int column,int x) {
        int side=side(column),cap=room.limit(side),start=offset[side],ink=side==0?0xffffb6d1:0xffb4dcff;
        boolean ffa=!RoomPage.defusal(room.n);
        if(ffa) ink=ACCENT;
        var font=mc.font;
        g.fill(x,TOP,x+WIDTH,TOP+155,0xff41425c);
        g.fillGradient(x+1,TOP+1,x+WIDTH-1,TOP+154,0xff212236,0xff161827);
        g.fill(x,TOP,x+WIDTH,TOP+1,ink);
        g.fill(x+1,TOP+1,x+WIDTH-1,TOP+20,ffa?0xff332f49:side==0?0xff393244:0xff30374a);
        boolean pool=false;
        for(int row=0;row<cap;row++) {
            int i=MatchSeats.index(side,row);
            if(!pool && row>=start && row<start+VISIBLE && naming() && room.n.getBoolean("bot"+i)) {
                pool=true;
                if(hot(x,TOP,WIDTH,20,()->mc.setScreen(new BotNameScreen(room,room.n,i,true)))) {
                    g.fill(x+1,TOP+1,x+WIDTH-1,TOP+20,0x20ffffff);
                }
            }
            if(row>=start && row<start+VISIBLE) seat(g,x,TOP+20+(row-start)*ROW,i);
        }
        if(!ffa) (side==0?PINK_FLAG:BLUE_FLAG).draw(g,x+2,TOP+2,16,ink);
        g.drawString(font,ffa?"FFA  "+(side*10+1)+"–"+(side*10+cap):column==0?"Team A":"Team B",x+20,TOP+6,ink,false);
        String total=room.n.getInt(side==0?"nt":"nc")+" / "+cap;
        g.drawString(font,total,x+WIDTH-6-font.width(total),TOP+6,WHITE,false);
        if(start>0) {
            g.fillGradient(x+1,TOP+20,x+WIDTH-1,TOP+25,0xb7000000,0x00000000);
            if(hot(x+1,TOP+145,28,10,()->shift(side,-VISIBLE))) g.fill(x+1,TOP+145,x+29,TOP+154,SELECTED);
            arrow(g,x+11,TOP+145,9,270,DIM);
        }
        if(start<last(side)) {
            g.fillGradient(x+1,TOP+137,x+WIDTH-1,TOP+154,0x00000000,0xff010107);
            boolean over=hot(x+29,TOP+145,WIDTH-30,10,()->shift(side,VISIBLE));
            DOWN.draw(g,x+54,TOP+145,10,over?LILAC:WHITE);
        }
    }
    private void seat(GuiGraphics g,int x,int y,int i) {
        var n=room.n;
        var font=mc.font;
        g.fill(x+1,y+ROW-1,x+WIDTH-1,y+ROW,0xff303145);
        if(!n.hasUUID("u"+i)) {
            if(RoomPage.locked(n)) return;
            int w=room.edit()?84:WIDTH-2;
            boolean over=hot(x+1,y,w,ROW,()->PersonalScreen.request("seat",i,""));
            if(over) g.fill(x+1,y,x+w+1,y+ROW-1,0xff36354e);
            SWAP.draw(g,x+WIDTH/2-7,y+5,14,over?WHITE:0xffa99fc8);
            if(room.edit()) {
                boolean add=hot(x+85,y,32,ROW,()->room.request("bot","+"+i));
                g.fill(x+87,y+5,x+113,y+20,add?SELECTED:0xff27283b);
                g.drawCenteredString(font,tr("add"),x+100,y+8,add?WHITE:LILAC);
            }
            return;
        }
        UUID id=n.getUUID("u"+i);
        boolean bot=n.getBoolean("bot"+i),self=mc.player!=null && id.equals(mc.player.getUUID());
        if(self) {
            g.fill(x+1,y,x+WIDTH-1,y+ROW-1,0xff30304b);
            g.fill(x,y,x+2,y+ROW-1,ACCENT);
        }
        MatchView.seatFace(g,mc,n,i,x+5,y+5,15);
        String label=n.getString("p"+i);
        if(!bot) {
            if(n.hasUUID("ownerId") && id.equals(n.getUUID("ownerId"))) label="★ "+label;
            if(n.getBoolean("ready"+i)) g.fill(x+4,y+17,x+20,y+20,0xff84efc1);
            g.drawString(font,MapScreen.shorten(font,label,self?75:88),x+24,y+8,WHITE,false);
            if(self) g.drawString(font,tr("me"),x+103,y+8,LILAC,false);
            return;
        }
        label=BotRoster.label(label,n.getInt("number"+i));
        boolean rename=naming() && hot(x+20,y,76,ROW,()->mc.setScreen(new BotNameScreen(room,n,i,false)));
        String rank="AI · "+tr("skill"+level(i)).getString();
        int available=room.edit()?72:90;
        boolean stack=font.width(label)+font.width(rank)+4>available;
        var shown=MapScreen.shorten(font,label,available);
        g.drawString(font,shown,x+24,y+(stack?3:8),rename?LILAC:WHITE,false);
        g.drawString(font,rank,stack?x+24:x+28+font.width(shown),y+(stack?14:8),DIM,false);
        if(!room.edit()) return;
        boolean over=hot(x+96,y,21,ROW,()->{
            menuSeat=i; menuBot=id; menuX=x+37; menuY=y+21;
            hits.clear();
        });
        g.fill(x+98,y+5,x+114,y+20,over?SELECTED:0xff292a3e);
        MORE.draw(g,x+100,y+6,12,over?WHITE:LILAC);
    }
    private int level(int i) {return room.n.getInt(room.n.contains("skill"+i)?"skill"+i:"skill");}
    private void botMenu(GuiGraphics g) {
        int x=menuX,y=Math.min(menuY,209),i=menuSeat,current=level(i);
        String key=menuBot.toString().replace("-","");
        g.pose().pushPose();
        g.pose().translate(0,0,230);
        g.fill(x-2,y-2,x+79,y+92,0xff0c0b1c);
        for(int j=0;j<5;j++) {
            int row=y+j*18,choice=j;
            boolean remove=j==4;
            boolean over=hot(x,row,77,18,()->{
                if(room.n.getBoolean("botMenu")) room.request(choice==4?"botRemove":"botSkill"+choice,key);
                else if(choice==4) room.request("bot","-"+i);
                else for(int count=(choice-current+4)%4;count>0;count--) room.request("skill",key);
            });
            g.fill(x,row,x+77,row+18,over?0xff45415e:j==current?SELECTED:0xff222336);
            if(j==current) g.fill(x,row,x+2,row+18,LILAC);
            if(remove) TRASH.draw(g,x+6,row+4,10,WARNING);
            g.drawString(mc.font,remove?text("remove","移除"):tr("skill"+j),x+20,row+5,remove?WARNING:over||j==current?WHITE:DIM,false);
        }
        g.pose().popPose();
    }

    private void viewers(GuiGraphics g) {
        var n=room.n;
        var names=n.getList("bench",Tag.TAG_STRING);
        var ids=n.getList("benchIds",Tag.TAG_INT_ARRAY);
        int end=RIGHT+WIDTH,limit=benchLast(),y=BENCH;
        if(limit>0) {
            end-=24;
            boolean next=hot(end,y,24,23,()->bench=(bench+1)%(limit+1));
            g.fill(end,y,end+24,y+23,next?SELECTED:0xff242539);
            NEXT.draw(g,end+7,y+6,11,next?WHITE:LILAC);
        }
        boolean join=!RoomPage.locked(n) && !"-".equals(n.getString("team"));
        boolean over=join && hot(LEFT,y,end-LEFT,23,()->room.request("leave",""));
        g.fill(LEFT,y,end,y+23,over?0xff302f4b:0xff181a2c);
        EYE.draw(g,LEFT+4,y+5,13,WHITE);
        var title=tr("bench",names.size());
        g.drawString(mc.font,title,LEFT+20,y+7,over?LILAC:WHITE,false);
        int first=LEFT+25+mc.font.width(title),step=(end-first)/3;
        for(int j=0;j<3 && bench*3+j<names.size();j++) {
            int i=bench*3+j,x=first+step*j;
            String name=names.getString(i);
            UUID id=i<ids.size() && ids.getIntArray(i).length==4?NbtUtils.loadUUID(ids.get(i)):
                    net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name);
            MatchView.face(g,mc,id,x,y+6,11);
            g.drawString(mc.font,MapScreen.shorten(mc.font,name,step-17),x+14,y+7,mc.player!=null && id.equals(mc.player.getUUID())?CT:DIM,false);
        }
    }

    private void matchCard(GuiGraphics g) {
        var n=room.n;
        int x=370,y=75;
        boolean open=n.contains("maps",Tag.TAG_LIST) && (room.edit() || n.getBoolean("roomOwner") || !maps().isEmpty());
        boolean over=open && hot(x,y,106,164,()->mc.setScreen(new MapScreen(room.n,room)));
        g.fill(x,y,x+106,y+164,over?0xff222238:0xff151627);
        g.fill(x,y,x+1,y+164,LILAC);
        boolean casual=n.contains("casual")?n.getBoolean("casual"):room.casual();
        var labels=new Component[]{text("mode","对局模式"),tr("capacity"),tr("maps")};
        boolean ffa="ffa".equals(n.getString("preset"));
        String map=n.getBoolean("roomActions") && n.getInt("matchMap")==0
                ?text("noSelection","待选图").getString():mapName(n);
        var values=new String[]{tr(ffa?"ffa":casual?"casual":"competitive").getString(),
                ffa?Integer.toString(room.limit(0)+room.limit(1)):room.limit(0)+" v "+room.limit(1),map};
        for(int j=0;j<3;j++) {
            int top=y+9+j*34;
            g.drawString(mc.font,labels[j],x+9,top,DIM,false);
            g.drawString(mc.font,MapScreen.shorten(mc.font,values[j],80),x+9,top+13,WHITE,false);
        }
        if(open) NEXT.draw(g,x+90,y+77,10,over?LILAC:WHITE);
        g.fill(x+9,y+103,x+98,y+156,0xff0d1020);
        var row=selected();
        if(row!=null) radar.drawPreview(g,row,x+28,y+104,51,true);
        else MAP.draw(g,x+43,y+119,21,0xff726e94);
    }
    private void footer(GuiGraphics g,boolean active) {
        var n=room.n;
        if(active) {
            if(n.getBoolean("watching")) control(g,74,90,text("stopWatching","退出观战"),ACCENT,
                    room.homePending()?null:()->room.homeAction("roomLeave",n.getInt("roomId")));
            else if(RoomPage.defusal(n) && ShopScreen.enrolled())
                control(g,74,90,tr("shop"),ACCENT,ShopScreen.canOpen()?()->room.request("shop",""):null);
            if(room instanceof ManagementScreen) control(g,170,90,tr("stop"),WARNING,()->room.request("stop",""));
            if(n.contains("surrenderId")) surrender(g);
            return;
        }
        boolean seated=n.contains("seat");
        boolean host=n.getBoolean("canStart");
        if(RoomPage.defusal(n) && room.edit() && n.getInt("nt")+n.getInt("nc")==0) {
            control(g,205,140,tr("practice"),ACCENT,()->room.request("practice",""));
        } else if(seated || host) {
            boolean kit=seated && !RoomPage.defusal(n) && n.getBoolean("ffaKit");
            int x=275-((seated?1:0)+(host?1:0)+(kit?1:0))*79+9;
            if(kit) {
                var label=text("ffaKit","FFA 配枪").copy();
                if(n.getBoolean("ffaEquipped")) label.append(" ✓");
                control(g,x,140,label,CT,()->mc.setScreen(new FfaLoadoutScreen(room)));
                x+=158;
            }
            if(seated) {
                boolean ready=n.getBoolean("ready");
                control(g,x,140,ready?text("unready","✕"):text("ready","✓"),
                        ready?WARNING:ACCENT,()->room.request(ready?"unready":"ready",""));
                x+=158;
            }
            if(host) control(g,x,140,maps().isEmpty()?tr("noMaps"):tr("maps").copy().append(" / ").append(tr("start")),
                    ACCENT,maps().isEmpty()?null:()->mc.setScreen(new MapScreen(n,room)));
        } else {
            var label="-".equals(n.getString("team"))?tr("title"):n.getInt("nt")==0 || n.getInt("nc")==0?
                    tr("need"):text("wait","等待开赛");
            g.drawCenteredString(mc.font,label,275,273,DIM);
        }
    }
    private void control(GuiGraphics g,int x,int w,Component label,int ink,Runnable action) {
        boolean over=hot(x,264,w,26,action);
        g.fill(x,264,x+w,290,over?0xff403e5b:0xff242538);
        g.drawCenteredString(mc.font,MapScreen.shorten(mc.font,label.getString(),w-8),x+w/2,273,action==null?DIM:ink);
    }
    private void surrender(GuiGraphics g) {
        var n=room.n;
        int id=n.getInt("surrenderId");
        if(!n.contains("surrenderTime")) {
            control(g,366,110,tr("surrenderStart"),WARNING,()->ArenaScreen.voteSurrender(id,"start"));
            return;
        }
        var tally=tr("surrender").copy().append("  "+n.getInt("surrenderYes")+"/"+n.getInt("surrenderNeed")+"  "+n.getInt("surrenderTime")+"s");
        g.drawCenteredString(mc.font,tally,326,273,WHITE);
        if(n.getBoolean("surrenderVoted")) control(g,385,91,tr("surrenderVoted"),DIM,null);
        else {
            control(g,385,44,tr("surrenderYes"),WARNING,()->ArenaScreen.voteSurrender(id,"yes"));
            control(g,432,44,tr("surrenderNo"),ACCENT,()->ArenaScreen.voteSurrender(id,"no"));
        }
    }
}
