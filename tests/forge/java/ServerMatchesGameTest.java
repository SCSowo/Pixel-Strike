package io.github.scsowo.pixelstrike.demo;

import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class ServerMatchesGameTest {
    @GameTest(template="rollback",timeoutTicks=60)
    public static void archivePages(GameTestHelper h) {
        var server=h.getLevel().getServer();
        var archive=ServerMatches.get(server);
        var game=new CompoundTag();
        game.putString("map","Test arena");
        archive.append(game);
        var menu=new CompoundTag();
        ServerMatches.get(server).page(menu,0,UUID.randomUUID());
        var latest=menu.getList("games",10).getCompound(0);
        h.assertTrue(latest.getString("map").equals("Test arena"),"New match missing from server history");
        h.assertTrue(latest.getInt("self")==-1,"Unrelated viewer treated as participant");
        h.succeed();
    }
}
