package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import io.github.scsowo.pixelstrike.demo.MatchSeats;

import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** A server-authorized control window sharing the lobby's live team roster. */
final class ManagementScreen extends ArenaScreen {
    private final ItemStack map=new ItemStack(Items.MAP),settings=new ItemStack(Items.COMPARATOR),
            spawn=new ItemStack(Items.COMPASS),gun=new ItemStack(Items.CROSSBOW),knife=new ItemStack(Items.IRON_SWORD),
            bots=new ItemStack(Items.TARGET);

    ManagementScreen(CompoundTag data) {
        super(data,Component.translatable(ArenaKeys.MANAGE.getName()));
    }

    // Resolve navigation from the current screen, never from a global "admin mode" flag.
    static ManagementScreen owner(Screen screen) {
        if(screen instanceof GunEditor editor) screen=editor.parent;
        if(screen instanceof PersonalScreen personal) screen=personal.parent;
        else if(screen instanceof BotNameScreen bot) screen=bot.room;
        else if(screen instanceof SpawnScreen points) screen=points.parent;
        else if(screen instanceof MapScreen maps) screen=maps.parent;
        return screen instanceof ManagementScreen manager?manager:null;
    }

    @Override void controls(GuiGraphics g,boolean active) {
        if(edit()) chip(g,368,12,81,"swap",WHITE,()->request("swap",""));
        chip(g,457,12,81,"back",ACCENT,()->minecraft.setScreen(new ArenaScreen(n)));
        header(g,368,tr(active?"live":"room").getString(),ACCENT);
        int side="CT".equals(n.getString("team"))?1:0;
        tool(g,69,map,tr("maps"),edit() && n.contains("maps",Tag.TAG_LIST),
                ()->minecraft.setScreen(new MapScreen(n,this)));
        tool(g,92,settings,tr("rules"),edit(),()->page(true));
        tool(g,115,spawn,tr("spawns"),edit() && n.getBoolean("editSpawns"),this::spawns);
        tool(g,138,gun,tr("loadout"),edit(),()->PersonalScreen.load(side*30,""));
        tool(g,161,bots,GunEditor.text("botPool"),edit() && n.getBoolean("botPools"),
                ()->PersonalScreen.botRequest("botPool",side*2,""));
        tool(g,184,knife,Component.translatable("pixelstrike.knives.slot"),edit(),
                ()->PersonalScreen.knife("knives",side,""));
        if(edit() && n.contains("teamSize")) {
            mode(g,12,MatchSeats.COMPETITIVE,"competitive");
            mode(g,190,MatchSeats.CASUAL,"casual");
        }
        boolean empty=n.getInt("nt")+n.getInt("nc")==0;
        String action=active?"stop":empty?"practice":"start";
        chip(g,368,225,170,action,active?T:ACCENT,()->request(action,""));
    }

    private void mode(GuiGraphics g,int x,int size,String key) {
        boolean selected=n.getInt("teamSize")==size;
        boolean enabled=n.getInt("nt")<=size && n.getInt("nc")<=size && !selected;
        g.fill(x,225,x+170,244,selected?SELECTED:enabled && hover(x,225,170,19)?0xff443d60:0xff242e40);
        if(selected) g.fill(x,242,x+170,244,ACCENT);
        g.drawCenteredString(font,tr(key).getString()+"  "+size+"v"+size,x+85,231,selected?ACCENT:enabled?WHITE:MUTED);
        if(enabled) hit(x,225,170,19,()->request("teamSize",Integer.toString(size)));
    }

    private void tool(GuiGraphics g,int y,ItemStack icon,Component text,boolean enabled,Runnable action) {
        boolean over=enabled && hover(368,y,170,21);
        g.fill(368,y,538,y+21,over?SELECTED:0xff1e293a);
        g.renderItem(icon,375,y+2);
        if(!enabled) {
            g.pose().pushPose();
            g.pose().translate(0,0,200);
            g.fill(368,y,538,y+21,0x9c101828);
            g.pose().popPose();
        }
        g.drawString(font,text,399,y+7,enabled?(over?ACCENT:WHITE):MUTED,false);
        if(enabled) {
            g.drawString(font,tr("next"),524,y+7,ACCENT,false);
            hit(368,y,170,21,action);
        }
    }
}
