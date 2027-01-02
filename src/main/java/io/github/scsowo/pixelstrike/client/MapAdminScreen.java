package io.github.scsowo.pixelstrike.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.MapAdminList.*;
import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import static org.lwjgl.glfw.GLFW.*;

/** Server map directory. Preview and filtering never select a map for other players. */
final class MapAdminScreen extends MenuPage {
    private static final int LIST=190,RIGHT=W-12,TOP=66,STEP=29,BOTTOM=TOP+ROWS*STEP;
    private static final String[] ZONES={"T","CT","A","B"};
    private static final int DIM=0xffb1b0ca,LINE=0xff393951,MINT=0xff88e3c6,AMBER=0xffffcf82;
    final ManagementScreen parent;
    private final MapAdminList list;
    private final MapRadar radar=new MapRadar();
    private final Button[] rows=new Button[ROWS];
    private EditBox search;
    private Button clear,open,test,prev,next;
    private int age,pending=-1;
    private Component tip;

    MapAdminScreen(ManagementScreen parent,MapAdminList list) {
        super(tr("mapSettings"));
        this.parent=parent;
        this.list=list;
    }

    private void activate(int slot) {
        if(pending>=0 || !parent.edit() || parent.n.contains("corner")) return;
        if(slot==parent.slot) parent.enterMap();
        else {
            pending=slot;
            age=0;
            update();
            parent.request("editSlot",Integer.toString(slot));
        }
    }
    void accept(CompoundTag n) {
        var msg=n.getString("msg");
        parent.update(n);
        if(pending>=0 && !msg.equals("poll")) {
            boolean switched=parent.slot==pending && !"refresh".equals(msg);
            pending=-1;
            if(switched) {parent.enterMap();return;}
        }
        list.accept(n);
        update();
    }
    void radar(CompoundTag n) {radar.accept(n,list.readyMaps());}
    @Override public void removed() {radar.clear();}
    @Override public void tick() {
        search.tick();
        if(++age%20==0) parent.request("poll","");
        if(pending>=0 && age>=60) {pending=-1;update();}
        var entry=list.preview();
        if(entry!=null && entry.map()!=null) radar.tick(entry.map());
    }
    @Override public void onClose() {minecraft.setScreen(parent);}

    private String name(Entry e) {
        if(!e.name().isBlank()) return e.name();
        if(e.kind()==Filter.FREE) return text("emptyMap","空位").getString();
        return tr("unnamed").getString();
    }
    private Component label(Filter f) {
        return switch(f) {
            case SAVED -> list.detailed()?text("savedMaps","已建"):text("allItems","全部");
            case READY -> text("readyMap","可用");
            case DRAFT -> text("mapDraft","待完善");
            case FREE -> text("emptyMap","空位");
        };
    }
    private Component status(Entry e) {
        if(e.map()!=null && e.map().getBoolean("defusalOnly")) return Component.literal("CS");
        if(e.map()!=null && e.map().getBoolean("ffaOnly")) return text("ffaOnly","仅 FFA");
        return e.map()!=null?Component.literal("CS / FFA"):label(e.kind());
    }
    private int color(Entry e) {
        return switch(e.kind()) {
            case READY -> MINT;
            case DRAFT -> AMBER;
            default -> DIM;
        };
    }
    private void filter(Filter f) {list.filter(f,search.getValue());update();}
    private void turn(int by) {list.turn(by);update();}
    private void update() {
        clear.visible=!list.query().isEmpty();
        prev.active=list.page()>0;
        next.active=list.page()<list.last();
        test.visible=parent.slot!=0;
        test.active=pending<0;
        for(int i=0;i<ROWS;i++) {
            var e=list.row(i);
            rows[i].visible=e!=null;
            if(e!=null) rows[i].setMessage(Component.literal("#"+e.slot()+"  "+name(e)));
        }
        var e=list.preview();
        open.visible=e!=null;
        open.active=e!=null && pending<0;
        if(e!=null) open.setMessage(e.slot()==parent.slot?text("editMap","编辑地图"):
                e.kind()==Filter.FREE?text("createMap","在此新建"):text("switchMap","切换并编辑"));
    }

    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        button(478,10,60,tr("spawn_back"),this::onClose);
        test=button(394,10,78,tr("test"),()->activate(0));
        int x=LIST;
        for(var f:Filter.values()) {
            if(!list.detailed() && (f==Filter.DRAFT || f==Filter.FREE)) continue;
            int w=f==Filter.DRAFT?46:36;
            addRenderableWidget(new Button(x,42,w,20,label(f),b->filter(f),s->s.get()) {
                @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    boolean on=list.filter()==f;
                    g.fill(getX(),42,getX()+w,62,on?SELECTED:isHoveredOrFocused()?0xff373751:0xff282942);
                    if(on) g.fill(getX(),60,getX()+w,62,ACCENT);
                    center(g,label(f).getString(),getX()+w/2,48,w-3,on?ACCENT:isHoveredOrFocused()?WHITE:DIM);
                }
            });
            x+=2+w;
        }
        search=addRenderableWidget(new EditBox(font,373,48,142,12,text("mapSearch","搜索地图名或编号")));
        search.setBordered(false);
        search.setTextColor(WHITE);
        search.setMaxLength(32);
        search.setValue(list.query());
        search.setResponder(s->filter(list.filter()));
        clear=button(518,42,20,Component.literal("×"),()->search.setValue(""));
        for(int i=0;i<ROWS;i++) {
            int index=i;
            rows[i]=addRenderableWidget(new Button(LIST,TOP+i*STEP,RIGHT-LIST,STEP,Component.empty(),
                    b->{list.select(index);update();},s->s.get()) {
                @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                    drawRow(g,index,isHoveredOrFocused());
                }
            });
        }
        open=action(21,262,148,25,ItemStack.EMPTY,title,ACCENT,()->{
            if(list.preview()!=null) activate(list.preview().slot());
        });
        prev=button(425,277,30,Component.literal("<"),()->turn(-1));
        next=button(508,277,30,Component.literal(">"),()->turn(1));
        update();
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        double u=localX(x),v=localY(y);
        if(button==0 && u>=352 && u<(clear.visible?518:RIGHT) && v>=42 && v<62) {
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
        if(hasControlDown() && key==GLFW_KEY_F) {
            setFocused(search);
            search.moveCursorToEnd();
            search.setHighlightPos(0);
        } else if(key==GLFW_KEY_PAGE_UP || key==GLFW_KEY_PAGE_DOWN) turn(key==GLFW_KEY_PAGE_UP?-1:1);
        else if(key==GLFW_KEY_UP || key==GLFW_KEY_DOWN) {
            list.move(key==GLFW_KEY_UP?-1:1);
            update();
        } else if((key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER) && search.isFocused()) setFocused(null);
        else return super.keyPressed(key,scan,mods);
        return true;
    }

    private void center(GuiGraphics g,String s,int cx,int y,int width,int color) {
        var label=MapScreen.shorten(font,s,width);
        g.drawString(font,label,cx-font.width(label)/2,y,color,false);
    }
    private void drawRow(GuiGraphics g,int i,boolean over) {
        var e=list.row(i);
        int y=TOP+i*STEP;
        boolean selected=e==list.preview();
        g.fill(LIST,y,RIGHT,y+STEP-1,selected?SELECTED:over?0xff33344d:0xff202237);
        if(selected) g.fill(LIST,y,LIST+2,y+STEP-1,ACCENT);
        center(g,"#"+e.slot(),LIST+22,y+10,38,selected?ACCENT:DIM);
        if(e.map()!=null) radar.drawPreview(g,e.map(),LIST+45,y+3,22,true);
        else VanillaIcons.MAP.draw(g,LIST+50,y+8,12,color(e));
        String name=name(e);
        g.drawString(font,MapScreen.shorten(font,name,163),LIST+76,y+10,e.kind()==Filter.FREE?DIM:WHITE,false);
        if(over && font.width(name)>163) tip=Component.literal(name);
        if(e.slot()==parent.slot) center(g,text("currentMap","当前").getString(),450,y+10,37,ACCENT);
        if(e.kind()==Filter.FREE || e.kind()==Filter.SAVED) return;
        int ink=color(e);
        g.fill(477,y+6,529,y+22,0x22000000|(ink&0xffffff));
        center(g,status(e).getString(),503,y+10,48,ink);
    }
    private void preview(GuiGraphics g) {
        var entry=list.preview();
        VanillaIcons.EYE.draw(g,22,52,10,ACCENT);
        g.drawString(font,text("mapPreview","地图预览"),38,53,WHITE,false);
        if(entry==null) return;
        center(g,"#"+entry.slot(),147,53,43,ACCENT);
        if(entry.map()!=null) radar.drawPreview(g,entry.map(),23,71,144,false);
        else {
            g.fillGradient(23,71,167,215,0xff31304b,0xff1e1e32);
            VanillaIcons.MAP.draw(g,81,115,28,color(entry));
            if(entry.kind()==Filter.DRAFT) {
                for(int i=0;i<4;i++) {
                    int x=33+i*32;
                    boolean done=(entry.mask()&(1<<i))!=0;
                    g.fill(x,163,x+28,183,done?0xff32424a:0xff191a2c);
                    center(g,ZONES[i],x+14,169,24,done?MINT:DIM);
                }
            }
        }
        center(g,name(entry),95,224,150,WHITE);
        var detail=switch(entry.kind()) {
            case READY -> status(entry);
            case DRAFT -> (entry.mask()&15)==15?text("checkBounds","检查边界"):
                    text("zoneProgress","区域 %s / 4",Integer.bitCount(entry.mask()&15));
            case FREE -> tr("slot",entry.slot());
            case SAVED -> text("mapSettings","地图设置");
        };
        center(g,detail.getString(),95,240,150,color(entry));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        tip=null;
        super.render(g,mx,my,partial);
        if(tip!=null) g.renderTooltip(font,tip,mx,my);
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        RoomChrome.background(g);
        g.fill(0,0,W,36,0xf0101122);
        VanillaIcons.MAP.draw(g,14,13,13,ACCENT);
        g.drawString(font,title,35,15,WHITE,false);
        int divider=45+font.width(title);
        g.fill(divider,13,divider+1,25,LINE);
        g.drawString(font,text("readyCount","%s / %s 可用",list.ready(),list.capacity()),divider+10,15,DIM,false);
        String active=parent.slot==0?tr("test").getString():"#"+parent.slot+"  "+RoomLobby.mapName(parent.n);
        center(g,active,297,15,173,ACCENT);
        g.fill(12,42,178,297,0xf01a1b30);
        g.fill(12,42,178,44,ACCENT);
        preview(g);
        drawAdminSearch(g,search,352);
        g.fill(LIST,TOP,RIGHT,BOTTOM,0xe518192d);
        if(list.size()==0) center(g,text("noMapMatch","没有匹配的地图").getString(),364,163,325,DIM);
        int first=list.page()*ROWS;
        String range=list.size()==0?"0":(first+1)+" – "+Math.min(list.size(),first+ROWS);
        g.drawString(font,range+"  /  "+list.size(),LIST+4,283,WHITE,false);
        center(g,(list.page()+1)+" / "+(list.last()+1),481,283,50,WHITE);
        super.renderPage(g,mx,my,partial);
    }
}
