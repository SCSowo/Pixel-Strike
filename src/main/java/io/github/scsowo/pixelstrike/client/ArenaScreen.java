package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

public class ArenaScreen extends MenuPage {
    CompoundTag n;
    int slot;
    static Component tr(String k,Object... args) {
        if(k.equals("ffa")) return Component.translatableWithFallback("pixelstrike.menu.ffa","FFA");
        return Component.translatable("pixelstrike.menu."+k,args);
    }
    ArenaScreen(CompoundTag tag) { this(tag,tr("title")); }
    ArenaScreen(CompoundTag tag,Component title) {
        super(title);
        n=tag;
        slot=n.getInt("slot");
        lobby=new RoomLobby(this);
    }
    public static void open(CompoundTag n) {
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof MatchTerminatedScreen) return;
        if(n.getBoolean("terminated")) {
            if(mc.level!=null && mc.player!=null) mc.setScreen(new MatchTerminatedScreen());
            return;
        }
        var manager=ManagementScreen.owner(mc.screen);
        if(ZonePreview.accept(mc,n) || SpawnPanel.accept(mc,n)) return;
        if("manage".equals(n.getString("msg"))) {
            if(mc.level!=null && mc.player!=null && n.getBoolean("op")
                    && (mc.screen==null || mc.screen instanceof ArenaScreen)) {
                n.putString("msg","");
                mc.setScreen(new ManagementScreen(n));
            }
            return;
        }
        if("records".equals(n.getString("msg")) || "loadout".equals(n.getString("msg"))) {
            var current=mc.screen instanceof GunEditor editor?editor.parent:mc.screen;
            String group=n.getString("group");
            boolean managing=manager!=null && manager.page==RoomPage.ADMIN && manager.edit();
            if("gunAdmin".equals(group)) {
                if(!managing || !n.getBoolean("editGuns")) return;
                if(current instanceof GunAdminScreen catalog) {
                    catalog.accept(n);
                    if(mc.screen!=catalog) mc.setScreen(catalog);
                } else if(current==manager && manager.openingGuns) {
                    manager.openingGuns=false;
                    mc.setScreen(new GunAdminScreen(manager,n));
                }
                return;
            }
            if(current instanceof GunAdminScreen) return;
            if("botBoard".equals(group)) {
                if(!managing || !manager.n.getBoolean("botBoard")) return;
                if(current instanceof BotBoardScreen board) board.accept(n);
                else if(current==manager && group.equals(manager.openingEquipment)) {
                    manager.openingEquipment="";
                    mc.setScreen(new BotBoardScreen(manager,n));
                }
                return;
            }
            boolean bots="botPool".equals(group);
            if(bots || (manager!=null && manager.n.getBoolean("gunAdmin")
                    && ("knives".equals(group) || "startPool".equals(group)))) {
                if(!managing || (bots && !manager.n.getBoolean("botPools"))
                        || ("knives".equals(group) && !n.getBoolean("editKnives"))) return;
                if(current instanceof EquipmentAdminScreen equipment) equipment.accept(n);
                else if(current==manager && group.equals(manager.openingEquipment)) {
                    manager.openingEquipment="";
                    mc.setScreen(new EquipmentAdminScreen(manager,n));
                }
                return;
            }
            if(!managing && "startPool".equals(group)) return;
            if(mc.screen instanceof PersonalScreen visible && visible.accept(n)) return;
            if(current instanceof PersonalScreen child) current=child.parent;
            if(current instanceof ArenaScreen room) mc.setScreen(new PersonalScreen(n,room));
            return;
        }
        if("mapRadar".equals(n.getString("msg"))) {
            if(mc.screen instanceof MapScreen picker) picker.accept(n);
            else if(mc.screen instanceof MapAdminScreen directory) directory.radar(n);
            else if(mc.screen instanceof ArenaScreen room) room.lobby.accept(n);
            return;
        }
        if(mc.screen instanceof MapAdminScreen directory && n.contains("maps",Tag.TAG_LIST)
                && RoomPage.settings(n)==RoomPage.ADMIN && !n.contains("aiProfiles")
                && !"close".equals(n.getString("msg"))) {
            directory.accept(n);
            return;
        }
        if(n.contains("aiProfiles",Tag.TAG_COMPOUND)) {
            if(manager!=null && manager.page==RoomPage.ADMIN && manager.edit()
                    && manager.slot==n.getInt("slot") && n.getBoolean("op") && !n.getBoolean("active")) {
                if(mc.screen instanceof BotProfileScreen profiles) profiles.accept(n);
                else if(mc.screen==manager && manager.openingProfiles) {
                    manager.openingProfiles=false;
                    mc.setScreen(new BotProfileScreen(manager,n));
                }
            }
            return;
        }
        if("spawnPoll".equals(n.getString("msg"))) {
            SpawnPanel.poll(n);
            return;
        }
        if(n.contains(SpawnPoints.KEY,Tag.TAG_COMPOUND)) {
            if(mc.screen instanceof ManagementScreen a && a.points!=null && a.points.valid(n))
                a.points.refresh(n);
            return;
        }
        if("poll".equals(n.getString("msg"))) {
            SpawnPanel.poll(n);
            boolean lost=manager!=null && !n.getBoolean("op");
            boolean playing=n.getBoolean("active") && ShopScreen.enrolled();
            if(lost || (mc.screen instanceof ArenaScreen && manager==null && n.getBoolean("op"))
                    || (manager!=null && n.getBoolean("active") && (manager.page.managing() || mc.screen instanceof BotNameScreen || mc.screen instanceof PersonalScreen))
                    || (mc.screen instanceof MapScreen picker && !picker.refresh(n))
                    || (mc.screen instanceof BotNameScreen editor && !editor.valid(n))
                    || (manager!=null && manager.points!=null && !manager.points.valid(n))
                    || (manager!=null && manager.page.managing() && manager.slot!=n.getInt("slot"))) {
                n.putString("msg","");
                mc.setScreen(playing?null:next(n,null));
            } else if(mc.screen instanceof BotBoardScreen board) {
                board.poll(n);
            } else if(manager!=null && (mc.screen instanceof GunAdminScreen || mc.screen instanceof EquipmentAdminScreen
                    || mc.screen instanceof GunEditor editor && editor.parent instanceof GunAdminScreen)) {
                manager.update(n);
            } else if(mc.screen instanceof PersonalScreen child && child.parent instanceof ArenaScreen parent) {
                if(n.getBoolean("active") || parent.n.getBoolean("op")!=n.getBoolean("op")) {
                    n.putString("msg","");
                    mc.setScreen(playing?null:next(n,null));
                } else {
                    parent.update(n);
                    child.roomUpdate(n);
                }
            } else if(mc.screen instanceof BotProfileScreen profiles) {
                profiles.poll(n);
            } else if(mc.screen instanceof ManagementScreen a && a.page==RoomPage.MAP) {
                a.refresh(n);
            } else if(mc.screen instanceof ArenaScreen a) {
                if(!a.n.getBoolean("active") && n.getBoolean("active") && ShopScreen.enrolled()) {
                    mc.setScreen(null); return;
                }
                a.update(n);
            }
            return;
        }
        if ("close".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof MapScreen || mc.screen instanceof ShopScreen || manager!=null) mc.setScreen(null);
        } else if(mc.level!=null) {
            if(mc.screen instanceof MapScreen picker && picker.refresh(n)) return;
            if(mc.screen instanceof ArenaScreen a && a.page==RoomPage.ROOM
                    && a.n.getBoolean("op")==n.getBoolean("op") && a.n.getBoolean("active")==n.getBoolean("active")) {
                a.update(n);
                return;
            }
            mc.setScreen(next(n,manager));
        }
    }
    private static ArenaScreen next(CompoundTag n,ManagementScreen manager) {
        if(!n.getBoolean("op")) return new ArenaScreen(n);
        ManagementScreen next=new ManagementScreen(n);
        if(manager==null) return next;
        next.page=manager.page.refresh(n);
        if(next.page==RoomPage.MAP) {
            if(manager.slot!=next.slot || next.slot==0) next.page=RoomPage.ADMIN;
            else next.restoreEditor(manager);
        }
        next.restoreNavigation(manager);
        return next;
    }
    void request(String action,String value) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,slot,value));
    }
    boolean edit() { return this instanceof ManagementScreen && RoomPage.settings(n)==RoomPage.ADMIN; }
    RoomPage page=RoomPage.ROOM;
    private final RoomLobby lobby;
    private int age,returnTab;

    final void restoreNavigation(ArenaScreen from) {
        returnTab=from.returnTab;
        lobby.copyScroll(from.lobby);
    }
    void update(CompoundTag data) {
        if("poll".equals(data.getString("msg"))) data.putString("msg",n.getString("msg"));
        var refreshed=page.refresh(data);
        boolean rebuild=refreshed!=page || page==RoomPage.ADMIN && (RoomPage.movement(data)!=RoomPage.movement(n)
                || data.getBoolean("gunAdmin")!=n.getBoolean("gunAdmin"));
        n=data;
        slot=n.getInt("slot");
        lobby.refresh();
        if(rebuild) showPage(refreshed);
    }

    static void returnFromMap(CompoundTag menu,ArenaScreen parent) {
        menu.putString("msg","");
        var mc=Minecraft.getInstance();
        if(parent.n.getBoolean("op")!=menu.getBoolean("op")) mc.setScreen(next(menu,null));
        else {
            parent.update(menu);
            mc.setScreen(parent);
        }
    }

    static void preferences(Screen parent,int tab) {
        if(!(parent instanceof ArenaScreen room)) return;
        room.returnTab=tab;
        room.showPage(RoomPage.settings(room.n));
        Minecraft.getInstance().setScreen(room);
    }

    boolean casual() {return n.getInt("teamSize")==10;}
    int limit(int side) {
        String key=side==0?"tLimit":"ctLimit";
        return n.contains(key)?n.getInt(key):casual()?10:5;
    }
    void showPage(RoomPage next) {
        page=next;
        lobby.closeMenu();
        n.putString("msg","");
        rebuildWidgets();
    }

    void navigate(int tab) {
        if(tab==3 && page.settingsHome()) {onClose();return;}
        if(page!=RoomPage.ROOM) showPage(RoomPage.ROOM);
        returnTab=0;
        if(tab==3) showPage(RoomPage.settings(n));
        else if(tab==1 && !n.getBoolean("active")) {
            if(n.getBoolean("roomStock")) PersonalScreen.stock();
            else PersonalScreen.load("CT".equals(n.getString("team"))?30:0,"");
        } else if(tab==2 && !n.getBoolean("active")) {
            if(n.getBoolean("records")) PersonalScreen.request("records",0,"");
            else if(MatchView.reviewable()) MatchView.review(this);
        }
    }
    @Override public void removed() { lobby.release(); }

    @Override public void tick() {
        if(minecraft.screen==this && page==RoomPage.ROOM) lobby.tick();
        if(++age%20==0) {
            if(page==RoomPage.ROOM) n.putString("msg","");
            request("poll","");
        }
    }
    void setting(net.minecraft.client.gui.components.Button button) {addRenderableWidget(button);}
    @Override protected void init() {
        lobby.closeMenu();
        if(page==RoomPage.MAP) button(458,11,80,tr("spawn_back"),this::onClose);
        else if(page.settingsHome()) RoomSettings.init(this);
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(page==RoomPage.ROOM) {lobby.draw(g,mx,my);return;}
        if(page.settingsHome()) {
            RoomChrome.draw(g,mx,my,3,n.getBoolean("active"),true);
            RoomSettings.headings(g,this);
        }
        super.renderPage(g,mx,my,partial);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button==0 && page!=RoomPage.MAP) {
            double u=localX(x),v=localY(y);
            if(page==RoomPage.ROOM && lobby.click(u,v)) return true;
            int tab=RoomChrome.hit(u,v,n.getBoolean("active"),RoomPage.settings(n)!=RoomPage.ROOM);
            if(tab>=0) {navigate(tab);return true;}
        }
        return page!=RoomPage.ROOM && super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(page==RoomPage.ROOM && lobby.scroll(localX(x),localY(y),amount)) return true;
        return super.mouseScrolled(x,y,amount);
    }

    static void voteSurrender(int revision,String action) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("surrender",revision,action));
        if(Minecraft.getInstance().screen instanceof ArenaScreen room) room.onClose();
    }
    @Override public void onClose() {
        if(lobby.closeMenu()) return;
        if(page.settingsHome()) navigate(returnTab);
        else if(page!=RoomPage.ROOM) showPage(page.back());
        else super.onClose();
    }
    @Override public boolean isPauseScreen() {return false;}
}
