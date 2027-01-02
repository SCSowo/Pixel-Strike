package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.MatchSeats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import static io.github.scsowo.pixelstrike.client.ArenaScreen.tr;
import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.RoomMaps.Grid.*;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;
import static org.lwjgl.glfw.GLFW.*;

/** The room stays visible underneath. Stage the preset and map together until the host confirms. */
final class MapScreen extends MenuPage {
    private static final int EDGE=300,MODE_END=405,FIELD_TOP=54,FIELD_BOTTOM=77;
    private static final int FIELD=59,FOOT=H-35,INK=0xffc1bfd4,PANEL=0xff292c40,HOVER=0xff464261;
    private final MapRadar radar=new MapRadar();
    private final EditBox[] limit=new EditBox[2];
    final ArenaScreen parent;
    private CompoundTag menu;
    private ListTag maps;
    private RoomMaps.Grid grid;
    private int age,focus,picked,scroll,pendingUntil,minutes,kills;
    private boolean keyboard,drawn,dropdown;

    MapScreen(CompoundTag menu,ArenaScreen parent) {
        super(tr("maps"));
        this.parent=parent;
        refresh(menu);
    }

    private String draft="";
    private ListTag presets=new ListTag();
    private int optionCount() {return hosting()?presets.size():menu.getBoolean("roomActions")?3:2;}
    private String optionId(int i) {
        return hosting()?presets.getCompound(i).getString("id"):i==2?"ffa":i==1?"casual":"competitive";
    }
    private String selectedId() {return hosting()?draft:"ffa".equals(menu.getString("preset"))?"ffa":casual()?"casual":"competitive";}
    private int capacity(int side) {
        if(hosting()) for(int i=0;i<presets.size();i++)
            if(optionId(i).equals(draft)) return presets.getCompound(i).getInt(side==0?"t":"ct");
        return parent.limit(side);
    }
    private boolean hosting() {return menu.getBoolean("canStart");}
    private boolean editable() {
        return !hosting() && !RoomPage.locked(menu) && (menu.getBoolean("roomOwner")
                || parent.edit() && menu.getInt("nt")+menu.getInt("nc")==0);
    }
    private boolean limitsEditable() {
        return editable() && RoomPage.defusal(menu) && RoomPage.canSetLimits(menu)
                && menu.getInt("nt")+menu.getInt("nc")==0;
    }
    private int selection() {
        return menu.getBoolean("roomActions")?menu.getInt("matchMap"):menu.getInt("slot");
    }
    private boolean switching() {return age<pendingUntil;}
    private boolean casual() {return menu.contains("casual")?menu.getBoolean("casual"):menu.getInt("teamSize")==MatchSeats.CASUAL;}
    private int slot(int index) {return maps.getCompound(index).getInt("slot");}

    boolean refresh(CompoundTag next) {
        if(!next.contains("maps",Tag.TAG_LIST) || next.getBoolean("op")!=(parent instanceof ManagementScreen)
                || (menu!=null && !menu.getBoolean("active") && next.getBoolean("active") && ShopScreen.enrolled())) return false;
        if(menu!=null && (menu.getInt("roomId")!=next.getInt("roomId")
                || hosting() && !next.getBoolean("canStart"))) return false;
        boolean changed=menu==null || next.getInt("slot")!=menu.getInt("slot")
                || next.getInt("matchMap")!=menu.getInt("matchMap") || !next.getString("preset").equals(menu.getString("preset"));
        if(!next.getBoolean("canStart")) {
            minutes=next.getInt("ffaMinutes");
            kills=next.getInt("ffaLimit");
        }
        if(next.getBoolean("canStart")) {
            presets=next.getList("presets",Tag.TAG_COMPOUND);
            if(menu==null || !hosting()) {
                draft=next.getString("preset");
                minutes=next.getInt("ffaMinutes");
                kills=next.getInt("ffaLimit");
            }
            String mode=RoomMaps.preset(presets,next.getList("maps",Tag.TAG_COMPOUND),draft);
            // An empty FFA pool must not silently turn the pending match into defusal.
            if("ffa".equals(draft) && "ffa".equals(next.getString("preset"))
                    && presets.stream().anyMatch(t->t instanceof CompoundTag row && "ffa".equals(row.getString("id"))
                    && row.getBoolean("enabled"))) mode=draft;
            if(menu!=null && hosting() && !mode.equals(draft)) {
                // A poll changed the available modes. Don't start a different mode on a stale click.
                picked=0;
                changed=true;
            }
            draft=mode;
        }
        if(switching() && (changed || "refresh".equals(next.getString("msg"))))
            pendingUntil=0;
        boolean controls=menu!=null && limitsEditable();
        if(menu!=null) parent.update(next);
        menu=next;
        if(!editable() && !hosting()) dropdown=false;
        rebuildMaps(changed);
        if(controls!=limitsEditable() && minecraft!=null) rebuildWidgets();
        syncLimits();
        return true;
    }

    private void rebuildMaps(boolean changed) {
        var rows=RoomMaps.visible(menu.getList("maps",Tag.TAG_COMPOUND),selectedId());
        var layout=new RoomMaps.Grid(rows.size(),editable() || hosting()?110:81,hosting()?FOOT-8:H-12);
        if(changed || !rows.equals(maps) || !layout.equals(grid)) {
            boolean first=maps==null;
            maps=rows;
            grid=layout;
            drawn=false;
            keyboard=false;
            focus=RoomMaps.index(rows,menu,editable()?selection():picked);
            int candidate=maps.isEmpty()?0:slot(focus);
            // The fallback is a preview only if the host's choice has disappeared.
            picked=first || !hosting() || picked==candidate?candidate:0;
            scroll=grid.reveal(focus,scroll);
        }
    }

    @Override protected void init() {
        for(int side=0;side<2;side++) {
            limit[side]=null;
            if(!limitsEditable()) continue;
            final int team=side;
            var field=addRenderableWidget(new EditBox(font,fieldX(side)+22,FIELD_TOP+8,20,11,tr("capacity")));
            field.setMaxLength(2);
            field.setBordered(false);
            field.setFilter(s->s.matches("[0-9]*"));
            field.setTextColor(WHITE);
            field.setValue(Integer.toString(parent.limit(team)));
            field.setResponder(s->{
                if(switching() || !field.isFocused() || !valid(team,s)) return;
                parent.request("teamLimit",(team==0?"t:":"ct:")+s);
            });
            limit[team]=field;
        }
    }

    private int fieldX(int side) {return RIGHT-FIELD-(1-side)*(FIELD+5);}
    private int min(int side) {return Math.max(1,menu.getInt(side==0?"nt":"nc"));}
    private boolean valid(int side,String value) {
        return !value.isEmpty() && value.charAt(0)!='0' && Integer.parseInt(value)>=min(side)
                && Integer.parseInt(value)<=MatchSeats.CASUAL;
    }
    private void syncLimits() {
        for(int side=0;side<2;side++) {
            EditBox field=limit[side];
            if(field==null || field.isFocused()) continue;
            String value=Integer.toString(capacity(side));
            if(!field.getValue().equals(value)) field.setValue(value);
        }
    }
    private void editLimit(int side,int delta) {
        var field=limit[side];
        setFocused(field);
        if(delta!=0) {
            int current=valid(side,field.getValue())?Integer.parseInt(field.getValue()):parent.limit(side);
            int value=Math.max(min(side),Math.min(MatchSeats.CASUAL,current+delta));
            if(value!=current) field.setValue(Integer.toString(value));
        }
        field.setCursorPosition(field.getValue().length());
        field.setHighlightPos(0);
    }

    @Override public void tick() {
        if(!maps.isEmpty()) radar.tick(maps.getCompound(focus));
        for(var field:limit) if(field!=null) field.tick();
        if(++age%20==0) parent.request("poll","");
    }

    @Override public void onClose() {
        if(dropdown) {dropdown=false;return;}
        ArenaScreen.returnFromMap(menu,parent);
    }
    void accept(CompoundTag data) {radar.accept(data,maps);}
    @Override public void removed() {radar.clear();}

    private void choose(int index) {
        focus=index;
        picked=slot(index);
        if(editable() && picked!=selection()) {
            if(menu.getBoolean("roomActions")) {
                PersonalScreen.request("roomMap",menu.getInt("roomId"),Integer.toString(picked));
                return;
            }
            pendingUntil=age+40;
            parent.request("selectMap",Integer.toString(picked));
        }
    }
    private boolean permitted(int i) {
        if(hosting()) return RoomMaps.permitted(presets.getCompound(i),menu.getList("maps",Tag.TAG_COMPOUND));
        return menu.contains("casual") || i==1 || Math.max(min(0),min(1))<=MatchSeats.COMPETITIVE;
    }
    private void mode(int i) {
        dropdown=false;
        if(i<0 || i>=optionCount() || !permitted(i)) return;
        if(hosting()) {
            draft=optionId(i);
            rebuildMaps(true);
            return;
        }
        if(menu.getBoolean("roomActions")) {
            if(!selectedId().equals(optionId(i))) PersonalScreen.request("roomPreset",menu.getInt("roomId"),optionId(i));
            return;
        }
        boolean next=i==1;
        if(next==casual()) return;
        if(menu.contains("casual")) parent.request("mode",next?"casual":"competitive");
        else parent.request("teamSize",next?"10":"5");
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return false;
        int x=(int)Math.floor(localX(mx)),y=(int)Math.floor(localY(my));
        if(x<EDGE || (x>=RIGHT-42 && x<RIGHT && y>=8 && y<29)) {
            dropdown=false;
            onClose();
            return true;
        }
        if(switching()) return true;
        if(dropdown) {
            if(x>=LEFT && x<MODE_END && y>=FIELD_BOTTOM && y<FIELD_BOTTOM+20*optionCount()) mode((y-FIELD_BOTTOM)/20);
            dropdown=false;
            return true;
        }
        if((hosting() || editable()) && y>=FIELD_TOP && y<FIELD_BOTTOM) {
            if(x>=LEFT && x<MODE_END) {setFocused(null);syncLimits();dropdown=true;return true;}
            for(int side=0;side<2;side++) {
                int offset=x-fieldX(side);
                if(offset<0 || offset>=FIELD) continue;
                if(hosting() && "ffa".equals(draft)) {
                    int delta=offset<FIELD/2?-1:1;
                    if(side==0) minutes=Math.max(1,Math.min(30,minutes+delta));
                    else kills=Math.max(1,Math.min(200,kills+delta*(hasShiftDown()?10:1)));
                    return true;
                }
                if(limit[side]==null) continue;
                editLimit(side,offset>=FIELD-16?(y<FIELD_TOP+12?1:-1):0);
                return true;
            }
        }
        setFocused(null);
        syncLimits();
        if(!drawn) return true;
        int index=grid.at(x,y,scroll);
        if(index>=0) choose(index);
        else if(hosting() && !draft.isEmpty() && picked>0 && x>=LEFT && x<RIGHT && y>=FOOT && y<H-10) {
            pendingUntil=age+40;
            PersonalScreen.request("hostStart",picked,menu.getInt("roomId")+":"+draft
                    +("ffa".equals(draft)?":"+minutes+":"+kills:""));
        }
        return true;
    }

    @Override public void mouseMoved(double mx,double my) {keyboard=false;}
    @Override public boolean mouseScrolled(double x,double y,double amount) {
        int mx=(int)localX(x),my=(int)localY(y);
        if(amount==0 || dropdown || switching()) return false;
        int step=amount>0?-1:1;
        if(my>=FIELD_TOP && my<FIELD_BOTTOM) for(int side=0;side<2;side++) {
            if(limit[side]!=null && mx>=fieldX(side) && mx<fieldX(side)+FIELD) {
                editLimit(side,-step);
                return true;
            }
        }
        if(mx<EDGE || mx>=W || my<grid.top() || my>=grid.bottom() || grid.maxScroll()==0) return false;
        scroll=Math.max(0,Math.min(grid.maxScroll(),scroll+step));
        focus=grid.visibleFocus(focus,scroll);
        keyboard=false;
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(switching() && key!=GLFW_KEY_ESCAPE) return true;
        boolean enter=key==GLFW_KEY_ENTER || key==GLFW_KEY_KP_ENTER;
        if(dropdown) {
            if(key==GLFW_KEY_UP || key==GLFW_KEY_DOWN) {
                for(int i=0;i<optionCount();i++) if(optionId(i).equals(selectedId())) {
                    mode(Math.floorMod(i+(key==GLFW_KEY_DOWN?1:-1),optionCount()));
                    break;
                }
            }
            else if(enter || key==GLFW_KEY_ESCAPE) dropdown=false;
            return true;
        }
        for(int side=0;side<2;side++) if(limit[side]!=null && limit[side].isFocused()) {
            if(key==GLFW_KEY_UP || key==GLFW_KEY_DOWN) {editLimit(side,key==GLFW_KEY_UP?1:-1);return true;}
            if(enter) {setFocused(null);syncLimits();return true;}
            return super.keyPressed(key,scan,mods);
        }
        if(!maps.isEmpty() && drawn) {
            if(key==GLFW_KEY_HOME || key==GLFW_KEY_END || key==GLFW_KEY_PAGE_UP || key==GLFW_KEY_PAGE_DOWN) {
                keyboard=true;
                if(key==GLFW_KEY_HOME || key==GLFW_KEY_END) {
                    focus=key==GLFW_KEY_HOME?0:maps.size()-1;
                    scroll=grid.reveal(focus,scroll);
                } else {
                    int step=(key==GLFW_KEY_PAGE_UP?-1:1)*grid.visibleRows();
                    scroll=Math.max(0,Math.min(grid.maxScroll(),scroll+step));
                    focus=grid.visibleFocus(focus+step*grid.columns(),scroll);
                }
                return true;
            }
            int delta=switch(key) {
                case GLFW_KEY_LEFT -> -1;
                case GLFW_KEY_RIGHT -> 1;
                case GLFW_KEY_UP -> -grid.columns();
                case GLFW_KEY_DOWN -> grid.columns();
                default -> 0;
            };
            if(delta!=0) {
                keyboard=true;
                focus=Math.floorMod(focus+delta,maps.size());
                scroll=grid.reveal(focus,scroll);
                return true;
            }
            if(enter) {choose(focus);return true;}
        }
        return super.keyPressed(key,scan,mods);
    }

    static String shorten(net.minecraft.client.gui.Font font,String name,int width) {
        return font.width(name)<=width?name:font.plainSubstrByWidth(name,Math.max(0,width-font.width("...")))+"...";
    }
    private String name(CompoundTag row) {
        String name=row.getString("name");
        return name.isBlank()?tr("slot",row.getInt("slot")).getString():name;
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        parent.renderPage(g,-1,-1,partial);
        g.pose().pushPose();
        g.pose().translate(0,0,160);
        g.fill(0,0,EDGE,H,0xb8020313);
        g.fill(EDGE,0,W,H,0xff1a1b29);
        g.fill(EDGE,0,EDGE+1,H,0xff9886d5);
        g.drawString(font,editable() || hosting()?text("matchSettings","对局设置"):text("matchInfo","对局信息"),LEFT,14,WHITE,false);
        boolean close=mx>=RIGHT-42 && mx<RIGHT && my>=8 && my<29;
        g.fill(RIGHT-42,8,RIGHT,29,close?HOVER:PANEL);
        g.drawCenteredString(font,"× Esc",RIGHT-21,14,close?WHITE:INK);
        g.fill(EDGE+1,36,W,37,0xff313146);
        if(editable() || hosting()) drawRules(g,mx,my,partial);
        else {
            g.drawString(font,tr(selectedId()),LEFT,48,ACCENT,false);
            String sizes="ffa".equals(selectedId())?menu.getInt("ffaMinutes")+":00  /  "+menu.getInt("ffaLimit")
                    :parent.limit(0)+" v "+parent.limit(1);
            g.drawString(font,sizes,RIGHT-font.width(sizes),48,ACCENT,false);
        }
        g.drawString(font,tr("maps"),LEFT,grid.top()-15,INK,false);
        var count=grid.maxScroll()==0?text("mapCount","共 %s 张",maps.size()):
                Component.literal((grid.first(scroll)+1)+" – "+grid.end(scroll)+"  /  "+maps.size());
        g.drawString(font,count,RIGHT-font.width(count),grid.top()-15,INK,false);
        int hover=dropdown || switching()?-1:grid.at(mx,my,scroll);
        if(!keyboard && hover>=0) focus=hover;
        if(maps.isEmpty()) {
            VanillaIcons.MAP.draw(g,LEFT+104,161,18,0xff706d8a);
            g.drawCenteredString(font,tr("noMaps"),(LEFT+RIGHT)/2,189,INK);
        } else {
            for(int index=grid.first(scroll);index<grid.end(scroll);index++) tile(g,index,index==(keyboard?focus:hover));
            if(grid.maxScroll()>0) {
                int track=grid.bottom()-grid.top();
                int y=grid.top()+track*scroll/grid.rows();
                g.fill(RIGHT+4,grid.top(),RIGHT+6,grid.bottom(),PANEL);
                g.fill(RIGHT+4,y,RIGHT+6,y+Math.max(5,track*grid.visibleRows()/grid.rows()),ACCENT);
            }
            if(hosting()) drawStart(g,mx,my);
            if(hover>=0 || keyboard || !editable()) preview(g,maps.getCompound(focus));
        }
        if(switching()) g.fill(LEFT,FIELD_TOP,RIGHT,H-10,0x60131425);
        if(dropdown) {
            for(int i=0;i<optionCount();i++) {
                int y=FIELD_BOTTOM+i*20;
                boolean over=mx>=LEFT && mx<MODE_END && my>=y && my<y+20;
                g.fill(LEFT,y,MODE_END,y+20,over?HOVER:PANEL);
                g.drawString(font,tr(optionId(i)),LEFT+6,y+6,
                        !permitted(i)?MUTED:optionId(i).equals(selectedId())?ACCENT:WHITE,false);
            }
        }
        g.pose().popPose();
        drawn=true;
    }

    private void drawRules(GuiGraphics g,int mx,int my,float partial) {
        g.drawString(font,text("mode","对局模式"),LEFT,42,INK,false);
        boolean ffa="ffa".equals(selectedId());
        if(ffa) {
            g.drawString(font,"mm:ss",fieldX(0),42,INK,false);
            g.drawString(font,Component.translatable("pixelstrike.tab.kills"),fieldX(1),42,INK,false);
        } else g.drawString(font,tr("capacity"),fieldX(0),42,INK,false);
        boolean over=my>=FIELD_TOP && my<FIELD_BOTTOM;
        g.fill(LEFT,FIELD_TOP,MODE_END,FIELD_BOTTOM,dropdown || over && mx>=LEFT && mx<MODE_END?HOVER:PANEL);
        String mode=selectedId();
        g.drawString(font,shorten(font,tr(mode.isEmpty()?"noMaps":mode).getString(),MODE_END-LEFT-20),LEFT+6,62,WHITE,false);
        VanillaIcons.DOWN.draw(g,MODE_END-14,61,9,ACCENT);
        for(int side=0;side<2;side++) {
            int x=fieldX(side);
            if(ffa) {
                g.fill(x,FIELD_TOP,x+FIELD,FIELD_BOTTOM,over && mx>=x && mx<x+FIELD?HOVER:PANEL);
                if(hosting()) g.drawString(font,"−",x+3,62,ACCENT,false);
                g.drawCenteredString(font,side==0?minutes+":00":Integer.toString(kills),x+FIELD/2,62,WHITE);
                if(hosting()) g.drawString(font,"+",x+FIELD-9,62,ACCENT,false);
                continue;
            }
            var field=limit[side];
            boolean active=field!=null && field.isFocused();
            boolean invalid=active && !valid(side,field.getValue());
            g.fill(x,FIELD_TOP,x+FIELD,FIELD_BOTTOM,active?0xff33354e:PANEL);
            g.drawString(font,side==0?"A":"B",x+7,62,side==0?T:CT,false);
            if(field==null) {
                g.drawString(font,Integer.toString(capacity(side)),x+22,62,WHITE,false);
                continue;
            }
            if(active) g.renderOutline(x,FIELD_TOP,FIELD,FIELD_BOTTOM-FIELD_TOP,invalid?WARNING:ACCENT);
            if(invalid) g.drawString(font,min(side)+" – "+MatchSeats.CASUAL,x+3,81,WARNING,false);
            int cx=x+FIELD-8;
            for(int d:new int[]{-1,1}) {
                int cy=65+5*d;
                boolean arrow=over && mx>=cx-8 && mx<cx+8 && (my<66)==(d<0);
                VanillaIcons.sort(g,cx,cy,d<0,arrow?WHITE:INK);
            }
        }
        super.renderPage(g,mx,my,partial);
    }

    private void drawStart(GuiGraphics g,int mx,int my) {
        if(picked==0) {
            g.fill(LEFT,FOOT,RIGHT,H-10,PANEL);
            g.drawCenteredString(font,text("chooseMap","请选择地图"),(LEFT+RIGHT)/2,FOOT+8,INK);
            return;
        }
        boolean over=mx>=LEFT && mx<RIGHT && my>=FOOT && my<H-10;
        g.fill(LEFT,FOOT,RIGHT,H-10,over?WHITE:ACCENT);
        String chosen=name(maps.getCompound(RoomMaps.index(maps,menu,picked)));
        String label=tr("start").getString()+" · "+chosen;
        g.drawCenteredString(font,shorten(font,label,RIGHT-LEFT-14),(LEFT+RIGHT)/2,FOOT+8,0xff211c33);
    }

    private void tile(GuiGraphics g,int index,boolean over) {
        int x=grid.left(index),y=grid.y(index,scroll),w=grid.width(),h=grid.height();
        var row=maps.getCompound(index);
        int id=slot(index);
        boolean chosen=id==(editable() && !switching()?selection():picked);
        g.fill(x,y,x+w,y+h,over?HOVER:chosen?0xff3c345c:PANEL);
        if(chosen || over) g.renderOutline(x,y,w,h,chosen?ACCENT:INK);
        g.fill(x+4,y+4,x+w-4,y+h-16,0xff11121e);
        int size=Math.min(w-8,h-20);
        radar.drawPreview(g,row,x+(w-size)/2,y+4+(h-20-size)/2,size,true);
        g.drawCenteredString(font,shorten(font,name(row),w-5),x+w/2,y+h-12,chosen?WHITE:INK);
        if(chosen) {
            int end=x+w;
            g.fill(end-13,y,end,y+12,0xff12182e);
            VanillaIcons.check(g,end-11,y+2);
        }
    }

    private void preview(GuiGraphics g,CompoundTag row) {
        g.fill(35,24,265,282,0xff1a1b29);
        g.fill(35,24,265,51,0xff292c40);
        g.drawString(font,"#"+row.getInt("slot"),45,34,ACCENT,false);
        g.drawString(font,shorten(font,name(row),183),73,34,WHITE,false);
        radar.drawPreview(g,row,42,58,216,false);
    }
}
