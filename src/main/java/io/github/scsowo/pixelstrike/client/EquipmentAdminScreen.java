package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import static io.github.scsowo.pixelstrike.client.EquipmentAdminList.*;
import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Server-wide starting equipment, AI purchase pools and knife designs. */
final class EquipmentAdminScreen extends MenuPage {
    private static final int LEFT=12,PANEL=174,LIST=186,RIGHT=W-12,TOP=70,STEP=29,BOTTOM=TOP+ROWS*STEP;
    private static final int INK=0xff171627,DIM=0xffb1b0ca,LINE=0xff393951,MINT=0xff88e3c6;
    final ManagementScreen parent;
    private final String group;
    private final boolean knives,bots;
    final InventoryAdminTabs inventory;
    private final EquipmentAdminList list;
    private final Map<String,LockerIcon> icons=new HashMap<>();
    private final Button[] rows=new Button[ROWS];
    private int code;
    private boolean automatic,manual,editingEmpty,canAdd,confirming;
    private String adding="";
    private Entry held;
    private Button add,remove,confirm,cancel,prev,next,clear;
    private EditBox search;
    private Component tip;

    EquipmentAdminScreen(ManagementScreen parent,CompoundTag n,InventoryAdminTabs inventory) {
        super(switch(n.getString("group")) {
            case "knives" -> RoomSettings.inventory();
            case "botPool" -> GunEditor.text("botPool");
            default -> RoomSettings.initial();
        });
        this.parent=parent;
        this.inventory=inventory;
        list=inventory==null?new EquipmentAdminList():inventory.knives;
        group=n.getString("group");
        knives="knives".equals(group);
        bots="botPool".equals(group);
        accept(n);
    }

    void accept(CompoundTag n) {
        if(!group.equals(n.getString("group"))) return;
        if(code!=n.getInt("code")) list.filter(list.query(),list.onlyAllowed());
        code=n.getInt("code");
        automatic=n.getBoolean("auto");
        manual=n.getBoolean("manual");
        editingEmpty=confirming=false;
        held=n.contains("heldKnife")?Entry.from(n.getCompound("heldKnife"),true):null;
        canAdd=held!=null && n.getBoolean("canAdd");
        var entries=new ArrayList<Entry>();
        for(var row:n.getList("items",Tag.TAG_COMPOUND)) entries.add(Entry.from((CompoundTag)row,knives));
        // The server also sends a personal "chosen" knife as focus on open and remove.
        list.accept(entries,adding.equals(n.getString("focus"))?adding:"");
        adding="";
        if(search!=null) {
            if(!list.query().equals(search.getValue())) search.setValue(list.query());
            update();
        }
    }

    @Override public void onClose() {
        if(confirming) confirm(false);
        else minecraft.setScreen(parent);
    }
    @Override public void tick() {
        parent.tick();
        search.tick();
    }
    private static Component knife(String key) {return Component.translatable("pixelstrike.knives."+key);}
    private boolean auto() {return automatic && !editingEmpty;}
    private void pool(int target) {
        if(target!=code) PersonalScreen.request(group,target,"");
    }
    private void mode(boolean useAuto) {
        if(auto()==useAuto) return;
        if(useAuto && editingEmpty) editingEmpty=false;
        else if(useAuto) PersonalScreen.request(bots?"botAuto":"startReset",code,"");
        else if(manual) PersonalScreen.request(bots?"botManual":"startManual",code,"");
        else {
            editingEmpty=true;
            if(list.onlyAllowed()) list.filter(list.query(),false);
        }
        update();
    }
    private void choose(int row) {
        var e=list.row(row);
        if(knives) {
            list.select(row);
            confirm(false);
        } else if(auto() && e.allowed()) mode(false);
        else if(bots) PersonalScreen.request(e.allowed()?"botBlock":"botAllow",code,e.key());
        else PersonalScreen.request(e.allowed()?"startBlock":"startAllow",code,e.key());
    }
    private void confirm(boolean value) {
        if(value) parent.openingEquipment="";
        confirming=value;
        update();
    }
    private void filter(boolean onlyAllowed) {
        list.filter(search.getValue(),onlyAllowed);
        confirm(false);
    }
    private void turn(int by) {
        list.turn(by);
        confirm(false);
    }

    private void update() {
        clear.visible=!list.query().isEmpty();
        prev.active=list.page()>0;
        next.active=list.page()<list.last();
        for(int i=0;i<ROWS;i++) {
            var entry=list.row(i);
            rows[i].visible=entry!=null;
            if(entry!=null) rows[i].setMessage(Component.literal(entry.name()));
        }
        if(knives) {
            add.active=canAdd && adding.isEmpty() && !confirming;
            remove.visible=!confirming && list.preview()!=null && !list.preview().standard();
            confirm.visible=cancel.visible=confirming;
        }
    }

    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        button(478,10,60,ArenaScreen.tr("spawn_back"),this::onClose);
        if(knives) {
            inventory.init(this::addRenderableWidget,parent,true);
            add=action(368,10,104,20,ItemStack.EMPTY,
                    Component.literal("+ ").append(knife("add")),ACCENT,()->{
                parent.openingEquipment="";
                adding=held.key();
                update();
                PersonalScreen.knife("knifeAdd",0,adding);
            });
            remove=addRenderableWidget(new Button(28,232,130,20,knife("remove"),b->confirm(true),s->s.get()) {
                @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    g.fill(28,232,158,252,isHoveredOrFocused()?0xff63333f:0xff402735);
                    int x=93-(font.width(getMessage())+15)/2;
                    VanillaIcons.TRASH.draw(g,x,237,10,WARNING);
                    g.drawString(font,getMessage(),x+15,238,WARNING,false);
                }
            });
            confirm=action(96,260,66,20,ItemStack.EMPTY,knife("remove"),WARNING,()->{
                var selected=list.preview();
                if(confirming && selected!=null && !selected.standard())
                    PersonalScreen.knife("knifeRemove",0,selected.key());
                confirm(false);
            });
            cancel=button(24,260,66,CommonComponents.GUI_CANCEL,()->confirm(false));
        } else {
            choice(22,66,69,Component.literal("T"),T,()->code<2,()->pool(code%2));
            choice(95,66,69,Component.literal("CT"),CT,()->code>=2,()->pool(2+code%2));
            choice(22,105,69,GunEditor.text("primary"),ACCENT,()->code%2==0,()->pool(code/2*2));
            choice(95,105,69,GunEditor.text("secondary"),ACCENT,()->code%2==1,()->pool(code/2*2+1));
            choice(22,155,69,GunEditor.text("auto"),ACCENT,this::auto,()->mode(true));
            choice(95,155,69,Component.translatableWithFallback("pixelstrike.pool.manual","手动"),ACCENT,
                    ()->!auto(),()->mode(false));
            choice(LIST,42,53,text("allItems","全部"),ACCENT,()->!list.onlyAllowed(),()->filter(false));
            choice(LIST+55,42,68,text("selectedOnly","仅看已选"),ACCENT,list::onlyAllowed,()->filter(true));
        }
        search=addRenderableWidget(new EditBox(font,367,48,147,12,
                knives?text("knifeSearch","搜索刀具或 ID"):text("gunSearch","搜索枪名或 ID")));
        search.setBordered(false);
        search.setTextColor(WHITE);
        search.setMaxLength(128);
        search.setValue(list.query());
        search.setResponder(value->{if(!value.equals(list.query())) filter(list.onlyAllowed());});
        clear=button(518,42,20,Component.literal("×"),()->search.setValue(""));
        for(int i=0;i<ROWS;i++) {
            int row=i;
            rows[i]=addRenderableWidget(new Button(LIST,TOP+STEP*i,RIGHT-LIST,STEP,Component.empty(),
                    b->choose(row),s->s.get()) {
                @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    drawRow(g,list.row(row),row,isHoveredOrFocused());
                }
            });
        }
        prev=button(425,277,30,Component.literal("<"),()->turn(-1));
        next=button(508,277,30,Component.literal(">"),()->turn(1));
        update();
    }

    private void choice(int x,int y,int w,Component label,int color,BooleanSupplier selected,Runnable action) {
        addRenderableWidget(new Button(x,y,w,20,label,b->action.run(),s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean on=selected.getAsBoolean(),over=isHoveredOrFocused();
                g.fill(x,y,x+w,y+20,on?SELECTED:over?0xff373751:0xff282942);
                if(on) g.fill(x,y+18,x+w,y+20,color);
                center(g,label.getString(),x+w/2,y+6,w-4,on?color:over?WHITE:DIM);
            }
        });
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        double u=localX(x),v=localY(y);
        if(button==0 && u>=346 && u<(clear.visible?518:RIGHT) && v>=42 && v<62) {
            confirm(false);
            setFocused(search);
            if(!search.mouseClicked(u,v,button)) search.moveCursorToEnd();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double by) {
        if(by==0 || localX(x)<LIST || localX(x)>=RIGHT || localY(y)<TOP || localY(y)>=BOTTOM) return false;
        turn(by>0?-1:1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(hasControlDown() && key==GLFW.GLFW_KEY_F) {
            confirm(false);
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

    private void center(GuiGraphics g,String s,int cx,int y,int width,int color) {
        String label=MapScreen.shorten(font,s,width);
        g.drawString(font,label,cx-font.width(label)/2,y,color,false);
    }
    private void right(GuiGraphics g,String label,int x,int y,int color) {
        g.drawString(font,label,x-font.width(label),y,color,false);
    }
    private int labelWidth() {return bots?146:189;}
    private void drawRow(GuiGraphics g,Entry item,int row,boolean over) {
        int y=TOP+row*STEP;
        boolean selected=knives?list.preview()==item:item.allowed() && !auto();
        int color=knives?ACCENT:code<2?T:CT;
        g.fill(LIST,y,RIGHT,y+STEP-1,over?0xff393953:selected?0xff302f49:row%2==0?0xff212239:0xff1d1e32);
        if(selected || over) g.fill(LIST,y,LIST+2,y+STEP-1,selected?color:ACCENT);
        var icon=knives?LockerIcon.ITEM:icons.computeIfAbsent(item.detail(),LockerIcon::gun);
        icon.draw(g,item.stack(),LIST+33,y+14,48,20);
        int left=LIST+66;
        g.drawString(font,MapScreen.shorten(font,item.name(),labelWidth()),left,y+4,selected?color:WHITE,false);
        g.drawString(font,MapScreen.shorten(font,item.detail(),labelWidth()),left,y+16,DIM,false);
        if(bots) right(g,"$"+item.price(),RIGHT-98,y+10,MINT);
        if(knives) {
            if(item.standard()) right(g,text("standardKnife","默认").getString(),RIGHT-26,y+10,DIM);
            if(selected || over) VanillaIcons.NEXT.draw(g,RIGHT-16,y+10,8,selected?color:WHITE);
        } else {
            var state=auto() && item.allowed()?Component.translatableWithFallback("pixelstrike.pool.saved","已保留"):
                    GunEditor.text(selected?"on":"off");
            right(g,state.getString(),RIGHT-42,y+10,selected?color:DIM);
            VanillaIcons.checkbox(g,RIGHT-23,y+14,selected,over);
        }
    }

    private void drawPool(GuiGraphics g) {
        g.drawString(font,text("gunTeam","阵营"),22,51,DIM,false);
        g.drawString(font,text("gunGroup","分类"),22,92,DIM,false);
        g.fill(22,133,164,134,LINE);
        g.drawString(font,bots?text("botMode","选枪方式"):text("startingMode","发放方式"),22,141,DIM,false);
        int color=code<2?T:CT;
        g.fill(22,189,164,190,LINE);
        g.drawString(font,text(auto()?"savedCount":"enabledCount",auto()?"已保留":"已启用"),22,201,WHITE,false);
        right(g,list.count()+" / "+list.total(),163,201,auto()?DIM:color);
        g.fill(22,216,164,219,LINE);
        if(list.count()>0) g.fill(22,216,22+142*list.count()/list.total(),219,auto()?DIM:color);
        Component hint;
        if(editingEmpty) hint=text("selectFirst","请在右侧选择枪械");
        else if(bots) hint=auto()?text("botAutoChoice","AI 按预算自动选枪"):text("botManualChoice","AI 只购买已选枪械");
        else if(!auto()) hint=text("startingChoice","玩家从已选枪械中选择");
        else hint=code%2==0?text("noPrimary","开局不发主武器"):text("autoPistol","使用阵营默认手枪");
        center(g,hint.getString(),93,232,148,DIM);
        if(editingEmpty) center(g,text("startPending","选择后启用手动").getString(),93,248,148,ACCENT);
    }
    private void knives(GuiGraphics g,int mx,int my) {
        if(held==null) right(g,knife("hold").getString(),358,15,DIM);
        else {
            LockerIcon.ITEM.draw(g,held.stack(),223,20,18,18);
            g.drawString(font,MapScreen.shorten(font,held.name(),118),238,15,WHITE,false);
            if(mx>=212 && mx<472 && my>=9 && my<31)
                tip=canAdd?Component.literal(held.name()):text("knifeUnavailable","该刀具已登记或刀具库已满");
        }
        VanillaIcons.EYE.draw(g,23,51,10,ACCENT);
        g.drawString(font,text("knifePreview","刀具预览"),39,52,WHITE,false);
        g.drawString(font,text("knifeShared","T / CT 共用"),LIST+4,48,DIM,false);
        var item=list.preview();
        if(item==null) return;
        g.fillGradient(20,70,166,166,0xff34334f,0xff202039);
        LockerIcon.ITEM.draw(g,item.stack(),93,117,94,78);
        center(g,item.name(),93,175,146,WHITE);
        String detail=item.detail();
        int variant=detail.indexOf("  ");
        center(g,variant<0?detail:detail.substring(0,variant),93,190,146,DIM);
        if(variant>=0) center(g,detail.substring(variant+(detail.startsWith("  /  ",variant)?5:2)),93,203,146,ACCENT);
        if(mx>=20 && mx<166 && my>=70 && my<214) tip=Component.literal(item.name()+"  /  "+detail);
        g.fill(23,220,163,221,LINE);
        if(item.standard()) center(g,text("knifeProtected","默认刀具始终保留").getString(),93,238,146,DIM);
        else if(confirming) center(g,text("knifeRemoveAll","从全服刀具库移除？").getString(),93,234,146,WARNING);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        tip=null;
        super.render(g,mx,my,partial);
        if(tip!=null) g.renderTooltip(font,tip,mx,my);
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        RoomChrome.background(g);
        g.fill(0,0,W,36,0xf0101122);
        if(knives) inventory.heading(g);
        else {
            (bots?VanillaIcons.GUN:VanillaIcons.FLAG).draw(g,14,13,13,ACCENT);
            g.drawString(font,title,35,15,WHITE,false);
            int divider=45+font.width(title);
            g.fill(divider,13,divider+1,25,LINE);
            g.drawString(font,text("gunCount","%s 款枪械",list.total()),divider+10,15,DIM,false);
        }
        g.fill(LEFT,42,PANEL,297,0xf01a1b30);
        g.fill(LEFT,42,PANEL,44,knives?ACCENT:code<2?T:CT);
        if(knives) knives(g,mx,my);
        else drawPool(g);
        drawAdminSearch(g,search,346);

        g.fill(LIST,TOP,RIGHT,BOTTOM,0xe518192d);
        if(list.size()==0) {
            var message=list.total()==0?text("equipmentEmpty","当前没有可用装备"):text("equipmentNoMatch","没有匹配的装备");
            center(g,message.getString(),(LIST+RIGHT)/2,166,330,DIM);
        }
        if(mx>=LIST+62 && mx<LIST+66+labelWidth() && my>=TOP && my<BOTTOM) {
            var item=list.row((my-TOP)/STEP);
            if(item!=null && (font.width(item.name())>labelWidth() || font.width(item.detail())>labelWidth()))
                tip=Component.literal(item.name()+"  /  "+item.detail());
        }
        int start=list.page()*ROWS;
        String range=list.size()==0?"0":(start+1)+" – "+Math.min(list.size(),start+ROWS);
        g.drawString(font,range+"  /  "+list.size(),LIST+4,283,WHITE,false);
        center(g,(list.page()+1)+" / "+(list.last()+1),481,283,50,WHITE);
        super.renderPage(g,mx,my,partial);
    }
}
