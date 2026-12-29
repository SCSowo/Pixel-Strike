package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.GunCatalog;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

final class GunEditor extends Screen {
    private static final String[] SIDES={"CT","T",""};
    private static final int[] COLORS={CT,T,ACCENT};
    private static final Component REMOVE=Component.translatable("pixelstrike.knives.remove");
    final Screen parent;
    private final CompoundTag entry;
    private final ItemStack gun;
    private final int code;
    private final boolean adding;
    private boolean confirming;
    private Button save,cancel;
    private String side;
    private EditBox price,reserve,reward;
    private int x,y,w,h;

    static MutableComponent text(String key) { return Component.translatable("pixelstrike.guns."+key); }

    GunEditor(Screen parent,CompoundTag entry,int code,boolean adding) {
        super(text(entry.getBoolean("new")?"add":"edit"));
        this.parent=parent;
        this.entry=entry;
        this.code=code;
        this.adding=adding;
        side=entry.getString("team");
        gun=ItemStack.of(entry.getCompound("stack"));
    }

    private EditBox number(String key,int left,int top,int width,EditBox previous) {
        var box=new EditBox(font,left+8,top+7,width-16,12,text(key));
        box.setBordered(false);
        box.setTextColor(WHITE);
        box.setMaxLength(8);
        box.setFilter(s->s.matches("[0-9]*"));
        box.setValue(previous==null?Integer.toString(entry.getInt(key)):previous.getValue());
        return addRenderableWidget(box);
    }

    @Override protected void init() {
        if(parent.width!=width || parent.height!=height) parent.resize(minecraft,width,height);
        w=Math.min(350,width-16);
        int col=(w-40)/2;
        h=confirming?116:entry.contains("reward")?234:196;
        x=(width-w)/2; y=(height-h)/2;
        if(confirming) {
            cancel=action(x+14,col,CommonComponents.GUI_CANCEL,ACCENT,b->onClose());
            action(x+26+col,col,REMOVE,WARNING,b->{
                cancel.active=b.active=false;
                PersonalScreen.request("gunRemove",code,entry.getString("key"));
            });
            setInitialFocus(cancel);
            return;
        }
        price=number("price",x+14,y+125,col,price);
        reserve=number("reserve",x+26+col,y+125,col,reserve);
        if(entry.contains("reward")) reward=number("reward",x+14,y+168,w-28,reward);
        boolean removable=!adding && entry.getBoolean("canRemove");
        save=action(x+14,removable?col:w-28,text("save"),ACCENT,b->save());
        if(removable) action(x+26+col,col,REMOVE,WARNING,b->confirmRemoval(true));
        setInitialFocus(price);
        price.setHighlightPos(0);
    }

    private Button action(int left,int width,Component label,int color,Button.OnPress press) {
        return addRenderableWidget(new Button(left,y+h-35,width,22,label,press,s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                g.fill(getX(),getY(),getX()+getWidth(),getY()+getHeight(),active?color:0xff374057);
                if(active && isHoveredOrFocused()) g.renderOutline(getX(),getY(),getWidth(),getHeight(),WHITE);
                g.drawString(font,label,getX()+(getWidth()-font.width(label))/2,getY()+7,active?0xff121827:MUTED,false);
            }
        });
    }

    private void confirmRemoval(boolean value) {
        confirming=value;
        rebuildWidgets();
        triggerImmediateNarration(true);
    }
    private Component heading() {return confirming?RoomChrome.text("removeGun","从全服库存移除？"):title;}
    @Override public Component getNarrationMessage() {
        return heading().copy().append("\n").append(gun.getHoverName()).append("\n").append(entry.getString("key"));
    }
    @Override public void tick() {
        parent.tick();
        if(confirming) return;
        price.tick();
        reserve.tick();
        if(reward!=null) reward.tick();
    }
    @Override public boolean isPauseScreen() {return false;}
    @Override public void onClose() {
        if(confirming && cancel.active) confirmRemoval(false);
        else minecraft.setScreen(parent);
    }

    private static int number(EditBox box) {
        return box.getValue().isEmpty()?-1:Integer.parseInt(box.getValue());
    }
    private boolean valid() {
        return number(price)>0 && number(price)<=GunCatalog.MAX_PRICE
                && number(reserve)>=0 && number(reserve)<=GunCatalog.MAX_RESERVE
                && (reward==null || number(reward)>=0 && number(reward)<=GunCatalog.MAX_REWARD);
    }
    private void save() {
        if(valid()) PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.GunEdit(
                code,adding,entry.getString("key"),side,number(price),number(reserve),reward==null?null:number(reward)));
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(!confirming && getFocused() instanceof EditBox && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) {
            save();
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }

    private boolean hover(double mx,double my,int left,int top,int width,int height) {
        return mx>=left && mx<left+width && my>=top && my<top+height;
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return super.mouseClicked(mx,my,button);
        if(hover(mx,my,x+w-50,y+6,36,18)) {onClose();return true;}
        if(confirming || my>=y+h-35) {
            boolean previous=confirming;
            boolean handled=super.mouseClicked(mx,my,button);
            // ContainerEventHandler focuses the clicked button even if it rebuilt this screen.
            if(previous!=confirming) setFocused(confirming?cancel:price);
            return handled;
        }
        int tab=(w-36)/3;
        for(int i=0;i<3;i++) if(hover(mx,my,x+14+i*(tab+4),y+76,tab,21)) {
            side=SIDES[i];
            return true;
        }
        for(var box:new EditBox[]{price,reserve,reward}) if(box!=null &&
                hover(mx,my,box.getX()-8,box.getY()-7,box.getWidth()+16,23)) {
            setFocused(box);
            if(!box.mouseClicked(mx,my,button)) box.moveCursorToEnd();
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    private void field(GuiGraphics g,EditBox box,int min,int max) {
        int left=box.getX()-8,top=box.getY()-7,col=box.getWidth()+16;
        g.drawString(font,box.getMessage(),left,top-14,WHITE,false);
        String range=min+" - "+max;
        g.drawString(font,range,left+col-font.width(range),top-14,MUTED,false);
        g.fill(left,top,left+col,top+23,0xff101625);
        int line=number(box)<min || number(box)>max?T:box.isFocused()?ACCENT:0xff48576c;
        g.fill(left,top+22,left+col,top+23,line);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        parent.render(g,-1,-1,partial);
        // GUI item models and text shadows write depth above their card backgrounds.
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0,0,400);
        g.fill(0,0,width,height,0xb8060911);
        g.fillGradient(x,y,x+w,y+h,0xff202a40,0xff141c2c);
        int color=confirming?WARNING:ACCENT;
        g.fill(x,y,x+w,y+2,color);
        g.drawString(font,heading(),x+14,y+11,color,false);
        g.drawCenteredString(font,"ESC",x+w-32,y+11,hover(mx,my,x+w-50,y+6,36,18)?WHITE:MUTED);
        g.fill(x+14,y+29,x+w-14,y+69,0xff101829);
        var icon=parent instanceof GunAdminScreen catalog?catalog.icon(gun):LockerIcon.ITEM;
        icon.draw(g,gun,x+37,y+49,40,32);
        String name=gun.getHoverName().getString();
        String detail=Component.translatable("pixelstrike.shop."+entry.getString("group")).getString()+"  /  "+entry.getString("key");
        g.drawString(font,font.plainSubstrByWidth(name,w-82),x+61,y+37,WHITE,false);
        g.drawString(font,font.plainSubstrByWidth(detail,w-82),x+61,y+53,MUTED,false);
        if(!confirming) form(g,mx,my);
        super.render(g,mx,my,partial);
        if(hover(mx,my,x+14,y+29,w-28,40) && (font.width(name)>w-82 || font.width(detail)>w-82))
            g.renderTooltip(font,Component.literal(name+"  /  "+entry.getString("key")),mx,my);
        g.pose().popPose();
    }

    private void form(GuiGraphics g,int mx,int my) {
        int tab=(w-36)/3;
        for(int i=0;i<3;i++) {
            int left=x+14+i*(tab+4);
            boolean active=side.equals(SIDES[i]);
            int color=COLORS[i];
            g.fill(left,y+76,left+tab,y+97,active?color:hover(mx,my,left,y+76,tab,21)?0xff34415b:0xff293247);
            var label=i==2?text("both"):Component.literal(SIDES[i]);
            g.drawString(font,label,left+(tab-font.width(label))/2,y+82,active?0xff121827:color,false);
        }
        field(g,price,1,GunCatalog.MAX_PRICE);
        field(g,reserve,0,GunCatalog.MAX_RESERVE);
        if(reward!=null) field(g,reward,0,GunCatalog.MAX_REWARD);
        save.active=valid();
    }
}
