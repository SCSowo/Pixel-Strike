package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import io.github.scsowo.pixelstrike.demo.BotRoster;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.*;
import java.util.UUID;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import net.minecraft.network.chat.Component;

public class ArenaScreen extends MenuPage {
    CompoundTag n;
    int slot;
    static Component tr(String k,Object... args) { return Component.translatable("pixelstrike.menu."+k,args); }
    ArenaScreen(CompoundTag tag) { this(tag,tr("title")); }
    ArenaScreen(CompoundTag tag,Component title) {
        super(title);
        n=tag;
        slot=n.getInt("slot");
        watching=n.getBoolean("active");
        teamPage=tag.getInt("seat")/MatchSeats.PAGE;
    }
    public static void open(CompoundTag n) {
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof MatchTerminatedScreen) return;
        if(n.getBoolean("terminated")) {
            if(mc.level!=null && mc.player!=null) mc.setScreen(new MatchTerminatedScreen());
            return;
        }
        var manager=ManagementScreen.owner(mc.screen);
        if(ZonePreview.accept(mc,n) || SpawnPanel.accept(mc,n)) return;
        if("manage".equals(n.getString("msg"))) {
            if(mc.level!=null && mc.player!=null && n.getBoolean("op")
                    && (mc.screen==null || mc.screen instanceof ArenaScreen)) {
                n.putString("msg","");
                mc.setScreen(new ManagementScreen(n));
            }
            return;
        }
        if("records".equals(n.getString("msg")) || "loadout".equals(n.getString("msg"))) {
            if("botPool".equals(n.getString("group")) && (manager==null || manager.page!=RoomPage.ADMIN || !manager.edit())) return;
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof PersonalScreen || mc.screen instanceof GunEditor)
                mc.setScreen(new PersonalScreen(n,manager));
            return;
        }
        if("mapRadar".equals(n.getString("msg"))) {
            if(mc.screen instanceof MapScreen picker) picker.accept(n);
            return;
        }
        if(n.contains("aiProfiles",Tag.TAG_COMPOUND)) {
            if(manager!=null && manager.page==RoomPage.ADMIN && manager.edit()
                    && manager.slot==n.getInt("slot") && n.getBoolean("op") && !n.getBoolean("active")) {
                if(mc.screen instanceof BotProfileScreen profiles) profiles.accept(n);
                else if(mc.screen==manager && manager.openingProfiles) {
                    manager.openingProfiles=false;
                    mc.setScreen(new BotProfileScreen(manager,n));
                }
            }
            return;
        }
        if("spawnPoll".equals(n.getString("msg"))) {
            SpawnPanel.poll(n);
            return;
        }
        if(n.contains(SpawnPoints.KEY,Tag.TAG_COMPOUND)) {
            if(mc.screen instanceof ManagementScreen a && a.points!=null && a.points.valid(n))
                a.points.refresh(n);
            return;
        }
        if("poll".equals(n.getString("msg"))) {
            SpawnPanel.poll(n);
            boolean lost=manager!=null && !n.getBoolean("op");
            boolean playing=n.getBoolean("active") && ShopScreen.enrolled();
            if(lost || (mc.screen instanceof ArenaScreen && manager==null && n.getBoolean("op"))
                    || (manager!=null && n.getBoolean("active") && (manager.page.managing() || mc.screen instanceof BotNameScreen || mc.screen instanceof PersonalScreen))
                    || (mc.screen instanceof MapScreen picker && !picker.refresh(n))
                    || (mc.screen instanceof BotNameScreen editor && !editor.valid(n))
                    || (manager!=null && manager.points!=null && !manager.points.valid(n))
                    || (manager!=null && manager.page.managing() && manager.slot!=n.getInt("slot"))) {
                n.putString("msg","");
                mc.setScreen(playing?null:next(n,null));
            } else if(mc.screen instanceof BotProfileScreen profiles) {
                profiles.poll(n);
            } else if(mc.screen instanceof ManagementScreen a && a.page==RoomPage.MAP) {
                a.refresh(n);
            } else if(mc.screen instanceof ArenaScreen a) {
                if(!a.n.getBoolean("active") && n.getBoolean("active") && ShopScreen.enrolled()) {
                    mc.setScreen(null); return;
                }
                n.putString("msg",a.n.getString("msg"));
                if(!n.contains("nevada")) a.musicOpen=false;
                var next=a.page.refresh(n);
                boolean rebuild=next!=a.page || (a.page==RoomPage.ADMIN && RoomPage.movement(n)!=RoomPage.movement(a.n));
                a.hits.clear();
                a.n=n;
                a.slot=n.getInt("slot");
                if(rebuild) a.showPage(next);
            }
            return;
        }
        if ("close".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof MapScreen || mc.screen instanceof ShopScreen || manager!=null) mc.setScreen(null);
        } else if(mc.level!=null) {
            mc.setScreen(next(n,manager));
        }
    }
    private static ArenaScreen next(CompoundTag n,ManagementScreen manager) {
        if(!n.getBoolean("op")) return new ArenaScreen(n);
        ManagementScreen next=new ManagementScreen(n);
        if(manager==null) return next;
        next.page=manager.page.refresh(n);
        if(next.page==RoomPage.MAP && manager.slot==next.slot) next.selectZone(manager.selectedZone());
        if(next.casual()) next.teamPage=manager.teamPage;
        if(manager.n.getBoolean("active")==n.getBoolean("active")) copyRoomTab(manager,next);
        return next;
    }
    private static void copyRoomTab(ArenaScreen from,ArenaScreen to) {
        to.watching=from.watching;
        to.viewerPage=from.viewerPage;
    }
    void request(String action,String value) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,slot,value));
    }
    boolean edit() { return this instanceof ManagementScreen && RoomPage.settings(n)==RoomPage.ADMIN; }
    private boolean naming() { return edit() && n.contains("lineups",Tag.TAG_LIST); }
    RoomPage page=RoomPage.ROOM;
    private boolean musicOpen;
    private int age;
    private record Hit(int x,int y,int w,int h,Runnable action) {}
    private final java.util.List<Hit> hits=new java.util.ArrayList<>();
    private int viewerPage;
    private boolean watching;
    private final RoomMaps roomMaps=new RoomMaps();
    int teamPage;
    boolean casual() {return n.getInt("teamSize")==MatchSeats.CASUAL;}
    private double mouseX,mouseY;
    int limit(int side) {
        String key=side==0?"tLimit":"ctLimit";
        return n.contains(key)?n.getInt(key):casual()?10:5;
    }
    void showPage(RoomPage next) {
        page=next;
        musicOpen=false;
        hits.clear();
        n.putString("msg","");
        rebuildWidgets();
    }
    public void tick() {
        if(++age%20==0) {
            if(page==RoomPage.ROOM) n.putString("msg","");
            request("poll","");
        }
    }
    protected void init() {
        hits.clear();
        if(page==RoomPage.ROOM) return;
        button(458,11,80,tr("spawn_back"),this::onClose);
        if(page.settingsHome() && RoomPage.movement(n)) movementButton();
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(page==RoomPage.ROOM) {room(g,mx,my);return;}
        if(page.settingsHome()) {
            heading(g,Component.translatable("options.title"));
            if(RoomPage.movement(n)) playerSettings(g);
        }
        super.renderPage(g,mx,my,partial);
    }
    boolean hover(int x,int y,int w,int h) {
        return mouseX>=x && mouseX<x+w && mouseY>=y && mouseY<y+h;
    }
    void hit(int x,int y,int w,int h,Runnable action) {
        hits.add(new Hit(x,y,w,h,action));
    }
    void chip(GuiGraphics g,int x,int y,int w,String key,int color,Runnable fn) {
        boolean primary=key.equals("start") || key.equals("practice") || key.equals("stop");
        var label=key.equals("edit")?GunEditor.text(key):tr(key);
        buttonLabel(g,x,y,w,label,color,primary,fn);
    }
    void buttonLabel(GuiGraphics g,int x,int y,int w,Component label,int color,boolean primary,Runnable fn) {
        boolean over=fn!=null && hover(x,y,w,20);
        g.fill(x,y,x+w,y+20,primary?(over?WHITE:color):(over?0xff443d60:0xff242e40));
        float size=Math.min(1,(w-4f)/Math.max(1,font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x+w/2.0,y+10,0);
        g.pose().scale(size,size,1);
        g.drawCenteredString(font,label,0,-4,primary?0x101b28:color);
        g.pose().popPose();
        if(fn!=null) hit(x,y,w,20,fn);
    }
    private void row(GuiGraphics g,int x,int y,int number,UUID id,String name,boolean over) {
        boolean self=minecraft.player.getUUID().equals(id);
        g.fill(x,y,x+170,y+30,self?SELECTED:over?0xff302e48:id==null?0xff141d2b:0xff1e293a);
        if(self || over) g.fill(x,y,x+2,y+30,ACCENT);
        g.drawString(font,(number<10?"0":"")+number,x+6,y+11,0x8292a8,false);
        if(id==null) return;
        MatchView.face(g,minecraft,id,x+24,y+6,17);
        g.drawString(font,MapScreen.shorten(font,name,self?111-font.width(tr("me")):117),x+47,y+11,WHITE,false);
        if(self) g.drawString(font,tr("me"),x+164-font.width(tr("me")),y+11,ACCENT,false);
    }

    private void seat(GuiGraphics g,int i,int x,int y) {
        var id=n.hasUUID("u"+i)?n.getUUID("u"+i):null;
        boolean bot=id!=null && n.getBoolean("bot"+i);
        boolean free=id==null && !n.getBoolean("active");
        int seatWidth=edit()?111:170;
        boolean over=free && hover(x,y,seatWidth,30);
        row(g,x,y,MatchSeats.number(i),id,bot?"":n.getString("p"+i),over);
        if(bot) {
            int level=n.getInt(n.contains("skill"+i)?"skill"+i:"skill");
            String label=BotRoster.label(n.getString("p"+i),n.getInt("number"+i));
            if(edit()) {
                if(hover(x+44,y+3,64,23)) g.fill(x+44,y+3,x+108,y+26,0xff443d60);
                hits.add(new Hit(x+44,y+3,64,23,()->request("skill",id.toString().replace("-",""))));
                if(naming()) chip(g,x+110,y+5,33,"edit",ACCENT,()->minecraft.setScreen(new BotNameScreen(this,n,i,false)));
                chip(g,x+146,y+5,20,"minus",T,()->request("bot","-"+i));
            }
            int limit=edit()?60:117;
            if(!edit()) g.drawString(font,"AI",x+150,y+17,MUTED,false);
            g.drawString(font,font.plainSubstrByWidth(label,limit),x+47,y+5,WHITE,false);
            g.drawString(font,tr("skill"+level).getString()+(edit()?" >":""),x+47,y+17,edit()?ACCENT:MUTED,false);
            if(!musicOpen && font.width(label)>limit && hover(x+44,y,limit+4,25))
                g.renderTooltip(font,Component.literal(label),(int)mouseX,(int)mouseY);
        } else if(free) {
            if(edit()) chip(g,x+113,y+5,53,"add",ACCENT,()->request("bot","+"+i));
            g.drawCenteredString(font,Component.literal("+  ").append(tr("take")),x+seatWidth/2+6,y+11,over?ACCENT:MUTED);
            hit(x,y,seatWidth,30,()->PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("seat",i,"")));
        }
    }

    void header(GuiGraphics g,int x,String label,int color) {
        g.fill(x,48,x+170,68,(color&0xffffff)|0x23000000);
        g.fill(x,48,x+2,68,color);
        g.drawString(font,label,x+8,54,color,false);
    }

    private void spectators(GuiGraphics g,int x) {
        var names=n.getList("bench",Tag.TAG_STRING);
        var ids=n.getList("benchIds",Tag.TAG_INT_ARRAY);
        int last=Math.max(0,(names.size()-1)/5);
        viewerPage=Math.min(viewerPage,last);
        if(last>0) {
            if(viewerPage>0) chip(g,x,FOOTER,32,"prev",ACCENT,()->viewerPage--);
            g.drawCenteredString(font,(viewerPage+1)+" / "+(last+1),x+85,FOOTER+6,MUTED);
            if(viewerPage<last) chip(g,x+138,FOOTER,32,"next",ACCENT,()->viewerPage++);
        }
        for(int i=0;i<5 && viewerPage*5+i<names.size();i++) {
            int j=viewerPage*5+i;
            UUID id=null;
            String name=names.getString(j);
            if(j<ids.size() && ids.getIntArray(j).length==4) id=NbtUtils.loadUUID(ids.get(j));
            else if(!name.isEmpty()) {
                var info=minecraft.getConnection().getPlayerInfo(name);
                id=info==null?net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name):info.getProfile().getId();
            }
            row(g,x,76+36*i,j+1,id,name,false);
        }
    }

    private void musicPicker(GuiGraphics g,int x,int w) {
        int y=FOOTER;
        var current=Soundtrack.read(n);
        g.fill(x,y,x+w,y+20,musicOpen?SELECTED:hover(x,y,w,20)?0xff443d60:0xff242e40);
        if(w>=91) disc(g,current,x+5,y+1);
        g.drawCenteredString(font,tr("musicKit"),x+w/2+(w>=91?3:-4),y+6,ACCENT);
        g.drawString(font,musicOpen?"−":"+",x+w-14,y+6,ACCENT,false);
        if(!musicOpen) {
            hit(x,y,w,20,()->musicOpen=true);
            return;
        }

        // A click outside the menu dismisses it without activating the seat behind it.
        hits.clear();
        var kits=Soundtrack.choices(n);
        int width=250,first=y-5-kits.size()*24;
        x=Math.min(x,W-12-width);
        // Seat text and player heads render above a fill at the room's depth.
        g.pose().pushPose();
        g.pose().translate(0,0,220);
        g.fill(x-2,first-2,x+width+2,y-4,0xff090e18);
        for(int i=0;i<kits.size();i++) {
            int top=first+i*24;
            var kit=kits.get(i);
            boolean selected=kit==current;
            g.fill(x,top,x+width,top+23,hover(x,top,width,23)?0xff443d60:selected?SELECTED:0xff242e40);
            if(selected) g.fill(x,top,x+2,top+23,ACCENT);
            disc(g,kit,x+5,top+3);
            g.drawString(font,font.plainSubstrByWidth(music(kit).getString(),width-31),x+26,top+7,selected?ACCENT:WHITE,false);
            hits.add(new Hit(x,top,width,23,()->{
                musicOpen=false;
                if(!selected) request("music",kit.id);
            }));
        }
        g.pose().popPose();
    }

    private void room(GuiGraphics g,int mx,int my) {
        hits.clear();
        mouseX=mx;mouseY=my;
        boolean active=n.getBoolean("active");
        String local=io.github.scsowo.pixelstrike.PixelStrike.BUILD;
        String remote=n.getString("serverBuild");
        boolean mismatch=!remote.isBlank() && !remote.equals(local);
        String msg=n.getString("msg");
        UiStyle.logo(g,12,7,28);
        g.drawString(font,"PIXEL STRIKE",46,10,WHITE,false);
        g.drawString(font,this instanceof ManagementScreen?title:tr(active?"live":"room"),46,23,ACCENT,false);
        g.fill(12,40,538,41,0xff36485f);
        g.fill(140,10,141,33,0xff36485f);
        g.drawString(font,tr("slot",slot),153,10,MUTED,false);
        if(n.contains("teamSize"))
            g.drawString(font,tr(casual()?"casual":"competitive"),209,10,ACCENT,false);
        String map=n.getString("name");
        String name=map.isBlank()?tr(slot==0?"test":"unnamed").getString():map;
        g.drawString(font,MapScreen.shorten(font,name,casual()?123:205),153,23,WHITE,false);
        if(casual()) {
            if(teamPage>0) chip(g,280,12,20,"prev",ACCENT,()->teamPage=0);
            g.drawCenteredString(font,(teamPage+1)+" / 2",319,18,WHITE);
            if(teamPage<1) chip(g,340,12,20,"next",ACCENT,()->teamPage=1);
        } else teamPage=0;
        for(int k=0;k<2;k++) {
            int x=12+178*k,side=n.getBoolean("swapped")?1-k:k;
            int first=(limit(side)>5?teamPage:0)*MatchSeats.PAGE+side*MatchSeats.COMPETITIVE;
            int color=side==0?T:CT;
            header(g,x,(k==0?ReviewStats.Team.A:ReviewStats.Team.B).label(),color);
            if(naming()) for(int i=first;i<first+MatchSeats.COMPETITIVE;i++) if(n.getBoolean("bot"+i)) {
                int anchor=i;
                chip(g,x+54,48,64,"botPool",ACCENT,
                        ()->minecraft.setScreen(new BotNameScreen(this,n,anchor,true)));
                break;
            }
            String total=n.getInt(side==0?"nt":"nc")+" / "+limit(side);
            g.drawString(font,total,x+164-font.width(total),54,color,false);
            for(int i=0;i<MatchSeats.COMPETITIVE && MatchSeats.number(first+i)<=limit(side);i++) seat(g,first+i,x,76+36*i);
        }
        g.fill(12,256,W-12,257,0xff30394b);
        var settings=RoomPage.settings(n);
        controls(g,active,settings==RoomPage.ROOM?170:146);
        if(settings!=RoomPage.ROOM) gear(g,settings);
        if(!msg.isEmpty()) g.drawCenteredString(font,tr(msg),W/2,291,0xffd895);
        if(mismatch) {
            g.drawString(font,"CLIENT  "+font.plainSubstrByWidth(local,80),12,291,MUTED,false);
            String server="SERVER  "+font.plainSubstrByWidth(remote,80);
            g.drawString(font,server,W-12-font.width(server),291,0xffc367,false);
        }
    }

    static final int FOOTER=264;

    private void tab(GuiGraphics g,int x,Component label,boolean bench) {
        boolean selected=watching==bench;
        boolean over=hover(x,48,83,20);
        g.fill(x,48,x+83,68,selected?SELECTED:over?0xff304059:0xff1e293a);
        if(selected) g.fill(x,66,x+83,68,ACCENT);
        g.drawCenteredString(font,MapScreen.shorten(font,label.getString(),79),x+41,54,selected?WHITE:MUTED);
        hit(x,48,83,20,()->watching=bench);
    }

    private record Control(String key,int color,Runnable click) {}
    static void voteSurrender(int revision,String action) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("surrender",revision,action));
        if(Minecraft.getInstance().screen instanceof ArenaScreen room) room.onClose();
    }
    private void surrender(GuiGraphics g) {
        int id=n.getInt("surrenderId");
        if(!n.contains("surrenderTime")) {
            buttonLabel(g,368,FOOTER,170,tr("surrenderStart"),WARNING,false,()->voteSurrender(id,"start"));
            return;
        }
        var tally=tr("surrender").copy().append("  "+n.getInt("surrenderYes")+"/"+n.getInt("surrenderNeed")
                +"  "+n.getInt("surrenderTime")+"s");
        g.drawCenteredString(font,MapScreen.shorten(font,tally.getString(),166),275,FOOTER+6,WHITE);
        if(n.getBoolean("surrenderVoted")) buttonLabel(g,368,FOOTER,170,tr("surrenderVoted"),MUTED,false,null);
        else {
            buttonLabel(g,368,FOOTER,83,tr("surrenderYes"),WARNING,false,()->voteSurrender(id,"yes"));
            buttonLabel(g,455,FOOTER,83,tr("surrenderNo"),ACCENT,false,()->voteSurrender(id,"no"));
        }
    }
    private void gear(GuiGraphics g,RoomPage settings) {
        int x=518,y=12;
        boolean over=!musicOpen && hover(x,y,20,20);
        int bg=over?0xff443d60:0xff242e40,ink=over?WHITE:ACCENT;
        g.fill(x,y,x+20,y+20,bg);
        g.fill(x+5,y+5,x+15,y+15,ink);
        g.fill(x+8,y+3,x+12,y+17,ink);
        g.fill(x+3,y+8,x+17,y+12,ink);
        for(int dx=4;dx<=13;dx+=9) for(int dy=4;dy<=13;dy+=9)
            g.fill(x+dx,y+dy,x+dx+3,y+dy+3,ink);
        g.fill(x+8,y+8,x+12,y+12,bg);
        if(!musicOpen) hit(x,y,20,20,()->showPage(settings));
    }

    private void playerSettings(GuiGraphics g) {
        boolean admin=page==RoomPage.ADMIN;
        int x=admin?12:76,y=admin?52:99,w=admin?526:398,size=admin?24:32;
        g.fill(x,y,x+w,y+size+16,0xff151f31);
        g.fill(x,y,x+2,y+size+16,ACCENT);
        MatchView.face(g,minecraft,minecraft.player.getUUID(),x+12,y+8,size);
        var name=minecraft.player.getGameProfile().getName();
        g.drawString(font,MapScreen.shorten(font,name,admin?139:330),x+size+22,y+size/2+4,WHITE,false);
    }

    private void movementButton() {
        boolean admin=page==RoomPage.ADMIN;
        var label=Component.translatableWithFallback("pixelstrike.menu.csMovement","CS · %s",
                Component.translatable("key.categories.movement"));
        addRenderableWidget(new Button(admin?206:76,admin?52:151,admin?332:398,admin?40:48,label,
                b->request("csMovement",n.getBoolean("csMovement")?"0":"1"),message->message.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                // The poll acknowledgement updates n without rebuilding the screen.
                boolean enabled=n.getBoolean("csMovement");
                var state=Component.translatable(enabled?"pixelstrike.guns.on":"pixelstrike.guns.off");
                int x=getX(),right=x+getWidth(),mid=getY()+getHeight()/2;
                g.fill(x,getY(),right,getY()+getHeight(),isHoveredOrFocused()?SELECTED:0xff243045);
                g.drawString(font,MapScreen.shorten(font,label.getString(),getWidth()-76-font.width(state)),x+14,mid-4,WHITE,false);
                g.drawString(font,state,right-50-font.width(state),mid-4,enabled?ACCENT:MUTED,false);
                g.fill(right-40,mid-7,right-14,mid+7,enabled?ACCENT:0xff566378);
                int knob=enabled?right-26:right-38;
                g.fill(knob,mid-5,knob+10,mid+5,enabled?0xff242e40:WHITE);
            }
        });
    }
    private void controls(GuiGraphics g,boolean active,int headerWidth) {
        if(active && n.contains("surrenderId")) surrender(g);
        if(active && this instanceof ManagementScreen) chip(g,368,12,headerWidth,"stop",WARNING,()->request("stop",""));
        else if(n.contains("voteNeed")) {
            int time=n.getInt("voteTime");
            var goal=RoomMaps.goal(n);
            g.drawString(font,MapScreen.shorten(font,goal.getString(),headerWidth-46),368,18,ACCENT,false);
            if(n.contains("voteTime")) {
                String clock="00:"+(time<10?"0":"")+time;
                g.drawString(font,clock,368+headerWidth-font.width(clock),18,time<=5?WARNING:WHITE,false);
            }
        } else if(this instanceof ManagementScreen && RoomPage.canSetLimits(n)) {
            var limits=tr("capacity").copy().append("  "+limit(0)+" v "+limit(1)+"  ").append(tr("next"));
            buttonLabel(g,368,12,headerWidth,limits,ACCENT,false,()->showPage(RoomPage.LIMITS));
        } else if(!active) {
            var state="-".equals(n.getString("team"))?tr("title"):n.getInt("nt")==0 || n.getInt("nc")==0?tr("need"):
                    Component.translatableWithFallback("pixelstrike.room.wait","等待开赛");
            g.drawCenteredString(font,MapScreen.shorten(font,state.getString(),headerWidth),368+headerWidth/2,18,MUTED);
        }
        tab(g,368,tr("maps"),false);
        tab(g,455,tr("bench",n.getList("bench",Tag.TAG_STRING).size()),true);
        if(watching) spectators(g,368);
        else roomMaps.render(g,this,font);
        var actions=new java.util.ArrayList<Control>();
        if(!active) {
            if(!"-".equals(n.getString("team"))) actions.add(new Control("leave",T,()->request("leave","")));
            actions.add(new Control("loadout",ACCENT,()->PersonalScreen.load("CT".equals(n.getString("team"))?30:0,"")));
            if(n.getBoolean("records")) actions.add(new Control("review",ACCENT,()->request("records","")));
            else if(MatchView.reviewable()) actions.add(new Control("review",ACCENT,()->MatchView.review(this)));
        } else if(ShopScreen.enrolled()) {
            boolean available=ShopScreen.canOpen();
            actions.add(new Control("shop",available?ACCENT:MUTED,available?()->request("shop",""):null));
        }
        if(n.contains("nevada")) actions.add(new Control("musicKit",ACCENT,null));
        if(edit() && !watching) {
            String action=n.getInt("nt")+n.getInt("nc")==0?"practice":"start";
            chip(g,368,FOOTER,170,action,ACCENT,()->request(action,""));
        }
        // Pack only actions available to this viewer. Render the open popup last.
        int musicX=0,musicWidth=0;
        int span=n.contains("surrenderTime")?174:352;
        for(int i=0;i<actions.size();i++) {
            var action=actions.get(i);
            int x=12+i*span/actions.size(),w=12+(i+1)*span/actions.size()-4-x;
            if(action.key.equals("musicKit")) {musicX=x;musicWidth=w;}
            else chip(g,x,FOOTER,w,action.key,action.color,action.click);
        }
        if(musicWidth>0) musicPicker(g,musicX,musicWidth);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(page!=RoomPage.ROOM) return super.mouseClicked(mx,my,button);
        if(button==0) {
            mouseX=localX(mx); mouseY=localY(my);
            for(var hit:hits) if(hover(hit.x,hit.y,hit.w,hit.h)) {
                hit.action.run();
                hits.clear();
                return true;
            }
            if(musicOpen) {musicOpen=false;hits.clear();return true;}
        }
        return false;
    }
    @Override public void onClose() {
        if(musicOpen) {musicOpen=false;hits.clear();return;}
        if(page!=RoomPage.ROOM) showPage(page.back()); else super.onClose();
    }
    public boolean isPauseScreen() { return false; }
}
