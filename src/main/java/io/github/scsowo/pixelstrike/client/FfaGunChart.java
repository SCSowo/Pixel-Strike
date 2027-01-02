package io.github.scsowo.pixelstrike.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import static io.github.scsowo.pixelstrike.client.RoomChrome.text;
import static io.github.scsowo.pixelstrike.client.TaczRefit.LABEL;
import static io.github.scsowo.pixelstrike.client.UiStyle.*;

/** Read-only TaCZ chart with the room's actual damage in place of gun-pack damage. */
final class FfaGunChart {
    static final int LEFT=263,TOP=48,RIGHT=538,BOTTOM=262;
    private static final int BAR=331,MAX_WIDTH=100,ROWS=19;
    private static final int DOWN=0xffff5555,UP=0xff55ff55;
    private record Row(Component label,FfaAdjustment stat) {}
    private final List<Row> rows=new ArrayList<>();
    private final List<TaczRefit.Stat> properties;
    private final CompoundTag profile;
    private final Component heading;
    private int scroll,barWidth;

    FfaGunChart(ItemStack stack,CompoundTag profile,int distance) {
        this.profile=profile;
        properties=TaczRefit.read(stack);
        String mode=stack.hasTag()?stack.getTag().getString("GunFireMode"):"";
        String key=mode.isEmpty()?"unknown":mode.toLowerCase(Locale.ROOT);
        var caption=Component.translatable(LABEL+"fire_mode").append(Component.translatableWithFallback(LABEL+key,mode));
        if(profile.getInt("pellets")>1) caption.append("  ").append(text("ffaVolley","%s 弹丸全中",profile.getInt("pellets")));
        heading=caption;
        range(distance);
    }

    void range(int distance) {
        rows.clear();
        barWidth=0;
        int capacity=profile.getInt("capacity");
        if(capacity>0) plain(LABEL+"ammo_capacity",Integer.toString(capacity),capacity/100d);
        // Preserve the order supplied by TaCZ, including extra rows from third-party packs.
        boolean damage=false,rpm=false;
        for(var stat:properties) {
            switch(stat.key()) {
                case LABEL+"damage" -> {damage(distance);damage=true;}
                case LABEL+"head_shot" -> multiplier(stat,distance);
                case LABEL+"rpm" -> {rpm();rpm=true;}
                default -> plain(stat.key(),stat.value(),stat.fraction());
            }
        }
        if(!damage) damage(distance);
        if(!rpm) rpm();
    }

    private void plain(String key,String value,double fraction) {
        double fill=Math.min(1,Math.max(0,fraction));
        rows.add(new Row(Component.translatable(key),new FfaAdjustment(value,"",fill,fill)));
    }
    private void rpm() {
        int rpm=profile.getInt("rpm");
        plain(LABEL+"rpm",rpm+"rpm",rpm/1200d);
    }
    private void damage(int d) {
        float raw=profile.getFloat("raw"+d),body=profile.getFloat("body"+d);
        float rawHead=profile.contains("rawHead"+d)?profile.getFloat("rawHead"+d):Float.NaN;
        float head=profile.getFloat("head"+d);
        double scale=Math.max(100,Math.max(raw,Float.isNaN(rawHead)?head:rawHead));
        rows.add(new Row(Component.literal("FFA ").append(text("ffaBody","身体")),FfaAdjustment.compare(raw,body,scale,false)));
        rows.add(new Row(Component.literal("FFA ").append(text("ffaHead","爆头")),FfaAdjustment.compare(rawHead,head,scale,false)));
    }
    private void multiplier(TaczRefit.Stat stat,int d) {
        double raw=profile.getFloat("raw"+d),body=profile.getFloat("body"+d);
        if(raw>0 && body>0 && profile.contains("rawHead"+d)) {
            // Use the effective multiplier, including the 100 HP ceiling at this distance.
            double before=profile.getFloat("rawHead"+d)/raw,after=profile.getFloat("head"+d)/body;
            rows.add(new Row(Component.translatable(stat.key()),FfaAdjustment.compare(before,after,5,true)));
        } else plain(stat.key(),stat.value(),stat.fraction());
    }

    boolean scroll(double amount) {
        if(rows.size()<=ROWS || amount==0) return false;
        scroll=Math.max(0,Math.min(rows.size()-ROWS,scroll+(amount>0?-1:1)));
        return true;
    }
    void draw(GuiGraphics g,Font font) {
        // Keep the bars aligned. A high-damage rifle may need space for "500.0 → 100.0  -80.0%".
        if(barWidth==0) {
            barWidth=MAX_WIDTH;
            for(var row:rows) {
                var stat=row.stat;
                if(!stat.change().isEmpty()) {
                    int needed=font.width(stat.value())+4+font.width(stat.change());
                    barWidth=Math.min(barWidth,Math.max(40,RIGHT-BAR-14-needed));
                }
            }
        }
        int valueX=BAR+barWidth+7;
        g.fill(LEFT,TOP,RIGHT,BOTTOM,0xff161f30);
        g.drawString(font,MapScreen.shorten(font,heading.getString(),132),LEFT+7,55,WHITE,false);
        g.fill(LEFT+6,66,RIGHT-6,67,0xff36485f);
        for(int i=0;i<ROWS && i+scroll<rows.size();i++) {
            Row row=rows.get(i+scroll);
            var stat=row.stat;
            int y=70+i*10;
            int tint=stat.adjusted()>stat.original()?UP:DOWN;
            int end=stat.end(barWidth),start=stat.start(barWidth);
            boolean changed=!stat.change().isEmpty();
            if(changed && start==end) {
                if(end<barWidth) end++;
                else start--;
            }
            g.drawString(font,MapScreen.shorten(font,row.label.getString(),BAR-LEFT-10),LEFT+7,y,changed?WHITE:0xffcccccc,false);
            g.fill(BAR,y+2,BAR+barWidth,y+6,0xff050910);
            g.fill(BAR,y+2,BAR+start,y+6,0xffffffff);
            if(changed) g.fill(BAR+start,y+2,BAR+end,y+6,tint);
            int right=RIGHT-7;
            if(changed) {
                int x=right-font.width(stat.change());
                g.drawString(font,stat.change(),x,y,tint,false);
                right=x-3;
            }
            g.drawString(font,MapScreen.shorten(font,stat.value(),right-valueX),valueX,y,changed?WHITE:0xffcccccc,false);
        }
        if(rows.size()>ROWS) {
            int y=70+ROWS*10*scroll/rows.size();
            g.fill(RIGHT-3,70,RIGHT-1,260,0xff36485f);
            g.fill(RIGHT-3,y,RIGHT-1,y+ROWS*10*ROWS/rows.size(),ACCENT);
        }
    }
}
