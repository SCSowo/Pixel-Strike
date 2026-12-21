package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.GunCatalog;
import io.github.scsowo.pixelstrike.network.ArenaPackets;
import io.github.scsowo.pixelstrike.network.PixelStrikeNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

final class GunEditor extends Screen {
    private static final String[] SIDES={"CT","T",""};
    private static final int[] COLORS={CT,T,ACCENT};
    private final PersonalScreen parent;
    private final CompoundTag entry;
    private final ItemStack gun;
    private final int code;
    private final boolean adding;
    private String side;
    private EditBox price,reserve;
    private int x,y,w,col;

    static MutableComponent text(String key) { return Component.translatable("pixelstrike.guns."+key); }

    GunEditor(PersonalScreen parent,CompoundTag entry,int code,boolean adding) {
        super(text(entry.getBoolean("new")?"add":"edit"));
        this.parent=parent;
        this.entry=entry;
        this.code=code;
        this.adding=adding;
        side=entry.getString("team");
        gun=ItemStack.of(entry.getCompound("stack"));
    }

    private EditBox number(String key,int left,EditBox previous) {
        var box=new EditBox(font,left+8,y+132,col-16,12,text(key));
        box.setBordered(false);
        box.setTextColor(WHITE);
        box.setMaxLength(8);
        box.setFilter(s->s.matches("[0-9]*"));
        box.setValue(previous==null?Integer.toString(entry.getInt(key)):previous.getValue());
        return addRenderableWidget(box);
    }

    @Override protected void init() {
        w=Math.min(350,width-16);
        col=(w-40)/2;
        x=(width-w)/2; y=(height-196)/2;
        price=number("price",x+14,price);
        reserve=number("reserve",x+26+col,reserve);
        setInitialFocus(price);
        price.setHighlightPos(0);
    }

    @Override public void tick() {
        if(ShopScreen.enrolled()) {minecraft.setScreen(null);return;}
        price.tick();
        reserve.tick();
    }
    @Override public boolean isPauseScreen() {return false;}
    @Override public void onClose() {minecraft.setScreen(parent);}

    private static int number(EditBox box) {
        return box.getValue().isEmpty()?-1:Integer.parseInt(box.getValue());
    }
    private boolean valid() {
        return number(price)>0 && number(price)<=GunCatalog.MAX_PRICE
                && number(reserve)>=0 && number(reserve)<=GunCatalog.MAX_RESERVE;
    }
    private void save() {
        if(valid()) PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.GunEdit(
                code,adding,entry.getString("key"),side,number(price),number(reserve)));
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) {save();return true;}
        return super.keyPressed(key,scan,mods);
    }

    private boolean hover(double mx,double my,int left,int top,int width,int height) {
        return mx>=left && mx<left+width && my>=top && my<top+height;
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return super.mouseClicked(mx,my,button);
        if(hover(mx,my,x+w-50,y+6,36,18)) {onClose();return true;}
        if(hover(mx,my,x+14,y+161,w-28,22)) {save();return true;}
        int tab=(w-36)/3;
        for(int i=0;i<3;i++) if(hover(mx,my,x+14+i*(tab+4),y+76,tab,21)) {
            side=SIDES[i];
            return true;
        }
        for(var box:new EditBox[]{price,reserve}) if(hover(mx,my,box.getX()-8,y+125,col,23)) {
            setFocused(box);
            if(!box.mouseClicked(mx,my,button)) box.moveCursorToEnd();
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    private void field(GuiGraphics g,EditBox box,int min,int max) {
        int left=box.getX()-8;
        g.drawString(font,box.getMessage(),left,y+111,WHITE,false);
        String range=min+" - "+max;
        g.drawString(font,range,left+col-font.width(range),y+111,MUTED,false);
        g.fill(left,y+125,left+col,y+148,0xff101625);
        int line=number(box)<min || number(box)>max?T:box.isFocused()?ACCENT:0xff48576c;
        g.fill(left,y+147,left+col,y+148,line);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        parent.render(g,-1,-1,partial);
        // GUI item models and text shadows write depth above their card backgrounds.
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0,0,400);
        g.fill(0,0,width,height,0xb8060911);
        g.fillGradient(x,y,x+w,y+196,0xff202a40,0xff141c2c);
        g.fill(x,y,x+w,y+2,ACCENT);
        g.drawString(font,title,x+14,y+11,ACCENT,false);
        g.drawCenteredString(font,"ESC",x+w-32,y+11,hover(mx,my,x+w-50,y+6,36,18)?WHITE:MUTED);
        g.fill(x+14,y+29,x+w-14,y+69,0xff101829);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+21,y+33,0);
        pose.scale(2,2,1);
        g.renderItem(gun,0,0);
        pose.popPose();
        g.drawString(font,font.plainSubstrByWidth(gun.getHoverName().getString(),w-82),x+61,y+37,WHITE,false);
        String group=Component.translatable("pixelstrike.shop."+entry.getString("group")).getString();
        g.drawString(font,font.plainSubstrByWidth(group+"  /  "+entry.getString("key"),w-82),x+61,y+53,MUTED,false);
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
        boolean enabled=valid();
        g.fill(x+14,y+161,x+w-14,y+183,!enabled?0xff374057:
                hover(mx,my,x+14,y+161,w-28,22)?0xffd1c3ff:ACCENT);
        var save=text("save");
        g.drawString(font,save,x+(w-font.width(save))/2,y+168,enabled?0xff121827:MUTED,false);
        super.render(g,mx,my,partial);
        g.pose().popPose();
    }
}
