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
        h=Math.min(38,(height-70)/Math.max(1,rows));
        x=(width-w*groups.size())/2;
        y=(height-62-h*rows)/2;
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
        if (WatchView.watching() || !enrolled() || mc.player==null || !mc.player.isAlive() ||
                mc.options.hideGui || mc.screen!=null || MatchView.held(mc)) return;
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
    static boolean hasReport() {
        return enrolled() && !state.getList("report",Tag.TAG_COMPOUND).isEmpty();
    }
    static void report(GuiGraphics g,Minecraft mc,BoardLayout layout) {
        if(!hasReport()) return;
        var lines=state.getList("report",Tag.TAG_COMPOUND);
        int height=33+lines.size()*49;
        float scale=Math.min((layout.sidebar()-11)/206f,(g.guiHeight()-layout.reportY()-6f)/height);
        if(scale<=0) return;
        var pose=g.pose();
        pose.pushPose();
        pose.translate(5,layout.reportY(),260);
        pose.scale(scale,scale,1);
        var font=mc.font;
        g.fillGradient(0,0,206,height,0xfc142234,0xfa0b121c);
        g.fill(0,0,206,17,0xff31465b);
        g.drawString(font,state.getBoolean("previous")?"上回合对战报告":"对战报告",6,4,0xffffffff,false);
        g.drawString(font,"造成",148,4,0xff8fd7ff,false);
        g.drawString(font,"受到",178,4,0xffffa698,false);
        g.drawString(font,"武器",33,20,0xffbccbdc,false);
        g.drawCenteredString(font,"命中",104,20,0xffbccbdc);
        g.drawCenteredString(font,"头 / 其他",145,20,0xffbccbdc);
        g.drawCenteredString(font,"伤害",189,20,0xffbccbdc);
        for(int i=0;i<lines.size();i++) {
            var n=lines.getCompound(i);
            int y=32+i*49;
            g.fill(0,y,206,y+14,0xff233348);
            g.drawString(font,font.plainSubstrByWidth(n.getString("name"),136),6,y+2,0xffffffff,false);
            if(n.getBoolean("kill") || n.getBoolean("death")) {
                boolean won=n.getBoolean("kill");
                g.drawCenteredString(font,won?"已击败":"击败你",180,y+2,won?0xff8fd7ff:0xffffa698);
            }
            if(n.hasUUID("id")) MatchView.face(g,mc,n.getUUID("id"),4,y+19,23);
            exchange(g,mc,n,"out",y+15,0xff8fd7ff);
            exchange(g,mc,n,"",y+31,0xffffa698);
        }
        pose.popPose();
    }
    private static void exchange(GuiGraphics g,Minecraft mc,CompoundTag n,String k,int y,int color) {
        var font=mc.font;
        int hp=n.getInt(k+"hp"),head=n.getInt(k+"headHp");
        g.fill(31,y,204,y+15,0xff162132);
        g.fill(31,y,31+Math.min(173,Math.round(hp*1.73f)),y+15,0x38000000|(color&0xffffff));
        g.fill(31,y,33,y+15,color);
        g.drawString(font,font.plainSubstrByWidth(n.getString(k+"weapon"),53),36,y+3,0xffe1ecfa,false);
        g.drawCenteredString(font,Integer.toString(n.getInt(k+"hits")),104,y+3,0xffccdbea);
        g.drawCenteredString(font,head+" / "+(hp-head),145,y+3,0xffe3edf6);
        g.drawCenteredString(font,Integer.toString(hp),189,y+3,color);
    }
    private boolean enabled(Card c) {
        return state.getInt("ticks")>0 && state.getInt("cash")>=price(c) && !state.getCompound("unavailable").getBoolean(c.key) && (c.index>=32 || (state.getInt("blocked")&(1<<c.index))==0);
    }
    private boolean over(Card c,double mx,double my) {
        int l=x+w*c.col,t=y+40+h*c.row;
        return mx>=l && mx<l+w-2 && my>=t && my<t+h-2;
    }
    private static int refund(Card card) {return state.getCompound("refunds").getInt(card.key);}
    private boolean overAll(double mx,double my) {
        int right=x+w*groups.size();
        return mx>=right-66 && mx<right-3 && my>=y+42+h*rows && my<y+58+h*rows;
    }
    public boolean mouseClicked(double mx,double my,int button) {
        if(button==0 && state.contains("refunds") && overAll(mx,my)) {
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("refund",-1,"all"));
            return true;
        }
        for (var c:cards) if (over(c,mx,my)) {
            boolean sell=refund(c)>0 && (button==1 || button==0 && mx>=x+w*(c.col+1)-19);
            if(!sell && (button!=0 || !enabled(c))) continue;
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(sell?"refund":"buy",c.index,c.key));
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    public void render(GuiGraphics g,int mx,int my,float partial) {
        int accent="T".equals(state.getString("team"))?0xffff9bbf:0xff9cddff;
        int right=x+w*groups.size();
        g.fillGradient(x-5,y-3,right+3,y+61+h*rows,0xf3202b39,0xf309101d);
        g.fill(x-5,y-3,right+3,y-1,accent);
        g.drawString(font,title,x+3,y+7,accent,false);
        String cash="$"+state.getInt("cash");
        g.drawString(font,cash,right-5-font.width(cash),y+7,0xffabedbd,false);
        if (groups.size()>1) g.drawCenteredString(font,"0:"+String.format(Locale.ROOT,"%02d",(state.getInt("ticks")+19)/20),width/2,y+7,0xffffffff);
        if(state.contains("refunds")) {
            int top=y+42+h*rows;
            g.fill(right-66,top,right-3,top+16,overAll(mx,my)?0xff2d6557:0xff234037);
            g.drawCenteredString(font,tr("refundAll"),right-35,top+4,0xffadf6cf);
        }
        for (int i=0;i<groups.size();i++) {
            g.drawCenteredString(font,tr(groups.get(i)),x+i*w+w/2,y+25,accent);
        }
        Component tip=null;
        for (var c:cards) {
            int l=x+c.col*w,t=y+40+c.row*h;
            boolean on=enabled(c),hover=over(c,mx,my);
            g.fill(l,t,l+w-2,t+h-2,on?(hover?0x704d859e:0x323d83a0):0x1fffffff);
            if (on && hover) g.fill(l,t,l+2,t+h-2,accent);
            g.renderItem(c.stack,l+4,t+(h-16)/2);
            Component name=switch(c.key) {
                case "full" -> tr(price(c)==350 || refund(c)==350?"helmet":"full");
                case "vest","kit" -> tr(c.key);
                default -> c.stack.getHoverName();
            };
            int count=state.getCompound("teammates").getInt(c.key);
            for(int i=0;i<Math.min(4,count);i++) {
                int dot=l+4+4*i;
                g.fill(dot,t+h-6,dot+3,t+h-3,accent);
            }
            int paid=refund(c);
            if (hover) tip=paid>0?Component.translatable("pixelstrike.shop.refund",paid):name;
            if(paid>0) {
                g.fill(l+w-19,t,l+w-2,t+h-2,hover?0xff2d6557:0xff234037);
                g.drawCenteredString(font,"↶",l+w-11,t+h/2-5,0xffadf6cf);
            }
            g.drawString(font,font.substrByWidth(name,Math.max(1,w-(paid>0?44:27))).getString(),l+23,t+h/2-11,on?0xffffffff:0xff93a1b1,false);
            g.drawString(font,paid>0?"$"+paid:price(c)==0?"✓":"$"+price(c),l+23,t+h/2+1,on||paid>0?0xffabedbd:0xff93a1b1,false);
        }
        if (tip!=null) g.renderTooltip(font,tip,mx,my);
    }
}
