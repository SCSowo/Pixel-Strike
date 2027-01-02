package io.github.scsowo.pixelstrike.client;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Preview and confirmation belong to this screen instance, even if the room is opened again. */
final class FfaLoadoutScreen extends MenuPage {
    private final ArenaScreen parent;
    private final int room;
    private final String token=Long.toHexString(System.nanoTime());
    private CompoundTag data;
    private GunPreview model;
    private ItemStack shown=ItemStack.EMPTY,selected=ItemStack.EMPTY;
    private static final int[] RANGES={10,25,45};
    private final Button[] ranges=new Button[RANGES.length];
    private FfaGunChart chart;
    private Button use,clear,held,saved;
    private boolean pending,showSelected;
    private int distance=10;
    private int age;

    FfaLoadoutScreen(ArenaScreen parent) {
        super(text("ffaKit","FFA 配枪"));
        this.parent=parent;
        room=parent.n.getInt("roomId");
    }
    @Override protected void init() {
        button(458,11,80,ArenaScreen.tr("spawn_back"),this::onClose);
        held=tab(12,270,120,20,text("ffaShowHeld","手持预览"),()->!showSelected,()->view(false));
        saved=tab(135,270,120,20,text("ffaSelected","当前出战配装"),()->showSelected,()->view(true));
        clear=button(263,270,112,text("ffaRotate","恢复轮换"),()->request("clear"));
        use=action(383,270,155,20,ItemStack.EMPTY,text("ffaEquip","使用手持枪"),ACCENT,()->request("equip"));
        for(int i=0;i<RANGES.length;i++) {
            int d=RANGES[i];
            ranges[i]=tab(406+i*42,49,41,17,text("ffaRange","%s 格",d),()->distance==d,()->{
                distance=d;
                chart.range(d);
            });
        }
        if(data==null && !pending) request("preview");
        else refresh();
    }
    private Button tab(int x,int y,int w,int h,Component name,BooleanSupplier selected,Runnable click) {
        return addRenderableWidget(new Button(x,y,w,h,name,b->{if(!selected.getAsBoolean()) click.run();},s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
                boolean current=selected.getAsBoolean(),over=active && isHoveredOrFocused();
                g.fill(x,y,x+w,y+h,current?SELECTED:over?0xff303d53:0xff1c283a);
                if(current) g.fill(x,y+h-2,x+w,y+h,ACCENT);
                g.drawCenteredString(font,MapScreen.shorten(font,name.getString(),w-4),x+w/2,y+h/2-4,current || over?WHITE:MUTED);
            }
        });
    }
    private void request(String action) {
        pending=true;
        refresh();
        PersonalScreen.request("ffaKit",room,action+":"+token);
    }
    private void refresh() {
        boolean equipped=showSelected || data!=null && data.getBoolean("equipped");
        held.visible=saved.visible=!selected.isEmpty() && data.contains("selectedStats");
        held.active=saved.active=!pending;
        for(Button range:ranges) range.visible=chart!=null;
        clear.visible=!selected.isEmpty();
        clear.active=!pending && !selected.isEmpty();
        use.active=!pending && model!=null && !equipped;
        use.setMessage(equipped?text("ffaUsing","已使用"):text("ffaEquip","使用手持枪"));
    }
    void accept(CompoundTag n) {
        if(room!=n.getInt("roomId") || !token.equals(n.getString("token"))) return;
        data=n;
        pending=false;
        selected=n.contains("selected")?ItemStack.of(n.getCompound("selected")):ItemStack.EMPTY;
        parent.n.putBoolean("ffaEquipped",!selected.isEmpty());
        view(false);
    }
    private void view(boolean saved) {
        showSelected=saved;
        var item=saved?selected:data.contains("gun")?ItemStack.of(data.getCompound("gun")):ItemStack.EMPTY;
        if(!ItemStack.matches(item,shown)) {
            shown=item;
            model=item.isEmpty()?null:new GunPreview(item,13,73,241,188);
        }
        chart=model==null?null:new FfaGunChart(item,saved?data.getCompound("selectedStats"):data,distance);
        refresh();
    }
    void poll(CompoundTag n) {
        if(room!=n.getInt("roomId") || !n.getBoolean("ffaKit") || parent.n.getBoolean("op")!=n.getBoolean("op"))
            ArenaScreen.returnFromMap(n,parent);
        else parent.update(n);
    }
    @Override public void tick() {if(++age%20==0) parent.request("poll","");}
    @Override public void onClose() {minecraft.setScreen(parent);}
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(model!=null && model.press(localX(x),localY(y),button)) return true;
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(model!=null && model.drag(dx/scale(width,height),dy/scale(width,height))) return true;
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if(model!=null && model.release()) return true;
        return super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double amount) {
        if(chart!=null && localX(x)>=FfaGunChart.LEFT && localX(x)<FfaGunChart.RIGHT
                && localY(y)>=FfaGunChart.TOP && localY(y)<FfaGunChart.BOTTOM) return chart.scroll(amount);
        if(model==null || !model.inside(localX(x),localY(y))) return false;
        model.zoom(amount,localX(x),localY(y));
        return true;
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        heading(g,title);
        if(use.active && data.getBoolean("changed"))
            g.drawString(font,text("ffaChanged","手持配装已变更，请重新确认"),124,16,WARNING,false);
        if(data!=null && selected.isEmpty())
            g.drawString(font,text("ffaRandom","本局轮换"),14,276,MUTED,false);
        if(model==null) {
            var message=data==null?text("ffaLoading","正在读取主手…"):data.getBoolean("noGun")?
                    text("ffaEmpty","主手拿好配装后的 TaCZ 枪械，再打开此页"):
                    text("ffaInvalid","这套配装不可用，或暂时无法计算伤害");
            g.drawCenteredString(font,message,W/2,142,WHITE);
        } else {
            g.fillGradient(12,48,255,262,0xff273348,0xff182130);
            g.drawCenteredString(font,MapScreen.shorten(font,shown.getHoverName().getString(),227),133,58,WHITE);
            model.draw(g);
            chart.draw(g,font);
        }
        super.renderPage(g,mx,my,partial);
    }
}
