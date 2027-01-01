package io.github.scsowo.pixelstrike.client;

import io.github.scsowo.pixelstrike.demo.KitRules;
import io.github.scsowo.pixelstrike.demo.MatchSupply;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.GuiOverlayManager;

/** A read-only input for one invocation of the installed gun pack's HUD. */
public record WatchAmmo(LivingEntity target,ItemStack gun,int capacity,int reserve) {
    // Only invoke the native renderer if our spectator hooks were actually applied.
    public interface Native {}
    private static WatchAmmo active;
    public static WatchAmmo active() {return active;}

    // The tracked entity has the display model and accessories, while the smaller
    // watch snapshot has the live counters. Never mix two guns during a switch.
    static boolean updateCopy(CompoundTag copy,CompoundTag frame) {
        if(copy==null || frame==null || frame.getString("GunId").isEmpty()
                || !copy.getString("GunId").equals(frame.getString("GunId"))
                || !frame.contains("GunCurrentAmmoCount",Tag.TAG_INT)) return false;
        copy.putInt("GunCurrentAmmoCount",frame.getInt("GunCurrentAmmoCount"));
        copy.putBoolean("HasBulletInBarrel",frame.getBoolean("HasBulletInBarrel"));
        if(frame.contains("DummyAmmo",Tag.TAG_INT)) copy.putInt("DummyAmmo",frame.getInt("DummyAmmo"));
        if(frame.contains("GunFireMode",Tag.TAG_STRING)) copy.putString("GunFireMode",frame.getString("GunFireMode"));
        return true;
    }

    static void draw(Minecraft mc,GuiGraphics g,float partial,ResourceLocation id,LivingEntity target,ItemStack slot) {
        var hand=target.getMainHandItem();
        if(slot.isEmpty() || !hand.is(slot.getItem())) return;
        var gun=hand.copy();
        var frame=slot.getTag();
        var data=gun.getTag();
        if(!updateCopy(data,frame)) return;
        var overlay=GuiOverlayManager.findOverlay(id);
        if(overlay==null || !(overlay.overlay() instanceof Native) || !(mc.gui instanceof ForgeGui gui)) {
            int rounds=data.getInt("GunCurrentAmmoCount")+(data.getBoolean("HasBulletInBarrel")?1:0);
            String value=rounds+" / "+data.getInt("DummyAmmo");
            g.drawString(mc.font,value,g.guiWidth()/2+91-mc.font.width(value),g.guiHeight()-51,0xffffff,true);
            return;
        }
        int capacity=frame.getInt("ammoCapacity");
        if(capacity<=0) capacity=MatchSupply.capacity(gun);
        if(capacity<=0) {
            var supply=KitRules.supply(data.getString("GunId"));
            if(supply!=null) capacity=supply.size();
        }
        // WatchHud cancels the ordinary pass. Use the same Forge overlay, options,
        // textures and formatting, with no changes to either entity or TaCZ's cache.
        active=new WatchAmmo(target,gun,capacity,data.getInt("DummyAmmo"));
        try {
            overlay.overlay().render(gui,g,partial,g.guiWidth(),g.guiHeight());
        } finally {
            active=null;
        }
    }
}
