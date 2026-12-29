package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Optional detail rows immediately under the selected home. Only edits send a revision and row. */
final class SpawnPanel {
    private static final int ROWS=4;
    private static SpawnPanel walking;
    private final ClientLevel world=Minecraft.getInstance().level;
    private final ManagementScreen parent;
    private final String side;
    private final int color;
    private List<SpawnMarkers.Marker> markers=List.of();
    private List<SpawnPoints.Spawn> points=List.of();
    private CompoundTag data;
    private int page,age,top;
    private int target=-1;
    private String selection;
    private boolean pending;

    SpawnPanel(ManagementScreen parent,int index) {
        this.parent=parent;
        side=index==0?"t":"ct";
        color=index==0?T:CT;
        parent.request("spawnList","");
    }

    boolean valid(CompoundTag n) {
        return parent.page==RoomPage.MAP && parent.edit() && n.getBoolean("editSpawns")
                && n.getInt("slot")==parent.slot && world==Minecraft.getInstance().level;
    }

    void walk() { walk(-1); }

    private void walk(int index) {
        var mc=Minecraft.getInstance();
        if(pending || data==null || preview(mc)!=this) return;
        target=index;
        selection=index<0?null:SpawnPoints.selection(data,side,index);
        walking=this;
        mc.setScreen(null);
    }

    static SpawnPanel preview(Minecraft mc) {
        var editor=mc.screen instanceof ManagementScreen menu ? menu.points : mc.screen==null ? walking : null;
        return editor!=null && editor.world==mc.level && mc.player!=null && mc.player.hasPermissions(2)
                && !ShopScreen.enrolled() ? editor : null;
    }

    static void tickPreview(Minecraft mc) {
        if(walking==null) return;
        if(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && walking.world==mc.level && mc.player!=null && mc.player.hasPermissions(2) && !ShopScreen.enrolled()) return;
        if(preview(mc)!=walking) walking=null;
        else walking.tick();
    }

    static boolean resume(Minecraft mc) {
        if(walking==null || preview(mc)!=walking) return false;
        var editor=walking;
        walking=null;
        mc.setScreen(editor.parent);
        return true;
    }

    static void poll(CompoundTag n) {
        var editor=preview(Minecraft.getInstance());
        if(editor==null) return;
        if(!editor.valid(n)) {
            walking=null;
            return;
        }
        if(!editor.pending && n.contains(SpawnPoints.KEY)) editor.refresh(n);
    }

    void tick() {
        if(data!=null && ++age%20==0) parent.request("poll","spawn:"+data.getInt("revision"));
    }

    void refresh(CompoundTag n) {
        boolean added=pending && "saved".equals(n.getString("msg"));
        pending=false;
        data=n.getCompound(SpawnPoints.KEY);
        markers=SpawnMarkers.read(data);
        var next=SpawnPoints.list(data,side);
        if(added && next.size()>points.size()) page=points.size()/ROWS;
        points=next;
        page=Math.min(page,Math.max(0,(points.size()-1)/ROWS));
        parent.pointsChanged("spawnPoll".equals(n.getString("msg"))?"":n.getString("msg"));
    }

    static boolean accept(Minecraft mc,CompoundTag n) {
        if(walking==null || !walking.pending || "spawnPoll".equals(n.getString("msg"))
                || !n.contains(SpawnPoints.KEY,Tag.TAG_COMPOUND)) return false;
        if(!walking.valid(n)) {walking=null;return false;}
        var panel=walking;
        panel.refresh(n);
        if(mc.player!=null) mc.player.displayClientMessage(tr(n.getString("msg")),true);
        if(panel.target>=0 && n.getString("msg").equals("saved"))
            panel.selection=SpawnPoints.selection(panel.data,panel.side,panel.target);
        return true;
    }

    Component hint(Minecraft mc) {
        var item=mc.player.getMainHandItem().is(Items.STICK)?mc.options.keyUse.getTranslatedKeyMessage():
                Items.STICK.getDescription();
        return tr(side).copy().append("  ").append(item).append(target<0?"  +":"  #"+(target+1));
    }

    void addWithWand(Minecraft mc) {
        if(data==null || pending) return;
        if(target<0) {
            if(points.size()<SpawnPoints.LIMIT) send("wandSpawn",points.size());
        } else if(selection.equals(SpawnPoints.selection(data,side,target))) send("wandUpdate",target);
        else if(resume(mc)) parent.pointsChanged("refresh");
    }

    private void send(String action,int index) {
        if(pending || data==null) return;
        pending=true;
        parent.request(action,SpawnPoints.selection(data,side,index));
    }

    private void select(int next) {
        if(pending) return;
        page=next;
        parent.pointsChanged("");
    }

    List<SpawnMarkers.Marker> markers() {return markers;}
    String count() {return data==null?"...":points.size()+" / "+SpawnPoints.LIMIT;}

    // Reserve space for all five zone headers. Changing point pages never moves the headers.
    int step() {return Math.min(33,(216-22-Math.min(ROWS,points.size())*21)/5);}
    int height() {return 216-5*step();}

    void controls(int y) {
        top=y;
        boolean paged=points.size()>ROWS;
        parent.action(19,y,paged?119:214,points.isEmpty()?height()-4:19,new ItemStack(Items.STICK),
                Component.translatableWithFallback("pixelstrike.spawn.walk","添加点位"),0,this::walk).active=data!=null && points.size()<SpawnPoints.LIMIT;
        if(paged) {
            parent.button(142,y,23,tr("prev"),()->select(page-1)).active=page>0;
            parent.button(210,y,23,tr("next"),()->select(page+1)).active=points.size()>(page+1)*ROWS;
        }
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i;
            if(index>=points.size()) break;
            int row=y+21+i*21;
            parent.action(129,row,49,19,ItemStack.EMPTY,tr("spawn_update"),0,()->walk(index));
            parent.action(181,row,52,19,ItemStack.EMPTY,tr("spawn_remove"),0,()->send("spawnRemove",index));
        }
        parent.action(444,267,94,27,new ItemStack(Items.STICK),ArenaKeys.MENU.getTranslatedKeyMessage(),
                0,this::walk).active=data!=null;
    }

    void draw(GuiGraphics g,ZoneMap map,int mx,int my) {
        var mc=Minecraft.getInstance();
        var font=mc.font;
        g.fill(12,top-3,15,top+height()-4,color);
        if(points.size()>ROWS) g.drawCenteredString(font,(page+1)+" / "+((points.size()+ROWS-1)/ROWS),187,top+6,WHITE);
        for(int i=0;i<ROWS;i++) {
            int index=page*ROWS+i;
            if(index>=points.size()) break;
            int y=top+21+i*21;
            var pos=points.get(index).pos();
            boolean over=mx>=19 && mx<233 && my>=y && my<y+19;
            g.fill(19,y,126,y+19,over?SELECTED:0xff202c3f);
            if(over) map.highlight(g,pos);
            g.drawString(font,String.format(Locale.ROOT,"%02d",index+1),23,y+5,color,false);
            String xyz=String.format(Locale.ROOT,"%.1f  %.1f  %.1f",pos.x,pos.y,pos.z);
            g.drawString(font,MapScreen.shorten(font,xyz,83),40,y+5,WHITE,false);
            if(over && mx<126) g.renderTooltip(font,Component.literal(coords(pos)),mx,my);
        }
        if(mc.player!=null) g.drawCenteredString(font,MapScreen.shorten(font,coords(mc.player.position()),192),340,276,MUTED);
    }

    private static String coords(Vec3 v) {
        return String.format(Locale.ROOT,"X %.2f   Y %.2f   Z %.2f",v.x,v.y,v.z);
    }
}
