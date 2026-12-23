package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Arrays;
import org.lwjgl.glfw.GLFW;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The same room as every player, with server-authorized configuration pages. */
final class ManagementScreen extends ArenaScreen {
    private final ItemStack map=new ItemStack(Items.MAP),gun=new ItemStack(Items.CROSSBOW),
            knife=new ItemStack(Items.IRON_SWORD),bots=new ItemStack(Items.TARGET);
    private final ZoneMap preview=new ZoneMap();
    private int zone;
    private EditBox name;
    private Button quick,finish;
    SpawnPanel points;
    boolean openingProfiles;

    ManagementScreen(CompoundTag data) {
        super(data,Component.translatable("key.pixelstrike.manage"));
        selectZone(0);
    }

    // Resolve navigation from the current screen, never from a global "admin mode" flag.
    static ManagementScreen owner(Screen screen) {
        if(screen instanceof GunEditor editor) screen=editor.parent;
        if(screen instanceof PersonalScreen personal) screen=personal.parent;
        else if(screen instanceof BotNameScreen bot) screen=bot.room;
        else if(screen instanceof BotProfileScreen profiles) screen=profiles.parent;
        else if(screen instanceof MapScreen maps) screen=maps.parent;
        return screen instanceof ManagementScreen manager?manager:null;
    }

    int selectedZone() {return zone;}
    void selectZone(int i) {
        int pending=Arrays.asList(Arena.KEYS).indexOf(n.getString("cornerKey"));
        zone=pending>=0?pending:i;
    }
    void refresh(CompoundTag next) {
        next.putString("msg",n.getString("msg"));
        boolean changed=n.contains("corner")!=next.contains("corner") || Arrays.stream(Arena.KEYS)
                .anyMatch(key->n.contains(key)!=next.contains(key));
        n=next;
        if(mapSettings && changed) {
            selectZone(zone);
            rebuildWidgets();
        }
    }

    @Override protected void init() {
        super.init();
        openingProfiles=false;
        if(!rules || !edit()) return;
        button(458,11,80,tr("spawn_back"),this::onClose);
        if(mapSettings) {
            mapControls();
            return;
        }
        if(n.contains("tLimit")) {
            addRenderableWidget(new Capacity(0,78));
            addRenderableWidget(new Capacity(1,111));
        }
        int side="CT".equals(n.getString("team"))?1:0;
        tool(150,map,tr("mapSettings"),()->page(true,true));
        tool(187,gun,tr("loadout"),()->PersonalScreen.load(side*30,""));
        boolean profiles=n.contains("profileRevision");
        action(12,224,profiles?260:526,32,bots,GunEditor.text("botPool"),0,()->PersonalScreen.botRequest("botPool",side*2,""))
                .active=n.getBoolean("botPools");
        if(profiles) action(278,224,260,32,new ItemStack(Items.NAME_TAG),tr("aiProfiles"),0,()->{
            openingProfiles=true;
            request("aiProfiles","");
        });
        tool(261,knife,Component.translatable("pixelstrike.knives.slot"),()->PersonalScreen.knife("knives",side,""));
    }

    private final class Capacity extends AbstractSliderButton {
        private final int side;
        private boolean dragging;
        Capacity(int side,int row) {
            super(90,row,393,18,tr("capacity"),(limit(side)-1)/9.0);
            this.side=side;
            updateMessage();
        }
        private int selected() {
            return Mth.clamp((int)Math.round(value*9)+1,Math.max(1,n.getInt(side==0?"nt":"nc")),MatchSeats.CASUAL);
        }
        @Override protected void updateMessage() {
            setMessage(Component.literal((side==0?ReviewStats.Team.A:ReviewStats.Team.B).label()+"  "+selected()));
        }
        @Override protected void applyValue() {
            value=(selected()-1)/9.0;
        }
        @Override public void onClick(double mx,double my) {
            dragging=true;
            super.onClick(mx,my);
        }
        private void save() {
            if(selected()!=limit(side)) request("teamLimit",(side==0?"t:":"ct:")+selected());
        }
        @Override public void onRelease(double mx,double my) {
            super.onRelease(mx,my);
            dragging=false;
            save();
        }
        @Override public boolean keyPressed(int key,int scan,int mods) {
            if(key!=GLFW.GLFW_KEY_RIGHT && key!=GLFW.GLFW_KEY_LEFT) return super.keyPressed(key,scan,mods);
            value+=(key==GLFW.GLFW_KEY_RIGHT?1:-1)/9.0;
            applyValue();
            updateMessage();
            save();
            return true;
        }
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            if(!dragging) value=(limit(side)-1)/9.0;
            int ink=side==0?T:CT;
            int left=getX()+4,top=getY()+9,right=getX()+getWidth()-4;
            int current=left+(right-left)*(selected()-1)/9;
            g.drawString(font,(side==0?ReviewStats.Team.A:ReviewStats.Team.B).label(),getX()-54,top-4,ink,false);
            g.fill(left,top-1,right,top+1,0xff46516a);
            g.fill(left,top-1,current,top+1,ink);
            for(int i=0;i<10;i++) {
                int mark=left+(right-left)*i/9;
                g.fill(mark-1,top-2,mark+1,top+2,mark<=current?ink:MUTED);
            }
            g.fill(current-3,top-6,current+4,top+6,isHoveredOrFocused()?WHITE:ink);
            g.drawCenteredString(font,Integer.toString(selected()),right+31,top-4,ink);
        }
    }

    private Button tool(int row,ItemStack icon,Component caption,Runnable click) {
        return action(12,row,526,32,icon,caption,0,click);
    }

    private void mapControls() {
        if(slot==0) {
            for(int i=1;i<=Arena.SLOTS;i++) {
                int index=i;
                int x=12+(i-1)%4*133,y=51+(i-1)/4*125;
                var caption=tr("slot",i);
                for(var entry:n.getList("maps",net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    var saved=(CompoundTag)entry;
                    if(saved.getInt("slot")==i && !saved.getString("name").isBlank())
                        caption=Component.literal(MapScreen.shorten(font,saved.getString("name"),80));
                }
                action(x,y,127,118,map,caption,0,()->request("editSlot",Integer.toString(index)));
            }
            return;
        }
        for(int i=0;i<=Arena.SLOTS;i++) {
            int index=i;
            var label=i==0?tr("test"):Component.literal(Integer.toString(i));
            action(i==0?146:216+(i-1)*29,11,i==0?66:25,20,ItemStack.EMPTY,label,
                    i==slot?ACCENT:0,()->request("editSlot",Integer.toString(index)));
        }
        boolean pending=n.contains("corner");
        String draft=name==null?n.getString("name"):name.getValue();
        name=addRenderableWidget(new EditBox(font,19,58,143,13,tr("name")));
        name.setBordered(false);
        name.setMaxLength(32);
        name.setValue(draft);
        name.setHint(tr("unnamed"));
        button(173,51,60,tr("name"),()->request("name",name.getValue()));
        boolean empty=Arrays.stream(Arena.KEYS).noneMatch(n::contains);
        boolean border=n.contains("bounds");
        int step=points!=null?points.step():empty || border || pending?28:36;
        int y=80;
        for(int i=0;i<Arena.KEYS.length;i++) {
            zoneRow(i,y,step-3,pending);
            y+=step;
            if(points!=null && i==zone) {
                points.controls(y);
                y+=points.height();
            }
        }
        if(points!=null) return;
        if(pending) {
            action(12,226,221,31,new ItemStack(Items.SPYGLASS),ArenaKeys.MENU.getTranslatedKeyMessage(),0,
                    ()->ZonePreview.walk(this));
        } else if(empty) button(12,231,221,tr("import"),()->request("import",""));
        else if(border) button(12,231,221,tr("unbound"),()->request("unbound",""));
        String key=Arena.KEYS[zone];
        int ink=ZoneMap.color(zone);
        action(12,267,163,27,new ItemStack(Items.STICK),Component.literal("1   ").append(tr("corner")),pending?0:ink,
                ()->request("corner",key)).active=!pending;
        finish=action(206,267,zone==4 && !pending?332:151,27,ItemStack.EMPTY,Component.literal("2   ").append(tr("finish")),pending?ink:0,
                ()->request("finish",key));
        finish.active=pending;
        quick=null;
        if(pending) action(366,267,172,27,new ItemStack(Items.BARRIER),tr("botReset"),0,
                ()->request("cancelCorner",""));
        else if(zone!=4) quick=action(366,267,172,27,new ItemStack(Items.RECOVERY_COMPASS),tr("set"),0,
                ()->request("set",key));

    }

    private void zoneRow(int index,int y,int height,boolean pending) {
        String id=Arena.KEYS[index];
        int ink=ZoneMap.color(index);
        boolean home=index<2 && n.getBoolean("editSpawns");
        int right=home?162:233;
        addRenderableWidget(new Button(12,y,right-12,height,tr(id),b->choose(index,false),message->message.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                int mid=getY()+getHeight()/2;
                boolean chosen=index==zone;
                g.fill(12,getY(),right,getY()+getHeight(),chosen?0x44000000|(ink&0xffffff):isHoveredOrFocused()?SELECTED:0xff202c3f);
                if(chosen) g.fill(12,getY(),15,getY()+getHeight(),ink);
                g.drawString(font,getMessage(),21,mid-4,ink,false);
                int[] box=n.getIntArray(id);
                boolean draft=chosen && pending && minecraft.player!=null;
                if(draft) box=Arena.zone(net.minecraft.core.BlockPos.of(n.getLong("corner")),minecraft.player.blockPosition());
                int tint=draft && !Arena.valid(box,index==4)?0xffff5757:ink;
                if(box.length==6) {
                    String dims=ZoneMap.dims(box);
                    g.drawString(font,dims,right-23-font.width(dims),mid-4,draft?tint:chosen?WHITE:MUTED,false);
                }
                if(!draft && box.length==6) g.fill(right-15,mid-3,right-8,mid+4,ink);
                else g.renderOutline(right-15,mid-3,7,7,draft?tint:MUTED);
            }
        }).active=!pending;
        if(!home) return;
        addRenderableWidget(new Button(165,y,68,height,tr("spawns"),b->choose(index,true),message->message.get()) {
            @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean expanded=points!=null && index==zone;
                int mid=getY()+getHeight()/2;
                int text=active?ink:MUTED;
                g.fill(165,getY(),233,getY()+getHeight(),active && isHoveredOrFocused()?SELECTED:0xff253148);
                String caption=expanded?points.count():getMessage().getString();
                g.drawCenteredString(font,MapScreen.shorten(font,caption,49),192,mid-4,text);
                for(int i=-3;i<=3;i++) {
                    int row=mid+(expanded?1:-1)*(Math.abs(i)-2);
                    g.fill(221+i,row,222+i,row+2,text);
                }
            }
        }).active=!pending;
    }

    private void choose(int index,boolean expand) {
        boolean collapse=points!=null && zone==index;
        zone=index;
        points=expand && !collapse?new SpawnPanel(this,index):null;
        pointsChanged("");
    }

    void pointsChanged(String message) {
        preview.invalidate();
        n.putString("msg",message);
        if(minecraft.screen==this) rebuildWidgets();
    }

    @Override public void tick() {
        if(points!=null) points.tick();
        else super.tick();
    }

    @Override public void onClose() {
        if(points!=null) choose(zone,false);
        else super.onClose();
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(mapSettings && slot!=0 && !name.isFocused() && ArenaKeys.MENU.matches(key,scan)) {
            if(points!=null) points.walk();
            else if(n.contains("corner")) ZonePreview.walk(this);
            else return super.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(points!=null && ArenaKeys.MENU.matchesMouse(button)) {
            points.walk();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(!rules) {super.renderPage(g,mx,my,partial);return;}
        heading(g,tr(mapSettings?"mapSettings":"rules"));
        if(mapSettings) drawMap(g,mx,my);
        else {
            g.fill(12,50,538,140,0xff111c2c);
            g.drawString(font,tr("capacity"),24,59,MUTED,false);
            g.drawString(font,tr(casual()?"casual":"competitive"),154,16,ACCENT,false);
        }
        super.renderPage(g,mx,my,partial);
    }

    private void drawMap(GuiGraphics g,int mx,int my) {
        if(slot==0) {
            g.drawString(font,tr("test"),154,16,ACCENT,false);
            return;
        }
        if(n.contains("corner") && minecraft.player!=null)
            finish.active=Arena.valid(Arena.zone(net.minecraft.core.BlockPos.of(n.getLong("corner")),
                    minecraft.player.blockPosition()),zone==4);
        g.fill(12,50,168,72,0xff0b1321);
        g.fill(12,71,168,72,name.isFocused()?ACCENT:MUTED);
        if(points!=null) {
            preview.draw(g,n,-1,false,points.markers());
            points.draw(g,preview,mx,my);
        } else {
            preview.draw(g,n,zone,quick!=null && quick.isHoveredOrFocused(),java.util.List.of());
            int ink=ZoneMap.color(zone);
            g.fill(175,279,206,281,ink);
            for(int i=0;i<5;i++) g.fill(193+i,275+i,194+i,285-i,ink);
        }
        String msg=n.getString("msg");
        if(!msg.isEmpty()) {
            String value=tr(msg).getString();
            int len=font.width(value);
            g.fill(530-len,54,534,70,0xee0e1623);
            g.drawString(font,value,532-len,58,msg.equals("saved")?ACCENT:0xffffbc87,false);
        }
    }
}
