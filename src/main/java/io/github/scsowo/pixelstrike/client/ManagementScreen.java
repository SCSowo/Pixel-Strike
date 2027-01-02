package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.Arena;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Arrays;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** The same room as every player, with server-authorized configuration pages. */
final class ManagementScreen extends ArenaScreen {
    private MapAdminList directory=new MapAdminList();
    private String draft;
    private final ZoneMap preview=new ZoneMap();
    private int zone;
    private EditBox name;
    private Button quick,save;
    SpawnPanel points;
    final BotAdminTabs ai=new BotAdminTabs(this);
    String openingEquipment="";

    ManagementScreen(CompoundTag data) {
        super(data,Component.translatable("key.pixelstrike.manage"));
        selectZone(0);
    }

    // Resolve navigation from the current screen, never from a global "admin mode" flag.
    static ManagementScreen owner(Screen screen) {
        if(screen instanceof GunEditor editor) screen=editor.parent;
        if(screen instanceof GunAdminScreen catalog) screen=catalog.parent;
        else if(screen instanceof BotBoardScreen board) screen=board.parent;
        else if(screen instanceof EquipmentAdminScreen equipment) screen=equipment.parent;
        else if(screen instanceof PersonalScreen personal) screen=personal.parent;
        else if(screen instanceof BotNameScreen bot) screen=bot.room;
        else if(screen instanceof BotProfileScreen profiles) screen=profiles.parent;
        else if(screen instanceof MapAdminScreen maps) screen=maps.parent;
        else if(screen instanceof MapScreen maps) screen=maps.parent;
        return screen instanceof ManagementScreen manager?manager:null;
    }

    void openMaps() {
        if(!edit()) return;
        if(slot>0 && n.contains("corner")) {showPage(RoomPage.MAP);return;}
        directory.accept(n);
        minecraft.setScreen(new MapAdminScreen(this,directory));
    }

    void enterMap() {
        page=slot==0?RoomPage.ADMIN:RoomPage.MAP;
        selectZone(0);
        preview.invalidate();
        minecraft.setScreen(this);
    }

    void restoreEditor(ManagementScreen previous) {
        directory=previous.directory;
        selectZone(previous.selectedZone());
        if(previous.name!=null && !previous.name.getValue().equals(previous.n.getString("name"))
                && n.getString("name").equals(previous.n.getString("name")))
            draft=previous.name.getValue();
    }

    int selectedZone() {return zone;}
    void selectZone(int i) {
        int pending=Arrays.asList(Arena.KEYS).indexOf(n.getString("cornerKey"));
        zone=pending>=0?pending:i;
    }
    void refresh(CompoundTag next) {
        next.putString("msg",n.getString("msg"));
        boolean changed=!n.getString("pool").equals(next.getString("pool"))
                || !java.util.Objects.equals(n.get("corner"),next.get("corner"))
                || n.getBoolean("canImport")!=next.getBoolean("canImport")
                || n.getBoolean("editSpawns")!=next.getBoolean("editSpawns")
                || Arrays.stream(Arena.KEYS)
                .anyMatch(key->!java.util.Objects.equals(n.get(key),next.get(key)));
        boolean rename=name!=null && !name.isFocused() && name.getValue().equals(n.getString("name"))
                && !name.getValue().equals(next.getString("name"));
        n=next;
        if(rename) name.setValue(n.getString("name"));
        if(name!=null) save.active=!name.getValue().strip().equals(n.getString("name"));
        if(page==RoomPage.MAP && changed) {
            preview.invalidate();
            selectZone(zone);
            rebuildWidgets();
        }
    }

    void openEquipment(String group,int code) {
        if(group.equals(openingEquipment)) return;
        openingEquipment=group;
        PersonalScreen.request(group,code,"");
    }

    @Override protected void init() {
        super.init();
        openingEquipment="";
        if(page==RoomPage.MAP && edit() && slot>0) mapControls();
        else name=null;
    }

    private void mapControls() {
        boolean pending=n.contains("corner");
        if(name!=null) draft=name.getValue();
        name=addRenderableWidget(new EditBox(font,19,58,143,13,tr("name")));
        name.setBordered(false);
        name.setMaxLength(32);
        name.setValue(draft==null?n.getString("name"):draft);
        draft=null;
        name.setHint(tr("unnamed"));
        save=button(173,51,60,tr("name"),this::saveName);
        name.setResponder(value->save.active=!value.strip().equals(n.getString("name")));
        save.active=!name.getValue().strip().equals(n.getString("name"));
        boolean canImport=(!n.contains("mapDrafts") || n.getBoolean("canImport")) && Arrays.stream(Arena.KEYS).noneMatch(n::contains);
        boolean border=n.contains("bounds");
        int step=points!=null?points.step():canImport || border || pending?28:36;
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
        if(!pending && canImport) button(12,231,221,tr("import"),()->request("import",""));
        else if(!pending && border) {
            button(12,231,98,tr("unbound"),()->request("unbound",""));
            boolean both=Arena.allowsFfa(n) && Arena.allowsDefusal(n);
            String next=both?"defusal":!Arena.allowsFfa(n)?"ffa":Arena.ready(n)?"both":"defusal";
            button(114,231,119,Component.literal(both?"CS / FFA":Arena.allowsFfa(n)?"FFA":"CS"),
                    ()->request("mapPool",next));
        }
        int ink=ZoneMap.color(zone);
        var walk=Component.translatableWithFallback("pixelstrike.zone.walk","实地圈选").append("  ").append(tr(Arena.KEYS[zone]));
        if(zone==4 && !pending && n.contains("ffaMaps",Tag.TAG_LIST))
            walk.append("   ·   ").append(RoomChrome.text("ffaBounds","FFA 只需圈选边界的两个对角"));
        action(12,267,zone==4 && !pending?526:348,27,new ItemStack(Items.STICK),
                walk,ink,()->ZonePreview.walk(this));
        quick=null;
        if(pending) action(368,267,170,27,new ItemStack(Items.BARRIER),tr("botReset"),0,
                ()->request("cancelCorner",""));
        else if(zone!=4) quick=action(368,267,170,27,new ItemStack(Items.RECOVERY_COMPASS),
                Component.translatableWithFallback("pixelstrike.zone.quick","快速选点  7 × 7"),0,
                ()->ZonePreview.quick(this));
    }

    private void saveName() {
        if(!name.getValue().strip().equals(n.getString("name"))) request("name",name.getValue().strip());
        setFocused(null);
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
                } else if(index==4 && n.contains("ffaMaps",Tag.TAG_LIST)) {
                    var hint=RoomChrome.text("ffaBoundsHint","FFA 仅需此项");
                    g.drawString(font,hint,right-23-font.width(hint),mid-4,ink,false);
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
                VanillaIcons.arrow(g,216,mid-5,10,expanded?270:90,text);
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
        else if(page==RoomPage.MAP && !n.contains("corner")) {
            name=null;
            page=RoomPage.ADMIN;
            directory.accept(n);
            directory.reveal(slot);
            minecraft.setScreen(new MapAdminScreen(this,directory));
        } else super.onClose();
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(page==RoomPage.MAP && name!=null && name.isFocused()
                && (key==org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key==org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            saveName();
            return true;
        }
        if(page==RoomPage.MAP && name!=null && !name.isFocused() && ArenaKeys.MENU.matches(key,scan)) {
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

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(page==RoomPage.MAP && name!=null) {
            RoomChrome.background(g);
            g.fill(0,0,W,36,0xf0101122);
            VanillaIcons.MAP.draw(g,14,13,13,ACCENT);
            g.drawString(font,tr("mapSettings"),35,15,WHITE,false);
            g.drawString(font,"#"+slot,112,15,ACCENT,false);
            g.drawString(font,MapScreen.shorten(font,n.getString("name").isBlank()?tr("unnamed").getString():n.getString("name"),205),148,15,WHITE,false);
            int done=0;
            for(int i=0;i<4;i++) if(Arena.valid(n.getIntArray(Arena.KEYS[i]),false)) done++;
            boolean defusal=Arena.allowsDefusal(n),ffa=Arena.allowsFfa(n);
            var status=ffa?(defusal?RoomChrome.text("bothModes","爆破 / FFA 可用"):RoomChrome.text("ffaOnly","仅 FFA"))
                    :defusal?RoomChrome.text("readyMap","可用"):done==4?RoomChrome.text("checkBounds","检查边界")
                    :RoomChrome.text("zoneProgress","区域 %s / 4",done);
            g.drawString(font,status,440-font.width(status),15,defusal || ffa?0xff88e3c6:0xffffcf82,false);
            drawMap(g,mx,my);
        }
        super.renderPage(g,mx,my,partial);
    }

    private void drawMap(GuiGraphics g,int mx,int my) {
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
