package io.github.scsowo.pixelstrike.client;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;

import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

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
        return new Button(left,6,58,25,label,b->{
            if(!parent.edit() || !parent.n.getBoolean("gunAdmin")) return;
            if(selected) parent.openingEquipment="";
            else parent.openEquipment(knife?"knives":"gunAdmin",0);
        },s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                var font=Minecraft.getInstance().font;
                boolean lit=selected || isHoveredOrFocused();
                int ink=lit?WHITE:0xffb1b0ca;
                if(lit)
                    g.fill(left,6,left+58,31,selected?SELECTED:0xff32324b);
                if(selected) g.fill(left+3,29,left+55,31,ACCENT);
                String name=MapScreen.shorten(font,label.getString(),38);
                int x=left+(58-16-font.width(name))/2;
                icon.draw(g,x,12,12,ink);
                g.drawString(font,name,x+16,15,ink,false);
            }
        };
    }

    void heading(GuiGraphics g) {
        var font=Minecraft.getInstance().font;
        VanillaIcons.BOX.draw(g,14,13,13,ACCENT);
        g.drawString(font,MapScreen.shorten(font,RoomSettings.inventory().getString(),49),35,15,WHITE,false);
    }
}
