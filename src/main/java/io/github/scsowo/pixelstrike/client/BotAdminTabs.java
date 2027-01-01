package io.github.scsowo.pixelstrike.client;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import static io.github.scsowo.pixelstrike.client.BotAdminPage.*;

/** Reuse each editor within one visit, but always refresh its data before showing it. */
final class BotAdminTabs {
    private final ManagementScreen parent;
    private BotProfileScreen profiles;
    private BotBoardScreen board;
    private EquipmentAdminScreen legacy;
    private Button rosterTab,weaponsTab;

    BotAdminTabs(ManagementScreen parent) {this.parent=parent;}

    void open() {
        profiles=null;
        board=null;
        legacy=null;
        request(entry(parent.n));
    }

    private void request(BotAdminPage page) {
        if(page==null || parent.page!=RoomPage.ADMIN || !page.available(parent.n)) return;
        int slot=switch(page) {
            case PROFILES -> parent.slot;
            case BOARD -> 0;
            case LEGACY -> legacy!=null?legacy.poolCode():"CT".equals(parent.n.getString("team"))?2:0;
        };
        parent.openEquipment(page.action,slot);
    }

    void init(Consumer<Button> add,boolean roster) {
        rosterTab=AdminTabs.tab(88,64,Component.translatable("createWorld.customize.presets"),
                VanillaIcons.NAME_TAG,roster,()->{
                    if(roster) parent.openingEquipment="";
                    else request(PROFILES);
                });
        weaponsTab=AdminTabs.tab(154,70,GunEditor.text("botPool"),VanillaIcons.GUN,!roster,()->{
            if(!roster) parent.openingEquipment="";
            else request(weapons(parent.n));
        });
        updateTabs();
        add.accept(rosterTab);
        add.accept(weaponsTab);
    }

    private void updateTabs() {
        rosterTab.visible=PROFILES.available(parent.n);
        weaponsTab.visible=weapons(parent.n)!=null;
    }

    private BotAdminPage current(Screen screen) {
        if(screen==null) return null;
        if(screen==profiles) return PROFILES;
        if(screen==board) return BOARD;
        if(screen==legacy) return LEGACY;
        return null;
    }

    void accept(BotAdminPage page,CompoundTag data) {
        var mc=Minecraft.getInstance();
        var visible=current(mc.screen);
        if(parent.page!=RoomPage.ADMIN || !page.available(parent.n)) return;
        if(page==PROFILES && (!PROFILES.available(data) || parent.slot!=data.getInt("slot")
                || parent.n.getInt("roomId")!=data.getInt("roomId"))) return;
        // A refresh or delayed edit acknowledgement may update the visible tab, never open another.
        if(visible!=page) {
            if(!page.action.equals(parent.openingEquipment) || visible==null && mc.screen!=parent) return;
            parent.openingEquipment="";
        }
        MenuPage target=switch(page) {
            case PROFILES -> {
                if(profiles==null) profiles=new BotProfileScreen(parent,data);
                else profiles.accept(data);
                yield profiles;
            }
            case BOARD -> {
                if(board==null) board=new BotBoardScreen(parent,data);
                else board.accept(data);
                yield board;
            }
            case LEGACY -> {
                if(legacy==null) legacy=new EquipmentAdminScreen(parent,data,null);
                else legacy.accept(data);
                yield legacy;
            }
        };
        if(mc.screen!=target) mc.setScreen(target);
        else updateTabs();
    }

    boolean poll(CompoundTag menu) {
        var mc=Minecraft.getInstance();
        var page=current(mc.screen);
        if(page==null) return false;
        parent.update(menu);
        if(parent.page!=RoomPage.ADMIN || !page.available(menu)) {
            mc.setScreen(parent);
            return true;
        }
        updateTabs();
        if(page==PROFILES) profiles.poll(menu);
        if(page==BOARD) board.poll(menu);
        return true;
    }
}
