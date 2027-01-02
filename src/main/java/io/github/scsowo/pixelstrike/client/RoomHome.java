package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** F6 directory. A room number is stable across polls, a row index is not. */
final class RoomHome {
    private static final int LEFT=24,RIGHT=526,TOP=104,ROW=31,PAGE=5,FOOT=268;
    private static final int DIM=0xff8589a1,INK=0xff19172c,OPEN=0xff8de2bd,BUSY=0xffffcf83;
    private final Minecraft mc=Minecraft.getInstance();
    private final ArenaScreen room;
    private final ArrayList<Hit> hits=new ArrayList<>();
    private int page,mx,my;
    private Change confirm;

    private record Hit(int x,int y,int w,int h,Runnable action) {
        boolean covers(double u,double v) {return u>=x && u<x+w && v>=y && v<y+h;}
    }
    private record Change(int from,String action,int id,String instance) {}

    RoomHome(ArenaScreen room) {this.room=room;}

    private int current() {return room.n.getInt("roomId");}
    private ListTag rooms() {return room.n.getList("rooms",Tag.TAG_COMPOUND);}
    private int pages() {return Math.max(1,(rooms().size()+PAGE-1)/PAGE);}
    private boolean seated() {
        String team=room.n.getString("team");
        return room.n.contains("seat") || "T".equals(team) || "CT".equals(team);
    }
    // The server also binds visitors without a seat to #1. Don't present that as a room they joined.
    private boolean member() {return current()!=1 || seated() || room.n.getBoolean("watching");}
    private boolean canSwitch() {
        return !RoomPage.inMatch(room.n) && (!RoomPage.locked(room.n) || current()==1 && !seated());
    }
    private boolean canLeave() {
        return room.n.getBoolean("watching") || !RoomPage.locked(room.n) && (current()!=1 || seated());
    }
    private String action(CompoundTag row) {
        boolean own=row.getInt("id")==current();
        if(!row.getBoolean("practice")) {
            String phase=row.getString("phase");
            if("PLAYING".equals(phase) && (own || current()==1) && !seated() && !RoomPage.inMatch(room.n))
                return "roomWatch";
            if(!own && ("WAITING".equals(phase) || "SELECTING".equals(phase))
                    && !row.getBoolean("full") && canSwitch()) return "join";
        }
        return own?"enter":"";
    }

    // Recheck the destination if a poll arrived while a change was awaiting confirmation.
    private boolean available(Change change) {
        if(change.from()!=current()) return false;
        return switch(change.action()) {
            case "create" -> canSwitch();
            case "roomLeave" -> canLeave();
            default -> {
                var rows=rooms();
                boolean found=false;
                for(int i=0;i<rows.size();i++) {
                    var row=rows.getCompound(i);
                    if(row.getInt("id")==change.id()) {found=action(row).equals(change.action()) && row.getString("instance").equals(change.instance());break;}
                }
                yield found;
            }
        };
    }
    private void choose(String action,int id) {choose(action,id,"");}
    private void choose(String action,int id,String instance) {
        if(!"enter".equals(action) && !"roomWatch".equals(action) && !room.n.getBoolean("watching")
                && member()) confirm=new Change(current(),action,id,instance);
        else room.homeAction(action,id,instance);
    }
    boolean cancelConfirm() {
        if(confirm==null) return false;
        confirm=null;
        hits.clear();
        return true;
    }
    private void move(int step) {
        page=Math.max(0,Math.min(pages()-1,page+step));
        hits.clear();
    }
    boolean scroll(double x,double y,double amount) {
        if(room.homePending() || amount==0 || x<LEFT || x>=RIGHT || y<84 || y>=FOOT+22) return false;
        cancelConfirm();
        move(amount<0?1:-1);
        return true;
    }
    boolean click(double x,double y) {
        if(room.homePending()) return true;
        for(var hit:hits) if(hit.covers(x,y)) {
            hits.clear();
            hit.action().run();
            return true;
        }
        return cancelConfirm() && y>=45;
    }
    private boolean hot(int x,int y,int w,int h,Runnable action) {
        if(action==null || room.homePending()) return false;
        var hit=new Hit(x,y,w,h,action);
        hits.add(hit);
        return hit.covers(mx,my);
    }

    void draw(GuiGraphics g,int mx,int my) {
        this.mx=mx;
        this.my=my;
        hits.clear();
        if(confirm!=null && !available(confirm)) cancelConfirm();
        var rows=rooms();
        page=Math.min(page,pages()-1);
        g.fill(LEFT,59,LEFT+2,72,ACCENT);
        label(g,text("roomList","房间列表"),LEFT+8,61,112,WHITE);
        label(g,text("roomCount","%s 个房间",rows.size()),LEFT+74,61,92,MUTED);
        int self=current();
        if(member()) {
            button(g,195,54,115,text("returnRoom","返回房间  #%s",self),ACCENT,()->choose("enter",self));
            var leave=room.n.getBoolean("watching")?text("stopWatching","退出观战"):
                    self==1?text("standUp","退座"):text("leaveRoom","离开房间");
            button(g,317,54,90,leave,WARNING,canLeave()?()->choose("roomLeave",self):null);
        }
        button(g,414,54,RIGHT-414,text("createRoom","+  新建房间"),INK,canSwitch()?()->choose("create",0):null);

        g.fill(LEFT,84,RIGHT,TOP,0xff131526);
        label(g,text("roomAndHost","房间 / 房主"),36,90,116,MUTED);
        label(g,text("mode","对局模式"),165,90,74,MUTED);
        label(g,text("roomMap","地图"),249,90,64,MUTED);
        center(g,text("seatCount","席位"),343,90,54,MUTED);
        center(g,text("roomStatus","状态"),409,90,66,MUTED);
        int start=page*PAGE;
        for(int i=0;i<PAGE && start+i<rows.size();i++) row(g,rows.getCompound(start+i),TOP+i*ROW);
        if(rows.isEmpty()) center(g,text("emptyRooms","暂无房间"),275,140,300,MUTED);
        footer(g);
    }

    private void row(GuiGraphics g,CompoundTag row,int y) {
        int id=row.getInt("id");
        boolean own=id==current() && member();
        String action=action(row);
        boolean enabled=!action.isEmpty() && !room.homePending();
        boolean over=enabled && hot(LEFT,y,RIGHT-LEFT,ROW-1,()->choose(action,id,row.getString("instance")));
        g.fill(LEFT,y,RIGHT,y+ROW-1,over?0xff363751:own?0xff2c2a45:0xf21c1e31);
        if(own || over) g.fill(LEFT,y,LEFT+2,y+ROW-1,ACCENT);
        var name=RoomChrome.roomName(id);
        label(g,name,36,y+5,own?85:118,own?ACCENT:WHITE);
        if(own) {
            g.fill(124,y+4,151,y+15,0xff494264);
            center(g,text("current","当前"),137,y+5,26,ACCENT);
        }
        String owner=row.getString("ownerName");
        label(g,owner.isBlank()?text("noHost","暂无房主"):text("roomHost","房主  %s",owner),36,y+17,118,MUTED);
        boolean defusal=RoomPage.defusal(row);
        (defusal?VanillaIcons.BATTLE:VanillaIcons.GUN).draw(g,164,y+8,14,WHITE);
        var mode=defusal?tr(row.getBoolean("casual") || "casual".equals(row.getString("preset"))?"casual":"competitive")
                :text("deathmatch","个人死斗");
        label(g,mode,183,y+11,61,WHITE);
        int map=row.getInt("map");
        label(g,row.getString("mapName").isBlank()?mapName(map):Component.literal(row.getString("mapName")),249,y+11,64,map>0?WHITE:DIM);
        int count=row.getInt("count"),capacity=row.getInt("capacity");
        center(g,Component.literal(count+" / "+capacity),343,y+11,58,WHITE);
        String phase=row.getString("phase");
        var status=row.getBoolean("practice")?tr("practice"):switch(phase) {
            case "WAITING" -> text("waiting","等待中");
            case "SELECTING" -> text("selecting","选图中");
            case "COPYING" -> text("copying","加载地图");
            case "COUNTDOWN" -> text("countdown","倒计时");
            case "PLAYING" -> tr("live");
            default -> text("unknownPhase","未知");
        };
        center(g,status,409,y+11,66,"WAITING".equals(phase)?OPEN:"PLAYING".equals(phase)?CT:BUSY);
        var caption=switch(action) {
            case "enter" -> text("enterRoom","进入");
            case "join" -> text("joinRoom","加入");
            case "roomWatch" -> text("watchRoom","观战");
            default -> row.getBoolean("full")?text("roomFull","已满"):text("roomLocked","不可加入");
        };
        if(enabled) g.fill(452,y+5,516,y+25,over?0xff544c78:own?0xff443c64:0xff303348);
        boolean watch="roomWatch".equals(action);
        if(watch) VanillaIcons.EYE.draw(g,462,y+9,12,WHITE);
        center(g,caption,watch?493:484,y+11,watch?37:61,enabled?over?WHITE:own?ACCENT:CT:DIM);
    }
    private Component mapName(int slot) {
        if(slot<=0) return text("noSelection","待选图");
        var maps=room.n.getList("maps",Tag.TAG_COMPOUND);
        for(int i=0;i<maps.size();i++) {
            var row=maps.getCompound(i);
            if(row.getInt("slot")==slot && !row.getString("name").isBlank())
                return Component.literal(row.getString("name"));
        }
        return tr("slot",slot);
    }

    private void footer(GuiGraphics g) {
        if(confirm!=null) {
            hits.clear();
            var change=confirm;
            var question=switch(change.action()) {
                case "create" -> text("confirmCreate","离开当前房间并新建房间？");
                case "join" -> text("confirmJoin","离开当前房间并加入 #%s？",change.id());
                default -> change.from()==1?text("confirmStandUp","退出当前座位？"):
                        text("confirmLeave","离开 #%s 并返回公共房间？",change.from());
            };
            g.fill(LEFT,FOOT-3,RIGHT,FOOT+25,0xff1e1e32);
            label(g,question,36,FOOT+7,382,WHITE);
            button(g,434,FOOT,50,Component.translatable("gui.yes"),WARNING,()->{
                cancelConfirm();
                if(available(change)) room.homeAction(change.action(),change.id(),change.instance());
            });
            button(g,489,FOOT,37,Component.translatable("gui.cancel"),WHITE,this::cancelConfirm);
            return;
        }
        if(room.homePending()) label(g,text("roomSending","正在连接…"),LEFT,FOOT+7,362,ACCENT);
        else if(room.homeError()!=null) label(g,room.homeError(),LEFT,FOOT+7,362,WARNING);
        if(pages()>1) {
            arrow(g,406,-1,page>0);
            center(g,Component.literal((page+1)+" / "+pages()),466,FOOT+7,62,WHITE);
            arrow(g,498,1,page+1<pages());
        }
    }
    private void arrow(GuiGraphics g,int x,int step,boolean enabled) {
        boolean over=hot(x,FOOT,28,22,enabled?()->move(step):null);
        g.fill(x,FOOT,x+28,FOOT+22,over?0xff454365:0xff25273c);
        VanillaIcons.arrow(g,x+9,FOOT+6,10,step<0?180:0,enabled?WHITE:DIM);
    }
    private void button(GuiGraphics g,int x,int y,int width,Component title,int color,Runnable action) {
        boolean over=hot(x,y,width,22,action);
        boolean enabled=action!=null && !room.homePending();
        int background=color==INK?(over?0xffd0c5ff:ACCENT):(over?0xff454365:0xff292b42);
        g.fill(x,y,x+width,y+22,enabled?background:0xff202235);
        center(g,title,x+width/2,y+7,width-6,enabled?color:DIM);
    }
    private void label(GuiGraphics g,Component value,int x,int y,int width,int color) {
        g.drawString(mc.font,MapScreen.shorten(mc.font,value.getString(),width),x,y,color,false);
    }
    private void center(GuiGraphics g,Component value,int x,int y,int width,int color) {
        var title=MapScreen.shorten(mc.font,value.getString(),width);
        g.drawString(mc.font,title,x-mc.font.width(title)/2,y,color,false);
    }
}
