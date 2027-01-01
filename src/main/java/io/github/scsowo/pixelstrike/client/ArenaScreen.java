package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.SpawnPoints;
import io.github.scsowo.pixelstrike.client.RoomPage.Tab;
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
        page=RoomPage.entry(n);
        returnTab=page==RoomPage.HOME?Tab.HOME:Tab.BATTLE;
        lobby=new RoomLobby(this);
        home=new RoomHome(this);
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
            boolean knives="knives".equals(group);
            boolean inventory=manager!=null && manager.n.getBoolean("gunAdmin");
            // Legacy loadouts request their own knife data from inside PersonalScreen.
            if(knives && !inventory && !(current instanceof PersonalScreen)) return;
            if("gunAdmin".equals(group) || knives && inventory) {
                if(!managing || !inventory || !n.getBoolean(knives?"editKnives":"editGuns")) return;
                if(!knives && current instanceof GunAdminScreen catalog) {
                    catalog.accept(n);
                    if(mc.screen!=catalog) mc.setScreen(catalog);
                } else if(knives && current instanceof EquipmentAdminScreen equipment) {
                    equipment.accept(n);
                } else if(current==mc.screen && group.equals(manager.openingEquipment)) {
                    manager.openingEquipment="";
                    if(!knives && current==manager)
                        mc.setScreen(new GunAdminScreen(manager,n,new InventoryAdminTabs()));
                    else if(knives && current instanceof GunAdminScreen catalog)
                        mc.setScreen(new EquipmentAdminScreen(manager,n,catalog.inventory));
                    else if(!knives && current instanceof EquipmentAdminScreen equipment && equipment.inventory!=null)
                        mc.setScreen(new GunAdminScreen(manager,n,equipment.inventory));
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
            if(bots || inventory && "startPool".equals(group)) {
                if(!managing || bots && !manager.n.getBoolean("botPools")) return;
                if(current instanceof EquipmentAdminScreen equipment) equipment.accept(n);
                else if(current==manager && group.equals(manager.openingEquipment)) {
                    manager.openingEquipment="";
                    mc.setScreen(new EquipmentAdminScreen(manager,n,null));
                }
                return;
            }
            if(!managing && "startPool".equals(group)) return;
            if(mc.screen instanceof PersonalScreen visible && visible.accept(n)) return;
            if(current instanceof PersonalScreen child) current=child.parent;
            if(current instanceof ArenaScreen room) {
                // Delayed archive and locker responses must not cross the lobby / room boundary.
                if(room.homePending() || room.page==RoomPage.MAP) return;
                if("records".equals(n.getString("msg")) && !room.acceptTab(Tab.HISTORY)) return;
                if("roomStock".equals(group) && !room.acceptTab(Tab.LOCKER)) return;
                mc.setScreen(new PersonalScreen(n,room));
            }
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
            boolean playing=n.getBoolean("participant") || n.getBoolean("active") && ShopScreen.enrolled();
            if(mc.screen instanceof ArenaScreen a && a.homePending() && a.finishHomeAction(n)) return;
            if(mc.screen instanceof MapScreen picker && !picker.refresh(n)) {
                if(playing) mc.setScreen(null);
                else returnFromMap(n,picker.parent);
                return;
            }
            if(lost || (mc.screen instanceof ArenaScreen && manager==null && n.getBoolean("op"))
                    || (manager!=null && n.getBoolean("active") && (manager.page.managing() || mc.screen instanceof BotNameScreen))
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
                if(!manager.edit() || manager.page!=RoomPage.ADMIN || (!n.getBoolean("gunAdmin")
                        && !(mc.screen instanceof EquipmentAdminScreen equipment && equipment.inventory==null)))
                    mc.setScreen(manager);
            } else if(mc.screen instanceof PersonalScreen child && child.parent instanceof ArenaScreen parent) {
                if(playing || parent.n.getBoolean("op")!=n.getBoolean("op")) {
                    n.putString("msg","");
                    mc.setScreen(playing?null:next(n,null));
                } else {
                    parent.update(n);
                    if(!child.available(parent)) mc.setScreen(parent);
                    else child.roomUpdate(n);
                }
            } else if(mc.screen instanceof BotProfileScreen profiles) {
                profiles.poll(n);
            } else if(mc.screen instanceof ManagementScreen a && a.page==RoomPage.MAP) {
                a.refresh(n);
            } else if(mc.screen instanceof ArenaScreen a) {
                if(!a.n.getBoolean("active") && playing) {
                    mc.setScreen(null); return;
                }
                a.update(n);
            }
            return;
        }
        if ("close".equals(n.getString("msg"))) {
            if(mc.screen instanceof ArenaScreen || mc.screen instanceof MapScreen || mc.screen instanceof ShopScreen || manager!=null) mc.setScreen(null);
        } else if(mc.level!=null) {
            if(mc.screen instanceof MapScreen picker) {
                if(!picker.refresh(n)) returnFromMap(n,picker.parent);
                return;
            }
            if(mc.screen instanceof ArenaScreen a && (a.page==RoomPage.ROOM || a.page==RoomPage.HOME)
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
    RoomPage page;
    private final RoomLobby lobby;
    private final RoomHome home;
    private Tab returnTab,openingTab;
    private int age,pendingUntil;
    private String pendingAction;
    private int pendingRoom;
    private Component homeError;

    java.util.List<Tab> tabs() {
        boolean directory=page==RoomPage.HOME || (page.settingsHome() && (returnTab==Tab.HOME || returnTab==Tab.HISTORY));
        return RoomPage.tabs(n,directory);
    }

    Component homeError() {return homeError;}
    private boolean acceptTab(Tab tab) {
        if(!tabs().contains(tab) || RoomPage.directory(n) && openingTab!=tab) return false;
        openingTab=null;
        return true;
    }
    boolean homePending() {return pendingAction!=null;}
    void homeAction(String action,int id) {
        if(homePending() || !RoomPage.directory(n)) return;
        openingTab=null;
        homeError=null;
        if("enter".equals(action)) {
            if(id==n.getInt("roomId")) showPage(RoomPage.ROOM);
            return;
        }
        pendingAction=action;
        pendingRoom=id;
        pendingUntil=age+100;
        PersonalScreen.request(action,id,"");
    }

    // Ordinary one-second polls can arrive before the server processes a click.
    private boolean finishHomeAction(CompoundTag data) {
        boolean success;
        if(pendingAction.equals(data.getString("roomAction"))) {
            success=data.getBoolean("roomSuccess");
            if(success && ("join".equals(pendingAction) || "roomWatch".equals(pendingAction))
                    && data.getInt("roomId")!=pendingRoom) return false;
        }
        else {
            if(data.getBoolean("roomActions")) return false;
            // Earlier multi-room servers acknowledge with only the new snapshot.
            int id=data.getInt("roomId");
            success=switch(pendingAction) {
                case "create" -> id!=n.getInt("roomId") && data.getBoolean("roomOwner");
                case "join" -> id==pendingRoom;
                case "roomLeave" -> id==1 && !data.contains("seat") && !data.getBoolean("watching");
                case "roomWatch" -> id==pendingRoom && data.getBoolean("active");
                default -> false;
            };
            if(!success) return false;
        }
        var action=pendingAction;
        pendingAction=null;
        update(data);
        if(!success) {
            homeError=RoomChrome.text("roomRejected","操作未完成，请检查房间状态后重试");
            return true;
        }
        if("roomWatch".equals(action)) minecraft.setScreen(null);
        else showPage("roomLeave".equals(action)?RoomPage.HOME:RoomPage.ROOM);
        return true;
    }

    final void restoreNavigation(ArenaScreen from) {
        returnTab=from.returnTab;
        lobby.copyScroll(from.lobby);
    }
    void update(CompoundTag data) {
        if("poll".equals(data.getString("msg"))) data.putString("msg",n.getString("msg"));
        var refreshed=page.refresh(data);
        boolean changedRoom=n.getInt("roomId")!=data.getInt("roomId");
        if(changedRoom || n.getBoolean("watching") && !data.getBoolean("watching")) refreshed=RoomPage.entry(data);
        boolean rebuild=refreshed!=page || page==RoomPage.ADMIN && (RoomPage.movement(data)!=RoomPage.movement(n)
                || data.getBoolean("gunAdmin")!=n.getBoolean("gunAdmin"));
        n=data;
        slot=n.getInt("slot");
        if(changedRoom) lobby.reset();
        else lobby.refresh();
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

    boolean casual() {return n.getInt("teamSize")==10;}
    int limit(int side) {
        String key=side==0?"tLimit":"ctLimit";
        return n.contains(key)?n.getInt(key):casual()?10:5;
    }
    void showPage(RoomPage next) {
        page=next;
        openingTab=null;
        homeError=null;
        lobby.closeMenu();
        n.putString("msg","");
        rebuildWidgets();
    }

    void navigate(Tab tab,Tab from) {
        if(homePending()) return;
        if(tab==Tab.SETTINGS) {
            if(page.settingsHome()) {onClose();return;}
            returnTab=from;
            showPage(RoomPage.settings(n));
            if(minecraft.screen!=this) minecraft.setScreen(this);
            return;
        }
        if(!tabs().contains(tab)) return;
        boolean global=tab==Tab.HOME || (tab==Tab.HISTORY && RoomPage.directory(n));
        var root=global?RoomPage.HOME:RoomPage.ROOM;
        if(page!=root) showPage(root);
        if(minecraft.screen!=this) minecraft.setScreen(this);
        openingTab=tab;
        if(tab==Tab.LOCKER) {
            if(n.getBoolean("roomStock")) PersonalScreen.stock();
            else PersonalScreen.load("CT".equals(n.getString("team"))?30:0,"");
        } else if(tab==Tab.HISTORY) {
            if(n.getBoolean("records")) PersonalScreen.request("records",0,"");
            else if(MatchView.reviewable()) MatchView.review(this);
        }
    }
    @Override public void removed() { lobby.release(); }

    @Override public void tick() {
        if(minecraft.screen==this && page==RoomPage.ROOM) lobby.tick();
        if(homePending() && age>=pendingUntil) {
            pendingAction=null;
            homeError=RoomChrome.text("roomTimeout","房间未响应，请刷新后重试");
        }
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
        if(page==RoomPage.HOME) {
            RoomChrome.draw(g,mx,my,Tab.HOME,this);
            home.draw(g,mx,my);
            return;
        }
        if(page==RoomPage.ROOM) {lobby.draw(g,mx,my);return;}
        if(page.settingsHome()) {
            RoomChrome.draw(g,mx,my,Tab.SETTINGS,this);
            RoomSettings.headings(g,this);
        }
        super.renderPage(g,mx,my,partial);
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button==0 && page!=RoomPage.MAP) {
            double u=localX(x),v=localY(y);
            if(homePending()) return true;
            if(page==RoomPage.HOME && home.click(u,v)) return true;
            if(page==RoomPage.ROOM && lobby.click(u,v)) return true;
            var tab=RoomChrome.hit(u,v,this);
            if(tab!=null) {navigate(tab,page==RoomPage.HOME?Tab.HOME:Tab.BATTLE);return true;}
        }
        return page!=RoomPage.ROOM && super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(page==RoomPage.HOME && home.scroll(localX(x),localY(y),amount)) return true;
        if(page==RoomPage.ROOM && lobby.scroll(localX(x),localY(y),amount)) return true;
        return super.mouseScrolled(x,y,amount);
    }

    static void voteSurrender(int revision,String action) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("surrender",revision,action));
        if(Minecraft.getInstance().screen instanceof ArenaScreen room) room.onClose();
    }
    @Override public void onClose() {
        if(page==RoomPage.HOME && home.cancelConfirm()) return;
        if(lobby.closeMenu()) return;
        if(page.settingsHome()) navigate(tabs().contains(returnTab)?returnTab:Tab.BATTLE,Tab.SETTINGS);
        else if(page==RoomPage.MAP) showPage(page.back());
        else if(page==RoomPage.ROOM && RoomPage.entry(n)==RoomPage.HOME && !homePending()) showPage(RoomPage.HOME);
        else super.onClose();
    }
    @Override public boolean isPauseScreen() {return false;}
}
