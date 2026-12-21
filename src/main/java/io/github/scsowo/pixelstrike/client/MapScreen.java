package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import static org.lwjgl.glfw.GLFW.*;

final class MapScreen extends Screen {
    private static final int W=510,H=254,TOP=46,STEP=25;
    private static final String[] LABELS={"T","CT","A","B"};
    private static final int[] COLORS={T,CT,0xffffdc84,0xffffdc84};
    private static final int[] OFFSETS={0,-20,20,-40,40,-60,60,-80,80,-100,100,-120,120,-140,140};
    private final ItemStack icon=new ItemStack(Items.MAP);
    private final MapRadar radar=new MapRadar();
    final ArenaScreen parent;
    private CompoundTag menu;
    private ListTag maps;
    private int age,focus;
    private float scale;
    private boolean keyboard,drawn;

    MapScreen(CompoundTag menu,ArenaScreen parent) {
        super(tr("maps"));
        this.parent=parent;
        refresh(menu);
    }

    boolean refresh(CompoundTag next) {
        if(!next.contains("maps",Tag.TAG_LIST) || (menu!=null && !menu.getBoolean("active")
                && next.getBoolean("active") && ShopScreen.enrolled())) return false;
        var rows=next.getList("maps",Tag.TAG_COMPOUND);
        if(menu==null || !rows.equals(maps) || next.getInt("slot")!=menu.getInt("slot")) {
            drawn=false;
            keyboard=false;
            focus=0;
            for(int i=0;i<rows.size();i++) if(rows.getCompound(i).getInt("slot")==next.getInt("slot")) focus=i;
        }
        menu=next;
        maps=rows;
        return true;
    }

    private boolean editable() {
        return parent instanceof ManagementScreen && menu.getBoolean("op") && !menu.getBoolean("active");
    }
    @Override public void tick() {
        if(!maps.isEmpty()) radar.tick(maps.getCompound(focus));
        if(++age%20==0) request("poll","");
    }
    private void request(String action,String value) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,menu.getInt("slot"),value));
    }
    @Override public void onClose() {
        menu.putString("msg","");
        ArenaScreen.open(menu);
    }
    void accept(CompoundTag data) { radar.accept(data,maps); }
    @Override public void removed() { radar.clear(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void init() {
        scale=Math.min(1.35f,Math.min((width-12f)/W,(height-12f)/H));
    }
    private double x(double mx) { return (mx-(width-W*scale)/2)/scale; }
    private double y(double my) { return (my-(height-H*scale)/2)/scale; }
    private boolean back(double x,double y) { return x>=418 && x<498 && y>=11 && y<31; }
    private int row(double x,double y) {
        if(x<12 || x>=278 || y<TOP || (y-TOP)%STEP>=STEP-2) return -1;
        int index=(int)(y-TOP)/STEP;
        return index<maps.size()?index:-1;
    }
    private void choose(int index) {
        focus=index;
        if(!editable()) return;
        int slot=maps.getCompound(index).getInt("slot");
        if(slot==menu.getInt("slot")) onClose();
        else request("selectMap",Integer.toString(slot));
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return false;
        if(back(x(mx),y(my))) { onClose(); return true; }
        int index=row(x(mx),y(my));
        if(index<0 || !drawn) return false;
        choose(index);
        return true;
    }
    @Override public void mouseMoved(double mx,double my) { keyboard=false; }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(!maps.isEmpty() && drawn) {
            if(key==GLFW_KEY_UP || key==GLFW_KEY_DOWN) {
                keyboard=true;
                focus=Math.floorMod(focus+(key==GLFW_KEY_UP?-1:1),maps.size());
                return true;
            }
            if(key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER) { choose(focus); return true; }
        }
        return super.keyPressed(key,scan,mods);
    }

    static String shorten(net.minecraft.client.gui.Font font,String name,int width) {
        return font.width(name)<=width?name:font.plainSubstrByWidth(name,width-font.width("..."))+"...";
    }
    private String name(CompoundTag row) {
        String name=row.getString("name");
        return name.isBlank()?tr("unnamed").getString():name;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        var pose=g.pose();
        pose.pushPose();
        pose.translate((width-W*scale)/2,(height-H*scale)/2,0);
        pose.scale(scale,scale,1);
        g.fillGradient(0,0,W,H,0xfa172132,0xfa0c111c);
        g.fill(0,0,W,1,ACCENT);
        g.renderItem(icon,14,13);
        g.drawString(font,title,37,17,WHITE,false);
        String count=tr("playable").getString()+"  "+maps.size()+" / "+Arena.SLOTS;
        g.drawString(font,count,278-font.width(count),17,ACCENT,false);
        g.fill(418,11,498,31,back(x(mx),y(my))?0xff443d60:0xff242e40);
        g.drawCenteredString(font,tr("spawn_back"),458,17,WHITE);
        g.fill(12,38,W-12,39,0xff36485f);

        int hover=row(x(mx),y(my));
        if(!keyboard && hover>=0) focus=hover;
        String tooltip=null;
        if(maps.isEmpty()) g.drawCenteredString(font,tr("noMaps"),W/2,H/2+13,MUTED);
        else {
            for(int i=0;i<maps.size();i++) {
                var entry=maps.getCompound(i);
                int slot=entry.getInt("slot"),top=TOP+i*STEP;
                boolean current=slot==menu.getInt("slot"),over=i==focus;
                g.fill(12,top,278,top+STEP-2,over?0xff393550:current?0xff2b2841:0xff1e293a);
                if(current) g.fill(12,top,14,top+STEP-2,ACCENT);
                g.drawString(font,tr("slot",slot),21,top+7,current?ACCENT:MUTED,false);
                String label=current?tr("currentMap").getString():editable() && over?">":"";
                int right=269-font.width(label);
                g.drawString(font,label,right,top+7,ACCENT,false);
                String name=name(entry);
                String visible=shorten(font,name,right-78);
                if(i==hover && !visible.equals(name)) tooltip=name;
                g.drawString(font,visible,70,top+7,WHITE,false);
            }
            preview(g,maps.getCompound(focus));
        }
        pose.popPose();
        if(tooltip!=null) g.renderTooltip(font,Component.literal(tooltip),mx,my);
        drawn=true;
    }

    private void preview(GuiGraphics g,CompoundTag entry) {
        g.fill(290,TOP,498,244,0xff111721);
        g.fill(290,TOP,498,76,0xff242e40);
        g.drawString(font,tr("slot",entry.getInt("slot")),300,57,ACCENT,false);
        g.drawString(font,shorten(font,name(entry),139),349,57,WHITE,false);
        if(radar.draw(g,entry,310,76,168)) return;
        for(int x=294;x<498;x+=20) g.fill(x,76,x+1,244,0xff1d2b3d);
        for(int y=80;y<244;y+=20) g.fill(290,y,498,y+1,0xff1d2b3d);
        int[] layout=entry.getIntArray("layout");
        if(layout.length!=8) return;
        int[] x=new int[4],y=new int[4];
        for(int i=0;i<4;i++) {
            x[i]=394+layout[2*i]*132/1000;
            int center=160+layout[2*i+1]*132/1000;
            // Vertically stacked sites can share the very same X/Z centre.
            for(int offset:OFFSETS) {
                int candidate=center+offset;
                if(candidate<86 || candidate>234) continue;
                boolean clear=true;
                for(int j=0;j<i;j++) if(Math.abs(x[i]-x[j])<26 && Math.abs(candidate-y[j])<19) clear=false;
                if(clear) { y[i]=candidate; break; }
            }
            if(y[i]!=center) g.vLine(x[i],center,y[i],0xff68778e);
        }
        for(int i=0;i<4;i++) {
            g.fill(x[i]-11,y[i]-8,x[i]+12,y[i]+8,COLORS[i]);
            g.drawString(font,LABELS[i],x[i]-font.width(LABELS[i])/2,y[i]-4,0xff101b28,false);
        }
    }
}
