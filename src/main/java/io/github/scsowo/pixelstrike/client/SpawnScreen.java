package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
    private static SpawnScreen walking;
    private final ClientLevel world;
    final ArenaScreen parent;
    private final ItemStack spyglass=new ItemStack(Items.SPYGLASS);
    private List<SpawnMarkers.Marker> markers;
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
        markers=SpawnMarkers.read(data);
        var mc=Minecraft.getInstance();
        world=mc.level;
        var p=mc.player;
        if(p!=null && Arena.inside(n.getIntArray("ct"),p.blockPosition(),false)
                && !Arena.inside(n.getIntArray("t"),p.blockPosition(),false)) side="ct";
    }

    boolean valid(CompoundTag n) {
        return n.getBoolean("editSpawns") && n.getInt("slot")==slot && world==Minecraft.getInstance().level;
    }

    // Keep the same editor (including tab and page) while releasing the mouse for movement.
    private void walk() {
        if(pending || preview(minecraft)!=this) return;
        walking=this;
        minecraft.setScreen(null);
    }

    static SpawnScreen preview(Minecraft mc) {
        var screen=mc.screen instanceof SpawnScreen editor ? editor : mc.screen==null ? walking : null;
        return screen!=null && screen.world==mc.level && mc.player!=null && mc.player.hasPermissions(2)
                && !ShopScreen.enrolled() ? screen : null;
    }

    static void tickPreview(Minecraft mc) {
        if(walking==null) return;
        if(preview(mc)!=walking) walking=null;
        else walking.tick();
    }

    static boolean resume(Minecraft mc) {
        if(walking==null || preview(mc)!=walking) return false;
        var editor=walking;
        walking=null;
        mc.setScreen(editor);
        return true;
    }

    static void poll(CompoundTag n) {
        var mc=Minecraft.getInstance();
        var editor=mc.screen instanceof SpawnScreen s ? s : walking;
        if(editor==null) return;
        if(!editor.valid(n)) {
            walking=null;
            return;
        }
        if(!editor.pending && n.contains(SpawnPoints.KEY)) editor.refresh(n);
    }

    List<SpawnMarkers.Marker> markers() { return markers; }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(!ArenaKeys.MANAGE.isUnbound() && ArenaKeys.MANAGE.matches(key,scan)) {
            walk();
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(ArenaKeys.MANAGE.matchesMouse(button)) {
            walk();
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    void refresh(CompoundTag n) {
        pending=false;
        boolean external="spawnPoll".equals(n.getString("msg"));
        message=external ? "" : n.getString("msg");
        data=n.getCompound(SpawnPoints.KEY);
        markers=SpawnMarkers.read(data);
        if(!external && SpawnPoints.list(data,side).size()>points.size()) page=points.size()/ROWS;
        if(minecraft.screen==this) rebuildWidgets();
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
        x=width>=540 ? 10 : width/2-151;
        y=height/2-114;
        points=SpawnPoints.list(data,side);
        page=Math.min(page,Math.max(0,(points.size()-1)/ROWS));
        button(6,6,57,tr("spawn_back"),this::onClose);
        button(67,6,48,Component.literal("    ").append(ArenaKeys.MANAGE.getTranslatedKeyMessage()),this::walk);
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
        g.renderItem(spyglass,x+69,y+6);
    }

    @Override public void tick() {
        if(++age%20==0) parent.request("poll","spawn:"+data.getInt("revision"));
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
