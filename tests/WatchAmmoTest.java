package io.github.scsowo.pixelstrike.client;

import net.minecraft.nbt.CompoundTag;

public final class WatchAmmoTest {
    public static void main(String[] args) {
        var hand=new CompoundTag();
        hand.putString("GunId","tacz:m4a1");
        hand.putString("GunDisplayId","pack:skin");
        hand.putInt("GunCurrentAmmoCount",29);
        hand.putBoolean("HasBulletInBarrel",true);
        hand.putInt("DummyAmmo",90);
        hand.putString("GunFireMode","AUTO");
        var frame=new CompoundTag();
        frame.putString("GunId","tacz:m4a1");
        frame.putString("GunDisplayId","ignored:other");
        frame.putInt("GunCurrentAmmoCount",0);
        frame.putInt("DummyAmmo",73);
        frame.putString("GunFireMode","SEMI");
        var copy=hand.copy();
        assert WatchAmmo.updateCopy(copy,frame);
        assert copy.getString("GunDisplayId").equals("pack:skin");
        assert copy.getInt("GunCurrentAmmoCount")==0 && !copy.getBoolean("HasBulletInBarrel");
        assert copy.getInt("DummyAmmo")==73 && copy.getString("GunFireMode").equals("SEMI");
        assert hand.getInt("GunCurrentAmmoCount")==29 && hand.getBoolean("HasBulletInBarrel");
        assert hand.getInt("DummyAmmo")==90 && hand.getString("GunFireMode").equals("AUTO");
        assert !frame.contains("HasBulletInBarrel");
        frame.putBoolean("HasBulletInBarrel",true);
        frame.putInt("GunCurrentAmmoCount",39);
        assert WatchAmmo.updateCopy(copy,frame) && copy.getBoolean("HasBulletInBarrel");
        assert copy.getInt("GunCurrentAmmoCount")==39;
        frame.putString("GunId","tacz:ak47");
        assert !WatchAmmo.updateCopy(hand,frame) && hand.getInt("GunCurrentAmmoCount")==29;
        frame.putString("GunId","tacz:m4a1");
        frame.remove("GunCurrentAmmoCount");
        assert !WatchAmmo.updateCopy(hand,frame);
        assert !WatchAmmo.updateCopy(null,frame) && !WatchAmmo.updateCopy(hand,null);
        assert WatchAmmo.active()==null;
        System.out.println("Spectator ammo snapshots passed");
    }
}
