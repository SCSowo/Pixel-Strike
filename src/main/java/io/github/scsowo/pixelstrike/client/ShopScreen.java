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

public final class ShopScreen extends MenuPage {
    private static ClientLevel world;
    private static int delta;
    private static long deltaUntil;
    private static CompoundTag state=new CompoundTag();
    private static SurrenderHud ballot;
    static final MatchHeader.Timers timers=new MatchHeader.Timers();
    private static final HudCountdown purchase=new HudCountdown();
    private static CombatReport report=new CombatReport(state);
    private record Card(int index,String key,int price,ItemStack stack,boolean gun,int col,int row) {}
    private final List<Card> cards=new ArrayList<>();
    private final List<String> groups=new ArrayList<>();
    private int x,y,w,h,rows;
    private final boolean fromRoom;
    private boolean tabHeld;
    private Component tip;
    private static Component tr(String key) { return Component.translatable("pixelstrike.shop."+key); }
    private ShopScreen(ListTag list,boolean fromRoom) {
        super(tr("header"));
        this.fromRoom=fromRoom;
        for(int i=0;i<list.size();i++) {
            String group=list.getCompound(i).getString("group");
            if(!groups.contains(group)) groups.add(group);
        }
        var order=List.of("pistols","smgs","rifles","gear");
        groups.sort(Comparator.comparingInt(g->order.contains(g)?order.indexOf(g):order.size()));
        var counts=new HashMap<String,Integer>();
        for (int i=0;i<list.size();i++) {
            var n=list.getCompound(i);
            String group=n.getString("group");
            int row=counts.merge(group,1,Integer::sum)-1;
            rows=Math.max(rows,row+1);
            cards.add(new Card(n.getInt("index"),n.getString("key"),n.getInt("price"),
                    ItemStack.of(n.getCompound("stack")),n.getBoolean("gun"),groups.indexOf(group),row));
        }
    }
    public static boolean enrolled() { return world!=null && world==Minecraft.getInstance().level && !state.isEmpty(); }
    static CompoundTag boardInfo() {return state.getCompound("board");}
    static boolean paused() { return enrolled() && state.getBoolean("paused"); }
    static SurrenderHud ballot() {
        return ballot!=null && enrolled() && MatchHeader.now()<ballot.expires()?ballot:null;
    }
    static int headerHeight() {
        var vote=ballot();
        return vote==null?BoardLayout.headerHeight(paused()):vote.bottom(paused());
    }
    static boolean canOpen() {
        return enrolled() && (state.contains("inBuyZone")?state.getBoolean("inBuyZone"):state.getInt("ticks")>0);
    }
    static boolean canThrow() { return enrolled() && state.getBoolean("canThrow"); }
    static void clock(io.github.scsowo.pixelstrike.demo.HudClock tick) {
        if(!enrolled() || !tick.apply(boardInfo(),state)) return;
        double now=MatchHeader.now();
        timers.sync(boardInfo(),now);
        purchase.sync(state.getInt("ticks"),state.getInt("buyTotal"),paused(),now);
    }
    public static void accept(CompoundTag tag) {
        var mc=Minecraft.getInstance();
        if(!enrolled() || tag.isEmpty() || !tag.getString("team").equals(state.getString("team"))) deltaUntil=0;
        else if(tag.getInt("cash")!=state.getInt("cash")) {
            delta=tag.getInt("cash")-state.getInt("cash");
            deltaUntil=net.minecraft.Util.getMillis()+1600;
        }
        world=mc.level;
        state=tag;
        double now=MatchHeader.now();
        timers.sync(boardInfo(),now);
        purchase.sync(tag.getInt("ticks"),tag.getInt("buyTotal"),paused(),now);
        ballot=world==null?null:SurrenderHud.read(tag,now,ballot);
        report=new CombatReport(tag);
        if(enrolled() && journey(mc.screen)) mc.setScreen(null);
        if (mc.screen instanceof ShopScreen screen && !canOpen()) screen.onClose();
        if (canOpen() && tag.contains("items") && (mc.screen==null || mc.screen instanceof ArenaScreen))
            mc.setScreen(new ShopScreen(tag.getList("items",Tag.TAG_COMPOUND),mc.screen instanceof ArenaScreen));
    }
    static void tick(Minecraft mc) {
        if (world!=mc.level) { state=new CompoundTag(); report=new CombatReport(state); ballot=null; world=mc.level; }
        while (ArenaKeys.BUY.consumeClick()) if (canOpen() && mc.screen==null)
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("shop",0,""));
    }
    protected void init() {
        if(fromRoom) {
            w=(W-24)/Math.max(1,groups.size());
            h=(H-80)/Math.max(1,rows);
            x=(W-w*groups.size())/2;
            y=10;
            return;
        }
        w=Math.min(100,(width-16)/Math.max(1,groups.size()));
        h=Math.min(38,(height-70)/Math.max(1,rows));
        x=(width-w*groups.size())/2;
        y=(height-62-h*rows)/2;
    }
    public boolean isPauseScreen() { return false; }
    private boolean boardKey(int key,int scan) {
        return key==org.lwjgl.glfw.GLFW.GLFW_KEY_TAB || minecraft.options.keyPlayerList.matches(key,scan);
    }
    boolean showingBoard() {return MatchView.shopBoard(minecraft,tabHeld);}
    public boolean keyPressed(int key,int scan,int mods) {
        if(boardKey(key,scan)) {tabHeld=true;return true;}
        if (ArenaKeys.BUY.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean keyReleased(int key,int scan,int mods) {
        if(boardKey(key,scan)) {tabHeld=false;return true;}
        return super.keyReleased(key,scan,mods);
    }
    private int price(Card c) {
        return (c.key.equals("vest") || c.key.equals("full")) && state.contains(c.key)
                ? state.getInt(c.key) : c.price;
    }
    static void armor(GuiGraphics g,Minecraft mc) {
        if (WatchView.watching() || !enrolled() || mc.player==null || !mc.player.isAlive() ||
                mc.options.hideGui || mc.screen!=null || MatchView.held(mc)) return;
        if(!boardInfo().contains("ffaLimit")) drawGear(g,mc,state,true);
    }
    static void drawGear(GuiGraphics g,Minecraft mc,CompoundTag gear,boolean local) {
        int x=g.guiWidth()/2-91,y=g.guiHeight()-67;
        g.fill(x,y,x+40,y+14,0xc4121922);
        g.renderItem(new ItemStack(gear.getBoolean("helmet") ? net.minecraft.world.item.Items.IRON_HELMET :
                net.minecraft.world.item.Items.IRON_CHESTPLATE),x,y-1);
        g.drawString(mc.font,Integer.toString(gear.getInt("armor")),x+17,y+3,0xffcbebff,false);
        if(!gear.contains("cash")) return;
        String cash="$"+gear.getInt("cash");
        g.fill(x+42,y,x+52+mc.font.width(cash),y+14,0xc4121922);
        g.drawString(mc.font,cash,x+47,y+3,0xffa6ebaa,false);
        if(!local) return; // Only the local player's purchases drive the cash animation.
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
        return enrolled() && !report.empty();
    }
    static void report(GuiGraphics g,Minecraft mc,BoardLayout layout) {
        if(hasReport()) report.draw(g,mc,layout);
    }
    private static boolean dropping(Card c) {
        return c.gun && Screen.hasControlDown();
    }
    private boolean enabled(Card c) {
        return state.getInt("ticks")>0 && state.getInt("cash")>=price(c) && (dropping(c) || !state.getCompound("unavailable").getBoolean(c.key) && (c.index>=32 || (state.getInt("blocked")&(1<<c.index))==0));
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
        if(showingBoard()) return true;
        if(fromRoom) {mx=localX(mx);my=localY(my);}
        if(button==0 && state.contains("refunds") && overAll(mx,my)) {
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request("refund",-1,"all"));
            return true;
        }
        for (var c:cards) if (over(c,mx,my)) {
            boolean drop=button==0 && dropping(c);
            boolean sell=!drop && refund(c)>0 && (button==1 || button==0 && mx>=x+w*(c.col+1)-19);
            if(!sell && (button!=0 || !enabled(c))) continue;
            PixelStrikeNetwork.CHANNEL.sendToServer(new ArenaPackets.Request(sell?"refund":drop?"buyDrop":"buy",c.index,c.key));
            return true;
        }
        return false;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        tip=null;
        if(!minecraft.isWindowActive()) tabHeld=false;
        if(showingBoard()) return;
        if(fromRoom) super.render(g,mx,my,partial);
        else renderPage(g,mx,my,partial);
        if(tip!=null) g.renderTooltip(font,tip,mx,my);
    }
    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        int accent=UiStyle.ACCENT;
        int right=x+w*groups.size();
        if(fromRoom) {
            UiStyle.logo(g,x,6,24);
            g.drawString(font,title,x+32,y+7,UiStyle.WHITE,false);
        } else {
            g.fillGradient(x-5,y-3,right+3,y+61+h*rows,0xf3202b39,0xf309101d);
            g.fill(x-5,y-3,right+3,y-1,accent);
            g.drawString(font,title,x+3,y+7,accent,false);
        }
        String cash="$"+state.getInt("cash");
        g.drawString(font,cash,right-5-font.width(cash),y+7,0xffabedbd,false);
        if (groups.size()>1) {
            int center=(fromRoom?W:width)/2;
            double now=MatchHeader.now();
            g.drawCenteredString(font,"0:"+String.format(Locale.ROOT,"%02d",(state.getInt("ticks")+19)/20),center,y+7,0xffffffff);
            if(state.getInt("buyTotal")>0) {
                g.fill(center-34,y+18,center+34,y+20,0xff374255);
                HudBar.fill(g::fill,center-34,y+18,68,2,purchase.fraction(now,0),accent);
            }
        }
        var hint=tr("drop");
        int available=right-x-(state.contains("refunds")?72:8);
        float hintScale=Math.min(1f,available/(float)Math.max(1,font.width(hint)));
        g.pose().pushPose();
        g.pose().translate(x+3,y+50+h*rows,0);
        g.pose().scale(hintScale,hintScale,1);
        g.drawString(font,hint,0,-4,Screen.hasControlDown()?accent:0xffadbdce,false);
        g.pose().popPose();
        if(state.contains("refunds")) {
            int top=y+42+h*rows;
            g.fill(right-66,top,right-3,top+16,overAll(mx,my)?0xff2d6557:0xff234037);
            g.drawCenteredString(font,tr("refundAll"),right-35,top+4,0xffadf6cf);
        }
        for (int i=0;i<groups.size();i++) {
            g.drawCenteredString(font,tr(groups.get(i)),x+i*w+w/2,y+25,accent);
        }
        for (var c:cards) {
            int l=x+c.col*w,t=y+40+c.row*h;
            boolean on=enabled(c),hover=over(c,mx,my);
            g.fill(l,t,l+w-2,t+h-2,on?(hover?0x90675b90:0x404d456b):0x1fffffff);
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
            int paid=dropping(c)?0:refund(c);
            if (hover) tip=dropping(c)?tr("drop"):paid>0?Component.translatable("pixelstrike.shop.refund",paid):name;
            if(paid>0) {
                g.fill(l+w-19,t,l+w-2,t+h-2,hover?0xff2d6557:0xff234037);
                g.drawCenteredString(font,"↶",l+w-11,t+h/2-5,0xffadf6cf);
            }
            g.drawString(font,font.substrByWidth(name,Math.max(1,w-(paid>0?44:27))).getString(),l+23,t+h/2-11,on?0xffffffff:0xff93a1b1,false);
            g.drawString(font,paid>0?"$"+paid:price(c)==0?"✓":"$"+price(c),l+23,t+h/2+1,on||paid>0?0xffabedbd:0xff93a1b1,false);
        }
    }
}
