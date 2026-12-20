package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public final class ArenaScreen extends Screen {
    private CompoundTag n;
    private int slot;
    private int x,y;
    private static Component tr(String k,Object... args) { return Component.translatable("pixelstrike.menu."+k,args); }
    private ArenaScreen(CompoundTag tag) {
        super(tr("title"));
        n=tag;
        slot=n.getInt("slot");
    }
    public static void open(CompoundTag n) {
        var mc=Minecraft.getInstance();
        if("records".equals(n.getString("msg")) || "loadout".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof PersonalScreen)
                mc.setScreen(new PersonalScreen(n));
            return;
        }
        if("poll".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen a && !a.rules) {
                if(!a.n.getBoolean("active") && n.getBoolean("active") && ShopScreen.enrolled()) {
                    mc.setScreen(null); return;
                }
                n.putString("msg",a.n.getString("msg"));
                a.n=n;
                a.slot=n.getInt("slot");
            }
            return;
        }
        if ("close".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen) mc.setScreen(null);
        } else if(mc.level!=null) {
            var next=new ArenaScreen(n);
            next.rules=mc.screen instanceof ArenaScreen a && a.rules && next.edit();
            mc.setScreen(next);
        }
    }
    private void request(String action,String value) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,slot,value));
    }
    private void button(int dx,int dy,int w,Component text,Runnable r) {
        addRenderableWidget(Button.builder(text,b->r.run()).bounds(x+dx,y+dy,w,17).build());
    }
    private void action(int dx,int dy,int w,String key) {
        button(dx,dy,w,tr(key),()->request(key,""));
    }
    private boolean edit() { return n.getBoolean("op") && !n.getBoolean("active"); }
    private boolean rules;
    private int age;
    private record Hit(int x,int y,int w,int h,Runnable action) {}
    private final java.util.List<Hit> hits=new java.util.ArrayList<>();
    private static final int W=492,H=268,T=0xffff93b6,CT=0xff88d5ff,MINT=0xff71efd0;
    private float scale;
    private double mouseX,mouseY;
    private void page(boolean settings) {
        rules=settings;
        hits.clear();
        n.putString("msg","");
        rebuildWidgets();
    }
    public void tick() {
        if(!rules && ++age%20==0) {
            n.putString("msg","");
            request("poll","");
        }
    }
    protected void init() {
        hits.clear();
        scale=Math.min(1.35f,Math.min((width-12f)/W,(height-12f)/H));
        if(!rules) return;
        x=width/2-151;
        y=height/2-114;
        button(6,24,90,tr("back"),()->page(false));
        action(6,48,32,"prev");
        action(112,48,32,"next");
        button(148,48,148,tr("done"),()->page(false));
        if(slot==0) return;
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
        g.fill(x,y,x+151,y+1,0xff9cddff);
        g.fill(x+151,y,x+302,y+1,0xffff9bbf);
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
        super.render(g,mx,my,partial);
    }
    private boolean hover(int x,int y,int w,int h) {
        return mouseX>=x && mouseX<x+w && mouseY>=y && mouseY<y+h;
    }
    private void chip(GuiGraphics g,int x,int y,int w,String key,int color,Runnable fn) {
        boolean over=hover(x,y,w,19);
        boolean primary=key.equals("start") || key.equals("train") || key.equals("stop");
        g.fill(x,y,x+w,y+19,primary?(over?0xffffffff:color):(over?0xff33485d:0xff1f3043));
        g.drawCenteredString(font,tr(key),x+w/2,y+6,primary?0x101b28:color);
        hits.add(new Hit(x,y,w,19,fn));
    }
    private void seat(GuiGraphics g,int i,int x,int y,int color) {
        boolean bot=n.getBoolean("bot"+i);
        boolean taken=n.hasUUID("u"+i);
        boolean self=taken && minecraft.player.getUUID().equals(n.getUUID("u"+i));
        boolean free=!taken && !bot && !n.getBoolean("active");
        boolean over=free && hover(x,y,170,25);
        g.fill(x,y,x+170,y+25,self?0xff284556:over?0xff283b51:taken||bot?0xff1b2b3c:0xff121e2e);
        if(self || over) g.fill(x,y,x+2,y+25,self?MINT:color);
        g.drawString(font,"0"+(i%5+1),x+6,y+9,0x758ba3,false);
        if(taken && !bot) {
            var id=n.getUUID("u"+i);
            var info=minecraft.getConnection().getPlayerInfo(id);
            var skin=info==null?net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(id):info.getSkinLocation();
            PlayerFaceRenderer.draw(g,skin,x+24,y+4,17);
            g.drawString(font,font.plainSubstrByWidth(n.getString("p"+i),96),x+47,y+9,0xffffff,false);
            if(self) g.drawString(font,tr("me"),x+147,y+9,MINT,false);
        } else if(bot) {
            if(edit()) chip(g,x+146,y+3,20,"minus",T,()->request("bot","-"+i));
            PlayerFaceRenderer.draw(g,net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(n.getUUID("u"+i)),x+24,y+4,17);
            g.drawString(font,"AI "+n.getInt("number"+i)+"  /  "+tr("skill"+n.getInt("skill")).getString(),x+47,y+9,color,false);
        } else if(free) {
            g.drawCenteredString(font,over?tr("take"):Component.literal("+"),x+(edit()?70:85),y+9,over?color:0x647c97);
            if(edit()) chip(g,x+127,y+3,40,"add",CT,()->request("bot","+"+i));
            hits.add(new Hit(x,y,edit()?126:170,25,()->PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("seat",i,""))));
        }
    }
    private void room(GuiGraphics g,int mx,int my) {
        hits.clear();
        var pose=g.pose();
        pose.pushPose();
        float ox=(width-W*scale)/2,oy=(height-H*scale)/2;
        pose.translate(ox,oy,0);
        pose.scale(scale,scale,1);
        mouseX=(mx-ox)/scale; mouseY=(my-oy)/scale;
        boolean active=n.getBoolean("active"),op=n.getBoolean("op");
        int bots=0; for(int i=0;i<10;i++) if(n.getBoolean("bot"+i)) bots++;
        g.fillGradient(0,0,W,H,0xfa152335,0xfa09111e);
        g.fill(0,0,W,1,MINT);
        for(int i=0;i<3;i++) g.fill(13+i*5,12+i*2,16+i*5,30-i*2,MINT);
        g.drawString(font,"PIXEL STRIKE",34,10,0xf2f8ff,false);
        g.drawString(font,tr(active?"live":"room"),34,23,MINT,false);
        g.fill(130,10,131,33,0xff36485f);
        g.drawString(font,tr("slot",slot),142,10,0x89a3bc,false);
        String map=n.getString("name");
        g.drawString(font,font.plainSubstrByWidth(map.isBlank()?tr(slot==0?"test":"unnamed").getString():map,153),142,23,0xffffff,false);
        if(edit()) {
            chip(g,316,12,74,"swap",0xffcee4ff,()->request("swap",""));
            chip(g,396,12,84,"rules",MINT,()->page(true));
        }
        for(int k=0;k<2;k++) {
            int x=12+178*k,c=k==0?T:CT;
            g.fill(x,45,x+170,65,(c&0xffffff)|0x23000000);
            g.fill(x,45,x+2,65,c);
            g.drawString(font,tr(k==0?"attack":"defend"),x+8,51,c,false);
            int total=k==0?n.getInt("nt"):n.getInt("nc");
            g.drawString(font,total+" / 5",x+136,51,c,false);
            for(int i=0;i<5;i++) seat(g,5*k+i,x,69+28*i,c);
        }
        var bench=n.getList("bench",8);
        g.fill(368,45,480,206,0xff101c2b);
        g.drawString(font,tr("bench",bench.size()),375,51,0xb7cce2,false);
        for(int i=0;i<Math.min(bench.size(),edit()?5:9);i++)
            g.drawString(font,font.plainSubstrByWidth(bench.getString(i),97),375,71+i*14,0xaac2d8,false);
        if(edit()) {
            g.fill(375,144,473,145,0xff36485f);
            g.drawString(font,tr("practiceLabel"),375,152,0xe4edff,false);
            chip(g,374,165,100,"skill"+n.getInt("skill"),CT,()->request("skill",""));
            g.drawCenteredString(font,tr("guards",bots),424,191,0x8da7bf);
        }
        g.fill(12,215,480,216,0xff28384b);
        if(!active && !"-".equals(n.getString("team"))) chip(g,12,225,76,"leave",T,()->request("leave",""));
        String msg=n.getString("msg");
        if(!msg.isEmpty()) g.drawString(font,font.plainSubstrByWidth(tr(msg).getString(),82),95,231,0xffd895,false);
        else if(!active) g.drawString(font,font.plainSubstrByWidth(tr("seatHint").getString(),82),95,231,0x96acc3,false);
        if(!active) {
            chip(g,184,225,80,"loadout",MINT,()->PersonalScreen.load("CT".equals(n.getString("team"))?30:0,""));
            if(n.getBoolean("records")) chip(g,272,225,84,"review",CT,()->request("records",""));
            else if(MatchView.reviewable()) chip(g,272,225,84,"review",CT,()->MatchView.review(this));
        }
        boolean empty=n.getInt("nt")+n.getInt("nc")==0;
        if(op) chip(g,364,225,116,active?"stop":empty?"practice":"start",active?T:MINT,()->request(active?"stop":empty?"practice":"start",""));
        if(active && ShopScreen.enrolled()) chip(g,12,225,95,"shop",MINT,()->request("shop",""));
        String local=io.github.scsowo.pixelstrike.PixelStrike.BUILD;
        String remote=n.getString("serverBuild");
        boolean mismatch=!remote.isBlank() && !remote.equals(local);
        g.drawString(font,"CLIENT  "+local,12,254,0x8fa7bc,false);
        String server="SERVER  "+font.plainSubstrByWidth(remote.isBlank()?"—":remote,168);
        g.drawString(font,server,W-12-font.width(server),254,mismatch?0xffc367:0x8fa7bc,false);
        pose.popPose();
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(rules) return super.mouseClicked(mx,my,button);
        if(button==0) {
            mouseX=(mx-(width-W*scale)/2)/scale; mouseY=(my-(height-H*scale)/2)/scale;
            for(var hit:hits) if(hover(hit.x,hit.y,hit.w,hit.h)) {
                hit.action.run();
                return true;
            }
        }
        return false;
    }
    @Override public void onClose() {
        if(rules) page(false); else super.onClose();
    }
    public boolean isPauseScreen() { return false; }
}
