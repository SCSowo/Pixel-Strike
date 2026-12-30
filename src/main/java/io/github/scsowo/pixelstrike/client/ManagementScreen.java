package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Arrays;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The same room as every player, with server-authorized configuration pages. */
final class ManagementScreen extends ArenaScreen {
    private static final int PAGE_SIZE=8;
    private final ItemStack map=new ItemStack(Items.MAP);
    private final ZoneMap preview=new ZoneMap();
    private int zone;
    private int mapPage=-1;
    private EditBox name;
    private Button quick;
    SpawnPanel points;
    boolean openingProfiles,openingGuns;
    String openingEquipment="";

    ManagementScreen(CompoundTag data) {
        super(data,Component.translatable("key.pixelstrike.manage"));
        selectZone(0);
    }

    // Resolve navigation from the current screen, never from a global "admin mode" flag.
    static ManagementScreen owner(Screen screen) {
        if(screen instanceof GunEditor editor) screen=editor.parent;
        if(screen instanceof GunAdminScreen catalog) screen=catalog.parent;
        else if(screen instanceof EquipmentAdminScreen equipment) screen=equipment.parent;
        else if(screen instanceof PersonalScreen personal) screen=personal.parent;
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
        boolean changed=n.contains("corner")!=next.contains("corner")
                || n.getInt("mapSlots")!=next.getInt("mapSlots")
                || (slot==0 && !java.util.Objects.equals(n.get("maps"),next.get("maps")))
                || Arrays.stream(Arena.KEYS)
                .anyMatch(key->n.contains(key)!=next.contains(key));
        n=next;
        if(page==RoomPage.MAP && changed) {
            selectZone(zone);
            rebuildWidgets();
        }
    }

    void openEquipment(String group,int code) {
        openingEquipment=group;
        PersonalScreen.request(group,code,"");
    }

    @Override protected void init() {
        super.init();
        openingProfiles=openingGuns=false;
        openingEquipment="";
        if(page==RoomPage.MAP && edit()) mapControls();
        else {
            mapPage=-1;
            name=null;
        }
    }

    private int mapSlots() {
        int total=n.getInt("mapSlots");
        return total>0?Math.min(total,Arena.SLOTS):PAGE_SIZE;
    }
    private int lastPage() {return (mapSlots()-1)/PAGE_SIZE;}
    private void turnPage(int delta) {
        int next=Math.max(0,Math.min(lastPage(),mapPage+delta));
        if(mapPage==next) return;
        mapPage=next;
        rebuildWidgets();
    }

    private void mapControls() {
        // Browsing another group of slots must not change the live map or reset a draft.
        mapPage=Math.min(lastPage(),mapPage<0?Math.max(0,slot-1)/PAGE_SIZE:mapPage);
        int first=mapPage*PAGE_SIZE+1,last=Math.min(mapSlots(),first+PAGE_SIZE-1);
        if(lastPage()>0) {
            button(slot==0?318:202,11,20,tr("prev"),()->turnPage(-1)).active=mapPage>0;
            button(433,11,20,tr("next"),()->turnPage(1)).active=mapPage<lastPage();
        }
        if(slot==0) {
            for(int i=first;i<=last;i++) {
                int index=i;
                int x=12+(i-first)%4*133,y=51+(i-first)/4*125;
                var caption=tr("slot",i);
                for(var entry:n.getList("maps",net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    var saved=(CompoundTag)entry;
                    if(saved.getInt("slot")==i && !saved.getString("name").isBlank())
                        caption=Component.literal(MapScreen.shorten(font,"#"+i+"  "+saved.getString("name"),111));
                }
                action(x,y,127,118,map,caption,0,()->request("editSlot",Integer.toString(index)));
            }
            return;
        }
        button(140,11,59,tr("test"),()->request("editSlot","0"));
        for(int i=first;i<=last;i++) {
            int index=i;
            action(225+(i-first)*26,11,23,20,ItemStack.EMPTY,Component.literal(Integer.toString(i)),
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
        if(!pending && empty) button(12,231,221,tr("import"),()->request("import",""));
        else if(!pending && border) button(12,231,221,tr("unbound"),()->request("unbound",""));
        int ink=ZoneMap.color(zone);
        action(12,267,zone==4 && !pending?526:348,27,new ItemStack(Items.STICK),
                Component.translatableWithFallback("pixelstrike.zone.walk","实地圈选").append("  ").append(tr(Arena.KEYS[zone])),
                ink,()->ZonePreview.walk(this));
        quick=null;
        if(pending) action(368,267,170,27,new ItemStack(Items.BARRIER),tr("botReset"),0,
                ()->request("cancelCorner",""));
        else if(zone!=4) quick=action(368,267,170,27,new ItemStack(Items.RECOVERY_COMPASS),
                Component.translatableWithFallback("pixelstrike.zone.quick","快速选点  7 × 7"),0,
                ()->ZonePreview.quick(this));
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
        if(page==RoomPage.MAP && slot!=0 && !name.isFocused() && ArenaKeys.MENU.matches(key,scan)) {
            if(points!=null) points.walk();
            else ZonePreview.walk(this);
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

    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(page==RoomPage.MAP && amount!=0 && lastPage()>0 && localY(y)>=11
                && (slot==0?localX(x)>=12 && localX(x)<538 && localY(y)<294:
                localX(x)>=202 && localX(x)<453 && localY(y)<31)) {
            turnPage(amount>0?-1:1);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(page==RoomPage.MAP) {
            String current=slot>0?"#"+slot:"";
            heading(g,Component.literal(MapScreen.shorten(font,tr("mapSettings").getString(),84-font.width(current))));
            if(slot>0) g.drawString(font,current,135-font.width(current),16,ACCENT,false);
            drawMap(g,mx,my);
        }
        super.renderPage(g,mx,my,partial);
    }

    private void drawMap(GuiGraphics g,int mx,int my) {
        if(slot==0) {
            g.drawString(font,tr("test"),154,16,ACCENT,false);
            if(lastPage()>0) g.drawCenteredString(font,(mapPage+1)+" / "+(lastPage()+1),385,17,WHITE);
            return;
        }
        g.fill(12,50,168,72,0xff0b1321);
        g.fill(12,71,168,72,name.isFocused()?ACCENT:MUTED);
        if(points!=null) {
            preview.draw(g,n,-1,false,points.markers());
            points.draw(g,preview,mx,my);
        } else {
            preview.draw(g,n,zone,quick!=null && quick.isHoveredOrFocused(),java.util.List.of());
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
