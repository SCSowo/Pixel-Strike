package io.github.scsowo.pixelstrike.demo;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class ZoneEditGameTest {
    @GameTest(template="rollback")
    public static void separateDrafts(GameTestHelper h) {
        var map=new Arena();
        map.editSlot(1);
        var one=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"BuilderA"));
        var two=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"BuilderB"));
        one.setPos(1.5,70,2.5);
        two.setPos(8.5,71,9.5);
        var first=one.blockPosition();
        map.startCorner(one,"a");
        map.startCorner(two,"ct");
        one.setPos(4,72,6);
        h.assertTrue(map.corner(one).first().equals(first) && map.corner(one).zone().equals("a"),
                "another editor or movement changed the first corner");
        h.assertTrue(Arena.load(map.save(new CompoundTag())).current().isEmpty(),"draft saved in the slot");
        map.cancelCorner(one);
        h.assertTrue(map.corner(one)==null && map.corner(two).first().equals(two.blockPosition()),
                "reset affected another editor");
        map.editSlot(2);
        h.assertTrue(map.corner(two)==null,"draft carried over to a different slot");
        h.succeed();
    }
}
