package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.BotRoster;
import io.github.scsowo.pixelstrike.demo.MatchSeats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Editing a single AI or assigning names to the AI members of its team. */
final class BotNameScreen extends Screen {
    final ArenaScreen room;
    private final CompoundTag data;
    private final int seat,ink;
    private final UUID id;
    private final boolean group;
    private final ListTag teams;
    private EditBox field;
    private int left,top,w,page;
    private record Action(int x,int y,int width,Runnable run) {}
    private final List<Action> buttons=new ArrayList<>();

    BotNameScreen(ArenaScreen room,CompoundTag data,int seat,boolean group) {
        super(group?tr("botPool"):GunEditor.text("edit"));
        this.room=room;
        this.data=data;
        this.seat=seat;
        this.group=group;
        id=data.getUUID("u"+seat);
        ink=MatchSeats.attacker(seat)?T:CT;
        teams=data.getList("lineups",Tag.TAG_COMPOUND);
    }

    boolean valid(CompoundTag next) {
        return next.getBoolean("op") && !next.getBoolean("active") && next.getInt("slot")==data.getInt("slot")
                && next.getBoolean("bot"+seat) && next.hasUUID("u"+seat) && id.equals(next.getUUID("u"+seat))
                && (group?teams.equals(next.getList("lineups",Tag.TAG_COMPOUND)):
                data.getString("p"+seat).equals(next.getString("p"+seat)));
    }
    private void submit(String action,String value) {
        room.request(action,id.toString().replace("-","")+value);
    }

    @Override protected void init() {
        w=Math.min(group?330:244,width-16);
        left=(width-w)/2;
        top=(height-heightOfPanel())/2;
        if(room.width!=width || room.height!=height) room.resize(minecraft,width,height);
        if(group) return;
        String text=field==null?data.getString("p"+seat):field.getValue();
        field=addRenderableWidget(new EditBox(font,left+20,top+46,w-40,12,getTitle()));
        field.setBordered(false);
        field.setTextColor(WHITE);
        field.setMaxLength(BotRoster.NAME_LIMIT);
        field.setValue(text);
        field.setHint(Component.literal(BotRoster.label("",data.getInt("number"+seat))));
        setInitialFocus(field);
        field.setHighlightPos(0);
    }
    private int heightOfPanel() {return group?(teams.isEmpty()?142:200):106;}
    @Override public boolean isPauseScreen() {return false;}
    @Override public void onClose() {minecraft.setScreen(room);}
    @Override public void tick() {
        room.tick();
        if(field!=null) field.tick();
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(field!=null && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) {
            submit("botName",field.getValue());
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    private boolean over(double mx,double my,int x,int y,int width) {
        return mx>=x && mx<x+width && my>=y && my<y+20;
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button==0) for(var action:buttons) if(over(mx,my,action.x,action.y,action.width)) {
            action.run.run();
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    private void button(GuiGraphics g,int mx,int my,int x,int y,int width,Component text,int color,Runnable run) {
        boolean over=over(mx,my,x,y,width);
        boolean primary=color==ACCENT;
        g.fill(x,y,x+width,y+20,primary?(over?WHITE:ACCENT):(over?0xff443d60:0xff283248));
        g.drawCenteredString(font,text,x+width/2,y+6,primary?0x101b28:color);
        buttons.add(new Action(x,y,width,run));
    }

    private void names(GuiGraphics g,int y,List<String> values,int mx,int my) {
        int width=(w-24)/5;
        for(int i=0;i<values.size();i++) {
            int x=left+12+width*(i%5),row=y+19*(i/5);
            var name=values.get(i);
            g.fill(x,row,x+width-2,row+17,0xff202b3d);
            g.drawCenteredString(font,font.plainSubstrByWidth(name,width-6),x+width/2-1,row+5,WHITE);
            if(font.width(name)>width-6 && over(mx,my,x,row,width))
                g.renderTooltip(font,Component.literal(name),mx,my);
        }
    }

    private void pool(GuiGraphics g,int mx,int my) {
        int x=left+12,right=left+w-12,y=top;
        button(g,mx,my,x,y+38,w-89,tr("botRandom"),ACCENT,()->submit("botRandom",""));
        button(g,mx,my,right-59,y+38,59,tr("botReset"),T,()->submit("botReset",""));
        names(g,y+63,BotRoster.RANDOM_NAMES,mx,my);
        g.fill(x,y+107,right,y+108,0xff36445a);
        g.drawString(font,tr("botPro"),x,y+119,teams.isEmpty()?MUTED:WHITE,false);
        String count=teams.isEmpty()?"0":(page+1)+" / "+teams.size();
        g.drawString(font,count,right-font.width(count),y+119,MUTED,false);
        if(teams.isEmpty()) return;
        var team=teams.getCompound(page);
        String name=team.getString("name");
        int end=right-65;
        if(teams.size()>1) {
            button(g,mx,my,x,y+137,21,tr("prev"),WHITE,()->page=Math.floorMod(page-1,teams.size()));
            button(g,mx,my,end-21,y+137,21,tr("next"),WHITE,()->page=(page+1)%teams.size());
        }
        g.drawCenteredString(font,font.plainSubstrByWidth(name,end-x-46),(x+end)/2,y+143,ink);
        button(g,mx,my,right-59,y+137,59,GunEditor.text("save"),ACCENT,()->submit("botPro",name));
        var players=new ArrayList<String>();
        for(int i=0;i<5;i++) players.add(team.getString("p"+i));
        names(g,y+164,players,mx,my);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        room.render(g,-1,-1,partial);
        buttons.clear();
        g.pose().pushPose();
        g.pose().translate(0,0,300);
        g.fill(0,0,width,height,0xa0040811);
        g.fillGradient(left,top,left+w,top+heightOfPanel(),0xff192337,0xff0d1321);
        g.fill(left,top,left+w,top+1,ink);
        if(group) {
            String team=(MatchSeats.attacker(seat)?ReviewStats.Team.A:ReviewStats.Team.B).label();
            g.drawString(font,team,left+12,top+14,ink,false);
            if(room.casual()) g.drawString(font,seat<MatchSeats.PAGE?"01–05":"06–10",left+155,top+14,MUTED,false);
        } else {
            MatchView.seatFace(g,minecraft,data,seat,left+12,top+8,20);
            g.drawString(font,BotRoster.label("",data.getInt("number"+seat)),left+48+font.width(getTitle()),top+14,ink,false);
        }
        g.drawString(font,getTitle(),left+(group?66:40),top+14,WHITE,false);
        button(g,mx,my,left+w-73,top+8,61,tr("spawn_back"),WHITE,this::onClose);
        if(group) pool(g,mx,my);
        else {
            g.fill(left+12,top+37,left+w-12,top+62,0xff0c1220);
            g.fill(left+12,top+61,left+w-12,top+62,field.isFocused()?ACCENT:MUTED);
            button(g,mx,my,left+12,top+74,w-24,GunEditor.text("save"),ACCENT,
                    ()->submit("botName",field.getValue()));
            super.render(g,mx,my,partial);
        }
        g.pose().popPose();
    }
}
