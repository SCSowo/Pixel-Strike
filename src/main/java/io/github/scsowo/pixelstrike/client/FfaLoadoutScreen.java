package io.github.scsowo.pixelstrike.client;

import java.util.Locale;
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
    private Button use,clear,details,compare;
    private boolean expanded,pending,showSelected;
    private int age;

    FfaLoadoutScreen(ArenaScreen parent) {
        super(text("ffaKit","FFA 配枪"));
        this.parent=parent;
        room=parent.n.getInt("roomId");
    }
    @Override protected void init() {
        button(458,11,80,ArenaScreen.tr("spawn_back"),this::onClose);
        compare=button(12,270,274,Component.empty(),()->view(!showSelected));
        clear=button(298,270,100,text("ffaRotate","恢复轮换"),()->request("clear"));
        use=action(406,270,132,20,ItemStack.EMPTY,text("ffaEquip","使用手持枪"),ACCENT,()->request("equip"));
        details=button(327,219,199,text("ffaDetails","查看距离明细"),()->{expanded=!expanded;refresh();});
        if(data==null && !pending) request("preview");
        else refresh();
    }
    private void request(String action) {
        pending=true;
        refresh();
        PersonalScreen.request("ffaKit",room,action+":"+token);
    }
    private void refresh() {
        boolean equipped=showSelected || data!=null && data.getBoolean("equipped");
        compare.visible=!selected.isEmpty() && data.contains("selectedStats");
        compare.active=compare.visible && !pending;
        if(compare.visible) {
            var label=showSelected?text("ffaShowHeld","返回手持预览"):
                    text("ffaShowSelected","查看已装备  %s",selected.getHoverName());
            compare.setMessage(Component.literal(MapScreen.shorten(font,label.getString(),252)));
        }
        clear.active=!pending && !selected.isEmpty();
        use.active=!pending && model!=null && !equipped;
        use.setMessage(equipped?text("ffaUsing","已使用"):text("ffaEquip","使用手持枪"));
        details.visible=model!=null;
        details.setMessage(expanded?text("ffaSummary","返回概览"):text("ffaDetails","查看距离明细"));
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
            model=item.isEmpty()?null:new GunPreview(item,13,76,293,146);
        }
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
        if(model==null || !model.inside(localX(x),localY(y))) return false;
        model.zoom(amount,localX(x),localY(y));
        return true;
    }

    @Override void renderPage(GuiGraphics g,int mx,int my,float partial) {
        heading(g,title);
        if(!compare.visible) {
            var status=selected.isEmpty()?text("ffaRandom","本局轮换"):text("ffaFixed","固定用枪  %s",selected.getHoverName());
            g.drawString(font,MapScreen.shorten(font,status.getString(),273),14,276,selected.isEmpty()?MUTED:CT,false);
        }
        if(model==null) {
            var message=data==null?text("ffaLoading","正在读取主手…"):data.getBoolean("noGun")?
                    text("ffaEmpty","主手拿好配装后的 TaCZ 枪械，再打开此页"):
                    text("ffaInvalid","这套配装不可用，或暂时无法计算伤害");
            g.drawCenteredString(font,message,W/2,142,WHITE);
        } else {
            g.fillGradient(12,52,307,251,0xff273348,0xff182130);
            g.drawCenteredString(font,MapScreen.shorten(font,shown.getHoverName().getString(),270),159,63,WHITE);
            model.draw(g);
            var profile=showSelected?data.getCompound("selectedStats"):data;
            boolean volley=profile.getInt("pellets")>1;
            String mode=shown.hasTag()?shown.getTag().getString("GunFireMode"):"";
            String selector=mode.isEmpty()?"":Component.translatableWithFallback(
                    "gui.tacz.gun_refit.property_diagrams."+mode.toLowerCase(Locale.ROOT),mode).getString()+"   ·   ";
            String stats=selector+profile.getInt("rpm")+" RPM"+(volley?"   ·   "+text("ffaVolley","%s 弹丸全中",profile.getInt("pellets")).getString():"");
            g.drawCenteredString(font,MapScreen.shorten(font,stats,274),159,230,MUTED);
            g.fill(315,52,538,251,0xff161f30);
            g.fill(315,52,538,54,ACCENT);
            if(expanded) table(g,profile);
            else summary(g,profile);
            if(showSelected) g.drawString(font,text("ffaSelected","当前出战配装"),124,16,CT,false);
            else if(data.getBoolean("changed")) g.drawString(font,text("ffaChanged","手持配装已变更，请重新确认"),124,16,WARNING,false);
            else if(!selected.isEmpty() && !data.getBoolean("equipped"))
                g.drawString(font,text("ffaPreviewOnly","手持预览 · 未应用"),124,16,WARNING,false);
        }
        super.renderPage(g,mx,my,partial);
    }
    private String number(float n) {
        return n>=10000?String.format(Locale.ROOT,"%.2g",n):String.format(Locale.ROOT,"%.1f",n);
    }
    private void summary(GuiGraphics g,CompoundTag profile) {
        float raw=profile.getFloat("raw10"),body=profile.getFloat("body10");
        g.drawCenteredString(font,text("ffaBody10","10 格 · 单发身体伤害"),427,70,WHITE);
        g.drawCenteredString(font,text("ffaBase","原伤害"),372,98,MUTED);
        g.drawCenteredString(font,text("ffaFinal","FFA 实战"),481,98,CT);
        g.pose().pushPose();
        g.pose().scale(1.5f,1.5f,1);
        g.drawCenteredString(font,number(raw),248,77,WHITE);
        g.drawCenteredString(font,"→",284,77,MUTED);
        g.drawCenteredString(font,number(body),321,77,CT);
        g.pose().popPose();
        var change=number((float)(Math.abs((double)body-raw)*100/raw))+"%";
        var label=raw==body?text("ffaSame","未修正"):raw>body?
                text("ffaDown","下调 %s",change):text("ffaUp","上调 %s",change);
        g.drawCenteredString(font,label,427,144,raw==body?MUTED:raw>body?T:0xff84efc1);
        g.fill(331,169,522,170,0xff32415a);
        g.drawCenteredString(font,text("ffaHits","100 血无甲 · %s 发击倒",(int)Math.ceil(100/body)),427,187,WHITE);
    }
    private void table(GuiGraphics g,CompoundTag profile) {
        g.drawCenteredString(font,text("ffaReport","距离明细 · 100 血无甲"),427,70,WHITE);
        var columns=new Component[]{text("ffaDistance","距离"),text("ffaRaw","原身体"),text("ffaBody","身体"),text("ffaHead","爆头")};
        for(int i=0;i<4;i++) g.drawCenteredString(font,columns[i],348+52*i,97,i<2?MUTED:CT);
        int y=121;
        for(int d:new int[]{10,25,45}) {
            g.fill(328,y-8,525,y-7,0xff32415a);
            g.drawCenteredString(font,text("ffaRange","%s 格",d),348,y,WHITE);
            g.drawCenteredString(font,number(profile.getFloat("raw"+d)),400,y,MUTED);
            g.drawCenteredString(font,number(profile.getFloat("body"+d)),452,y,CT);
            g.drawCenteredString(font,number(profile.getFloat("head"+d)),504,y,CT);
            y+=32;
        }
    }
}
