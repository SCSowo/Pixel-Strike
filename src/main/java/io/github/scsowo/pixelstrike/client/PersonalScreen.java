package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class PersonalScreen extends Screen {
    private static final int W=540,H=296,BLUE=0xff97d9ff,PINK=0xffff9abb,PRICE=0xff72ead1,
            TEXT=0xffe8f2ff,DIM=0xffa1b6c9;
    private final CompoundTag data;
    private final ReviewPanel review;
    private final Screen parent;
    private int selected,page;
    private double u,v;
    private Runnable click;
    private static final String[] GROUP={"pistols","smgs","rifles"};

    PersonalScreen(CompoundTag data) {this(data,null);}
    PersonalScreen(CompoundTag data,Screen parent) {
        super(Component.translatable("pixelstrike.menu."+("records".equals(data.getString("msg"))?"review":"loadout")));
        this.data=data;
        this.parent=parent;
        review="records".equals(data.getString("msg"))
                ?new ReviewPanel(data.getList("games",Tag.TAG_COMPOUND),this::onClose):null;
        selected=data.getInt("code")%10;
        if(!data.getString("focus").isEmpty()) {
            int pending=0;
            for(var row:data.getList("items",Tag.TAG_COMPOUND)) {
                var entry=(CompoundTag)row;
                if(entry.getString("key").equals(data.getString("focus"))) {
                    if(entry.getInt("slot")<0) page=pending/10;
                    else selected=entry.getInt("slot");
                    break;
                }
                if(entry.getInt("slot")<0) pending++;
            }
        }
    }
    static void load(int code,String key) {
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("loadout",code,key));
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        if(parent!=null) {minecraft.setScreen(parent);return;}
        super.onClose();
        PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("open",0,""));
    }
    @Override public void tick(){if(ShopScreen.enrolled()) minecraft.setScreen(null);}
    private float reviewScale() {
        return Math.min((width-12f)/ReviewPanel.W,(height-12f)/ReviewPanel.H);
    }
    private double localX(double x) {return (x-width*.5)/reviewScale()+ReviewPanel.W*.5;}
    private double localY(double y) {return (y-height*.5)/reviewScale()+ReviewPanel.H*.5;}
    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(review!=null && localX(x)>=0 && localX(x)<ReviewPanel.LEFT && amount!=0) {
            review.move(amount<0?1:-1);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(review!=null) return button==0 && review.click(localX(x),localY(y));
        if(button!=0 || click==null) return false;
        var run=click;
        click=null;
        run.run();
        return true;
    }
    private void label(GuiGraphics g,String str,int x,int y,int width,int color) {
        g.drawString(font,font.plainSubstrByWidth(str,width),x,y,color,false);
    }
    private void box(GuiGraphics g,int x,int y,int w,int h,boolean active,int color,Runnable run) {
        boolean hover=u>=x && u<x+w && v>=y && v<y+h;
        g.fill(x,y,x+w,y+h,hover?0xff30465a:active?UiStyle.SELECTED:0xff142537);
        if(active) g.fill(x,y,x+2,y+h,color);
        if(hover) click=run;
    }
    private void tab(GuiGraphics g,String name,int x,int y,int width,boolean active,int color,Runnable run) {
        box(g,x,y,width,18,active,color,run);
        g.drawCenteredString(font,name,x+width/2,y+5,active?color:DIM);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        renderBackground(g);
        if(review!=null) {
            float s=reviewScale();
            var pose=g.pose();
            pose.pushPose();
            pose.translate((width-ReviewPanel.W*s)/2,(height-ReviewPanel.H*s)/2,0);
            pose.scale(s,s,1);
            review.render(new ReviewPainter(g,minecraft),localX(mx),localY(my));
            pose.popPose();
            return;
        }
        float scale=Math.min(1.25f,Math.min((width-12f)/W,(height-12f)/H));
        float x=(width-W*scale)/2,y=(height-H*scale)/2;
        u=(mx-x)/scale; v=(my-y)/scale; click=null;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,0); pose.scale(scale,scale,1);
        g.fillGradient(0,0,W,H,0xfd122234,0xfd08111d);
        g.fill(0,0,W,1,UiStyle.ACCENT);
        g.drawString(font,title,14,14,TEXT,false);
        tab(g,"ESC",483,8,44,false,DIM,this::onClose);
        loadout(g);
        pose.popPose();
    }
    private void loadout(GuiGraphics g) {
        int code=data.getInt("code"),side=code/30,group=code%30/10;
        int color=side==0?PINK:BLUE;
        tab(g,"T",102,8,40,side==0,PINK,()->load(group*10,""));
        tab(g,"CT",145,8,40,side==1,BLUE,()->load(30+group*10,""));
        for(int i=0;i<3;i++) {
            int k=i;
            tab(g,Component.translatable("pixelstrike.shop."+GROUP[i]).getString(),195+i*88,8,85,
                    group==i,UiStyle.ACCENT,()->load(side*30+k*10,""));
        }
        var pool=new ArrayList<CompoundTag>();
        var slots=new CompoundTag[5];
        for(var e:data.getList("items",Tag.TAG_COMPOUND)) {
            var item=(CompoundTag)e;
            int i=item.getInt("slot");
            if(i<0) pool.add(item); else if(i<5) slots[i]=item;
        }
        label(g,"出战  /  选择槽位",14,43,160,color);
        label(g,"备选  /  点击替换",202,43,160,TEXT);
        if(data.getBoolean("editGuns")) {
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
        boolean edit=data.getBoolean("editGuns");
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
