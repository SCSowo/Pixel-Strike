package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class PersonalScreen extends Screen {
    private static final int W=540,H=296,BLUE=UiStyle.CT,PINK=UiStyle.T,PRICE=0xff72ead1,
            TEXT=UiStyle.WHITE,DIM=UiStyle.MUTED;
    private final CompoundTag data;
    private final GameHistoryPanel history;
    private final LockerPanel locker;
    private final boolean knifeAdmin;
    final Screen parent;
    private int selected,page;
    private boolean editingEmptyPool;
    private String pendingRemoval,itemTip;
    private double u,v;
    private Runnable click;
    private static final String[] GROUP={"pistols","smgs","rifles"};

    private static boolean standalone(Screen parent) {
        return parent instanceof ManagementScreen admin && admin.page==RoomPage.ADMIN && admin.edit() && admin.n.getBoolean("gunAdmin");
    }
    private static Component heading(CompoundTag data,Screen parent) {
        String group=data.getString("group");
        if("botPool".equals(group)) return GunEditor.text("botPool");
        if(standalone(parent)) {
            if("knives".equals(group)) return RoomSettings.knives();
            if("startPool".equals(group)) return RoomSettings.initial();
        }
        return Component.translatable("pixelstrike.menu."+("records".equals(data.getString("msg"))?"review":"loadout"));
    }
    PersonalScreen(CompoundTag data) {this(data,null);}
    PersonalScreen(CompoundTag data,Screen parent) {
        super(heading(data,parent));
        this.data=data;
        this.parent=parent;
        history="records".equals(data.getString("msg"))?new GameHistoryPanel(data,this):null;
        locker="roomStock".equals(data.getString("group"))?new LockerPanel(data):null;
        knifeAdmin=standalone(parent) && "knives".equals(data.getString("group"));
        selected=data.getInt("code")%10;
        if(!focus().isEmpty()) {
            int pending=0;
            for(var row:data.getList("items",Tag.TAG_COMPOUND)) {
                var entry=(CompoundTag)row;
                if(entry.getString("key").equals(focus())) {
                    if(botPool() || knifeAdmin) page=pending/15;
                    else if(entry.getInt("slot")<0) page=pending/10;
                    else selected=entry.getInt("slot");
                    break;
                }
                if(botPool() || knifeAdmin || entry.getInt("slot")<0) pending++;
            }
        }
    }
    private String focus() {
        String key=data.getString("focus");
        // A knife list normally focuses the player's equipped item. Only jump to newly added designs here.
        return knifeAdmin && key.equals(data.getString("chosen"))?"":key;
    }
    static void stock() {request("roomStock",0,"");}
    boolean accept(CompoundTag n) {
        if(history!=null) return history.accept(n);
        if(locker==null || !"roomStock".equals(n.getString("group"))) return false;
        locker.accept(n);
        return true;
    }
    void roomUpdate(CompoundTag n) {
        if(locker!=null) locker.music(n);
    }
    static void load(int code,String key) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("loadout",code,key));
    }
    static void request(String action,int code,String key) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,code,key));
    }
    private boolean botPool() {return starter() || "botPool".equals(data.getString("group"));}
    private boolean starter() {return data.getString("group").startsWith("start");}
    private boolean managing() {return parent instanceof ManagementScreen admin && admin.page==RoomPage.ADMIN && admin.edit();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        if(history!=null && history.back() || locker!=null && locker.back()) return;
        if(parent!=null) {minecraft.setScreen(parent);return;}
        super.onClose();
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("open",0,""));
    }
    @Override public void tick(){
        if(ShopScreen.enrolled()) minecraft.setScreen(null);
        else if(parent instanceof ArenaScreen room) room.tick();
    }
    private double localX(double x) {return (x-width*.5)/MenuPage.scale(width,height)+MenuPage.W*.5;}
    private double localY(double y) {return (y-height*.5)/MenuPage.scale(width,height)+MenuPage.H*.5;}
    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(locker!=null) return locker.scroll(localX(x),localY(y),amount);
        if(history!=null) return history.scroll(localX(x),localY(y),amount);
        if((botPool() || knifeAdmin) && amount!=0) {
            int last=Math.max(0,(data.getList("items",Tag.TAG_COMPOUND).size()-1)/15);
            page=Math.max(0,Math.min(last,page+(amount<0?1:-1)));
            pendingRemoval=null;
            click=null;
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(history!=null || locker!=null) {
            double rx=localX(x),ry=localY(y);
            if(button==0 && parent instanceof ArenaScreen room && !(history!=null && history.detail())) {
                int tab=RoomChrome.hit(rx,ry,false,true);
                if(tab>=0) {
                    if(tab==0) minecraft.setScreen(room);
                    else if(tab==3) ArenaScreen.preferences(room,locker!=null?1:2);
                    else if(tab!=(locker!=null?1:2)) room.navigate(tab);
                    return true;
                }
            }
            return locker!=null?locker.click(rx,ry,button):history.click(rx,ry,button);
        }
        if(button!=0 || click==null) {pendingRemoval=null;return false;}
        var run=click;
        click=null;
        pendingRemoval=null;
        run.run();
        return true;
    }
    private void label(GuiGraphics g,String str,int x,int y,int width,int color) {
        g.drawString(font,font.plainSubstrByWidth(str,width),x,y,color,false);
    }
    private void box(GuiGraphics g,int x,int y,int w,int h,boolean active,int color,Runnable run) {
        boolean hover=u>=x && u<x+w && v>=y && v<y+h;
        g.fill(x,y,x+w,y+h,hover?0xff304059:active?UiStyle.SELECTED:0xff1e293a);
        if(active) g.fill(x,y,x+2,y+h,color);
        if(hover) click=run;
    }
    private void tab(GuiGraphics g,String name,int x,int y,int width,boolean active,int color,Runnable run) {
        boolean hover=u>=x && u<x+width && v>=y && v<y+18;
        if(hover) click=run;
        g.fill(x,y,x+width,y+18,active?UiStyle.SELECTED:hover?0xff304059:0xff1e293a);
        if(active) g.fill(x,y+16,x+width,y+18,color);
        g.drawCenteredString(font,fit(name,width-4),x+width/2,y+5,active?TEXT:hover?UiStyle.ACCENT:DIM);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        if(history!=null || locker!=null) {
            float s=MenuPage.scale(width,height);
            var pose=g.pose();
            pose.pushPose();
            pose.translate((width-MenuPage.W*s)/2,(height-MenuPage.H*s)/2,0);
            pose.scale(s,s,1);
            int x=(int)Math.floor(localX(mx)),y=(int)Math.floor(localY(my));
            if(history!=null && history.detail()) RoomChrome.background(g);
            else RoomChrome.draw(g,x,y,locker!=null?1:2,false,parent instanceof ArenaScreen);
            if(locker!=null) locker.draw(g,x,y);
            else history.draw(g,x,y);
            pose.popPose();
            return;
        }
        float scale=MenuPage.scale(width,height);
        float x=(width-W*scale)/2,y=(height-H*scale)/2;
        u=(mx-x)/scale; v=(my-y)/scale; click=null;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0); pose.scale(scale,scale,1);
        pose.translate((W-MenuPage.W)/2,(H-MenuPage.H)/2,0);
        MenuPage.background(g);
        pose.translate((MenuPage.W-W)/2,(MenuPage.H-H)/2,0);
        UiStyle.logo(g,7,3,26);
        g.drawString(font,fit(title.getString(),57),42,12,TEXT,false);
        tab(g,ArenaScreen.tr("spawn_back").getString(),483,8,50,false,DIM,this::onClose);
        g.fill(7,36,W-7,37,0xff36485f);
        itemTip=null;
        if(botPool()) bots(g);
        else if(knifeAdmin) knives(g,0,UiStyle.ACCENT);
        else loadout(g);
        pose.popPose();
        if(itemTip!=null) g.renderTooltip(font,Component.literal(itemTip),mx,my);
    }
    private void bots(GuiGraphics g) {
        int code=data.getInt("code"),side=code/2,group=code%2;
        String mode=data.getString("group");
        boolean personal=mode.equals("starter");
        int color=side==0?PINK:BLUE;
        boolean tabs=starter() && !standalone(parent);
        if(tabs) inventoryTabs(g,side,-1,false);
        else {
            tab(g,"T",102,8,40,side==0,PINK,()->request(mode,group,""));
            tab(g,"CT",146,8,40,side==1,BLUE,()->request(mode,2+group,""));
        }
        int x0=tabs?12:196,y0=tabs?38:8;
        tab(g,GunEditor.text("primary").getString(),x0,y0,74,group==0,UiStyle.ACCENT,()->request(mode,side*2,""));
        tab(g,GunEditor.text("secondary").getString(),x0+78,y0,74,group==1,UiStyle.ACCENT,()->request(mode,side*2+1,""));
        boolean auto=!personal && !editingEmptyPool && data.getBoolean("auto");
        if(!personal) {
            int x=tabs?176:356;
            tab(g,GunEditor.text("auto").getString(),x,y0,58,auto,UiStyle.ACCENT,()->{
                if(editingEmptyPool) editingEmptyPool=false;
                else if(!auto) request(starter()?"startReset":"botAuto",code,"");
            });
            String manual=Component.translatableWithFallback("pixelstrike.pool.manual","手动").getString();
            tab(g,manual,x+62,y0,58,!auto,UiStyle.ACCENT,()->{
                if(auto && data.getBoolean("manual")) request(starter()?"startManual":"botManual",code,"");
                else if(auto) editingEmptyPool=true;
            });
        }
        var items=data.getList("items",Tag.TAG_COMPOUND);
        int selectedCount=0;
        for(int i=0;i<items.size();i++) if(items.getCompound(i).getBoolean("allowed")) selectedCount++;
        String count=selectedCount+" / "+items.size();
        if(!starter()) {
            String heading=auto?GunEditor.text("auto").getString():GunEditor.text("allow").getString()+"   "+count;
            label(g,heading,12,43,300,color);
        }
        else if(!personal && !auto) label(g,count,tabs?308:12,43,92,DIM);
        if(items.isEmpty()) label(g,"—",14,72,40,DIM);
        if(items.size()>15) label(g,(page+1)+" / "+((items.size()+14)/15),412,43,49,DIM);
        pages(g,items.size(),15,465,36);
        for(int i=0;i<15 && page*15+i<items.size();i++) {
            var entry=items.getCompound(page*15+i);
            boolean on=entry.getBoolean("allowed");
            int x=12+i%3*173,y=62+i/3*44;
            box(g,x,y,169,40,on && !auto,color,()->{
                if(auto && on) request(starter()?"startManual":"botManual",code,entry.getString("key"));
                else request(personal?"starter":starter()?(on?"startBlock":"startAllow"):(on?"botBlock":"botAllow"),code,entry.getString("key"));
            });
            var stack=ItemStack.of(entry.getCompound("stack"));
            g.renderItem(stack,x+8,y+12);
            String name=stack.getHoverName().getString();
            if(u>=x && u<x+169 && v>=y && v<y+40) itemTip=name+"  /  "+entry.getString("key");
            label(g,fit(name,128),x+32,y+8,128,on && !auto?color:TEXT);
            label(g,starter()?"$0":"$"+entry.getInt("price"),x+32,y+23,65,PRICE);
            var state=auto?(on?Component.translatableWithFallback("pixelstrike.pool.saved","已保留"):Component.empty()):
                    GunEditor.text(on?"on":"off");
            g.drawString(font,state,x+160-font.width(state),y+23,on && !auto?color:DIM,false);
        }
    }
    private void inventoryTabs(GuiGraphics g,int side,int group,boolean knives) {
        boolean initial=group<0;
        tab(g,"T",102,8,40,side==0,PINK,()->switchSide(knives,0,group));
        tab(g,"CT",146,8,40,side==1,BLUE,()->switchSide(knives,1,group));
        int step=data.getBoolean("knifeTab")?57:71;
        for(int i=0;i<3;i++) {
            int k=i;
            tab(g,Component.translatable("pixelstrike.shop."+GROUP[i]).getString(),195+i*step,8,step-4,
                    !knives && group==i,UiStyle.ACCENT,()->load(side*30+k*10,""));
        }
        if(data.getBoolean("knifeTab"))
            tab(g,knifeText("slot"),366,8,53,knives,UiStyle.ACCENT,()->knife("knives",side,""));
        tab(g,RoomSettings.initial().getString(),
                195+(data.getBoolean("knifeTab")?4:3)*step,8,step-4,initial,UiStyle.ACCENT,
                ()->request(managing()?"startPool":"starter",side*2+1,""));
    }

    private void loadout(GuiGraphics g) {
        int code=data.getInt("code"),side=code/30,group=code%30/10;
        int color=side==0?PINK:BLUE;
        boolean knives="knives".equals(data.getString("group"));
        inventoryTabs(g,side,group,knives);
        if(knives) {
            knives(g,side,color);
            return;
        }
        var pool=new ArrayList<CompoundTag>();
        var slots=new CompoundTag[5];
        for(var e:data.getList("items",Tag.TAG_COMPOUND)) {
            var item=(CompoundTag)e;
            int i=item.getInt("slot");
            if(i<0) pool.add(item); else if(i<5) slots[i]=item;
        }
        label(g,"出战",14,43,44,color);
        label(g,"备选",202,43,94,TEXT);
        if(managing() && data.getBoolean("editGuns")) {
            if(data.contains("heldGun")) {
                var held=data.getCompound("heldGun");
                tab(g,"+ "+GunEditor.text("add").getString(),375,37,80,true,UiStyle.ACCENT,
                        ()->minecraft.setScreen(new GunEditor(this,held,code,true)));
            } else {
                label(g,GunEditor.text("hold").getString(),299,43,74,DIM);
                g.fill(375,37,455,55,0xff142537);
                g.drawCenteredString(font,"+ "+GunEditor.text("add").getString(),415,42,0xff718296);
            }
        }
        for(int i=0;i<5;i++) {
            int k=i,y=62+44*i;
            if(slots[i]==null) {
                if(!pool.isEmpty() && (i==0 || slots[i-1]!=null)) {
                    box(g,12,y,174,40,i==selected,UiStyle.ACCENT,()->selected=k);
                    g.drawCenteredString(font,"+",99,y+16,DIM);
                } else g.fill(12,y,186,y+40,0xff101c29);
                continue;
            }
            box(g,12,y,174,40,i==selected,UiStyle.ACCENT,()->selected=k);
            weapon(g,slots[i],16,y,164);
        }
        for(int i=0;i<10 && page*10+i<pool.size();i++) {
            var item=pool.get(page*10+i);
            int x=200+166*(i%2),y=62+44*(i/2);
            box(g,x,y,162,40,item.getString("key").equals(data.getString("focus")),color,
                    ()->load(side*30+group*10+selected,item.getString("key")));
            weapon(g,item,x+4,y,154);
        }
        if(pool.isEmpty()) label(g,"—",206,78,80,DIM);
        pages(g,pool.size(),10,465,36);
    }
    private void switchSide(boolean knives,int side,int group) {
        if(group<0) request(data.getString("group"),side*2+data.getInt("code")%2,"");
        else if(knives) knife("knives",side,"");
        else load(side*30+group*10,"");
    }
    private static String knifeText(String key) {
        return Component.translatable("pixelstrike.knives."+key).getString();
    }
    static void knife(String action,int side,String key) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(action,side,key));
    }
    private void knives(GuiGraphics g,int side,int color) {
        var items=data.getList("items",Tag.TAG_COMPOUND);
        String chosen=knifeAdmin?"":data.getString("chosen");
        boolean admin=managing() && data.getBoolean("editKnives");
        if(knifeAdmin) label(g,(page+1)+" / "+Math.max(1,(items.size()+14)/15),14,43,90,DIM);
        else {
            label(g,"出战",14,43,170,color);
            label(g,"备选",202,43,94,TEXT);
        }
        if(admin) {
            var held=data.getCompound("heldKnife");
            if(held.isEmpty()) label(g,knifeText("hold"),299,43,74,DIM);
            else {
                var preview=ItemStack.of(held.getCompound("stack"));
                g.renderItem(preview,351,38);
                if(u>=348 && u<372 && v>=36 && v<56) itemTip=preview.getHoverName().getString();
            }
            String add="+ "+knifeText("add");
            if(data.getBoolean("canAdd")) tab(g,add,375,37,80,true,UiStyle.ACCENT,
                    ()->knife("knifeAdd",side,held.getString("key")));
            else {
                g.fill(375,37,455,55,0xff142537);
                g.drawCenteredString(font,add,415,42,0xff718296);
            }
        }
        if(!knifeAdmin) for(var value:items) {
            var row=(CompoundTag)value;
            if(!chosen.equals(row.getString("key"))) continue;
            var stack=ItemStack.of(row.getCompound("stack"));
            g.fillGradient(12,62,186,278,UiStyle.SELECTED,0xff112033);
            g.fill(12,62,186,64,UiStyle.ACCENT);
            var pose=g.pose();
            pose.pushPose();
            pose.translate(59,91,0);
            pose.scale(5,5,1);
            g.renderItem(stack,0,0);
            pose.popPose();
            String name=stack.getHoverName().getString();
            String meta=knifeVariant(stack);
            if(u>=12 && u<186 && v>=62 && v<233 && (font.width(name)>150 || font.width(meta)>150))
                itemTip=name+"  "+meta;
            g.drawCenteredString(font,fit(name,150),99,meta.isEmpty()?198:191,TEXT);
            g.drawCenteredString(font,fit(meta,150),99,208,DIM);
            if(!chosen.equals("reset"))
                tab(g,knifeText("reset"),33,244,132,false,UiStyle.ACCENT,()->knife("knives",side,"reset"));
            break;
        }
        int columns=knifeAdmin?3:2,per=columns*5;
        for(int i=0;i<per && page*per+i<items.size();i++) {
            var row=items.getCompound(page*per+i);
            String key=row.getString("key");
            boolean equipped=key.equals(chosen);
            int x=(knifeAdmin?12:200)+(knifeAdmin?173:166)*(i%columns),y=62+44*(i/columns);
            if(knifeAdmin) g.fill(x,y,x+169,y+40,0xff1e293a);
            else box(g,x,y,162,40,equipped,UiStyle.ACCENT,()->knife("knives",side,key));
            if(!equipped && key.equals(focus())) g.fill(x,y,x+2,y+40,color);
            var stack=ItemStack.of(row.getCompound("stack"));
            g.renderItem(stack,x+9,y+12);
            boolean removable=admin && !key.equals("reset");
            String name=stack.getHoverName().getString();
            String meta=knifeVariant(stack);
            int nameWidth=removable && meta.isEmpty()?79:124,metaWidth=removable?79:124;
            if(u>=x && u<x+162 && v>=y && v<y+40 && (font.width(name)>nameWidth || font.width(meta)>metaWidth))
                itemTip=name+"  "+meta;
            label(g,fit(name,nameWidth),x+33,y+(meta.isEmpty()?16:8),nameWidth,equipped?UiStyle.ACCENT:TEXT);
            label(g,fit(meta,metaWidth),x+33,y+23,metaWidth,DIM);
            if(removable) {
                boolean confirm=key.equals(pendingRemoval);
                if(confirm) g.fill(x,y,x+2,y+40,PINK);
                tab(g,knifeText("remove")+(confirm?"?":""),x+114,y+18,44,confirm,PINK,()->{
                    if(confirm) knife("knifeRemove",side,key);
                    else pendingRemoval=key;
                });
            }
        }
        pages(g,items.size(),per,465,36);
    }
    private String fit(String text,int width) {
        return font.width(text)<=width?text:font.plainSubstrByWidth(text,width-font.width("..."))+"...";
    }
    private static String knifeVariant(ItemStack stack) {
        String base=stack.hasCustomHoverName()?stack.getItem().getName(stack).getString():"";
        var n=stack.getTag();
        if(n!=null && n.contains("CustomModelData"))
            return "#"+n.getInt("CustomModelData")+(base.isEmpty()?"":"  "+base);
        return base;
    }
    private void pages(GuiGraphics g,int count,int per,int x,int y) {
        if(page>0) tab(g,"<",x,y,26,false,DIM,()->page--);
        if((page+1)*per<count) tab(g,">",x+32,y,26,false,DIM,()->page++);
    }
    private void weapon(GuiGraphics g,CompoundTag entry,int x,int y,int w) {
        var stack=ItemStack.of(entry.getCompound("stack"));
        g.renderItem(stack,x+6,y+12);
        label(g,stack.getHoverName().getString(),x+30,y+8,w-32,TEXT);
        String price="$"+entry.getInt("price");
        label(g,price,x+30,y+23,w-32,PRICE);
        boolean edit=managing() && data.getBoolean("editGuns");
        if(entry.contains("reserve")) {
            var ammo=GunEditor.text("reserve").append(" "+entry.getInt("reserve"));
            int left=x+38+font.width(price),right=x+w-(edit?34:2);
            float scale=Math.min(1f,(right-left)/(float)font.width(ammo));
            g.pose().pushPose();
            g.pose().translate(left,y+27-4*scale,0);
            g.pose().scale(scale,scale,1);
            g.drawString(font,ammo,0,0,DIM,false);
            g.pose().popPose();
        }
        if(edit) tab(g,GunEditor.text("edit").getString(),x+w-30,y+18,30,false,UiStyle.ACCENT,
                ()->minecraft.setScreen(new GunEditor(this,entry,data.getInt("code"),false)));
    }
}
