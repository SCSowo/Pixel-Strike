package io.github.scsowo.pixelstrike.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;

import static io.github.scsowo.pixelstrike.client.RoomChrome.text;

/** One visit to the server inventory. Each tab keeps its filters and page between server refreshes. */
final class InventoryAdminTabs {
    final GunAdminList guns=new GunAdminList();
    final EquipmentAdminList knives=new EquipmentAdminList();

    void init(Consumer<Button> add,ManagementScreen parent,boolean showingKnives) {
        add.accept(tab(parent,88,false,showingKnives));
        add.accept(tab(parent,148,true,showingKnives));
    }

    private Button tab(ManagementScreen parent,int left,boolean knife,boolean showingKnives) {
        var label=knife?text("inventoryKnives","刀具"):text("inventoryGuns","枪械");
        var icon=knife?VanillaIcons.KNIFE:VanillaIcons.GUN;
        boolean selected=knife==showingKnives;
        return AdminTabs.tab(left,58,label,icon,selected,()->{
            if(!parent.edit() || !parent.n.getBoolean("gunAdmin")) return;
            if(selected) parent.openingEquipment="";
            else parent.openEquipment(knife?"knives":"gunAdmin",0);
        });
    }
}
