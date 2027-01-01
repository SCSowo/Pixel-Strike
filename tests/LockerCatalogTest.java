package io.github.scsowo.pixelstrike.client;

import static io.github.scsowo.pixelstrike.client.LockerCatalog.Kind.*;
import net.minecraft.nbt.CompoundTag;
import io.github.scsowo.pixelstrike.demo.Soundtrack;

public final class LockerCatalogTest {
    public static void main(String[] args) throws java.io.IOException {
        for (int side: new int[]{0,1}) {
            String team=side==1?"CT":"T";
            var data=new CompoundTag();
            data.putString("team",team);
            data.putByte("start"+team,(byte)1);
            var pistol=new LockerCatalog.Item("p",PISTOL,data,null,null,"P");
            var primary=new LockerCatalog.Item("p2",MID,data,null,null,"P2");
            assert pistol.matches(ALL,1-side) && !pistol.matches(PISTOL,1-side);
            assert pistol.matches(PISTOL,side) && pistol.matches(START,side);
            assert !pistol.matches(START,1-side) && !pistol.matches(PRIMARY,side);
            assert !primary.matches(START,side) && !primary.matches(PRIMARY,1-side);
            assert primary.matches(PRIMARY,side) && primary.matches(MID,side);
            data.putString("team","");
            assert primary.matches(MID,1-side);
        }
        var atlas=javax.imageio.ImageIO.read(LockerCatalogTest.class.getResource("/assets/pixelstrike/textures/gui/locker_albums.png"));
        var tiles=new java.util.HashSet<LockerIcon>();
        for(var song:Soundtrack.values()){
            var cover=LockerIcon.cover(song);
            assert tiles.add(cover);
            assert cover.width()==32 && cover.height()==32;
            assert cover.tw()==atlas.getWidth() && cover.th()==atlas.getHeight();
            assert cover.u()>=0 && cover.u()+cover.width()<=cover.tw();
            assert cover.v()>=0 && cover.v()+cover.height()<=cover.th();
            var tag=new CompoundTag();
            song.write(tag);
            assert Soundtrack.choices(tag).contains(song) && Soundtrack.read(tag)==song;
        }
        System.out.println("Locker team eligibility, starter categories, music snapshot and sprites passed");
    }
}
