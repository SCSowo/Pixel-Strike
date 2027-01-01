package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import static io.github.scsowo.pixelstrike.client.BotBoardList.*;
import static io.github.scsowo.pixelstrike.client.EquipmentAdminList.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Two independent transfer lists. Only server acknowledgements change a gun's column. */
final class BotBoardScreen extends MenuPage {
    private static final int[] X={12,142,281,411};
    private static final int WIDTH=127,TOP=86,STEP=29,BOTTOM=TOP+ROWS*STEP;
    private static final int DIM=0xffb1b0ca,GREY=0xff969699,DARK=0xff68686e;
    private static final Component AVAILABLE=Component.translatable("pack.available.title");
    private static final Component SELECTED_TITLE=Component.translatable("pack.selected.title");
    final ManagementScreen parent;
    private final BotBoardList list=new BotBoardList();
    private final Map<String,LockerIcon> icons=new HashMap<>();
    private final Button[][] rows=new Button[X.length][ROWS];
    private final ItemStack shears=new ItemStack(Items.SHEARS),tnt=new ItemStack(Items.TNT);
    private EditBox search;
    private Button clear;
    private Button clickedButton;
    private boolean all;
    private int revision,hovered=-1,dragging=-1;
    private double grab;
    private Component tip;

    BotBoardScreen(ManagementScreen parent,CompoundTag n) {
        super(GunEditor.text("botPool"));
        this.parent=parent;
        accept(n);
    }
    static Component selectAll() {return RoomChrome.text("botSelectAll","全选");}

    void accept(CompoundTag n) {
        all=n.getBoolean("all");
        revision=n.getInt("botRevision");
        var guns=new ArrayList<Gun>();
        for(var tag:n.getList("items",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)tag;
            guns.add(new Gun(Entry.from(row,false),row.getString("team"),
                    row.getBoolean("ctSelected"),row.getBoolean("tSelected")));
        }
        list.accept(guns);
        parent.n.putBoolean("botAll",all);
        parent.n.putInt("botCT",list.columns.get(1).total());
        parent.n.putInt("botT",list.columns.get(3).total());
        if(search!=null) update();
    }

    void poll(CompoundTag n) {
        parent.update(n);
        if(n.getInt("botRevision")!=revision) PersonalScreen.request("botBoard",0,"");
    }
    @Override public void tick() {
        parent.tick();
        search.tick();
    }
    @Override public void onClose() {minecraft.setScreen(parent);}

    private void transfer(Column column,int index) {
        var entry=column.row(index);
        if(!all && entry!=null)
            PersonalScreen.request(column.selected?"botDrop":"botAdd",column.ct?1:0,entry.key());
    }
    private void update() {
        search.active=!all;
        search.setEditable(!all);
        clear.visible=!all && !list.query().isEmpty();
        if(all) {
            dragging=-1;
            if(getFocused()==search) setFocused(null);
        }
        for(int i=0;i<X.length;i++) for(int j=0;j<ROWS;j++) {
            var entry=list.columns.get(i).row(j);
            var button=rows[i][j];
            button.active=!all;
            button.visible=entry!=null;
            if(entry!=null) button.setMessage(Component.literal(entry.name()));
        }
    }
    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        clickedButton=null;
        dragging=-1;
        search=addRenderableWidget(new EditBox(font,185,14,134,12,Component.translatable("gui.recipebook.search_hint")));
        search.setBordered(false);
        search.setTextColor(WHITE);
        search.setMaxLength(128);
        search.setValue(list.query());
        search.setResponder(value->{list.filter(value);update();});
        clear=button(324,8,20,Component.literal("×"),()->search.setValue(""));
        addRenderableWidget(new Button(370,9,94,20,selectAll(),
                b->PersonalScreen.request("botAll",all?0:1,""),s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean over=isHoveredOrFocused();
                g.fill(370,9,464,29,over?0xff454160:all?SELECTED:0xff25273d);
                g.drawString(font,getMessage(),380,15,all?ACCENT:WHITE,false);
                g.fill(433,13,455,25,all?ACCENT:0xff505269);
                int knob=all?445:435;
                g.fill(knob,15,knob+8,23,all?0xff171627:WHITE);
            }
        });
        button(478,9,60,ArenaScreen.tr("spawn_back"),this::onClose);
        for(int i=0;i<X.length;i++) for(int j=0;j<ROWS;j++) {
            int x=X[i],y=TOP+j*STEP,index=j;
            var column=list.columns.get(i);
            rows[i][j]=addRenderableWidget(new Button(x,y,WIDTH,STEP,Component.empty(),
                    b->transfer(column,index),s->s.get()) {
                @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    drawRow(g,x,y,column,column.row(index),active && (isFocused() || (isHovered() && clickedButton!=this)));
                }
            });
        }
        update();
    }

    private int columnAt(double x,double y) {
        if(y>=65 && y<BOTTOM) for(int i=0;i<X.length;i++)
            if(x>=X[i] && x<X[i]+WIDTH) return i;
        return -1;
    }
    private void scroll(int i,int count) {
        var col=list.columns.get(i);
        col.scrollTo(col.offset()+count);
        update();
    }
    @Override public boolean mouseScrolled(double x,double y,double by) {
        int i=columnAt(localX(x),localY(y));
        if(all || by==0 || i<0) return false;
        scroll(i,by>0?-1:1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(!all && hasControlDown() && key==GLFW.GLFW_KEY_F) {
            setFocused(search);
            search.moveCursorToEnd();
            search.setHighlightPos(0);
            return true;
        }
        if(!all && (key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN)) {
            int i=hovered;
            for(int j=0;j<X.length;j++) for(var row:rows[j]) if(row.isFocused()) i=j;
            scroll(i<0?0:i,key==GLFW.GLFW_KEY_PAGE_UP?-ROWS:ROWS);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    private int thumb(Column col) {return Math.max(12,(BOTTOM-TOP)*ROWS/col.size());}
    private int thumbY(Column col) {return TOP+(BOTTOM-TOP-thumb(col))*col.offset()/col.last();}
    @Override public boolean mouseClicked(double x,double y,int button) {
        double u=localX(x),v=localY(y);
        if(!all && button==0) {
            if(u>=164 && u<(clear.visible?324:344) && v>=8 && v<28) {
                setFocused(search);
                if(!search.mouseClicked(u,v,button)) search.moveCursorToEnd();
                return true;
            }
            int i=columnAt(u,v);
            if(i>=0 && v>=TOP && u>=X[i]+WIDTH-5) {
                var col=list.columns.get(i);
                if(col.last()>0) {
                    grab=v-thumbY(col);
                    if(grab>=0 && grab<thumb(col)) dragging=i;
                    else scroll(i,grab<0?-ROWS:ROWS);
                    return true;
                }
            }
        }
        boolean handled=super.mouseClicked(x,y,button);
        if(handled && getFocused() instanceof Button pressed) {
            // Rows are reused after a transfer. Don't leave mouse focus on the replacement gun.
            clickedButton=pressed;
            setFocused(null);
        }
        return handled;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(dragging<0) return super.mouseDragged(x,y,button,dx,dy);
        var col=list.columns.get(dragging);
        if(col.last()>0) {
            col.scrollTo((int)Math.round((localY(y)-TOP-grab)*col.last()/(BOTTOM-TOP-thumb(col))));
            update();
        }
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=-1;
        return super.mouseReleased(x,y,button);
    }

    private void team(GuiGraphics g,int x,boolean ct) {
        int color=all?GREY:ct?CT:T;
        g.fill(x,42,x+257,65,all?0xff313135:ct?0xff243952:0xff483044);
        g.fill(x,42,x+257,44,color);
        int center=x+128;
        g.renderItem(ct?shears:tnt,center-18,46);
        if(all) g.fill(center-18,46,center-2,62,200,0xd1313135);
        g.drawString(font,ct?"CT":"T",center+3,50,color,false);
    }
    private void column(GuiGraphics g,int x,Column col) {
        int color=all?GREY:col.ct?CT:T;
        g.fill(x,65,x+WIDTH,TOP,all?0xff252529:0xff1c1e31);
        g.fill(x,TOP,x+WIDTH,BOTTOM,all?0xff151518:0xeb10111f);
        var label=col.selected?SELECTED_TITLE:AVAILABLE;
        String count=col.size()==col.total()?""+col.total():col.size()+"/"+col.total();
        int end=x+WIDTH-7-font.width(count);
        int left=Math.min(x+(WIDTH-font.width(label))/2,end-4-font.width(label));
        g.drawString(font,label,left,71,all?GREY:WHITE,false);
        g.fill(left,81,left+font.width(label)-1,82,all?DARK:color);
        g.drawString(font,count,end,71,color,false);
        if(col.size()==0) g.drawCenteredString(font,"—",x+WIDTH/2,TOP+38,all?DARK:0xff5f6071);
    }
    private void drawRow(GuiGraphics g,int x,int y,Column col,Entry item,boolean over) {
        int color=col.ct?CT:T;
        int fill=all?0xff252529:over?(col.ct?0xff344d66:0xff5a3b51):
                col.selected?(col.ct?0xff1e2d42:0xff342436):0xff202135;
        g.fill(x,y,x+WIDTH,y+STEP-1,fill);
        if(col.selected || over) g.fill(x,y,x+2,y+STEP-1,all?DARK:color);
        var icon=icons.computeIfAbsent(item.detail(),LockerIcon::gun);
        icon.draw(g,item.stack(),x+23,y+14,36,20);
        String name=MapScreen.shorten(font,item.name(),WIDTH-52);
        g.drawString(font,name,x+45,y+4,all?GREY:WHITE,false);
        g.drawString(font,"$"+item.price(),x+45,y+16,all?DARK:over?WHITE:col.selected?color:DIM,false);
        if(over && !name.equals(item.name())) tip=Component.literal(item.name()+"  /  "+item.detail());
        if(all) {
            g.fill(x+2,y,x+43,y+STEP-1,200,0xb6252529);
        } else {
            g.pose().pushPose();
            g.pose().translate(x+WIDTH-14,y+20,0);
            if(col.selected) g.pose().scale(-1,-1,1);
            RoomChrome.icon(g,RoomChrome.NEXT,-4,-4,8,over?WHITE:col.selected?color:0xff77798f);
            g.pose().popPose();
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        tip=null;
        super.render(g,mx,my,partial);
        if(tip!=null) g.renderTooltip(font,tip,mx,my);
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        if(clickedButton!=null && !clickedButton.isMouseOver(mx,my)) clickedButton=null;
        hovered=columnAt(mx,my);
        RoomChrome.background(g);
        g.fill(0,0,W,36,0xf0101122);
        RoomChrome.icon(g,RoomChrome.GUN,14,13,13,ACCENT);
        g.drawString(font,title,35,15,WHITE,false);
        drawAdminSearch(g,search,164,344);
        team(g,X[0],true);
        team(g,X[2],false);
        for(int i=0;i<X.length;i++) column(g,X[i],list.columns.get(i));
        super.renderPage(g,mx,my,partial);
        for(int i=0;i<X.length;i++) {
            var col=list.columns.get(i);
            if(col.last()==0) continue;
            int edge=X[i]+WIDTH,top=thumbY(col);
            g.fill(edge-3,TOP,edge,BOTTOM,all?0xff19191b:0xff10111f);
            g.fill(edge-3,top,edge,top+thumb(col),all?DARK:dragging==i?WHITE:hovered==i?(col.ct?CT:T):0xff686a82);
        }
    }
}
