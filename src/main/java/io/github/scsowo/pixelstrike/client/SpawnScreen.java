package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The server records the operator's pose. Only a versioned row selection travels upstream. */
final class SpawnScreen extends Screen {
    private static final int ROWS=5;
    private final ArenaScreen parent;
    private final int slot;
    private CompoundTag data;
    private String side="t",message="";
    private List<SpawnPoints.Spawn> points;
    private int page,x,y,age;
    private boolean pending;

    SpawnScreen(ArenaScreen parent,CompoundTag n) {
        super(tr("spawns"));
        this.parent=parent;
        slot=n.getInt("slot");
        data=n.getCompound(SpawnPoints.KEY);
        var p=net.minecraft.client.Minecraft.getInstance().player;
        if(p!=null && Arena.inside(n.getIntArray("ct"),p.blockPosition(),false)
                && !Arena.inside(n.getIntArray("t"),p.blockPosition(),false)) side="ct";
    }

    boolean valid(CompoundTag n) {
        return n.getBoolean("editSpawns") && n.getInt("slot")==slot;
    }

    void refresh(CompoundTag n) {
        pending=false;
        message=n.getString("msg");
        data=n.getCompound(SpawnPoints.KEY);
        if(SpawnPoints.list(data,side).size()>points.size()) page=points.size()/ROWS;
        rebuildWidgets();
    }

    private void send(String action,int index) {
        if(pending) return;
        pending=true;
        parent.request(action,SpawnPoints.selection(data,side,index));
    }

    private Button button(int dx,int dy,int width,Component text,Runnable click) {
        return addRenderableWidget(Button.builder(text,b->click.run())
                .bounds(x+dx,y+dy,width,17).build());
    }

    private void select(String team,int number) {
        if(pending) return;
        side=team;
        page=number;
        message="";
        rebuildWidgets();
    }

    private void tab(String team,int dx,int color) {
        int count=SpawnPoints.list(data,team).size();
        var label=tr(team).copy().append("   "+count+" / "+SpawnPoints.LIMIT);
        button(dx,28,143,label.withStyle(s->s.withColor(color & 0xffffff)),()->select(team,0));
    }

    @Override protected void init() {
        x=width/2-151;
        y=height/2-114;
        points=SpawnPoints.list(data,side);
        page=Math.min(page,Math.max(0,(points.size()-1)/ROWS));
        button(6,6,62,tr("spawn_back"),this::onClose);
        tab("t",6,T);
        tab("ct",153,CT);
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i;
            if(index>=points.size()) break;
            int row=56+i*25;
            button(196,row,48,tr("spawn_update"),()->send("spawnUpdate",index));
            button(248,row,48,tr("spawn_remove"),()->send("spawnRemove",index));
        }
        button(6,184,182,tr("spawn_add"),()->send("spawnAdd",points.size())).active=points.size()<SpawnPoints.LIMIT;
        button(196,184,26,tr("prev"),()->select(side,page-1)).active=page>0;
        button(270,184,26,tr("next"),()->select(side,page+1)).active=points.size()>(page+1)*ROWS;
    }

    private String coords(SpawnPoints.Spawn p) {
        var v=p.pos();
        return String.format(Locale.ROOT,"X %.2f   Y %.2f   Z %.2f",v.x,v.y,v.z);
    }

    private String angles(SpawnPoints.Spawn p) {
        return String.format(Locale.ROOT,"%.1f°   %.1f°",Mth.wrapDegrees(p.yaw()),p.pitch());
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        int color=side.equals("t") ? T : CT;
        int left=x+(side.equals("t")?6:153);
        g.fillGradient(x,y,x+302,y+228,0xf21a2532,0xf210151f);
        g.fill(x,y,x+302,y+1,ACCENT);
        g.drawCenteredString(font,title,x+151,y+11,WHITE);
        g.drawCenteredString(font,tr("slot",slot),x+264,y+11,MUTED);
        g.fill(left,y+46,left+143,y+48,color);
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i,top=y+53+i*25;
            if(index>=SpawnPoints.LIMIT) break;
            boolean exists=index<points.size();
            g.fill(x+6,top,x+192,top+23,exists?0xff253043:0x5515202e);
            g.drawString(font,String.format(Locale.ROOT,"%02d",index+1),x+12,top+8,exists?color:MUTED,false);
            if(!exists) continue;
            var point=points.get(index);
            var pos=coords(point);
            var pose=g.pose();
            pose.pushPose();
            pose.translate(x+33,top+3,0);
            float scale=Math.min(1f,154f/font.width(pos));
            pose.scale(scale,scale,1);
            g.drawString(font,pos,0,0,WHITE,false);
            pose.popPose();
            g.drawString(font,angles(point),x+33,top+13,MUTED,false);
        }
        int pages=Math.max(1,(points.size()+ROWS-1)/ROWS);
        g.drawCenteredString(font,(page+1)+" / "+pages,x+246,y+189,WHITE);
        if(!message.isEmpty()) g.drawCenteredString(font,tr(message),x+151,y+211,
                message.equals("saved") ? ACCENT : 0xffffbc87);
        else if(minecraft.player!=null) {
            var p=minecraft.player;
            var here=new SpawnPoints.Spawn(p.position(),p.getYRot(),p.getXRot());
            g.drawCenteredString(font,font.plainSubstrByWidth(coords(here)+"     "+angles(here),288),x+151,y+211,MUTED);
        }
        super.render(g,mx,my,partial);
    }

    @Override public void tick() {
        if(++age%20==0) parent.request("poll","");
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
