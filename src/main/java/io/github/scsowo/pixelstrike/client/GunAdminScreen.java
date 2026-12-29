package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.ArenaPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import java.util.function.BooleanSupplier;

import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Server-wide gun registrations. This screen never selects or writes a player's slots. */
final class GunAdminScreen extends MenuPage {
    private static final int LEFT=12,RIGHT=W-12,TOP=88,STEP=23,BOTTOM=TOP+GunAdminList.ROWS*STEP;
    private static final int INK=0xff171627,DIM=0xffb1b0ca,LINE=0xff393951,MINT=0xff88e3c6;
    private final GunAdminList list=new GunAdminList();
    private final Map<String,LockerIcon> icons=new HashMap<>();
    private final Button[] rows=new Button[GunAdminList.ROWS];
    final ManagementScreen parent;
    private CompoundTag held;
    private String focus;
    private int highlight;
    private EditBox search;
    private Button add,prev,next,reset,clear;
    private Component tip;

    GunAdminScreen(ManagementScreen parent,CompoundTag n) {
        super(text("inventoryAdmin","库存管理"));
        this.parent=parent;
        accept(n);
    }

    void accept(CompoundTag n) {
        held=n.getCompound("heldGun");
        focus=n.getString("focus");
        highlight=focus.isEmpty()?0:60;
        var guns=new ArrayList<GunAdminList.Gun>();
        for(var value:n.getList("items",Tag.TAG_COMPOUND)) guns.add(GunAdminList.Gun.from((CompoundTag)value));
        list.accept(guns,focus);
        parent.n.putInt("gunCount",list.total());
        if(search!=null) {
            if(!search.getValue().equals(list.query())) search.setValue(list.query());
            update();
        }
    }

    @Override public void onClose() {minecraft.setScreen(parent);}
    @Override public void tick() {
        parent.tick();
        search.tick();
        if(highlight>0) highlight--;
    }

    private void edit(CompoundTag entry,boolean adding) {
        minecraft.setScreen(new GunEditor(this,entry,ArenaPackets.GUN_ADMIN_CODE,adding));
    }
    private void update() {
        add.active=!held.isEmpty();
        clear.visible=!list.query().isEmpty();
        reset.visible=list.filtered();
        prev.active=list.page()>0;
        next.active=list.page()<list.last();
        for(int i=0;i<rows.length;i++) {
            var gun=list.row(i);
            rows[i].visible=gun!=null;
            if(gun!=null) rows[i].setMessage(Component.literal(gun.name()).append("  ").append(GunEditor.text("edit")));
        }
    }
    private void turn(int delta) {
        list.page(list.page()+delta);
        update();
    }
    private void filter(String group,String team) {
        list.filter(group,team,search.getValue());
        update();
    }

    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        add=addRenderableWidget(new Button(368,10,104,20,Component.literal("+ ").append(GunEditor.text("add")),
                b->edit(held,true),s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                g.fill(368,10,472,30,!active?0xff292b40:isHoveredOrFocused()?WHITE:ACCENT);
                center(g,getMessage(),420,16,active?INK:DIM);
            }
        });
        button(478,10,60,ArenaScreen.tr("spawn_back"),this::onClose);

        group(12,42,"");
        group(55,46,"pistols");
        group(102,64,"smgs");
        group(167,46,"rifles");
        team(232,43,"*",ACCENT);
        team(276,26,"T",T);
        team(303,30,"CT",CT);
        team(334,45,"",ACCENT);

        search=addRenderableWidget(new EditBox(font,410,48,105,12,text("gunSearch","搜索枪名或 ID")));
        search.setBordered(false);
        search.setTextColor(WHITE);
        search.setMaxLength(128);
        search.setValue(list.query());
        search.setResponder(value->{
            if(!value.equals(list.query())) filter(list.group(),list.team());
        });
        clear=button(518,42,20,Component.literal("×"),()->search.setValue(""));
        for(int i=0;i<rows.length;i++) {
            int row=i;
            rows[i]=addRenderableWidget(new Button(LEFT,TOP+row*STEP,RIGHT-LEFT,STEP,Component.empty(),
                    b->edit(list.row(row).data(),false),s->s.get()) {
                @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    drawGun(g,list.row(row),getY(),row,isHoveredOrFocused());
                }
            });
        }
        reset=button(125,277,72,text("clearFilters","清空筛选"),()->{
            search.setValue("");
            filter("","*");
        });
        prev=button(425,277,30,Component.literal("<"),()->turn(-1));
        next=button(508,277,30,Component.literal(">"),()->turn(1));
        update();
    }

    private void group(int x,int w,String group) {
        choice(x,w,group.isEmpty()?text("allGroups","全部分类"):category(group),ACCENT,
                ()->list.group().equals(group),()->filter(group,list.team()));
    }
    private void team(int x,int w,String side,int color) {
        choice(x,w,side.equals("*")?text("allTeams","全部阵营"):faction(side),color,
                ()->list.team().equals(side),()->filter(list.group(),side));
    }
    private void choice(int x,int w,Component label,int color,BooleanSupplier selected,Runnable action) {
        addRenderableWidget(new Button(x,42,w,20,label,b->action.run(),s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean on=selected.getAsBoolean(),over=isHoveredOrFocused();
                g.fill(x,42,x+w,62,on?SELECTED:over?0xff32324b:0xff202137);
                if(on) g.fill(x,60,x+w,62,color);
                center(g,label,x+w/2,48,on?color:over?WHITE:DIM);
            }
        });
    }

    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(amount==0 || localX(x)<LEFT || localX(x)>=RIGHT || localY(y)<69 || localY(y)>=BOTTOM) return false;
        turn(amount>0?-1:1);
        return true;
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        double u=localX(x),v=localY(y);
        if(button==0 && u>=391 && u<(clear.visible?518:RIGHT) && v>=42 && v<62) {
            setFocused(search);
            if(!search.mouseClicked(u,v,button)) search.moveCursorToEnd();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(hasControlDown() && key==GLFW.GLFW_KEY_F) {
            setFocused(search);
            search.moveCursorToEnd();
            search.setHighlightPos(0);
            return true;
        }
        if(key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    private static Component category(String group) {return Component.translatable("pixelstrike.shop."+group);}
    private static Component faction(String team) {return team.isEmpty()?GunEditor.text("both"):Component.literal(team);}
    private void center(GuiGraphics g,Component label,int cx,int y,int color) {
        g.drawString(font,label,cx-font.width(label)/2,y,color,false);
    }
    private void number(GuiGraphics g,String label,int right,int y,int color) {
        g.drawString(font,label,right-font.width(label),y,color,false);
    }

    LockerIcon icon(ItemStack stack) {
        String id=stack.getTag()==null?"":stack.getTag().getString("GunId");
        return icons.computeIfAbsent(id,LockerIcon::gun);
    }
    private void drawGun(GuiGraphics g,GunAdminList.Gun gun,int y,int index,boolean hover) {
        boolean saved=highlight>0 && gun.key().equals(focus);
        g.fill(LEFT,y,RIGHT,y+STEP,hover?0xff393953:saved?0xff2f3d46:index%2==0?0xff212239:0xff1d1e32);
        if(hover || saved) g.fill(LEFT,y,LEFT+2,y+STEP,saved?MINT:ACCENT);
        icon(gun.stack()).draw(g,gun.stack(),38,y+11,39,17);
        int baseline=y+7;
        g.drawString(font,MapScreen.shorten(font,gun.name(),120),65,baseline,WHITE,false);
        center(g,category(gun.group()),216,baseline,DIM);
        int color=gun.team().equals("CT")?CT:gun.team().equals("T")?T:DIM;
        g.fill(257,y+4,293,y+18,0x20000000 | (color&0xffffff));
        center(g,faction(gun.team()),275,baseline,color);
        number(g,"$"+gun.data().getInt("price"),353,baseline,MINT);
        number(g,Integer.toString(gun.data().getInt("reserve")),406,baseline,WHITE);
        number(g,"$"+gun.data().getInt("reward"),473,baseline,WHITE);
        center(g,GunEditor.text("edit"),502,baseline,hover?WHITE:ACCENT);
        if(hover) RoomChrome.icon(g,RoomChrome.NEXT,521,y+7,8,WHITE);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        tip=null;
        super.render(g,mx,my,partial);
        if(tip!=null) g.renderTooltip(font,tip,mx,my);
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        RoomChrome.background(g);
        g.fill(0,0,W,36,0xf0101122);
        RoomChrome.icon(g,RoomChrome.BOX,14,13,13,ACCENT);
        g.drawString(font,title,35,15,WHITE,false);
        int divider=45+font.width(title);
        g.fill(divider,13,divider+1,25,LINE);
        g.drawString(font,text("gunCount","%s 款枪械",list.total()),divider+10,15,DIM,false);
        if(!add.active) number(g,GunEditor.text("hold").getString(),358,15,DIM);
        else if(mx>=368 && mx<472 && my>=10 && my<30)
            tip=ItemStack.of(held.getCompound("stack")).getHoverName();
        g.fill(222,46,223,58,LINE);
        g.fill(391,42,RIGHT,62,INK);
        g.renderOutline(391,42,RIGHT-391,20,search.isFocused()?ACCENT:LINE);
        g.renderOutline(397,48,6,6,DIM);
        for(int i=0;i<3;i++) g.fill(402+i,53+i,404+i,54+i,DIM);
        if(!search.isFocused() && list.query().isEmpty())
            g.drawString(font,search.getMessage(),410,48,DIM,false);

        g.fill(LEFT,69,RIGHT,BOTTOM,0xee181a2e);
        g.fill(LEFT,69,RIGHT,TOP,0xff303149);
        RoomChrome.icon(g,RoomChrome.GUN,32,73,11,ACCENT);
        g.drawString(font,text("gunName","枪械名称"),65,75,DIM,false);
        center(g,text("gunGroup","分类"),216,75,DIM);
        center(g,text("gunTeam","阵营"),275,75,DIM);
        number(g,GunEditor.text("price").getString(),353,75,DIM);
        number(g,GunEditor.text("reserve").getString(),406,75,DIM);
        number(g,GunEditor.text("reward").getString(),473,75,DIM);
        if(list.size()==0) center(g,list.filtered()?text("gunNoMatch","没有匹配的枪械"):
                text("gunEmpty","暂无枪械"),W/2,176,DIM);
        if(mx>=LEFT && mx<188 && my>=TOP && my<BOTTOM) {
            var gun=list.row((my-TOP)/STEP);
            if(gun!=null) tip=Component.literal(gun.name()+"  /  "+gun.key());
        }

        int first=list.page()*GunAdminList.ROWS;
        String range=list.size()==0?"0":(first+1)+" – "+Math.min(list.size(),first+GunAdminList.ROWS);
        g.drawString(font,range+"  /  "+list.size(),LEFT+4,283,WHITE,false);
        center(g,Component.literal((list.page()+1)+" / "+(list.last()+1)),481,283,WHITE);
        super.renderPage(g,mx,my,partial);
    }
}
