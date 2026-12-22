package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The server records the operator's pose. Only a versioned row selection travels upstream. */
final class SpawnScreen extends MenuPage {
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
    private int page,age;
    private final ZoneMap map=new ZoneMap();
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
        if(!ArenaKeys.MENU.isUnbound() && ArenaKeys.MENU.matches(key,scan)) {
            walk();
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(ArenaKeys.MENU.matchesMouse(button)) {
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
        map.invalidate();
        if(!external && SpawnPoints.list(data,side).size()>points.size()) page=points.size()/ROWS;
        if(minecraft.screen==this) rebuildWidgets();
    }

    private void send(String action,int index) {
        if(pending) return;
        pending=true;
        parent.request(action,SpawnPoints.selection(data,side,index));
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
        var label=tr(team).copy().append("  "+count+"/"+SpawnPoints.LIMIT);
        action(dx,50,108,23,ItemStack.EMPTY,label,side.equals(team)?color:0,()->select(team,0));
    }

    @Override protected void init() {
        points=SpawnPoints.list(data,side);
        page=Math.min(page,Math.max(0,(points.size()-1)/ROWS));
        button(458,11,80,tr("spawn_back"),this::onClose);
        button(417,11,32,Component.empty(),this::walk);
        tab("t",12,T);
        tab("ct",125,CT);
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i;
            if(index>=points.size()) break;
            int row=86+i*35;
            button(127,row,50,tr("spawn_update"),()->send("spawnUpdate",index));
            button(181,row,52,tr("spawn_remove"),()->send("spawnRemove",index));
        }
        if(points.isEmpty()) action(12,81,221,177,new ItemStack(Items.COMPASS),
                tr("spawn_add"),0,()->send("spawnAdd",0));
        boolean paged=points.size()>ROWS;
        if(!points.isEmpty()) action(12,267,paged?123:221,27,ItemStack.EMPTY,tr("spawn_add"),ACCENT,
                ()->send("spawnAdd",points.size())).active=points.size()<SpawnPoints.LIMIT;
        if(paged) {
            button(140,270,24,tr("prev"),()->select(side,page-1)).active=page>0;
            button(209,270,24,tr("next"),()->select(side,page+1)).active=points.size()>(page+1)*ROWS;
        }
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        heading(g,title);
        g.drawString(font,tr("slot",slot),154,16,MUTED,false);
        map.draw(g,parent.n,-1,false,markers);
        int color=side.equals("t")?T:CT;
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i,top=81+i*35;
            if(index>=points.size()) break;
            var pos=points.get(index).pos();
            boolean hover=mx>=12 && mx<233 && my>=top && my<top+30;
            g.fill(12,top,123,top+30,hover?SELECTED:0xff202c3f);
            if(hover) map.highlight(g,pos);
            g.drawString(font,String.format(Locale.ROOT,"%02d",index+1),17,top+11,color,false);
            String xyz=String.format(Locale.ROOT,"%.1f  %.1f  %.1f",pos.x,pos.y,pos.z);
            g.drawString(font,MapScreen.shorten(font,xyz,84),34,top+11,WHITE,false);
            if(mx>=12 && mx<123 && my>=top && my<top+30)
                g.renderTooltip(font,Component.literal(coords(pos)),mx,my);
        }
        int pages=Math.max(1,(points.size()+ROWS-1)/ROWS);
        if(pages>1) g.drawCenteredString(font,(page+1)+" / "+pages,186,276,WHITE);
        int labelX=points.isEmpty()?W/2:390;
        if(!message.isEmpty()) g.drawCenteredString(font,tr(message),labelX,276,message.equals("saved")?ACCENT:0xffffbc87);
        else if(minecraft.player!=null) g.drawCenteredString(font,coords(minecraft.player.position()),labelX,276,MUTED);
        super.renderPage(g,mx,my,partial);
        g.renderItem(spyglass,425,13);
        if(mx>=417 && mx<449 && my>=11 && my<31)
            g.renderTooltip(font,ArenaKeys.MENU.getTranslatedKeyMessage(),mx,my);
    }

    private String coords(net.minecraft.world.phys.Vec3 v) {
        return String.format(Locale.ROOT,"X %.2f   Y %.2f   Z %.2f",v.x,v.y,v.z);
    }

    @Override public void tick() {
        if(++age%20==0) parent.request("poll","spawn:"+data.getInt("revision"));
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
