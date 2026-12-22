package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import io.github.scsowo.pixelstrike.demo.BotRoster;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import io.github.scsowo.pixelstrike.demo.Soundtrack;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import java.util.UUID;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import net.minecraft.network.chat.Component;

public class ArenaScreen extends Screen {
    CompoundTag n;
    int slot;
    private int x,y;
    static Component tr(String k,Object... args) { return Component.translatable("pixelstrike.menu."+k,args); }
    ArenaScreen(CompoundTag tag) { this(tag,tr("title")); }
    ArenaScreen(CompoundTag tag,Component title) {
        super(title);
        n=tag;
        slot=n.getInt("slot");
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
        if("manage".equals(n.getString("msg"))) {
            if(mc.level!=null && mc.player!=null && n.getBoolean("op")
                    && (mc.screen==null || mc.screen instanceof ArenaScreen)) {
                n.putString("msg","");
                mc.setScreen(new ManagementScreen(n));
            }
            return;
        }
        if("records".equals(n.getString("msg")) || "loadout".equals(n.getString("msg"))) {
            if("botPool".equals(n.getString("group")) && (manager==null || !manager.edit())) return;
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof PersonalScreen || mc.screen instanceof GunEditor)
                mc.setScreen(new PersonalScreen(n,manager));
            return;
        }
        if("mapRadar".equals(n.getString("msg"))) {
            if(mc.screen instanceof MapScreen picker) picker.accept(n);
            return;
        }
        if("spawnPoll".equals(n.getString("msg"))) {
            SpawnScreen.poll(n);
            return;
        }
        if(n.contains(SpawnPoints.KEY,Tag.TAG_COMPOUND)) {
            if(mc.screen instanceof SpawnScreen editor && editor.valid(n)) editor.refresh(n);
            else if(mc.screen instanceof ManagementScreen a && a.openingSpawns
                    && a.slot==n.getInt("slot") && a.edit()) {
                a.openingSpawns=false;
                mc.setScreen(new SpawnScreen(a,n));
            }
            return;
        }
        if("poll".equals(n.getString("msg"))) {
            SpawnScreen.poll(n);
            boolean lost=manager!=null && !n.getBoolean("op");
            boolean playing=n.getBoolean("active") && ShopScreen.enrolled();
            if(lost || (manager!=null && n.getBoolean("active") && (mc.screen!=manager || manager.rules))
                    || (mc.screen instanceof MapScreen picker && !picker.refresh(n))
                    || (mc.screen instanceof BotNameScreen editor && !editor.valid(n))
                    || (mc.screen instanceof SpawnScreen spawns && !spawns.valid(n))
                    || (manager!=null && manager.rules && manager.slot!=n.getInt("slot"))) {
                n.putString("msg","");
                mc.setScreen(playing?null:lost?new ArenaScreen(n):next(n,manager));
            } else if(mc.screen instanceof ArenaScreen a && !a.rules) {
                if(!a.n.getBoolean("active") && n.getBoolean("active") && ShopScreen.enrolled()) {
                    mc.setScreen(null); return;
                }
                n.putString("msg",a.n.getString("msg"));
                if(!n.contains("nevada")) a.musicOpen=false;
                a.hits.clear();
                a.n=n;
                a.slot=n.getInt("slot");
            }
            return;
        }
        if ("close".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof MapScreen || manager!=null) mc.setScreen(null);
        } else if(mc.level!=null) {
            mc.setScreen(next(n,manager));
        }
    }
    private static ArenaScreen next(CompoundTag n,ManagementScreen manager) {
        if(manager==null || !n.getBoolean("op")) return new ArenaScreen(n);
        ArenaScreen next=new ManagementScreen(n);
        next.rules=manager.rules && next.edit();
        if(next.casual()) next.teamPage=manager.teamPage;
        return next;
    }
    void request(String action,String value) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,slot,value));
    }
    private void button(int dx,int dy,int w,Component text,Runnable r) {
        addRenderableWidget(Button.builder(text,b->r.run()).bounds(x+dx,y+dy,w,17).build());
    }
    private void action(int dx,int dy,int w,String key) {
        button(dx,dy,w,tr(key),()->request(key,""));
    }
    boolean edit() { return this instanceof ManagementScreen && n.getBoolean("op") && !n.getBoolean("active"); }
    private boolean naming() { return edit() && n.contains("lineups",Tag.TAG_LIST); }
    boolean rules,openingSpawns;
    private boolean musicOpen;
    private int age;
    private record Hit(int x,int y,int w,int h,Runnable action) {}
    private final java.util.List<Hit> hits=new java.util.ArrayList<>();
    private static final int W=550,H=268;
    private int viewerPage;
    int teamPage;
    boolean casual() {return n.getInt("teamSize")==MatchSeats.CASUAL;}
    private float scale;
    private double mouseX,mouseY;
    void page(boolean settings) {
        rules=settings;
        openingSpawns=false;
        hits.clear();
        n.putString("msg","");
        rebuildWidgets();
    }
    public void tick() {
        if(++age%20==0) {
            if(!rules) n.putString("msg","");
            request("poll","");
        }
    }
    protected void init() {
        hits.clear();
        scale=Math.min(1.35f,Math.min((width-12f)/W,(height-12f)/H));
        if(!rules) return;
        x=width/2-151;
        y=height/2-114;
        button(6,24,90,tr("spawn_back"),()->page(false));
        action(6,48,32,"prev");
        action(112,48,32,"next");
        if(n.contains("maps",Tag.TAG_LIST))
            button(148,48,148,tr("maps"),()->minecraft.setScreen(new MapScreen(n,this)));
        else button(148,48,148,tr("done"),()->page(false));
        if(slot==0) return;
        if(n.getBoolean("editSpawns")) button(148,24,148,tr("spawns"),this::spawns);
        var name=new EditBox(font,x+7,y+70,136,15,tr("name"));
        name.setMaxLength(32);
        name.setValue(n.getString("name"));
        addRenderableWidget(name);
        button(148,69,68,tr("name"),()->request("name",name.getValue()));
        action(220,69,76,"import");
        action(6,90,138,"corner");
        action(148,90,148,"unbound");
        for(int i=0;i<5;i++) {
            String key=Arena.KEYS[i];
            int row=111+i*19;
            if(i<4) button(150,row,70,tr("set"),()->request("set",key));
            button(223,row,73,tr("finish"),()->request("finish",key));
        }
    }
    public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        if(!rules) { room(g,mx,my);return; }
        int h=228;
        g.fillGradient(x,y,x+302,y+h,0xf21a2532,0xf210151f);
        g.fill(x,y,x+302,y+1,ACCENT);
        g.drawString(font,tr("rules"),x+8,y+9,0xffffff,false);
        g.drawString(font,tr("side",n.getString("team")),x+205,y+9,0xb7cadd,false);
        if(edit()) {
            g.drawCenteredString(font,tr("slot",slot),x+75,y+53,0xffffff);
            if (slot==0) g.drawCenteredString(font,tr("manual"),x+151,y+98,0x9cddff);
            else for(int i=0;i<5;i++) {
                String k=Arena.KEYS[i];
                int[] q=n.getIntArray(k);
                int row=y+116+i*19;
                g.drawString(font,tr(k),x+7,row,q.length==6?0x9cddff:0xb7cadd,false);
                if(q.length==6) {
                    String center=((q[0]+q[1])>>1)+" "+((q[2]+q[3])>>1)+" "+((q[4]+q[5])>>1);
                    g.drawString(font,font.plainSubstrByWidth(center,94),x+51,row,0xdce5ee,false);
                    if(mx>=x+5 && mx<x+148 && my>=row-3 && my<row+13)
                        g.renderTooltip(font,Component.literal(java.util.Arrays.toString(q)),mx,my);
                }
            }
        } else g.drawCenteredString(font,tr("map",slot,n.getString("name")),x+151,y+53,0xe5ecff);
        String msg=n.getString("msg");
        if (!msg.isEmpty()) g.drawCenteredString(font,tr(msg),x+151,y+h-12,0xffdf99);
        else if(edit() && slot>0 && minecraft.player!=null) {
            var here=minecraft.player.blockPosition();
            var first=n.contains("corner")?net.minecraft.core.BlockPos.of(n.getLong("corner")):here;
            var q=Arena.zone(first,here);
            String dims=(q[1]-q[0]+1)+" × "+(q[3]-q[2]+1)+" × "+(q[5]-q[4]+1);
            String end=here.toShortString();
            g.drawCenteredString(font,n.contains("corner") ? first.toShortString()+" → "+end+"    "+dims : end,
                    x+151,y+h-12,Arena.valid(q,true)?0x9cddff:0xff8989);
            if(x>118 || width-x-302>118) zonePreview(g,q,x>118?x-116:x+306,y+55);
        }
        super.render(g,mx,my,partial);
        if(edit() && slot>0 && minecraft.player!=null && x<=118 && mx>=x+6 && mx<x+144 && my>=y+90 && my<y+107) {
            var pos=minecraft.player.blockPosition();
            zonePreview(g,Arena.zone(n.contains("corner")?net.minecraft.core.BlockPos.of(n.getLong("corner")):pos,pos),x+157,y+98);
        }
    }
    private void zonePreview(GuiGraphics g,int[] candidate,int px,int py) {
        int minX=candidate[0],maxX=candidate[1],minZ=candidate[4],maxZ=candidate[5];
        for(String id:Arena.KEYS) {
            int[] a=n.getIntArray(id);
            if(a.length!=6) continue;
            minX=Math.min(minX,a[0]);maxX=Math.max(maxX,a[1]);
            minZ=Math.min(minZ,a[4]);maxZ=Math.max(maxZ,a[5]);
        }
        double scale=100.0/Math.max(1.0+maxX-minX,1.0+maxZ-minZ);
        g.fill(px,py,px+112,py+112,0xf0111924);
        for(int i=4;i>=-1;i--) {
            var a=i<0?candidate:n.getIntArray(Arena.KEYS[i]);
            if(a.length!=6) continue;
            int color=switch(i){case 0->T;case 1->CT;case 2,3->0xffffcf74;case 4->0xff637589;default->0xff87f1bd;};
            int u=px+6+(int)((a[0]-minX)*scale),v=py+6+(int)((a[4]-minZ)*scale);
            int w=Math.max(2,(int)((a[1]-a[0]+1)*scale)),h=Math.max(2,(int)((a[5]-a[4]+1)*scale));
            g.fill(u,v,u+w,v+h,0x33000000|(color&0xffffff));
            g.renderOutline(u,v,w,h,color|0xff000000);
            if(i>=0 && i<4) g.drawCenteredString(font,Arena.KEYS[i].toUpperCase(java.util.Locale.ROOT),u+w/2,v+h/2-4,color);
        }
    }
    void spawns() {
        if(!edit() || !n.getBoolean("editSpawns") || openingSpawns) return;
        openingSpawns=true;
        request("spawnList","");
    }
    boolean hover(int x,int y,int w,int h) {
        return mouseX>=x && mouseX<x+w && mouseY>=y && mouseY<y+h;
    }
    void hit(int x,int y,int w,int h,Runnable action) {
        hits.add(new Hit(x,y,w,h,action));
    }
    void chip(GuiGraphics g,int x,int y,int w,String key,int color,Runnable fn) {
        boolean over=hover(x,y,w,19);
        boolean primary=key.equals("start") || key.equals("practice") || key.equals("stop");
        g.fill(x,y,x+w,y+19,primary?(over?0xffffffff:color):(over?0xff443d60:0xff242e40));
        g.drawCenteredString(font,key.equals("edit")?GunEditor.text(key):tr(key),x+w/2,y+6,primary?0x101b28:color);
        hits.add(new Hit(x,y,w,19,fn));
    }
    private void row(GuiGraphics g,int x,int y,int number,UUID id,String name,boolean over) {
        boolean self=minecraft.player.getUUID().equals(id);
        g.fill(x,y,x+170,y+25,self?SELECTED:over?0xff302e48:id==null?0xff141d2b:0xff1e293a);
        if(self || over) g.fill(x,y,x+2,y+25,ACCENT);
        g.drawString(font,(number<10?"0":"")+number,x+6,y+9,0x8292a8,false);
        if(id==null) return;
        MatchView.face(g,minecraft,id,x+24,y+4,17);
        g.drawString(font,font.plainSubstrByWidth(name,self?95:118),x+47,y+9,WHITE,false);
        if(self) g.drawString(font,tr("me"),x+147,y+9,ACCENT,false);
    }

    private void seat(GuiGraphics g,int i,int x,int y) {
        var id=n.hasUUID("u"+i)?n.getUUID("u"+i):null;
        boolean bot=id!=null && n.getBoolean("bot"+i);
        boolean free=id==null && !n.getBoolean("active");
        boolean over=free && !edit() && hover(x,y,170,25);
        row(g,x,y,MatchSeats.number(i),id,bot?"":n.getString("p"+i),over);
        if(bot) {
            int level=n.getInt(n.contains("skill"+i)?"skill"+i:"skill");
            String label=BotRoster.label(n.getString("p"+i),n.getInt("number"+i));
            if(edit()) {
                if(hover(x+44,y+1,64,23)) g.fill(x+44,y+1,x+108,y+24,0xff443d60);
                hits.add(new Hit(x+44,y+1,64,23,()->request("skill",id.toString().replace("-",""))));
                if(naming()) chip(g,x+110,y+3,33,"edit",ACCENT,()->minecraft.setScreen(new BotNameScreen(this,n,i,false)));
                chip(g,x+146,y+3,20,"minus",T,()->request("bot","-"+i));
            }
            int limit=edit()?60:118;
            g.drawString(font,font.plainSubstrByWidth(label,limit),x+47,y+3,WHITE,false);
            g.drawString(font,tr("skill"+level).getString()+(edit()?" >":""),x+47,y+14,edit()?ACCENT:MUTED,false);
            if(!musicOpen && font.width(label)>limit && hover(x+44,y,limit+4,25))
                g.renderTooltip(font,Component.literal(label),(int)mouseX,(int)mouseY);
        } else if(free) {
            if(edit()) {
                chip(g,x+46,y+3,120,"add",ACCENT,()->request("bot","+"+i));
                return;
            }
            g.drawCenteredString(font,over?tr("take"):Component.literal("+"),x+85,y+9,over?ACCENT:0x647c97);
            hits.add(new Hit(x,y,170,25,()->PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("seat",i,""))));
        }
    }

    void header(GuiGraphics g,int x,String label,int color) {
        g.fill(x,45,x+170,65,(color&0xffffff)|0x23000000);
        g.fill(x,45,x+2,65,color);
        g.drawString(font,label,x+8,51,color,false);
    }

    private void spectators(GuiGraphics g,int x) {
        var names=n.getList("bench",Tag.TAG_STRING);
        var ids=n.getList("benchIds",Tag.TAG_INT_ARRAY);
        int last=Math.max(0,(names.size()-1)/5);
        viewerPage=Math.min(viewerPage,last);
        header(g,x,tr("bench",names.size()).getString(),MUTED);
        if(viewerPage>0) chip(g,x+126,45,20,"prev",ACCENT,()->viewerPage--);
        if(viewerPage<last) chip(g,x+149,45,20,"next",ACCENT,()->viewerPage++);
        for(int i=0;i<5;i++) {
            int j=viewerPage*5+i;
            UUID id=null;
            String name=j<names.size()?names.getString(j):"";
            if(j<ids.size() && ids.getIntArray(j).length==4) id=NbtUtils.loadUUID(ids.get(j));
            else if(!name.isEmpty()) {
                var info=minecraft.getConnection().getPlayerInfo(name);
                id=info==null?net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name):info.getProfile().getId();
            }
            row(g,x,69+28*i,j+1,id,name,false);
        }
    }

    private void musicPicker(GuiGraphics g) {
        int x=279,y=225,w=102;
        var current=Soundtrack.read(n);
        g.fill(x,y,x+w,y+19,musicOpen?SELECTED:hover(x,y,w,19)?0xff443d60:0xff242e40);
        disc(g,current,x+5,y+1);
        g.drawCenteredString(font,tr("musicKit"),x+54,y+6,ACCENT);
        g.drawString(font,musicOpen?"−":"+",x+w-14,y+6,ACCENT,false);
        if(!musicOpen) {
            hits.add(new Hit(x,y,w,19,()->musicOpen=true));
            return;
        }

        // A click outside the menu dismisses it without activating the seat behind it.
        hits.clear();
        var kits=Soundtrack.choices(n);
        int width=250,first=y-5-kits.size()*24;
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
        var pose=g.pose();
        pose.pushPose();
        float ox=(width-W*scale)/2,oy=(height-H*scale)/2;
        pose.translate(ox,oy,0);
        pose.scale(scale,scale,1);
        mouseX=(mx-ox)/scale; mouseY=(my-oy)/scale;
        boolean active=n.getBoolean("active");
        g.fillGradient(0,0,W,H,0xfa172132,0xfa0c111c);
        g.fill(0,0,W,1,ACCENT);
        UiStyle.logo(g,12,7,28);
        g.drawString(font,"PIXEL STRIKE",46,10,WHITE,false);
        g.drawString(font,this instanceof ManagementScreen?title:tr(active?"live":"room"),46,23,ACCENT,false);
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
            int first=teamPage*MatchSeats.PAGE+side*MatchSeats.COMPETITIVE;
            int color=side==0?T:CT;
            header(g,x,(k==0?ReviewStats.Team.A:ReviewStats.Team.B).label(),color);
            if(naming()) for(int i=first;i<first+MatchSeats.COMPETITIVE;i++) if(n.getBoolean("bot"+i)) {
                int anchor=i;
                chip(g,x+54,45,64,"botPool",ACCENT,
                        ()->minecraft.setScreen(new BotNameScreen(this,n,anchor,true)));
                break;
            }
            String total=n.getInt(side==0?"nt":"nc")+" / "+(casual()?MatchSeats.CASUAL:MatchSeats.COMPETITIVE);
            g.drawString(font,total,x+164-font.width(total),51,color,false);
            for(int i=0;i<MatchSeats.COMPETITIVE;i++) seat(g,first+i,x,69+28*i);
        }
        g.fill(12,215,W-12,216,0xff30394b);
        controls(g,active);
        String msg=n.getString("msg");
        if(!msg.isEmpty()) g.drawCenteredString(font,tr(msg),W/2,254,0xffd895);

        String local=io.github.scsowo.pixelstrike.PixelStrike.BUILD;
        String remote=n.getString("serverBuild");
        boolean mismatch=!remote.isBlank() && !remote.equals(local);
        g.drawString(font,"CLIENT  "+font.plainSubstrByWidth(local,80),12,254,0x8fa7bc,false);
        String server="SERVER  "+font.plainSubstrByWidth(remote.isBlank()?"—":remote,80);
        g.drawString(font,server,W-12-font.width(server),254,mismatch?0xffc367:0x8fa7bc,false);
        pose.popPose();
    }
    void controls(GuiGraphics g,boolean active) {
        if(n.contains("maps",Tag.TAG_LIST))
            chip(g,457,12,81,"maps",ACCENT,()->minecraft.setScreen(new MapScreen(n,this)));
        spectators(g,368);
        if(!active) {
            if(!"-".equals(n.getString("team"))) chip(g,12,225,81,"leave",T,()->request("leave",""));
            chip(g,101,225,81,"loadout",ACCENT,()->PersonalScreen.load("CT".equals(n.getString("team"))?30:0,""));
            if(n.getBoolean("records")) chip(g,190,225,81,"review",ACCENT,()->request("records",""));
            if(n.getBoolean("roomRecords")) {
                g.fill(389,225,538,244,hover(389,225,149,19)?0xff443d60:0xff242e40);
                g.drawCenteredString(font,tr("room").getString()+" / "+tr("review").getString(),463,231,ACCENT);
                hit(389,225,149,19,()->request("roomRecords",""));
            } else if(!n.getBoolean("records") && MatchView.reviewable()) chip(g,190,225,81,"review",ACCENT,()->MatchView.review(this));
        } else if(ShopScreen.enrolled()) chip(g,12,225,95,"shop",ACCENT,()->request("shop",""));
        if(n.contains("nevada")) musicPicker(g);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(!rules && !ArenaKeys.MANAGE.isUnbound() && ArenaKeys.MANAGE.matches(key,scan)) {
            if(this instanceof ManagementScreen) onClose();
            else if(n.getBoolean("op")) request("manage","");
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(rules) return super.mouseClicked(mx,my,button);
        if(button==0) {
            mouseX=(mx-(width-W*scale)/2)/scale; mouseY=(my-(height-H*scale)/2)/scale;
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
        if(rules) page(false); else super.onClose();
    }
    public boolean isPauseScreen() { return false; }
}
