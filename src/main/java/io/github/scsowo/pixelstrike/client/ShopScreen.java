package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class ShopScreen extends Screen {
    private static ClientLevel world;
    private static int delta;
    private static long deltaUntil;
    private static CompoundTag state=new CompoundTag();
    private record Card(int index,String key,int price,ItemStack stack,int col,int row) {}
    private final List<Card> cards=new ArrayList<>();
    private final List<String> groups=new ArrayList<>();
    private int x,y,w,h,rows;
    private static Component tr(String key) { return Component.translatable("pixelstrike.shop."+key); }
    private ShopScreen(ListTag list) {
        super(tr("header"));
        var counts=new HashMap<String,Integer>();
        for (int i=0;i<list.size();i++) {
            var n=list.getCompound(i);
            String group=n.getString("group");
            if (!groups.contains(group)) groups.add(group);
            int row=counts.merge(group,1,Integer::sum)-1;
            rows=Math.max(rows,row+1);
            cards.add(new Card(n.getInt("index"),n.getString("key"),n.getInt("price"),
                    ItemStack.of(n.getCompound("stack")),groups.indexOf(group),row));
        }
    }
    public static boolean enrolled() { return world!=null && world==Minecraft.getInstance().level && !state.isEmpty(); }
    static boolean paused() { return enrolled() && state.getBoolean("paused"); }
    public static void accept(CompoundTag tag) {
        var mc=Minecraft.getInstance();
        if(!enrolled() || tag.isEmpty() || !tag.getString("team").equals(state.getString("team"))) deltaUntil=0;
        else if(tag.getInt("cash")!=state.getInt("cash")) {
            delta=tag.getInt("cash")-state.getInt("cash");
            deltaUntil=net.minecraft.Util.getMillis()+1600;
        }
        world=mc.level;
        state=tag;
        if(enrolled() && journey(mc.screen)) mc.setScreen(null);
        if (mc.screen instanceof ShopScreen screen && (tag.isEmpty() || paused())) screen.onClose();
        if (enrolled() && !paused() && tag.contains("items") && (mc.screen==null || mc.screen instanceof ArenaScreen))
            mc.setScreen(new ShopScreen(tag.getList("items",Tag.TAG_COMPOUND)));
    }
    static void tick(Minecraft mc) {
        if (world!=mc.level) { state=new CompoundTag(); world=mc.level; }
        while (ArenaKeys.BUY.consumeClick()) if (enrolled() && !paused() && mc.screen==null)
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("shop",0,""));
    }
    protected void init() {
        w=Math.min(100,(width-16)/Math.max(1,groups.size()));
        h=Math.min(38,(height-56)/Math.max(1,rows));
        x=(width-w*groups.size())/2;
        y=(height-44-h*rows)/2;
    }
    public boolean isPauseScreen() { return false; }
    public boolean keyPressed(int key,int scan,int mods) {
        if (ArenaKeys.BUY.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }
    private int price(Card c) {
        return state.contains(c.key) ? state.getInt(c.key) : c.price;
    }
    static void armor(GuiGraphics g,Minecraft mc) {
        if (!enrolled() || mc.player==null || !mc.player.isAlive() ||
                mc.options.hideGui || mc.screen!=null || mc.options.keyPlayerList.isDown()) return;
        int x=g.guiWidth()/2-91,y=g.guiHeight()-67;
        g.fill(x,y,x+40,y+14,0xc4121922);
        g.renderItem(new ItemStack(state.getBoolean("helmet") ? net.minecraft.world.item.Items.IRON_HELMET :
                net.minecraft.world.item.Items.IRON_CHESTPLATE),x,y-1);
        g.drawString(mc.font,Integer.toString(state.getInt("armor")),x+17,y+3,0xffcbebff,false);
        String cash="$"+state.getInt("cash");
        g.fill(x+42,y,x+52+mc.font.width(cash),y+14,0xc4121922);
        g.drawString(mc.font,cash,x+47,y+3,0xffa6ebaa,false);
        long left=deltaUntil-net.minecraft.Util.getMillis();
        if(left>0) {
            int alpha=(int)Math.min(255,left*255/400);
            if(alpha>=5) g.drawString(mc.font,(delta>0?"+":"")+delta,x+56+mc.font.width(cash),y+3,
                    (alpha<<24)|(delta>0?0x99efac:0xff9088),true);
        }
    }
    static boolean journey(Screen screen) {
        return screen!=null && screen.getClass().getName().startsWith("journeymap.");
    }
    static void report(GuiGraphics g,Minecraft mc,int inset) {
        if(!enrolled()) return;
        var lines=state.getList("report",Tag.TAG_COMPOUND);
        if(lines.isEmpty()) return;
        int h=16+24*lines.size();
        float scale=Math.min(1f,Math.min((inset-11)/140f,(g.guiHeight()-inset-22f)/h));
        if(scale<=0) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(6,inset+15,260);
        pose.scale(scale,scale,1);
        g.fill(0,0,140,h,0xe0101722);
        var font=mc.font;
        g.drawString(font,Component.translatable("pixelstrike.report.received"),5,4,0xffbcdaf1,false);
        for(int i=0;i<lines.size();i++) {
            var n=lines.getCompound(i);
            int y=16+i*24;
            g.fill(0,y,140,y+1,0x45496380);
            String hp=n.getInt("hp")+" HP";
            g.drawString(font,font.plainSubstrByWidth(n.getString("name"),89),5,y+3,n.getBoolean("friendly")?0xff87caff:0xffffffff,false);
            g.drawString(font,hp,135-font.width(hp),y+3,0xffff9688,false);
            var hits=Component.translatable("pixelstrike.report.hits",n.getInt("hits"),n.getInt("heads"));
            g.drawString(font,font.plainSubstrByWidth(n.getString("weapon"),Math.max(1,126-font.width(hits))),5,y+14,0xffb6c8db,false);
            g.drawString(font,hits,135-font.width(hits),y+14,0xffb6c8db,false);
        }
        pose.popPose();
    }
    private boolean enabled(Card c) {
        return state.getInt("ticks")>0 && state.getInt("cash")>=price(c) && (state.getInt("blocked")&(1<<c.index))==0;
    }
    private boolean over(Card c,double mx,double my) {
        int l=x+w*c.col,t=y+40+h*c.row;
        return mx>=l && mx<l+w-2 && my>=t && my<t+h-2;
    }
    public boolean mouseClicked(double mx,double my,int button) {
        for (var c:cards) if (button==0 && over(c,mx,my) && enabled(c)) {
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("buy",c.index,c.key));
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    public void render(GuiGraphics g,int mx,int my,float partial) {
        int accent="T".equals(state.getString("team"))?0xffff9bbf:0xff9cddff;
        int right=x+w*groups.size();
        g.fillGradient(x-5,y-3,right+3,y+44+h*rows,0xf3202b39,0xf309101d);
        g.fill(x-5,y-3,right+3,y-1,accent);
        g.drawString(font,title,x+3,y+7,accent,false);
        String cash="$"+state.getInt("cash");
        g.drawString(font,cash,right-5-font.width(cash),y+7,0xffabedbd,false);
        if (groups.size()>1) g.drawCenteredString(font,"0:"+String.format(Locale.ROOT,"%02d",(state.getInt("ticks")+19)/20),width/2,y+7,0xffffffff);
        for (int i=0;i<groups.size();i++) g.drawCenteredString(font,tr(groups.get(i)),x+i*w+w/2,y+25,accent);
        Component tip=null;
        for (var c:cards) {
            int l=x+c.col*w,t=y+40+c.row*h;
            boolean on=enabled(c),hover=over(c,mx,my);
            g.fill(l,t,l+w-2,t+h-2,on?(hover?0x704d859e:0x323d83a0):0x1fffffff);
            if (on && hover) g.fill(l,t,l+2,t+h-2,accent);
            g.renderItem(c.stack,l+4,t+(h-16)/2);
            Component name=switch(c.key) {
                case "full" -> tr(price(c)==350?"helmet":"full");
                case "vest","kit" -> tr(c.key);
                default -> c.stack.getHoverName();
            };
            if (hover) tip=name;
            g.drawString(font,font.substrByWidth(name,w-27).getString(),l+23,t+h/2-11,on?0xffffffff:0xff93a1b1,false);
            g.drawString(font,price(c)==0?"✓":"$"+price(c),l+23,t+h/2+1,on?0xffabedbd:0xff93a1b1,false);
        }
        if (tip!=null) g.renderTooltip(font,tip,mx,my);
    }
}
