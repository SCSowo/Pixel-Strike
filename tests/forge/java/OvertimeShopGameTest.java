package io.github.scsowo.pixelstrike.demo;

import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.gametest.*;

@GameTestHolder("pixelstrike")
@PrefixGameTestTemplate(false)
public final class OvertimeShopGameTest {
    @GameTest(template="rollback",timeoutTicks=40)
    public static void overtimeEconomy(GameTestHelper h) {
        var level=h.getLevel();
        var player=UUID.randomUUID();
        var bot=UUID.randomUUID();
        var teams=Map.of(player,true,bot,false);
        h.assertTrue(!RoundDemo.running(),"cannot isolate shop during a match");
        try {
            Shop.beginHalf(level,teams.keySet());
            h.assertTrue(Shop.boardCash(teams,player,false).getInt(player.toString())==800,"regulation cash");
            for(boolean swapped:new boolean[]{false,true}) {
                // Arrive with unequal balances, a loss streak and a surviving CT loadout.
                Shop.finish(player,false,RoundClock.Outcome.TIME,true,false,0);
                Shop.finish(bot,true,RoundClock.Outcome.TIME,false,true,0);
                Shop.credit(bot,10_000);
                Shop.equipBot(bot,false);
                h.assertTrue(Shop.armor(bot)!=null,"missing previous bot equipment");
                Shop.beginHalf(level,teams.keySet(),true);
                var sides=Map.of(player,!swapped,bot,swapped);
                var cash=Shop.boardCash(sides,player,false);
                Shop.balance(bot,cash);
                h.assertTrue(cash.getInt(player.toString())==10_000 && cash.getInt("cash")==10_000,
                        "unequal overtime starting balances");
                var losses=new CompoundTag();
                Shop.lossLevels(losses,sides);
                h.assertTrue(losses.getInt("tLoss")==1 && losses.getInt("ctLoss")==1,"loss bonus carried over");
                h.assertTrue(Shop.armor(bot)==null && Shop.stock(level,teams,player,false)
                        .equals(new BotMarket.Stock(0,0,0,0,0)),"bot equipment carried over");
                h.assertTrue(Shop.teamBuy(sides,swapped,false,false)==BotTactics.Buy.FULL,"overtime buy plan");
                Shop.credit(player,-2700);
                Shop.nextRound();
                h.assertTrue(Shop.boardCash(sides,player,false).getInt(player.toString())==7300,
                        "balance reset mid-half");
            }
        } finally {
            Shop.clear(level);
        }
        h.succeed();
    }
}
